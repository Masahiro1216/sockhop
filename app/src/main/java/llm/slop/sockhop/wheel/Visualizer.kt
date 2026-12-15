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
 * ビジュアライザー: 鳴っている音に合わせて、細い線を束ねた光の布がねじれながら流れる全画面の模様。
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

/** ぼやけた光の玉（高い音で少し増え、ゆっくり漂って消える） */
private class Mote(val x: Float, var y: Float, val r: Float, val vy: Float, var life: Float)

/** 1フレームごとに書き換える音の様子 */
private class SceneState {
    var t = 0f
    /** 波が流れる量。音が大きいほど少し早く進む */
    var flow = 0f
    var bass = 0f
    var mid = 0f
    var high = 0f
    var slowBass = 0f
    var kick = 0f
    var hue = 215f
    val levels = FloatArray(16)
    val motes = ArrayList<Mote>()
    val rnd = java.util.Random()

    fun step(dt: Long, target: FloatArray) {
        val sec = dt / 1000f
        t += sec
        for (i in levels.indices) levels[i] = Spectrum.fall(levels[i], target[i], dt)
        val e = Visualizer.energies(levels)
        bass = Visualizer.follow(bass, e[0], dt, 90f)
        mid = Visualizer.follow(mid, e[1], dt, 220f)
        high = Visualizer.follow(high, e[2], dt, 120f)
        slowBass = Visualizer.follow(slowBass, e[0], dt, 900f)
        kick = maxOf(Visualizer.kick(e[0], slowBass), kick - dt / 500f)
        flow += sec * (0.45f + 0.9f * mid + 0.4f * bass)
        // 色はとてもゆっくり変わる（数分で一回り）
        hue = (hue + sec * 1.5f) % 360f
        motes.forEach { it.y -= it.vy * sec; it.life -= sec / 9f }
        motes.removeAll { it.life <= 0f || it.y < -0.1f }
        val born = (0.8f + 2.5f * high * high) * sec
        if (motes.size < MOTES && rnd.nextFloat() < born) {
            motes.add(Mote(rnd.nextFloat(), 0.2f + rnd.nextFloat() * 0.8f, 0.015f + rnd.nextFloat() * 0.045f,
                0.004f + rnd.nextFloat() * 0.012f, 1f))
        }
    }
}

@Composable
private fun Scene(isPlaying: () -> Boolean, modifier: Modifier) {
    val st = remember { SceneState() }
    val spectrum = remember { Spectrum(st.levels.size) }
    val buf = remember { ShortArray(Spectrum.N) }
    val frame = remember { mutableLongStateOf(0L) }
    val sheets = remember { Array(SHEETS) { Sheet() } }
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
        drawMotes(st, far = true)
        for (i in SHEETS - 1 downTo 0) drawSheet(st, i, sheets[i])
        drawMotes(st, far = false)
    }
}

private const val SHEETS = 2
private const val THREADS = 24
private const val STEPS = 64
private const val MOTES = 28

private fun hsv(h: Float, s: Float, v: Float, a: Float = 1f) =
    Color.hsv(((h % 360f) + 360f) % 360f, s, v, a.coerceIn(0f, 1f))

/** 背景: 上と下は暗く、真ん中の少し下が明るい。斜めに淡い光が差す */
private fun DrawScope.drawBackground(st: SceneState) {
    drawRect(Brush.verticalGradient(
        0f to hsv(st.hue + 8f, 0.70f, 0.08f),
        0.55f to hsv(st.hue, 0.62f, 0.30f + 0.05f * st.bass),
        1f to hsv(st.hue - 10f, 0.75f, 0.10f),
    ))
    val sheen = Color.White.copy(alpha = 0.035f + 0.05f * st.bass + 0.05f * st.kick)
    drawRect(Brush.linearGradient(listOf(Color.Transparent, sheen, Color.Transparent),
        Offset(0f, size.height * 0.15f), Offset(size.width, size.height * 0.85f)), blendMode = BlendMode.Plus)
}

/** 布の帯の、横の位置ごとの真ん中の高さと幅（毎フレーム使い回す） */
private class Sheet {
    val mid = FloatArray(STEPS + 1)
    val half = FloatArray(STEPS + 1)
}

/**
 * 光の布: 細い線をたくさん並べた、ねじれながら流れる薄い帯。
 * 帯の幅は横に進むと符号が変わり、そこでくるっと裏返る。中音で大きく波打ち、低音で太る。太鼓の一打で明るくなる。
 */
private fun DrawScope.drawSheet(st: SceneState, i: Int, sh: Sheet) {
    val w = size.width
    val h = size.height
    val far = i * 0.45f
    val base = h * (0.56f - 0.07f * i)
    val amp = h * (0.06f + 0.10f * st.mid + 0.03f * st.bass) * (1f - far * 0.4f)
    val width = h * (0.05f + 0.05f * st.bass + 0.03f * st.kick) * (1f - far * 0.3f)
    val f = st.flow * (1f - far * 0.3f) + i * 2.1f
    for (k in 0..STEPS) {
        val u = k.toFloat() / STEPS * 2f * PI.toFloat()
        sh.mid[k] = base + amp * (0.7f * sin(u * 0.9f + f) + 0.3f * sin(u * 1.9f - f * 0.7f + 1.3f))
        sh.half[k] = width * sin(u * 0.75f - f * 0.55f + i * 1.1f) + width * 0.15f
    }
    val glow = (0.55f + 0.35f * st.mid + 0.45f * st.kick) * (1f - far * 0.55f)
    // 帯の芯の淡いにじみ
    val core = Path()
    for (k in 0..STEPS) {
        val x = w * k / STEPS
        if (k == 0) core.moveTo(x, sh.mid[k]) else core.lineTo(x, sh.mid[k])
    }
    // 太さを変えて重ねると、縁がくっきりせずにぼやける
    for (layer in 1..4) {
        drawPath(core, hsv(st.hue + 20f, 0.35f, 1f, 0.018f * glow), style = Stroke(width = width * 0.5f * layer),
            blendMode = BlendMode.Plus)
    }
    val line = Stroke(width = 1.dp.toPx())
    for (n in 0 until THREADS) {
        val s = n.toFloat() / (THREADS - 1) * 2f - 1f
        val p = Path()
        for (k in 0..STEPS) {
            val x = w * k / STEPS
            val y = sh.mid[k] + s * sh.half[k]
            if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        // 縁の線は明るく、内側は淡く（布の端が光って見える）
        val edge = s * s
        val a = (0.05f + 0.20f * edge) * glow
        drawPath(p, hsv(st.hue + 30f * s, 0.18f, 1f, a), style = line, blendMode = BlendMode.Plus)
    }
}

/** ぼやけた光の玉。奥の玉は小さく暗く、手前の玉は大きく淡い */
private fun DrawScope.drawMotes(st: SceneState, far: Boolean) {
    for ((n, m) in st.motes.withIndex()) {
        if ((n % 2 == 0) != far) continue
        val fade = (m.life * 4f).coerceAtMost(1f) * ((1f - m.life) * 6f).coerceAtMost(1f)
        val r = size.minDimension * m.r * (if (far) 0.6f else 1.4f)
        val c = Offset(m.x * size.width, m.y * size.height)
        val a = fade * (if (far) 0.30f else 0.14f) * (0.7f + 0.6f * st.high)
        drawCircle(Brush.radialGradient(listOf(hsv(st.hue + 25f, 0.25f, 1f, a), Color.Transparent), c, r), r, c,
            blendMode = BlendMode.Plus)
    }
}
