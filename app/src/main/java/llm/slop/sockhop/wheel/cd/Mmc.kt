// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * USB の CD ドライブと話す（USB Mass Storage の Bulk-Only Transport で、SCSI・MMC の命令を送る）。
 * 音楽の CD はファイルとして読めない（ファイルシステムがない）ので、セクターを直接読む（READ CD）。
 * 端末のカーネルがドライブをつかんでいたら、外してから使う（claimInterface の force）
 */
class Mmc private constructor(
    private val conn: UsbDeviceConnection,
    private val intf: UsbInterface,
    private val bulkIn: UsbEndpoint,
    private val bulkOut: UsbEndpoint,
) : Closeable, SectorSource {
    /** ドライブの名前（INQUIRY。オフセットを覚えるのに使う） */
    var name = ""
        internal set

    override fun read(lba: Int, count: Int): ByteArray = readCd(lba, count)

    private var tag = 1

    /** 命令の失敗。[sense] はドライブが答えた理由（キー・ASC） */
    class Failed(message: String, val sense: Sense? = null) : IOException(message)

    data class Sense(val key: Int, val asc: Int, val ascq: Int) {
        /** ディスクが入っていない */
        val noDisc get() = key == NOT_READY && asc == ASC_NO_MEDIUM
        /** 抜かれた・入れ替えられた */
        val discGone get() = noDisc || key == UNIT_ATTENTION && asc == ASC_MEDIUM_CHANGED
        /** 入ったばかりで、まだ回り始め */
        val becomingReady get() = key == NOT_READY && asc == ASC_BECOMING_READY || key == UNIT_ATTENTION
    }

    /** 周辺機器の種類（5 が CD・DVD）と、メーカー・機種・版の名前 */
    fun inquiry(): Pair<Int, String> {
        val b = command(byteArrayOf(INQUIRY, 0, 0, 0, INQUIRY_LEN.toByte(), 0), INQUIRY_LEN)
        fun text(from: Int, to: Int) = String(b, from, to - from, Charsets.US_ASCII).trim()
        return (b[0].toInt() and 0x1F) to listOf(text(8, 16), text(16, 32), text(32, 36)).filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** ディスクが読めるか。読めなければ理由（入っていない・回り始め） */
    fun ready(): Sense? = try {
        command(ByteArray(6), 0)
        null
    } catch (e: Failed) {
        e.sense ?: Sense(NOT_READY, 0, 0)
    }

    fun toc(): Toc? {
        val cdb = byteArrayOf(READ_TOC, 0, 0, 0, 0, 0, 1, (TOC_LEN shr 8).toByte(), TOC_LEN.toByte(), 0)
        return Toc.parse(command(cdb, TOC_LEN))
    }

    /** 音楽のセクターを読む（[count] セクター × 2352 バイト） */
    fun readCd(lba: Int, count: Int): ByteArray {
        val cdb = ByteArray(12)
        cdb[0] = READ_CD
        cdb[1] = (CDDA shl 2).toByte()
        ByteBuffer.wrap(cdb, 2, 4).order(ByteOrder.BIG_ENDIAN).putInt(lba)
        cdb[6] = (count shr 16).toByte(); cdb[7] = (count shr 8).toByte(); cdb[8] = count.toByte()
        cdb[9] = USER_DATA
        return command(cdb, count * Toc.SECTOR_BYTES)
    }

    /** ディスクを出す */
    fun eject() { runCatching { command(byteArrayOf(START_STOP, 0, 0, 0, EJECT, 0), 0) } }

    override fun close() {
        runCatching { conn.releaseInterface(intf) }
        conn.close()
    }

    /** 命令を送り、[length] バイト受け取り、状態を受け取る。失敗なら理由を聞いて [Failed] */
    private fun command(cdb: ByteArray, length: Int): ByteArray {
        val data = transfer(cdb, length)
        val status = status()
        if (status != 0) {
            val sense = if (cdb[0] == REQUEST_SENSE) null else requestSense()
            throw Failed("command 0x%02x failed (status $status, sense $sense)".format(cdb[0]), sense)
        }
        return data
    }

    private fun requestSense(): Sense? = runCatching {
        val b = transfer(byteArrayOf(REQUEST_SENSE, 0, 0, 0, SENSE_LEN.toByte(), 0), SENSE_LEN)
        status()
        Sense(b[2].toInt() and 0x0F, b[12].toInt() and 0xFF, b[13].toInt() and 0xFF)
    }.getOrNull()

    private fun transfer(cdb: ByteArray, length: Int): ByteArray {
        val cbw = ByteBuffer.allocate(CBW_LEN).order(ByteOrder.LITTLE_ENDIAN)
        cbw.putInt(CBW_SIGNATURE).putInt(tag++).putInt(length)
        cbw.put(if (length > 0) DIR_IN else 0).put(0).put(cdb.size.toByte()).put(cdb.copyOf(CDB_MAX))
        if (conn.bulkTransfer(bulkOut, cbw.array(), CBW_LEN, TIMEOUT_MS) != CBW_LEN) {
            clearHalt(bulkOut)
            throw Failed("command not sent")
        }
        val data = ByteArray(length)
        var got = 0
        while (got < length) {
            val n = conn.bulkTransfer(bulkIn, data, got, minOf(CHUNK, length - got), TIMEOUT_MS)
            if (n <= 0) { clearHalt(bulkIn); break }
            got += n
        }
        return data
    }

    private fun status(): Int {
        val csw = ByteArray(CSW_LEN)
        var n = conn.bulkTransfer(bulkIn, csw, CSW_LEN, TIMEOUT_MS)
        if (n != CSW_LEN) { clearHalt(bulkIn); n = conn.bulkTransfer(bulkIn, csw, CSW_LEN, TIMEOUT_MS) }
        if (n != CSW_LEN) throw Failed("no status")
        val b = ByteBuffer.wrap(csw).order(ByteOrder.LITTLE_ENDIAN)
        if (b.getInt(0) != CSW_SIGNATURE) throw Failed("bad status")
        return csw[12].toInt() and 0xFF
    }

    private fun clearHalt(ep: UsbEndpoint) {
        conn.controlTransfer(UsbConstants.USB_DIR_OUT or UsbConstants.USB_TYPE_STANDARD or RECIPIENT_ENDPOINT,
            CLEAR_FEATURE, ENDPOINT_HALT, ep.address, null, 0, TIMEOUT_MS)
    }

    companion object {
        private const val CBW_SIGNATURE = 0x43425355
        private const val CSW_SIGNATURE = 0x53425355
        private const val CBW_LEN = 31
        private const val CSW_LEN = 13
        private const val CDB_MAX = 16
        private const val DIR_IN = 0x80.toByte()
        private const val CHUNK = 16384
        private const val TIMEOUT_MS = 20_000
        private const val RECIPIENT_ENDPOINT = 0x02
        private const val CLEAR_FEATURE = 1
        private const val ENDPOINT_HALT = 0
        private const val INQUIRY = 0x12.toByte()
        private const val INQUIRY_LEN = 36
        private const val REQUEST_SENSE = 0x03.toByte()
        private const val SENSE_LEN = 18
        private const val READ_TOC = 0x43.toByte()
        private const val TOC_LEN = 804
        private const val READ_CD = 0xBE.toByte()
        private const val CDDA = 1
        private const val USER_DATA = 0x10.toByte()
        private const val START_STOP = 0x1B.toByte()
        private const val EJECT = 0x02.toByte()
        private const val NOT_READY = 2
        private const val UNIT_ATTENTION = 6
        private const val ASC_NO_MEDIUM = 0x3A
        private const val ASC_BECOMING_READY = 0x04
        private const val ASC_MEDIUM_CHANGED = 0x28
        const val MASS_STORAGE = 8
        private const val BULK_ONLY = 0x50
        /** CD・DVD ドライブの種類 */
        const val TYPE_CDROM = 5

        /** Mass Storage（Bulk-Only）の口。ないなら null */
        fun storageInterface(d: UsbDevice): UsbInterface? = (0 until d.interfaceCount).map { d.getInterface(it) }
            .firstOrNull { it.interfaceClass == MASS_STORAGE && it.interfaceProtocol == BULK_ONLY }

        /** ドライブを開く（許可をもらってから）。開けなければ null */
        fun open(usb: UsbManager, d: UsbDevice): Mmc? {
            val intf = storageInterface(d) ?: return null
            val eps = (0 until intf.endpointCount).map { intf.getEndpoint(it) }.filter { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK }
            val inEp = eps.firstOrNull { it.direction == UsbConstants.USB_DIR_IN }
            val outEp = eps.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT }
            val conn = if (inEp != null && outEp != null) usb.openDevice(d) else null
            if (conn == null || inEp == null || outEp == null) return null
            // カーネルがつかんでいたら外して使う（force）
            if (!conn.claimInterface(intf, true)) { conn.close(); return null }
            return Mmc(conn, intf, inEp, outEp)
        }
    }
}
