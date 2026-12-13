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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** ホイールを何度回したら1刻みか */
private const val STEP_RAD = (PI / 12).toFloat() // 15°

/** これだけ回したら「回している」と判断する（タップと区別するため。回した角度は最初から数える） */
private const val START_RAD = (PI / 45).toFloat() // 4°

/** 真ん中のボタンの直径（ホイールの直径に対する割合） */
private const val CENTER = 0.373f

/** 中心付近（ホイールの幅の12%以内）は角度が暴れるので無視する */
private const val DEAD_ZONE = 0.12f

/** MENU を長押しして管理役を開くまでの時間 */
private const val MENU_HOLD_MS = 5000L

/** 真ん中の長押し（お気に入りの付け外し） */
private const val CENTER_HOLD_MS = 700L
/** ◀◀・▶▶ をこれだけ押し続けると早送り・早戻しになる */
const val SEEK_HOLD_MS = 500L
/** ▶❚❚ をこれだけ押し続けると、ロックが掛かる・外れる */
const val PLAY_HOLD_MS = 1000L
/** 早送り・早戻しの間隔 */
const val SEEK_REPEAT_MS = 200L

/**
 * 加速。一覧画面だけに効かせる（呼ぶ側で決める）。1刻み（15°）で進む行数を、
 * 1. 回す速さ（rad/秒。1周/秒 ≒ 6.3）で 1/2/4/8 倍
 * 2. 速く回し続けている時間で、さらに 1/2/4/8 倍（大量の曲を端まで行くため）
 * 3. 一覧の長さで上限（[cap]。短い一覧では飛びすぎないように）
 * で決める。
 */
object WheelAccel {
    fun forSpeed(radPerSec: Float): Int = when {
        radPerSec < 5f -> 1
        radPerSec < 9f -> 2
        radPerSec < 14f -> 4
        else -> 8
    }

    /** 速く（2倍以上で）同じ向きに回し続けた時間による倍率 */
    fun boost(fastForMs: Long): Int = when {
        fastForMs < 1000 -> 1
        fastForMs < 2000 -> 2
        fastForMs < 3000 -> 4
        else -> 8
    }

    fun of(radPerSec: Float, fastForMs: Long): Int {
        val n = forSpeed(radPerSec)
        return if (n > 1) n * boost(fastForMs) else 1
    }

    /** 1刻みで進むのは、一覧の 1/25 まで（いちばん速いとき、ほぼ1周で端から端） */
    fun cap(size: Int): Int = (size / 25).coerceAtLeast(1)
}

/**
 * クリックホイール。
 * [onScroll] は (向き ±1, 加速の倍率) を受け取る。時計回りが正。
 */
