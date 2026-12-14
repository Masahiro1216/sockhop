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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

/**
 * ビジュアライザー: 鳴っている音に合わせて、光の帯と光の玉がゆらめく全画面の模様。
 * メニューの「Visualizer」で出す（自分からは出ない）。画面のどこかに触るか、戻るで閉じる。
 * 出している間は、曲が鳴っていれば画面をつけたままにする（止まると、ふつうの時間で消える）。
 * 画面が消えたら閉じる。音は再生画面のバーと同じ所（いまスピーカーから出ている音）から取る。
 */
object Visualizer {
    val showing = mutableStateOf(false)

    /** 16本のバー（[Spectrum]）から、低音・中音・高音の強さ（0〜1）。60〜250 Hz・250 Hz〜2 kHz・それより上 */
    fun energies(levels: FloatArray): FloatArray {
        if (levels.isEmpty()) return FloatArray(3)
        val n = levels.size
        val bassEnd = (n / 4).coerceAtLeast(1)
        val midEnd = (n * 5 / 8).coerceIn(bassEnd + 1, n)
        fun avg(from: Int, to: Int) = if (to <= from) 0f else (from until to).map { levels[it] }.average().toFloat()
        // バーの値は 60 dB を 0〜1 にしたもの。曲はたいてい 0.3 より上にいるので、そこから上を広げる
        fun lift(v: Float) = ((v - FLOOR) / (1f - FLOOR)).coerceIn(0f, 1f)
        return floatArrayOf(lift(avg(0, bassEnd)), lift(avg(bassEnd, midEnd)), lift(avg(midEnd, n)))
    }

    /** 前の値から今の値へ、[tauMs] くらいかけて寄せる（ゆっくり追いかける） */
    fun follow(prev: Float, now: Float, dtMs: Long, tauMs: Float): Float =
        prev + (now - prev) * (dtMs / tauMs).coerceIn(0f, 1f)

    /** 低音が、ならした低音より急に上がった分（太鼓の一打で光らせる）。0〜1 */
    fun kick(bass: Float, slowBass: Float): Float = ((bass - slowBass) * 4f).coerceIn(0f, 1f)

    private const val FLOOR = 0.3f

    @Composable
    fun Overlay(isPlaying: () -> Boolean, title: () -> String?) {
        val show = showing.value
        BackHandler(enabled = show) { showing.value = false }
        AnimatedVisibility(show, enter = fadeIn(tween(400)), exit = fadeOut(tween(300))) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    // 触ったら閉じる。ロック中は閉じない（ロック中は何も効かない決まり）
                    awaitEachGesture {
                        awaitFirstDown().consume()
                        if (!Guard.locked.value) showing.value = false
                    }
                }
            ) {
                LightStatusIcons()
                Scene(isPlaying, Modifier.fillMaxSize())
                val text = androidx.compose.runtime.produceState<String?>(null) {
                    while (true) { value = title(); kotlinx.coroutines.delay(1000) }
                }.value
                text?.let {
                    Text(it, color = Color.White.copy(alpha = 0.55f), fontSize = 15.sp, textAlign = TextAlign.Center,
                        maxLines = 2, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp, 40.dp))
                }
            }
        }
    }
}

/** 出している間だけ、上端の時計や電池のアイコンを白くする（暗い模様の上で見えるように）。閉じたら元に戻す */
@Composable
private fun LightStatusIcons() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val window = (view.context as? android.app.Activity)?.window
        val ctl = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        val before = ctl?.isAppearanceLightStatusBars
        ctl?.isAppearanceLightStatusBars = false
        onDispose { if (before != null) ctl.isAppearanceLightStatusBars = before }
    }
}

/** 光の粒（高い音で湧いて、上へ漂って消える） */
private class Spark(var x: Float, var y: Float, val vy: Float, var life: Float)

/** 1フレームごとに書き換える音の様子 */
private class SceneState {
    var t = 0f
    var bass = 0f
    var mid = 0f
    var high = 0f
    var slowBass = 0f
    var kick = 0f
    var hue = 220f
    val levels = FloatArray(16)
    val sparks = ArrayList<Spark>()
    val rnd = java.util.Random()

    fun step(dt: Long, target: FloatArray) {
        t += dt / 1000f
        for (i in levels.indices) levels[i] = Spectrum.fall(levels[i], target[i], dt)
        val e = Visualizer.energies(levels)
        bass = Visualizer.follow(bass, e[0], dt, 60f)
        mid = Visualizer.follow(mid, e[1], dt, 120f)
        high = Visualizer.follow(high, e[2], dt, 80f)
        slowBass = Visualizer.follow(slowBass, e[0], dt, 900f)
        kick = maxOf(Visualizer.kick(e[0], slowBass), kick - dt / 350f)
        // 色はゆっくり一周する。音が大きいと少し早く回る
        hue = (hue + dt / 1000f * (6f + 30f * mid)) % 360f
        sparks.forEach { it.y -= it.vy * dt / 1000f; it.life -= dt / 1600f }
        sparks.removeAll { it.life <= 0f }
        val born = high * high * dt / 8f
        repeat(born.toInt() + if (rnd.nextFloat() < born % 1f) 1 else 0) {
            if (sparks.size < 120) sparks.add(Spark(rnd.nextFloat(), 0.35f + rnd.nextFloat() * 0.4f, 0.04f + rnd.nextFloat() * 0.12f, 1f))
        }
    }
}

