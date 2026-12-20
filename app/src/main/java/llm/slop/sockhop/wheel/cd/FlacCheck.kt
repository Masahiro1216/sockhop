// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.security.MessageDigest

/**
 * 書いた FLAC を読み戻して、CD から読んだ音と1バイトも違わないか確かめる
 * （読み戻した音の MD5 と、CD から読んだ音の MD5 を比べる）
 */
object FlacCheck {
    private const val WAIT_US = 10_000L
    /** 何も出てこない回数がこれを超えたら、止まったとみなす（10 秒） */
    private const val MAX_IDLE = 1000
    /** 展開済みの音を1回に読む量（FLAC の1フレームは長くても数百 KB） */
    private const val RAW_BUFFER = 1 shl 20

    /** 読み戻した音の MD5 とバイト数。読めなければ null */
    fun decode(f: File): Pair<ByteArray, Long>? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            ex.setDataSource(f.path)
            val index = (0 until ex.trackCount).firstOrNull { mimeOf(ex, it) in MIMES } ?: return null
            val format = ex.getTrackFormat(index)
            ex.selectTrack(index)
            // Android の読み出し部品（FLACExtractor）は、FLAC を自分で展開して生の音で返す。そのときは部品を通さずに読む
            if (format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_RAW) return raw(ex, format)
            val c = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_FLAC).also { codec = it }
            c.configure(format, null, null, 0)
            c.start()
            run(ex, c)
        } catch (e: java.io.IOException) {
            android.util.Log.w("FlacCheck", "decode ${f.name} failed", e)
            null
        } catch (e: IllegalStateException) { // MediaCodec.CodecException も
            android.util.Log.w("FlacCheck", "decode ${f.name} failed", e)
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            ex.release()
        }
    }

    private val MIMES = setOf(MediaFormat.MIMETYPE_AUDIO_FLAC, MediaFormat.MIMETYPE_AUDIO_RAW)

    private fun mimeOf(ex: MediaExtractor, i: Int) = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)

    /** 展開済みの音（16 bit でなければ比べられないので null） */
    private fun raw(ex: MediaExtractor, format: MediaFormat): Pair<ByteArray, Long>? {
        val enc = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            else android.media.AudioFormat.ENCODING_PCM_16BIT
        if (enc != android.media.AudioFormat.ENCODING_PCM_16BIT) return null
        val md5 = MessageDigest.getInstance("MD5")
        val buf = java.nio.ByteBuffer.allocate(RAW_BUFFER)
        val b = ByteArray(RAW_BUFFER)
        var bytes = 0L
        var n = ex.readSampleData(buf, 0)
        while (n > 0) {
            buf.position(0)
            buf.get(b, 0, n)
            md5.update(b, 0, n)
            bytes += n
            buf.clear()
            ex.advance()
            n = ex.readSampleData(buf, 0)
        }
        return md5.digest() to bytes
    }

    private fun run(ex: MediaExtractor, c: MediaCodec): Pair<ByteArray, Long> {
        val md5 = MessageDigest.getInstance("MD5")
        val info = MediaCodec.BufferInfo()
        var bytes = 0L
        var inputDone = false
        var idle = 0
        while (idle < MAX_IDLE) {
            if (!inputDone) inputDone = feed(ex, c)
            val o = c.dequeueOutputBuffer(info, WAIT_US)
            if (o < 0) { idle++; continue }
            idle = 0
            c.getOutputBuffer(o)?.let { buf ->
                val b = ByteArray(info.size)
                buf.position(info.offset)
                buf.get(b)
                md5.update(b)
                bytes += b.size
            }
            c.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return md5.digest() to bytes
        }
        throw java.io.IOException("decoder stalled")
    }

    /** 1つ入れる。入れ終わったら true */
    private fun feed(ex: MediaExtractor, c: MediaCodec): Boolean {
        val i = c.dequeueInputBuffer(WAIT_US)
        if (i < 0) return false
        val buf = c.getInputBuffer(i) ?: return false
        val n = ex.readSampleData(buf, 0)
        if (n < 0) {
            c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            return true
        }
        c.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
        ex.advance()
        return false
    }
}