@Composable
fun ClickWheel(
    onScroll: (dir: Int, accel: Int) -> Unit,
    onSelect: () -> Unit,
    onMenu: () -> Unit,
    onMenuHold: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    onCenterDown: () -> Unit = {},
    onCenterUp: () -> Unit = {},
    onButtonDown: () -> Unit = {},
    onSelectHold: () -> Unit = {},
    /** ◀◀・▶▶ の長押し: 押している間 [SEEK_REPEAT_MS] ごとに呼ぶ（向き ±1、押してからの時間） */
    onSeekHold: (dir: Int, heldMs: Long) -> Unit = { _, _ -> },
    /** ロック中: ▶❚❚ の長押し（[PLAY_HOLD_MS]）だけ効く。ほかに触ると [onLockedTouch] */
    locked: Boolean = false,
    onPlayHold: () -> Unit = {},
    onLockedTouch: () -> Unit = {},
) {
    val scroll by rememberUpdatedState(onScroll)
    val select by rememberUpdatedState(onSelect)
    val menu by rememberUpdatedState(onMenu)
    val menuHold by rememberUpdatedState(onMenuHold)
    val prev by rememberUpdatedState(onPrev)
    val next by rememberUpdatedState(onNext)
    val playPause by rememberUpdatedState(onPlayPause)
    val centerDown by rememberUpdatedState(onCenterDown)
    val selectHold by rememberUpdatedState(onSelectHold)
    val centerUp by rememberUpdatedState(onCenterUp)
    val buttonDown by rememberUpdatedState(onButtonDown)
    val seekHold by rememberUpdatedState(onSeekHold)
    val isLocked by rememberUpdatedState(locked)
    val playHold by rememberUpdatedState(onPlayHold)
    val lockedTouch by rememberUpdatedState(onLockedTouch)
    val theme = ThemeStore.current

    // 指の位置の目印（離すと 350ms で消える）
    var touchAngle by remember { mutableStateOf<Float?>(null) }
    var shownAngle by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val markAlpha by animateFloatAsState(
        if (touchAngle != null) 1f else 0f,
        tween(if (touchAngle != null) 80 else 350),
        label = "mark",
    )
    val markColor = theme.accent

    Box(
        modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(theme.wheel)
            .pointerInput(Unit) {
                fun zone(p: Offset): Int {
                    val dx = p.x - size.width / 2f
                    val dy = p.y - size.height / 2f
                    if (hypot(dx, dy) < size.width / 2f * CENTER) return 0 // 真ん中
                    val deg = Math.toDegrees(atan2(dy, dx).toDouble())
                    return when {
                        deg in -135.0..-45.0 -> 1 // MENU（上）
                        deg in -45.0..45.0 -> 2   // 次（右）
                        deg in 45.0..135.0 -> 3   // 再生と一時停止（下）
                        else -> 4                 // 前（左）
                    }
                }
                var held = false
                detectTapGestures(
                    onPress = { p ->
                        held = false
                        if (zone(p) == 3) {
                            // ▶❚❚ の長押し: ロックを掛ける・外す（iPod のホールドの代わり）
                            val released = withTimeoutOrNull(PLAY_HOLD_MS) { tryAwaitRelease() }
                            if (released == null) {
                                held = true
                                buttonDown()
                                playHold()
                                tryAwaitRelease()
                            }
                        }
                        if (isLocked) return@detectTapGestures // ロック中はほかの長押しも効かない
                        if (zone(p) == 0) {
                            // 押した瞬間と離した瞬間に手ごたえ（離さずに指を外へずらしても、離したときに鳴る）
                            centerDown()
                            // 長押し（CENTER_HOLD_MS）: お気に入りの付け外し。離したときの「選ぶ」はしない
                            val released = withTimeoutOrNull(CENTER_HOLD_MS) { tryAwaitRelease() }
                            if (released == null) {
                                held = true
                                selectHold()
                                tryAwaitRelease()
                            }
                            centerUp()
                        }
                        if (zone(p) == 2 || zone(p) == 4) {
                            // 長押しで早送り・早戻し（離すまで）。回し始めたら取り消される
                            val released = withTimeoutOrNull(SEEK_HOLD_MS) { tryAwaitRelease() }
                            if (released == null) {
                                held = true
                                buttonDown()
                                val dir = if (zone(p) == 2) 1 else -1
                                val start = System.currentTimeMillis()
                                kotlinx.coroutines.coroutineScope {
                                    val job = launch {
                                        while (true) {
                                            seekHold(dir, System.currentTimeMillis() - start)
                                            kotlinx.coroutines.delay(SEEK_REPEAT_MS)
                                        }
                                    }
                                    tryAwaitRelease()
                                    job.cancel()
                                }
                            }
                        }
                        if (zone(p) == 1) {
                            val released = withTimeoutOrNull(MENU_HOLD_MS) { tryAwaitRelease() }
                            if (released == null) {
                                held = true
                                menuHold()
                            }
                        }
                    },
                    onTap = { p ->
                        if (held) return@detectTapGestures
                        if (isLocked) { lockedTouch(); return@detectTapGestures }
                        // MENU・前・次・再生の手ごたえ。押した瞬間ではなく、回さずに離したとき
                        // （輪に触れた瞬間に鳴らすと、回し始めのたびに鳴ってしまう）
                        if (zone(p) != 0) buttonDown()
                        when (zone(p)) {
                            0 -> select()
                            1 -> menu()
                            2 -> next()
                            3 -> playPause()
                            else -> prev()
                        }
                    },
                )
            }
            .pointerInput(Unit) {
                // 回す操作。指が少し動くまで待つ標準のドラッグ検出は使わない（実機の高密度の画面では、
                // その「遊び」で回し始めの数度が消える）。触れた瞬間からの角度をすべて数え、
                // 合計で START_RAD を超えたら回していると判断して、タップを取り消す。
                fun angleOf(p: Offset): Float? {
                    val dx = p.x - size.width / 2f
                    val dy = p.y - size.height / 2f
                    return if (hypot(dx, dy) < size.width * DEAD_ZONE) null else atan2(dy, dx)
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var last = angleOf(down.position)
                    var lastTime = down.uptimeMillis
                    var acc = 0f
                    var moved = 0f
                    var speed = 0f // rad/秒（EMA でなめらかにした値）
                    var turning = false
                    var fastSince = -1L // 速く回し始めた時刻（-1 = 速くない）
                    var fastDir = 0
                    if (isLocked) {
                        // ロック中は回しても何もしない（離したときに、タップの側で「ロック中」と知らせる）
                        do { val ev = awaitPointerEvent() } while (ev.changes.any { it.pressed })
                        return@awaitEachGesture
                    }
                    last?.let { touchAngle = it; shownAngle = it }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val a = angleOf(change.position)
                        val l = last
                        val now = change.uptimeMillis
                        if (a != null && l != null) {
                            var d = a - l
                            if (d > PI) d -= (2 * PI).toFloat()
                            if (d < -PI) d += (2 * PI).toFloat()
                            val dt = (now - lastTime).coerceAtLeast(1L)
                            speed = speed * 0.7f + abs(d) / dt * 1000f * 0.3f
                            acc += d // 画面座標では時計回りが正
                            moved += abs(d)
                            if (!turning && moved >= START_RAD) turning = true
                            if (turning) {
                                val dir = if (d > 0) 1 else -1
                                if (WheelAccel.forSpeed(speed) > 1 && (fastSince < 0 || dir == fastDir)) {
                                    if (fastSince < 0) { fastSince = now; fastDir = dir }
                                } else fastSince = -1 // 遅くなった・逆に回した
                                val n = WheelAccel.of(speed, if (fastSince < 0) 0 else now - fastSince)
                                while (acc >= STEP_RAD) { acc -= STEP_RAD; scroll(1, n) }
                                while (acc <= -STEP_RAD) { acc += STEP_RAD; scroll(-1, n) }
                            }
                        }
                        if (turning) change.consume() // タップとして扱わせない
                        last = a
                        lastTime = now
                        if (a != null) { touchAngle = a; shownAngle = a }
                    }
                    touchAngle = null
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            if (markAlpha <= 0f) return@Canvas
            val w = size.width
            val outer = w / 2f
            val inner = w * CENTER / 2f
            val mid = (outer + inner) / 2f
            val band = (outer - inner) * 0.8f
            val deg = Math.toDegrees(shownAngle.toDouble()).toFloat()
            drawArc(
                color = markColor.copy(alpha = 0.22f * markAlpha),
                startAngle = deg - 22f, sweepAngle = 44f, useCenter = false,
                topLeft = Offset(w / 2f - mid, w / 2f - mid),
                size = Size(mid * 2, mid * 2),
                style = Stroke(width = band, cap = StrokeCap.Round),
            )
            drawCircle(
                color = markColor.copy(alpha = markAlpha),
                radius = 7.dp.toPx(),
                center = Offset(w / 2f + mid * cos(shownAngle), w / 2f + mid * sin(shownAngle)),
            )
        }
        Text("MENU", Modifier.align(Alignment.TopCenter).padding(top = 22.dp),
            color = theme.wheelLabel, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text("◀◀", Modifier.align(Alignment.CenterStart).padding(start = 20.dp),
            color = theme.wheelLabel, fontSize = 15.sp)
        Text("▶▶", Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
            color = theme.wheelLabel, fontSize = 15.sp)
        Text("▶❚❚", Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp),
            color = theme.wheelLabel, fontSize = 15.sp)
        Box(
            Modifier
                .fillMaxWidth(CENTER)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(theme.center)
                .border(1.dp, theme.centerBorder, CircleShape)
        )
    }
}
