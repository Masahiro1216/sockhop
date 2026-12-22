// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.zip.CRC32

/** セクターを読む口（本物はドライブ [Mmc]、テストでは作り物） */
fun interface SectorSource {
    fun read(lba: Int, count: Int): ByteArray
}

/**
 * 曲の音を読む。読み取り位置のずれ（[offset] サンプル）を直し、ディスクの外（先頭より前・終わりより後）は無音にする。
 * 読めないときは読み直し、それでもだめなら1セクターずつ。読めないセクターは無音にして数える。
 * CD が抜かれた・入れ替えられたときは、無音にせずそこで止める
 */
class TrackReader(private val source: SectorSource, private val discEnd: Int, private val offset: Int) {
    /** 1回読んだ結果: 音の CRC32（2回読みで比べる）、読めなかったセクターの数 */
    data class Pass(val crc32: Long, val unreadable: Int)

    /**
     * [startLba] から [endLba] の手前までの曲を、ずれを直して読み、[out] に書く（CD の音のまま）。
     * [listen] には読んだ順に音を渡す（チェックサムなど）。[progress] は読んだセクター数
     */
    fun pass(startLba: Int, endLba: Int, out: File, listen: (ByteArray) -> Unit = {}, progress: (Int) -> Unit = {}): Pass {
        val crc = CRC32()
        var bad = 0
        out.outputStream().buffered().use { o ->
            var s = startLba.toLong() * SPS + offset
            val end = endLba.toLong() * SPS + offset
            while (s < end) {
                val n = minOf(CHUNK_SAMPLES.toLong(), end - s).toInt()
                val (pcm, unreadable) = samples(s, n)
                bad += unreadable
                crc.update(pcm)
                listen(pcm)
                o.write(pcm)
                s += n
                progress(((s - offset) / SPS - startLba).toInt())
            }
        }
        return Pass(crc.value, bad)
    }

    /** サンプル [from] から [count] 個（ずれは直してある位置で）。ディスクの外は無音 */
    fun samples(from: Long, count: Int): Pair<ByteArray, Int> {
        val out = ByteArray(count * BYTES)
        val first = Math.floorDiv(from, SPS.toLong()).toInt()
        val last = Math.floorDiv(from + count - 1, SPS.toLong()).toInt()
        val lo = maxOf(first, 0)
        val hi = minOf(last, discEnd - 1)
        if (lo > hi) return out to 0
        val (data, bad) = sectors(lo, hi - lo + 1)
        // data の先頭はセクター lo の頭。欲しいのはサンプル from から
        val skip = (from - lo.toLong() * SPS) * BYTES
        val srcFrom = maxOf(skip, 0L).toInt()
        val dstFrom = maxOf(-skip, 0L).toInt()
        val len = minOf(data.size - srcFrom, out.size - dstFrom)
        if (len > 0) data.copyInto(out, dstFrom, srcFrom, srcFrom + len)
        return out to bad
    }

    /** オフセット探し用: 曲の前後に [margin] サンプルずつ足した範囲を、32 ビットずつ（ずれは直さない。4 分の曲で約 40 MB） */
    fun words(startLba: Int, endLba: Int, margin: Int): IntArray {
        val reader = TrackReader(source, discEnd, 0)
        val from = startLba.toLong() * SPS - margin
        val count = ((endLba - startLba).toLong() * SPS + 2 * margin).toInt()
        val out = IntArray(count)
        var at = 0
        while (at < count) {
            val n = minOf(CHUNK_SAMPLES, count - at)
            val (pcm, _) = reader.samples(from + at, n)
            for (k in 0 until n) out[at + k] = word(pcm, k * BYTES).toInt()
            at += n
        }
        return out
    }

    private fun sectors(lba: Int, n: Int): Pair<ByteArray, Int> {
        tryRead(lba, n)?.let { return it to 0 }
        val out = ByteArray(n * Toc.SECTOR_BYTES)
        var bad = 0
        for (k in 0 until n) {
            val one = tryRead(lba + k, 1)
            if (one == null) bad++ else one.copyInto(out, k * Toc.SECTOR_BYTES)
        }
        return out to bad
    }

    private fun tryRead(lba: Int, n: Int): ByteArray? {
        repeat(RETRIES) {
            val r = runCatching { source.read(lba, n) }
            r.getOrNull()?.let { return it }
            val e = r.exceptionOrNull()
            if (e is Mmc.Failed && e.sense?.discGone == true) throw IOException(DISC_GONE)
        }
        return null
    }

    companion object {
        const val SPS = AccurateRip.SAMPLES_PER_SECTOR
        const val BYTES = 4
        /** 1回に読む量（26 セクター分のサンプル。約 0.35 秒） */
        const val CHUNK_SAMPLES = 26 * SPS
        private const val RETRIES = 3
        const val DISC_GONE = "the CD was taken out"

        fun word(pcm: ByteArray, at: Int): Long = (pcm[at].toLong() and 0xFF) or ((pcm[at + 1].toLong() and 0xFF) shl 8) or
            ((pcm[at + 2].toLong() and 0xFF) shl 16) or ((pcm[at + 3].toLong() and 0xFF) shl 24)

        /**
         * 3回読んだ音から、セクターごとに2回以上同じだったものを選んで [out] に書く。
         * どれも違うセクターは1回目を使い、その数を返す（あやしいセクター）
         */
        fun majority(a: File, b: File, c: File, out: File): Int {
            val files = listOf(a, b, c).map { RandomAccessFile(it, "r") }
            try {
                return out.outputStream().buffered().use { o -> vote(files, a.length(), o) }
            } finally {
                files.forEach { it.close() }
            }
        }

        private fun vote(files: List<RandomAccessFile>, length: Long, o: java.io.OutputStream): Int {
            var suspicious = 0
            val (x, y, z) = List(3) { ByteArray(Toc.SECTOR_BYTES) }
            var left = length
            while (left > 0) {
                val n = minOf(Toc.SECTOR_BYTES.toLong(), left).toInt()
                files[0].readFully(x, 0, n)
                files[1].readFully(y, 0, n)
                files[2].readFully(z, 0, n)
                val pick = when {
                    same(x, y, n) || same(x, z, n) -> x
                    same(y, z, n) -> y
                    else -> x.also { suspicious++ }
                }
                o.write(pick, 0, n)
                left -= n
            }
            return suspicious
        }

        private fun same(p: ByteArray, q: ByteArray, n: Int): Boolean {
            for (i in 0 until n) if (p[i] != q[i]) return false
            return true
        }
    }
}
