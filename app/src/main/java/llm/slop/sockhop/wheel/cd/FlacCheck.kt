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

    /** 読み戻した音の MD5 とバイト数。読めなければ null */
    fun decode(f: File): Pair<ByteArray, Long>? {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            ex.setDataSource(f.path)
            val index = (0 until ex.trackCount)
                .firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_FLAC } ?: return null
            val format = ex.getTrackFormat(index)
            ex.selectTrack(index)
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
