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
 * バーを細かくすると、低い音のバーは FFT の1目盛りより狭くなる。そのときは隣の目盛りとの間を按分する
 * （同じ高さのバーが階段のように並ばないように）。細かい表示では [size] を大きくして低い音を細かく分ける。
 */
class Spectrum(val bands: Int = 16, val size: Int = N, low: Double = LOW, high: Double = HIGH) {
    private val re = DoubleArray(size)
    private val im = DoubleArray(size)
    private val window = DoubleArray(size) { 0.5 - 0.5 * cos(2 * PI * it / (size - 1)) }
    private val edges = DoubleArray(bands + 1) { low * (high / low).pow(it.toDouble() / bands) }

    /** 目盛り [k] の強さ */
    private fun mag(k: Int) = sqrt(re[k] * re[k] + im[k] * im[k])

    fun levels(pcm: ShortArray, rate: Int): FloatArray {
        val out = FloatArray(bands)
        if (rate <= 0 || pcm.size < size) return out
        for (i in 0 until size) { re[i] = pcm[i] / 32768.0 * window[i]; im[i] = 0.0 }
        fft(re, im)
        for (b in 0 until bands) {
            val from = edges[b] * size / rate
            val to = edges[b + 1] * size / rate
            val peak = if (to - from < 1.0) {
                // 1目盛りより狭い: 真ん中の周波数の強さを、両隣の目盛りから按分
                val c = ((from + to) / 2).coerceIn(1.0, size / 2.0 - 1)
                val k = c.toInt()
                val t = c - k
                mag(k) * (1 - t) + mag(k + 1) * t
            } else {
                val lo = from.toInt().coerceIn(1, size / 2 - 1)
                val hi = to.toInt().coerceIn(lo + 1, size / 2)
                (lo until hi).maxOf(::mag)
            }
            // 窓をかけた正弦波（振幅 1）の山は size/4。それを 0 dB とする
            val tilt = TILT_DB * kotlin.math.ln(sqrt(edges[b] * edges[b + 1]) / 1000.0) / kotlin.math.ln(2.0)
            val db = 20 * log10(peak / (size / 4.0) + 1e-9) + tilt
            out[b] = ((db + RANGE_DB) / RANGE_DB).toFloat().coerceIn(0f, 1f)
        }
        return out
    }

    companion object {
        const val N = 1024
        /** 細かい表示で使う長さ（低い音を細かく分ける）。エンジンが渡せるのは 4096 まで */
        const val FINE_N = 4096
        private const val LOW = 60.0
        private const val HIGH = 16000.0
        /** バーの高さの幅（一番下が -60 dB、一番上が 0 dB）。目盛りの数字もこれに合わせる */
        const val RANGE_DB = 60.0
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
                // 回転の値は k ごとに1回だけ求める（長い FFT でも毎コマ回せるように）
                for (k in 0 until len / 2) {
                    val wr = cos(ang * k); val wi = sin(ang * k)
                    for (i in 0 until n step len) {
                        val a = i + k; val b = a + len / 2
                        val xr = re[b] * wr - im[b] * wi; val xi = re[b] * wi + im[b] * wr
                        re[b] = re[a] - xr; im[b] = im[a] - xi
                        re[a] += xr; im[a] += xi
                    }
                }
                len = len shl 1
            }
        }

        /** 前の高さから: 上がるときはすぐ、下がるときはゆっくり（デッキのメーターのように） */
        fun fall(prev: Float, now: Float, dtMs: Long): Float =
            if (now >= prev) now else maxOf(now, prev - dtMs / 600f)

        /**
         * なめらかに追う（大きな表示用）: 上がるときは [RISE_MS] で追いつき（一瞬で跳ねない）、
         * 下がるときはゆっくり落ちる
         */
        fun glide(prev: Float, now: Float, dtMs: Long): Float =
            if (now >= prev) prev + (now - prev) * (1 - kotlin.math.exp(-dtMs / RISE_MS))
            else maxOf(now, prev - dtMs / GLIDE_FALL_MS)

        private const val RISE_MS = 40f
        private const val GLIDE_FALL_MS = 900f
    }
}
