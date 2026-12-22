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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * ビジュアライザー: 鳴っている音に合わせて動く全画面の模様。模様は [VisKind] から選ぶ（左右になぞると次・前）。
 * メニューの「Visualizer」で出す（自分からは出ない）。画面のどこかに触るか、戻るで閉じる。
 * 出している間は、曲が鳴っていれば画面をつけたままにする（止まると、ふつうの時間で消える）。
 * 画面が消えたら閉じる。音は再生画面のバーと同じ所（いまスピーカーから出ている音）から取る。
 */
object Visualizer {
    val showing = mutableStateOf(false)
    /** いまの模様（[VisKind] の番号）。選んだものを覚えておく */
    val pattern = mutableIntStateOf(0)
    private const val PREFS = "wheel-visualizer"

    fun load(c: Context) {
        pattern.intValue = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("pattern", 0).coerceIn(0, VisKind.entries.size - 1)
    }

    /** 手で替えた回数（替えたときだけ名前を出すため。自動で進んだときは出さない） */
    val turnedByHand = mutableIntStateOf(0)

    /** 次（[by] = 1）・前（-1）の模様にして覚える。[byHand] は手で替えたとき */
    fun turn(c: Context, by: Int, byHand: Boolean = true) {
        if (byHand) turnedByHand.intValue++
        pattern.intValue = Math.floorMod(pattern.intValue + by, VisKind.entries.size)
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("pattern", pattern.intValue).apply()
    }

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
            val context = LocalContext.current
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    // 触ったら閉じる。左右になぞったら模様を替える。ロック中は何もしない（ロック中は何も効かない決まり）
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var dx = 0f
                        var dy = 0f
                        var up = false
                        while (!up) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (c != null) {
                                dx = c.position.x - down.position.x
                                dy = c.position.y - down.position.y
                                c.consume()
                            }
                            up = c == null || !c.pressed
                        }
                        when {
                            Guard.locked.value -> Unit
                            abs(dx) > SWIPE_DP.dp.toPx() && abs(dx) > abs(dy) -> turn(context, if (dx < 0) 1 else -1)
                            else -> showing.value = false
                        }
                    }
                }
            ) {
                LightStatusIcons()
                Scene(isPlaying, Modifier.fillMaxSize())
                PatternName(Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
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

/** 手で模様を替えたとき、上に名前を少しだけ出す（開いたときと、自動で進んだときは出さない） */
@Composable
private fun PatternName(modifier: Modifier) {
    val turns = Visualizer.turnedByHand.intValue
    var shown by remember { mutableStateOf<VisKind?>(null) }
    val opened = remember { turns }
    LaunchedEffect(turns) {
        if (turns == opened) return@LaunchedEffect
        shown = VisKind.entries[Visualizer.pattern.intValue]
        kotlinx.coroutines.delay(NAME_MS)
        shown = null
    }
    AnimatedVisibility(shown != null, modifier, enter = fadeIn(tween(200)), exit = fadeOut(tween(600))) {
        Text(shown?.label ?: "", color = Color.White.copy(alpha = 0.7f), fontSize = 17.sp)
    }
}

/** 音を読んで、選んでいる模様を毎フレーム描く。替えたら溶けるように替わり、鳴っている間は [AUTO_TURN_MS] ごとに次へ進む */
@Composable
private fun Scene(isPlaying: () -> Boolean, modifier: Modifier) {
    val st = remember { SceneState() }
    val spectrum = remember { Spectrum(st.levels.size) }
    val buf = remember { ShortArray(Spectrum.N) }
    val frame = remember { mutableLongStateOf(0L) }
    val kind = VisKind.entries[Visualizer.pattern.intValue]
    val mixer = remember { PatternMixer(kind) }
    val auto = remember { AutoTurn() }
    val context = LocalContext.current
    // 手で替えたら（または自動で進んだら）、溶けるように替える。手で替えたときは、次に進むまでの時間を数え直す
    LaunchedEffect(kind) { mixer.show(kind) }
    LaunchedEffect(Visualizer.turnedByHand.intValue) { auto.reset() }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameMillis { now ->
                val dt = if (last == 0L) 16L else (now - last).coerceIn(1L, 100L)
                last = now
                val playing = isPlaying()
                val rate = if (playing) llm.slop.sockhop.Engine.visSnapshot(buf) else 0
                val target = if (playing) spectrum.levels(buf, rate) else FloatArray(st.levels.size)
                waveOf(buf, if (rate > 0) Spectrum.N else 0, st.wave)
                st.step(dt, target)
                mixer.step(st, dt)
                if (auto.tick(dt, playing)) Visualizer.turn(context, 1, byHand = false)
                frame.longValue = now
            }
        }
    }
    val layer = remember { Paint() }
    Canvas(modifier) {
        frame.longValue // フレームごとに描き直す
        val old = mixer.previous
        if (old == null) {
            with(mixer.current) { draw(st) }
        } else {
            with(old) { draw(st) }
            layer.alpha = mixer.mix
            drawContext.canvas.saveLayer(Rect(Offset.Zero, size), layer)
            with(mixer.current) { draw(st) }
            drawContext.canvas.restore()
        }
    }
}

/** これより長く横になぞったら、模様を替える（短ければ閉じる） */
private const val SWIPE_DP = 60
/** 替えた模様の名前を出しておく長さ */
private const val NAME_MS = 1200L
