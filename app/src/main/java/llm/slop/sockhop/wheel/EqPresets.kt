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

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import llm.slop.sockhop.EqBand
import llm.slop.sockhop.SettingsStore
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Rockbox の EQ のバンドの型と同じ並び（0 low shelf / 1 peak / 2 high shelf） */
enum class FilterType(val rockbox: Int) { LowShelf(0), Peak(1), HighShelf(2) }

/** フィルター1本。freq は Hz、gain は dB、q は鋭さ（小さいほどなだらか） */
data class Band(val type: FilterType, val freq: Double, val gain: Double, val q: Double = 0.71)

data class EqPreset(val name: String, val bands: List<Band>)

/**
 * プリセットの中身。値はプロトタイプ（Equalizer.kt の EqPresets）と同じ。
 * 「ハーマン風」は特定のイヤホン用ではない近似（低音の棚 +6.4dB/105Hz、高音の棚 -1.4dB/2.5kHz）。
 */
val EqPresets = listOf(
    EqPreset("Off", emptyList()),
    EqPreset("Harman (Simple)", listOf(
        Band(FilterType.LowShelf, 105.0, 6.4, 0.71),
        Band(FilterType.HighShelf, 2500.0, -1.4, 0.4),
    )),
    EqPreset("Bass Booster", listOf(
        Band(FilterType.LowShelf, 100.0, 6.0),
    )),
    EqPreset("Treble Booster", listOf(
        Band(FilterType.HighShelf, 4000.0, 5.0),
    )),
    EqPreset("Rock", listOf(
        Band(FilterType.LowShelf, 90.0, 4.0),
        Band(FilterType.Peak, 1000.0, -2.0, 0.8),
        Band(FilterType.HighShelf, 5000.0, 3.5),
    )),
    EqPreset("Pop", listOf(
        Band(FilterType.Peak, 120.0, 2.0, 0.9),
        Band(FilterType.Peak, 2500.0, 2.5, 1.0),
        Band(FilterType.HighShelf, 8000.0, 1.5),
    )),
    EqPreset("Vocal Booster", listOf(
        Band(FilterType.LowShelf, 120.0, -2.0),
        Band(FilterType.Peak, 1800.0, 3.0, 0.9),
        Band(FilterType.Peak, 3500.0, 2.0, 1.2),
    )),
    EqPreset("Low Volume", listOf(
        Band(FilterType.LowShelf, 100.0, 5.0),
        Band(FilterType.HighShelf, 6000.0, 3.0),
    )),
)

/**
 * 今のプリセット。音は Rockbox の EQ（Sockhop の SettingsStore 経由で DSP に届く）で変える。
 * 自前のフィルターは使わない。
 */
object EqState {
    val index = mutableIntStateOf(0)

    fun load(c: Context) {
        index.intValue = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("eq", 0)
            .coerceIn(0, EqPresets.size - 1)
    }

    fun save(c: Context) =
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("eq", index.intValue).apply()

    /** その場で音を変える。保存は [save]（決定したとき）。 */
    fun select(c: Context, i: Int) {
        index.intValue = i
        apply(SettingsStore.get(c), EqPresets[i])
    }

    /**
     * プリセットを Rockbox の EQ 設定に書く。
     * - "eq filter N": cutoff（Hz）、Q（×10）、gain（dB×10）、型
     * - 使わないバンドは Rockbox の既定値（gain 0）に戻す
     * - "eq precut"（dB×10、0〜240 で下げる量）: 持ち上げた分だけ全体を下げて音割れを防ぐ
     * - "eq enabled": オフのプリセットでは切る
     */
    fun apply(store: SettingsStore, preset: EqPreset) {
        for (b in 0 until SettingsStore.EQ_BANDS) {
            val band = preset.bands.getOrNull(b)
            val v = if (band == null) SettingsStore.DEFAULT_BANDS[b]
            else EqBand(
                type = band.type.rockbox,
                cutoff = band.freq.roundToInt(),
                q = (band.q * 10).roundToInt().coerceIn(1, 64),
                gain = (band.gain * 10).roundToInt().coerceIn(-240, 240),
            )
            if (store.eqBand(b) != v) store.setEqBand(b, v)
        }
        val cat = store.catalog
        cat.byCfg["eq precut"]?.let { store.set(it, (preampDb(preset) * -10).roundToInt().coerceIn(0, 240)) }
        cat.byCfg["eq enabled"]?.let { store.set(it, if (preset.bands.isEmpty()) 0 else 1) }
    }
}

// ---------- グラフ用の計算（RBJ Audio EQ Cookbook）。音には使わない ----------

private class Coeffs(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double)

private fun coeffsFor(band: Band, sampleRate: Double): Coeffs {
    val a = 10.0.pow(band.gain / 40.0)
    val w0 = 2 * PI * band.freq / sampleRate
    val cw = cos(w0)
    val alpha = sin(w0) / (2 * band.q)
    val sa = 2 * sqrt(a) * alpha
    val p = when (band.type) {
        FilterType.Peak -> doubleArrayOf(1 + alpha * a, -2 * cw, 1 - alpha * a, 1 + alpha / a, -2 * cw, 1 - alpha / a)
        FilterType.LowShelf -> doubleArrayOf(
            a * ((a + 1) - (a - 1) * cw + sa), 2 * a * ((a - 1) - (a + 1) * cw), a * ((a + 1) - (a - 1) * cw - sa),
            (a + 1) + (a - 1) * cw + sa, -2 * ((a - 1) + (a + 1) * cw), (a + 1) + (a - 1) * cw - sa,
        )
        FilterType.HighShelf -> doubleArrayOf(
            a * ((a + 1) + (a - 1) * cw + sa), -2 * a * ((a - 1) + (a + 1) * cw), a * ((a + 1) + (a - 1) * cw - sa),
            (a + 1) - (a - 1) * cw + sa, 2 * ((a - 1) - (a + 1) * cw), (a + 1) - (a - 1) * cw - sa,
        )
    }
    return Coeffs(p[0] / p[3], p[1] / p[3], p[2] / p[3], p[4] / p[3], p[5] / p[3])
}

/** ある周波数での効き（dB）。画面のグラフと precut の計算に使う（Rockbox の実際の特性とは少しずれうる） */
fun responseDb(preset: EqPreset, freq: Double, sampleRate: Double = 48000.0): Double {
    var total = 0.0
    val w = 2 * PI * freq / sampleRate
    val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
    for (band in preset.bands) {
        val k = coeffsFor(band, sampleRate)
        val nr = k.b0 + k.b1 * c1 + k.b2 * c2
        val ni = -(k.b1 * s1 + k.b2 * s2)
        val dr = 1 + k.a1 * c1 + k.a2 * c2
        val di = -(k.a1 * s1 + k.a2 * s2)
        total += 10 * log10((nr * nr + ni * ni) / (dr * dr + di * di))
    }
    return total
}

/** 持ち上げた分だけ全体を下げる量（dB、0 以下） */
fun preampDb(preset: EqPreset): Double {
    var peak = 0.0
    var f = 20.0
    while (f < 20000.0) {
        peak = max(peak, responseDb(preset, f))
        f *= 1.05
    }
    return -peak
}