@Composable
private fun Scene(isPlaying: () -> Boolean, modifier: Modifier) {
    val st = remember { SceneState() }
    val spectrum = remember { Spectrum(st.levels.size) }
    val buf = remember { ShortArray(Spectrum.N) }
    val frame = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (last == 0L) 16L else (now - last).coerceIn(1L, 100L)
                last = now
                val target = if (isPlaying()) spectrum.levels(buf, llm.slop.sockhop.Engine.visSnapshot(buf))
                    else FloatArray(st.levels.size)
                st.step(dt, target)
                frame.longValue = now
            }
        }
    }
    Canvas(modifier) {
        frame.longValue // フレームごとに描き直す
        drawBackground(st)
        drawGlow(st)
        for (i in 0 until RIBBONS) drawRibbon(st, i)
        drawSparks(st)
    }
}

private const val RIBBONS = 4

private fun hsv(h: Float, s: Float, v: Float, a: Float = 1f) = Color.hsv(((h % 360f) + 360f) % 360f, s, v, a)

private fun DrawScope.drawBackground(st: SceneState) {
    drawRect(Brush.verticalGradient(listOf(hsv(st.hue, 0.7f, 0.24f), hsv(st.hue + 50f, 0.85f, 0.07f))))
}

/** 真ん中の光: 低音で膨らみ、太鼓の一打で明るくなる */
private fun DrawScope.drawGlow(st: SceneState) {
    val c = Offset(size.width / 2, size.height * 0.5f)
    val r = size.minDimension * (0.45f + 0.35f * st.bass + 0.15f * st.kick)
    val core = hsv(st.hue + 20f, 0.55f, 1f, 0.22f + 0.30f * st.bass + 0.35f * st.kick)
    drawCircle(Brush.radialGradient(listOf(core, Color.Transparent), c, r), r, c, blendMode = BlendMode.Plus)
}

/** 光の帯: 2つの波の間を塗り、真ん中に細い線。中音で波打ち、低音で太る */
private fun DrawScope.drawRibbon(st: SceneState, i: Int) {
    val w = size.width
    val h = size.height
    val steps = 48
    val base = h * (0.47f + 0.09f * (i - 1.5f))
    val amp = h * (0.05f + 0.14f * st.mid + 0.06f * st.bass) * (1f - i * 0.12f)
    val thick = h * (0.025f + 0.06f * st.bass + 0.03f * st.kick)
    val phase = i * 1.7f
    val speed = 0.35f + i * 0.13f
    fun y(x: Float, off: Float): Float {
        val u = x / w * 2f * PI.toFloat()
        return base + amp * (0.6f * sin(u * (1.1f + 0.2f * i) + st.t * speed + phase) + 0.4f * sin(u * 2.3f - st.t * speed * 1.4f + off))
    }
    val top = Path()
    val line = Path()
    for (k in 0..steps) {
        val x = w * k / steps
        val y0 = y(x, 0f)
        if (k == 0) { top.moveTo(x, y0); line.moveTo(x, y0) } else { top.lineTo(x, y0); line.lineTo(x, y0) }
    }
    for (k in steps downTo 0) {
        val x = w * k / steps
        top.lineTo(x, y(x, 0.8f) + thick * (0.6f + 0.4f * sin(x / w * 7f + st.t * 0.9f + phase)))
    }
    top.close()
    val c1 = hsv(st.hue + i * 28f, 0.7f, 1f, 0.32f + 0.20f * st.mid)
    val c2 = hsv(st.hue + i * 28f + 60f, 0.8f, 1f, 0.12f + 0.15f * st.high)
    drawPath(top, Brush.horizontalGradient(listOf(c2, c1, c2)), blendMode = BlendMode.Plus)
    drawPath(line, hsv(st.hue + i * 28f, 0.3f, 1f, 0.45f + 0.35f * st.mid), style = Stroke(width = 1.5.dp.toPx()),
        blendMode = BlendMode.Plus)
}

private fun DrawScope.drawSparks(st: SceneState) {
    val r = 2.dp.toPx()
    for (s in st.sparks) {
        drawCircle(hsv(st.hue + 180f * s.x, 0.25f, 1f, 0.8f * s.life), r * (0.6f + s.life), Offset(s.x * size.width, s.y * size.height),
            blendMode = BlendMode.Plus)
    }
}
