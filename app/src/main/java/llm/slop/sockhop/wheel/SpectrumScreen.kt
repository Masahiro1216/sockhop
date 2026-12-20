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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ln

/**
 * 音のバーだけの画面（再生画面の曲名の右の小さなバーをタップで開く）。
 * 60 Hz〜16 kHz を [BANDS] 本に分け、毎コマなめらかに動かす（上がるときも一瞬で跳ねない）。
 * それぞれのバーの上に、少し残ってからゆっくり落ちる山の印。下に薄い映り込み。
 * どこかをタップ・MENU・右へなぞるで再生画面に戻る。ホイールはこれまでどおり音量。
 */
@Composable
internal fun SpectrumScreen(state: PlayerState, onClose: () -> Unit) {
    val shown = Shown.of(state, state.currentId?.let(Catalog::row))
    val accent = ThemeStore.current.accent
    val bars = remember { SpectrumBars() }
    LaunchedEffect(state.isPlaying) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) FRAME_MS else ((now - last) / 1_000_000).coerceIn(1, 100)
                last = now
                bars.step(state.isPlaying, dt)
            }
            if (!state.isPlaying && bars.settled()) break
        }
    }
    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .padding(horizontal = 16.dp, vertical = 18.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text(shown.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val byline = listOf(shown.artist, shown.album).filter { it.isNotBlank() }.joinToString(" — ")
            if (byline.isNotEmpty()) Text(byline, color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Canvas(Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp)) {
                bars.frame.intValue // コマごとに描き直す
                drawBars(bars, accent)
            }
            FrequencyLabels()
        }
    }
}

/** バーの高さと山の印。毎コマ [step] で進める */
private class SpectrumBars {
    private val spectrum = Spectrum(BANDS, Spectrum.FINE_N)
    private val buf = ShortArray(Spectrum.FINE_N)
    val levels = FloatArray(BANDS)
    val peaks = FloatArray(BANDS)
    private val held = LongArray(BANDS)
    /** 描き直しの合図 */
    val frame = mutableIntStateOf(0)

    fun step(playing: Boolean, dt: Long) {
        val target = if (playing) spectrum.levels(buf, llm.slop.sockhop.Engine.visSnapshot(buf)) else FloatArray(BANDS)
        for (i in 0 until BANDS) {
            levels[i] = Spectrum.glide(levels[i], target[i], dt)
            if (levels[i] >= peaks[i]) { peaks[i] = levels[i]; held[i] = PEAK_HOLD_MS }
            else if (held[i] > 0) held[i] -= dt
            else peaks[i] = maxOf(levels[i], peaks[i] - dt / PEAK_FALL_MS)
        }
        frame.intValue++
    }

    fun settled() = levels.all { it == 0f } && peaks.all { it == 0f }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(bars: SpectrumBars, accent: Color) {
    val n = BANDS
    val gap = 2.dp.toPx()
    val w = (size.width - gap * (n - 1)) / n
    // 映り込みのぶんを下に残す
    val base = size.height * (1 - REFLECTION)
    val r = CornerRadius(w / 2, w / 2)
    val top = lerp(accent, Color.White, 0.55f)
    val fill = Brush.verticalGradient(listOf(top, accent), startY = 0f, endY = base)
    val mirror = Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent), startY = base, endY = size.height)
    val minH = 2.dp.toPx()
    val cap = 2.dp.toPx()
    for (i in 0 until n) {
        val x = i * (w + gap)
        val h = maxOf(minH, bars.levels[i] * (base - cap * 3))
        drawRoundRect(fill, Offset(x, base - h), Size(w, h), r)
        drawRoundRect(mirror, Offset(x, base + gap), Size(w, h * REFLECTION / (1 - REFLECTION)), r)
        val p = bars.peaks[i]
        if (p > 0.02f) drawRoundRect(Color.White.copy(alpha = 0.85f),
            Offset(x, base - p * (base - cap * 3) - cap * 2), Size(w, cap), CornerRadius(cap / 2, cap / 2))
    }
}

/** バーの下の周波数の目盛り（対数の位置に） */
@Composable
private fun FrequencyLabels() {
    BoxWithConstraints(Modifier.fillMaxWidth().height(20.dp)) {
        for ((hz, label) in LABELS) {
            val f = (ln(hz / LOW_HZ) / ln(HIGH_HZ / LOW_HZ)).toFloat()
            Text(label, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp,
                modifier = Modifier.offset(x = maxWidth * f - 12.dp))
        }
    }
}

/** 本数（細かく） */
private const val BANDS = 96
private const val FRAME_MS = 16L
/** 下の映り込みの高さ（全体に対して） */
private const val REFLECTION = 0.18f
/** 山の印: 少し残してから落とす */
private const val PEAK_HOLD_MS = 350L
private const val PEAK_FALL_MS = 1400f
private const val LOW_HZ = 60.0
private const val HIGH_HZ = 16000.0
private val LABELS = listOf(100.0 to "100", 1000.0 to "1k", 10000.0 to "10k")
