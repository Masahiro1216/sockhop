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
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 横にしたときの画面（Settings → Landscape）。Off なら横にしても縦のまま */
internal enum class LandscapeMode(val label: String) {
    Off("Off"),
    /** 左に日時、右に音のバー */
    Bars("Bars"),
    /** 左に日時、右に勉強用のタイマー */
    Timer("Timer");

    fun next(): LandscapeMode = entries[(ordinal + 1) % entries.size]

    companion object {
        val current = mutableStateOf(Off)
        /** いま横の画面を出しているか（出している間は画面を消さない: 置き時計・タイマーとして使う） */
        val showing = mutableStateOf(false)

        fun load(c: Context) {
            val name = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("landscape", Off.name)
            current.value = entries.firstOrNull { it.name == name } ?: Off
        }

        fun save(c: Context) {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("landscape", current.value.name).apply()
        }
    }
}

/**
 * 勉強用のタイマー（横にしたときの右側）。分を決めて Start、0 になったらブルブル。
 * 時刻は [SystemClock.elapsedRealtime]（画面が消えても進む）。縦に戻しても動き続ける
 */
internal object StudyTimer {
    /** 決めた長さ（分） */
    val minutes = mutableIntStateOf(DEFAULT_MIN)
    /** 0 になる時刻。止まっていれば 0 */
    val endAt = mutableLongStateOf(0L)
    /** 止めているときの残り（ミリ秒） */
    val leftMs = mutableLongStateOf(DEFAULT_MIN * MINUTE_MS)
    /** 0 になったところ（「Time's up」と出す） */
    val done = mutableStateOf(false)

    val running get() = endAt.longValue != 0L

    fun remaining(now: Long): Long = if (running) (endAt.longValue - now).coerceAtLeast(0) else leftMs.longValue

    /** Start・Pause・Resume（0 まで行ったあとは、決めた長さからやり直す） */
    fun toggle(now: Long) {
        if (running) {
            leftMs.longValue = remaining(now)
            endAt.longValue = 0L
        } else {
            if (leftMs.longValue <= 0L) leftMs.longValue = minutes.intValue * MINUTE_MS
            endAt.longValue = now + leftMs.longValue
            done.value = false
        }
    }

    /** 長さを変える（動いている間は変えない）。1〜180分 */
    fun add(deltaMin: Int) {
        if (running) return
        minutes.intValue = (minutes.intValue + deltaMin).coerceIn(1, MAX_MIN)
        reset()
    }

    fun reset() {
        endAt.longValue = 0L
        leftMs.longValue = minutes.intValue * MINUTE_MS
        done.value = false
    }

    fun finish() {
        endAt.longValue = 0L
        leftMs.longValue = 0L
        done.value = true
    }

