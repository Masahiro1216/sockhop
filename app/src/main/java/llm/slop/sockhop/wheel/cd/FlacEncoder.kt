// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.media.MediaCodec
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * CD の音（44.1 kHz・16 bit・2ch）を FLAC のファイルにする。圧縮は Android の FLAC 書き出し部品（MediaCodec）。
 * 音は削らない（読み戻すと元と同じ）。頭の STREAMINFO には、長さと MD5 を書き入れる（[FlacHeader]）。
 * 使い方: [write] を音の順に何度か呼び、最後に [finish]
 */
class FlacEncoder(private val out: File, private val totalSamples: Long) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_FLAC)
    private val file = RandomAccessFile(out, "rw")
    private val md5 = MessageDigest.getInstance("MD5")
    private val info = MediaCodec.BufferInfo()
    private var csd: ByteArray? = null
    private var fed = 0L
    private var done = false
    private var wrote = false

    init {
        val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_FLAC, RATE, CHANNELS)
        f.setInteger(MediaFormat.KEY_FLAC_COMPRESSION_LEVEL, LEVEL)
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, INPUT_BYTES)
        codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        file.setLength(0)
        file.write(ByteArray(FlacHeader.FILE_HEADER_BYTES)) // 頭はあとで書く
    }

    /** CD の音（リトルエンディアン、左右交互）を足す */
    fun write(pcm: ByteArray, length: Int = pcm.size) {
        md5.update(pcm, 0, length)
        var at = 0
        while (at < length) {
            val i = codec.dequeueInputBuffer(WAIT_US)
            if (i >= 0) {
                val buf = codec.getInputBuffer(i) ?: throw IOException("no input buffer")
                buf.clear()
                val n = minOf(buf.remaining(), length - at)
                buf.put(pcm, at, n)
                codec.queueInputBuffer(i, 0, n, presentationUs(), 0)
                fed += n / BYTES_PER_FRAME
                at += n
            }
            drain(false)
        }
    }

    /** 終わり: 残りを書き出し、頭を書き入れる */
    fun finish() {
        try {
            while (true) {
                val i = codec.dequeueInputBuffer(WAIT_US)
                if (i >= 0) { codec.queueInputBuffer(i, 0, 0, presentationUs(), MediaCodec.BUFFER_FLAG_END_OF_STREAM); break }
                drain(false)
            }
            while (!done) drain(true)
            val streamInfo = FlacHeader.streamInfoOf(csd) ?: FlacHeader.defaultStreamInfo(RATE, CHANNELS, BITS)
            file.seek(0)
            file.write(FlacHeader.fileHeader(FlacHeader.patch(streamInfo, totalSamples, md5.digest())))
        } finally {
            close()
        }
    }

    /** やめる（書きかけのファイルは消す） */
    fun abort() {
        close()
        out.delete()
    }

    private fun close() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { file.close() }
    }

    private fun presentationUs() = fed * 1_000_000L / RATE

    private fun drain(wait: Boolean) {
        while (true) {
            val o = codec.dequeueOutputBuffer(info, if (wait) WAIT_US else 0)
            if (o < 0) return
            val buf = codec.getOutputBuffer(o)
            if (buf != null && info.size > 0) {
                val b = ByteArray(info.size)
                buf.position(info.offset)
                buf.get(b)
                // 頭は「設定」の印つきで来る。印がなくても「fLaC」で始まる最初の塊は頭として扱う
                val config = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0 ||
                    (!wrote && FlacHeader.streamInfoOf(b) != null && b[0] == 'f'.code.toByte())
                if (config) csd = (csd ?: ByteArray(0)) + b else { file.write(b); wrote = true }
            }
            codec.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { done = true; return }
        }
    }

    companion object {
        const val RATE = 44_100
        const val CHANNELS = 2
        const val BITS = 16
        const val BYTES_PER_FRAME = 4
        private const val LEVEL = 5
        private const val INPUT_BYTES = 64 * 1024
        private const val WAIT_US = 10_000L
    }
}
