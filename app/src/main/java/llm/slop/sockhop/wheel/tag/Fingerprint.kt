/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation; either version 2 of the License, or (at your option)
 * any later version.
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel.tag

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder

/**
 * 曲の音から、AcoustID に送る指紋を作る。Android のデコーダ（MediaExtractor・MediaCodec）で
 * 先頭の最大 120 秒を 16 bit の PCM にして、Chromaprint に渡す。読めない形式は null（飛ばす）
 */
object Fingerprint {
    class Result(val fingerprint: String, val durationSec: Int)

    private const val MAX_US = 120_000_000L
    private const val TIMEOUT_US = 10_000L

    suspend fun of(ctx: Context, uri: Uri): Result? = withContext(Dispatchers.IO) {
        val ex = MediaExtractor()
        try {
            val fd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext null
            fd.use { ex.setDataSource(it.fileDescriptor) }
            val track = (0 until ex.trackCount).firstOrNull { isAudio(ex.getTrackFormat(it)) } ?: return@withContext null
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            val fp = Decoder(ex, fmt).run() ?: return@withContext null
            Result(fp, durationSec(fmt))
        } catch (e: java.io.IOException) {
            android.util.Log.i("WheelTag", "can't read $uri: $e")
            null
        } catch (e: IllegalStateException) {
            android.util.Log.i("WheelTag", "can't decode $uri: $e")
            null
        } finally {
            ex.release()
        }
    }

    private fun isAudio(f: MediaFormat) = f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true

    private fun durationSec(f: MediaFormat) =
        if (f.containsKey(MediaFormat.KEY_DURATION)) ((f.getLong(MediaFormat.KEY_DURATION) + 500_000) / 1_000_000).toInt() else 0

    /** 1曲を PCM にしながら Chromaprint に渡す */
    private class Decoder(private val ex: MediaExtractor, fmt: MediaFormat) {
        private val codec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!).apply {
            configure(fmt, null, null, 0)
            start()
        }
        private val info = MediaCodec.BufferInfo()
        private var handle = 0L
        private var buf = ShortArray(0)
        private var inputDone = false

        suspend fun run(): String? = try {
            var state = Step.MORE
            while (state == Step.MORE) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) inputDone = feedInput()
                state = drainOne()
            }
            if (state == Step.DONE) Native.fpFinish(handle).also { handle = 0L } else null
        } finally {
            if (handle != 0L) Native.fpFinish(handle)
            runCatching { codec.stop() }
            codec.release()
        }

        private enum class Step { MORE, DONE, FAILED }

        private fun drainOne(): Step {
            val i = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (handle != 0L) Native.fpFinish(handle)
                handle = start(codec.outputFormat)
                return if (handle == 0L) Step.FAILED else Step.MORE
            }
            if (i < 0) return Step.MORE
            if (handle == 0L) handle = start(codec.outputFormat)
            val n = copyOut(i)
            val ok = handle != 0L && (n == 0 || Native.fpFeed(handle, buf, n))
            val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || info.presentationTimeUs >= MAX_US
            return when {
                !ok -> Step.FAILED
                end -> Step.DONE
                else -> Step.MORE
            }
        }

        private fun copyOut(i: Int): Int {
            val out = codec.getOutputBuffer(i)!!
            out.position(info.offset).limit(info.offset + info.size)
            val n = info.size / 2
            if (buf.size < n) buf = ShortArray(n)
            out.order(ByteOrder.nativeOrder()).asShortBuffer().get(buf, 0, n)
            codec.releaseOutputBuffer(i, false)
            return n
        }

        /** 入力を1つ渡す。終わりまで渡したら true */
        private fun feedInput(): Boolean {
            val i = codec.dequeueInputBuffer(TIMEOUT_US)
            if (i < 0) return false
            val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
            if (n < 0 || ex.sampleTime >= MAX_US) {
                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                return true
            }
            codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
            ex.advance()
            return false
        }

        /** デコーダの出力が 16 bit の PCM なら、その形で指紋を始める（float などは扱わない） */
        private fun start(f: MediaFormat): Long {
            val enc = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
            if (enc != AudioFormat.ENCODING_PCM_16BIT) return 0L
            return Native.fpStart(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), f.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        }
    }
}