    /** 「25:00」。1時間を超えたら「1:05:00」 */
    fun format(ms: Long): String {
        val s = (ms + 999) / 1000 // 0.2秒残っていれば「0:01」
        val h = s / 3600
        val m = s % 3600 / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    const val DEFAULT_MIN = 25
    const val MAX_MIN = 180
    const val MINUTE_MS = 60_000L
}

/** タイマーが 0 になったらブルブル（横・縦どちらでも。振動の設定が Off でも鳴らす） */
@Composable
internal fun StudyTimerAlarm() {
    val c = LocalContext.current
    val end = StudyTimer.endAt.longValue
    LaunchedEffect(end) {
        if (end == 0L) return@LaunchedEffect
        delay((end - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
        alarm(c)
        StudyTimer.finish()
    }
}

private fun alarm(c: Context) {
    val v = if (android.os.Build.VERSION.SDK_INT >= 31)
        c.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
    else c.getSystemService(android.os.Vibrator::class.java)
    if (v == null || !v.hasVibrator()) return
    // ブブブ・ブブブ・ブブブ
    val beats = longArrayOf(0, 300, 150, 300, 150, 300, 700, 300, 150, 300, 150, 300, 700, 300, 150, 300, 150, 300)
    v.vibrate(android.os.VibrationEffect.createWaveform(beats, -1))
}

/**
 * 横にしたときの画面: 左に時刻と日付（と再生中の曲）、右に音のバーかタイマー。
 * 縦に戻すといつもの画面。ホイールは出さない（音量は横のボタン）
 */
@Composable
internal fun LandscapeScreen(state: PlayerState?, mode: LandscapeMode, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        ClockPanel(state, Modifier.weight(1f))
        Spacer(Modifier.width(28.dp))
        val right = Modifier.weight(1.15f).fillMaxHeight()
        if (mode == LandscapeMode.Timer) TimerPanel(right) else SpectrumView(state, right.padding(vertical = 12.dp))
    }
}

@Composable
private fun ClockPanel(state: PlayerState?, modifier: Modifier) {
    val c = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L) // 秒の変わり目に合わせる
        }
    }
    val time = DateTimeFormatter.ofPattern(if (android.text.format.DateFormat.is24HourFormat(c)) "H:mm" else "h:mm", Locale.ENGLISH)
    Column(modifier) {
        Text(now.format(time), color = Color.White, fontSize = 96.sp, fontWeight = FontWeight.Light,
            style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1)
        Text(now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)),
            color = Color.White.copy(alpha = 0.8f), fontSize = 22.sp, maxLines = 1)
        // 目覚ましの時刻と、自動停止の残り
        val marks = listOfNotNull(
            Alarm.timeLabel().takeIf { Alarm.enabled.value }?.let { "⏰ $it" },
            SleepTimer.endAt.longValue.takeIf { it != 0L }
                ?.let { "☾ ${SleepTimer.minutesLeft(it, SystemClock.elapsedRealtime())} min" },
        )
        if (marks.isNotEmpty()) Text(marks.joinToString("    "), color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp,
            modifier = Modifier.padding(top = 6.dp))
        if (state != null && state.count > 0) {
            val shown = Shown.of(state, state.currentId?.let(Catalog::row))
            Spacer(Modifier.height(18.dp))
            Text((if (state.isPlaying) "♪ " else "") + shown.title, color = Color.White.copy(alpha = 0.7f), fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TimerPanel(modifier: Modifier) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val running = StudyTimer.running
    LaunchedEffect(running) {
        now = SystemClock.elapsedRealtime()
        while (running) {
            delay(TIMER_TICK_MS)
            now = SystemClock.elapsedRealtime()
        }
    }
    val tap = remember { MutableInteractionSource() }
    Column(modifier, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                StudyTimer.done.value -> "Time's up"
                running -> "Studying"
                else -> "Study Timer · ${StudyTimer.minutes.intValue} min"
            },
            color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp,
        )
        // 数字をタップでも Start・Pause
        Text(StudyTimer.format(StudyTimer.remaining(now)), color = Color.White, fontSize = 88.sp, fontWeight = FontWeight.Light,
            style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1,
            modifier = Modifier.clickable(tap, indication = null) { StudyTimer.toggle(SystemClock.elapsedRealtime()) })
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimerKey("−5", enabled = !running) { StudyTimer.add(-STEP_MIN) }
            TimerKey(
                when {
                    running -> "Pause"
                    StudyTimer.leftMs.longValue in 1 until StudyTimer.minutes.intValue * StudyTimer.MINUTE_MS -> "Resume"
                    else -> "Start"
                },
                wide = true,
            ) { StudyTimer.toggle(SystemClock.elapsedRealtime()) }
            TimerKey("+5", enabled = !running) { StudyTimer.add(STEP_MIN) }
            TimerKey("Reset") { StudyTimer.reset() }
        }
    }
}

@Composable
private fun TimerKey(label: String, enabled: Boolean = true, wide: Boolean = false, onTap: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = if (enabled) 0.18f else 0.07f))
            .clickable(enabled = enabled, onClick = onTap)
            .padding(horizontal = if (wide) 28.dp else 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 18.sp, fontWeight = FontWeight.Medium)
    }
}

private const val STEP_MIN = 5
private const val TIMER_TICK_MS = 200L
