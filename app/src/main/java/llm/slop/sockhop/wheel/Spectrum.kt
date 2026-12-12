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
package llm.slop.sockhop.wheel

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 音に合わせて動くバー（デッキのスペクトラム表示）の計算。
 * いま鳴っている [N] サンプルにハン窓をかけて FFT し、60 Hz〜16 kHz を対数の間隔で [bands] 本に分け、
 * それぞれの強さを 0〜1（-60 dB〜0 dB）で返す。曲は高い音ほど弱いので、ふつうのスペクトラム表示と同じく
 * 1 kHz を境に 1 オクターブあたり 3 dB 持ち上げる（高い方のバーがいつも寝ていないように）。
 */
class Spectrum(val bands: Int = 16) {
    private val re = DoubleArray(N)
    private val im = DoubleArray(N)
    private val window = DoubleArray(N) { 0.5 - 0.5 * cos(2 * PI * it / (N - 1)) }

    fun levels(pcm: ShortArray, rate: Int): FloatArray {
        val out = FloatArray(bands)
        if (rate <= 0 || pcm.size < N) return out
        for (i in 0 until N) { re[i] = pcm[i] / 32768.0 * window[i]; im[i] = 0.0 }
        fft(re, im)
        val edges = DoubleArray(bands + 1) { LOW * (HIGH / LOW).pow(it.toDouble() / bands) }
        for (b in 0 until bands) {
            val lo = (edges[b] * N / rate).toInt().coerceIn(1, N / 2 - 1)
            val hi = (edges[b + 1] * N / rate).toInt().coerceIn(lo + 1, N / 2)
            var peak = 0.0
            for (k in lo until hi) peak = maxOf(peak, sqrt(re[k] * re[k] + im[k] * im[k]))
            // 窓をかけた正弦波（振幅 1）の山は N/4。それを 0 dB とする
            val tilt = TILT_DB * kotlin.math.ln(sqrt(edges[b] * edges[b + 1]) / 1000.0) / kotlin.math.ln(2.0)
            val db = 20 * log10(peak / (N / 4.0) + 1e-9) + tilt
            out[b] = ((db + RANGE_DB) / RANGE_DB).toFloat().coerceIn(0f, 1f)
        }
        return out
    }

    companion object {
        const val N = 1024
        private const val LOW = 60.0
        private const val HIGH = 16000.0
        private const val RANGE_DB = 60.0
        private const val TILT_DB = 3.0

        /** その場で書き換える基数2の FFT */
        fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j or bit
                if (i < j) { re[i] = re[j].also { re[j] = re[i] }; im[i] = im[j].also { im[j] = im[i] } }
            }
            var len = 2
            while (len <= n) {
                val ang = -2 * PI / len
                for (i in 0 until n step len) for (k in 0 until len / 2) {
                    val wr = cos(ang * k); val wi = sin(ang * k)
                    val a = i + k; val b = a + len / 2
                    val xr = re[b] * wr - im[b] * wi; val xi = re[b] * wi + im[b] * wr
                    re[b] = re[a] - xr; im[b] = im[a] - xi
                    re[a] += xr; im[a] += xi
                }
                len = len shl 1
            }
        }

        /** 前の高さから: 上がるときはすぐ、下がるときはゆっくり（デッキのメーターのように） */
        fun fall(prev: Float, now: Float, dtMs: Long): Float =
            if (now >= prev) now else maxOf(now, prev - dtMs / 600f)
    }
}
