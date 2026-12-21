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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ln

/**
 * 音のバーだけの画面（再生画面の曲名の右の小さなバーをタップで開く）。
 * 20 Hz〜20 kHz（人に聞こえる範囲）を [BANDS] 本に分け、毎コマなめらかに動かす（上がるときも一瞬で跳ねない）。
 * 後ろに周波数の目盛りの線（1・2・5 の位置は濃く、ほかは薄く）、下にその数字。
 * それぞれのバーの上に、少し残ってからゆっくり落ちる山の印。下に薄い映り込み。
 * どこかをタップ・MENU・右へなぞるで再生画面に戻る。ホイールはこれまでどおり音量。
 */
@Composable
internal fun SpectrumScreen(state: PlayerState, onClose: () -> Unit) {
    val shown = Shown.of(state, state.currentId?.let(Catalog::row))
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
            SpectrumView(state, Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp))
        }
    }
}

/** 目盛りの線・バー・下の周波数の数字（この画面と、横にしたときの右側で使う）。曲がなければ平らなまま */
@Composable
internal fun SpectrumView(state: PlayerState?, modifier: Modifier = Modifier) {
    val playing = state?.isPlaying == true
    val bars = remember { SpectrumBars() }
    LaunchedEffect(playing) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) FRAME_MS else ((now - last) / 1_000_000).coerceIn(1, 100)
                last = now
                bars.step(playing, dt)
            }
            if (!playing && bars.settled()) break
        }
    }
    val measurer = rememberTextMeasurer()
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            // 左に dB の目盛りの数字、その右にバー
            drawDbLabels(measurer)
            inset(left = DB_GUTTER.dp.toPx(), top = 0f, right = 0f, bottom = 0f) {
                drawGrid()
                bars.frame.intValue // コマごとに描き直す
                drawBars(bars)
            }
        }
        FrequencyLabels(Modifier.padding(start = DB_GUTTER.dp))
    }
}

/** バーの高さと山の印。毎コマ [step] で進める */
private class SpectrumBars {
    private val spectrum = Spectrum(BANDS, Spectrum.FINE_N, LOW_HZ, HIGH_HZ)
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

/** 周波数の位置（0〜1、対数） */
private fun xOf(hz: Double) = (ln(hz / LOW_HZ) / ln(HIGH_HZ / LOW_HZ)).toFloat()

/** 後ろの目盛りの線: 数字のある所（1・2・5）は濃く、そのあいだ（3・4・6〜9）は薄く */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGrid() {
    val base = size.height * (1 - REFLECTION)
    var decade = 10.0
    while (decade < HIGH_HZ) {
        for (m in 1..9) {
            val hz = decade * m
            if (hz < LOW_HZ || hz > HIGH_HZ) continue
            val major = m == 1 || m == 2 || m == 5
            val x = xOf(hz) * size.width
            drawLine(Color.White.copy(alpha = if (major) 0.16f else 0.06f), Offset(x, 0f), Offset(x, base), 1.dp.toPx())
        }
        decade *= 10
    }
    // 横の線（10 dB ごと。0 dB は少し濃く）
    for (db in DB_MARKS) {
        val y = yOfDb(db, base, 2.dp.toPx())
        drawLine(Color.White.copy(alpha = if (db == 0) 0.14f else 0.07f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
}

/** [db]（0〜-60）の高さ。バーの高さと同じ計算（上に山の印のぶんを残す） */
private fun yOfDb(db: Int, base: Float, cap: Float) = base - ((db + Spectrum.RANGE_DB) / Spectrum.RANGE_DB).toFloat() * (base - cap * 3)

/** 左の dB の数字（0・-10・…・-50）。横の線の高さに、数字の真ん中を合わせる */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDbLabels(measurer: TextMeasurer) {
    val base = size.height * (1 - REFLECTION)
    val gutter = DB_GUTTER.dp.toPx()
    val style = TextStyle(color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
    for (db in DB_MARKS) {
        val t = measurer.measure(db.toString(), style)
        val y = (yOfDb(db, base, 2.dp.toPx()) - t.size.height / 2f).coerceAtLeast(0f)
        drawText(t, topLeft = Offset(gutter - t.size.width - 5.dp.toPx(), y))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(bars: SpectrumBars) {
    val n = BANDS
    val gap = 2.dp.toPx()
    val w = (size.width - gap * (n - 1)) / n
    // 映り込みのぶんを下に残す
    val base = size.height * (1 - REFLECTION)
    val r = CornerRadius(w / 2, w / 2)
    // 白（どのジャケットの色の上でもなじむ）。下ほど少し透ける
    val fill = Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.55f)), startY = 0f, endY = base)
    val mirror = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), startY = base, endY = size.height)
    val minH = 2.dp.toPx()
    val cap = 2.dp.toPx()
    for (i in 0 until n) {
        val x = i * (w + gap)
        val h = maxOf(minH, bars.levels[i] * (base - cap * 3))
        drawRoundRect(fill, Offset(x, base - h), Size(w, h), r)
        drawRoundRect(mirror, Offset(x, base + gap), Size(w, h * REFLECTION / (1 - REFLECTION)), r)
        val p = bars.peaks[i]
        if (p > 0.02f) drawRoundRect(Color.White,
            Offset(x, base - p * (base - cap * 3) - cap * 2), Size(w, cap), CornerRadius(cap / 2, cap / 2))
    }
}

/**
 * バーの下の周波数の数字（対数の位置に、数字の真ん中を合わせる。両端は内側に収める）。
 * 幅が足りず隣とくっつく数字は出さない（右の 20k から順に残す。縦の画面で「10k20k」とつながったため）
 */
@Composable
private fun FrequencyLabels(modifier: Modifier = Modifier) {
    Layout(
        content = {
            for ((_, label) in LABELS) Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
        },
        modifier = modifier.fillMaxWidth().height(20.dp),
    ) { measurables, c ->
        val width = c.maxWidth
        val placeables = measurables.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
        val xs = placeables.mapIndexed { i, p ->
            (xOf(LABELS[i].first) * width - p.width / 2).toInt().coerceIn(0, (width - p.width).coerceAtLeast(0))
        }
        val gap = LABEL_GAP.dp.roundToPx()
        val keep = BooleanArray(placeables.size)
        var left = Int.MAX_VALUE
        for (i in placeables.indices.reversed()) {
            if (xs[i] + placeables[i].width + gap <= left) { keep[i] = true; left = xs[i] }
        }
        layout(width, c.maxHeight) { placeables.forEachIndexed { i, p -> if (keep[i]) p.place(xs[i], 0) } }
    }
}

/** 周波数の数字どうしの、少なくとも空ける幅 */
private const val LABEL_GAP = 6
/** 左の dB の数字の幅 */
private const val DB_GUTTER = 30
/** 横の線と数字（10 dB ごと） */
private val DB_MARKS = listOf(0, -10, -20, -30, -40, -50)
/** 本数（細かく） */
private const val BANDS = 96
private const val FRAME_MS = 16L
/** 下の映り込みの高さ（全体に対して） */
private const val REFLECTION = 0.18f
/** 山の印: 少し残してから落とす */
private const val PEAK_HOLD_MS = 350L
private const val PEAK_FALL_MS = 1400f
private const val LOW_HZ = 20.0
private const val HIGH_HZ = 20000.0
private val LABELS = listOf(20.0 to "20", 50.0 to "50", 100.0 to "100", 200.0 to "200", 500.0 to "500",
    1000.0 to "1k", 2000.0 to "2k", 5000.0 to "5k", 10000.0 to "10k", 20000.0 to "20k")
