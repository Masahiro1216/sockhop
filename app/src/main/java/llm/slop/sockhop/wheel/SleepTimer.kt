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

import android.app.AlarmManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf

/**
 * 音楽の自動停止（Settings → Sleep Timer）。聴きながら寝てしまっても、決めた時間で止まる。
 * 押すたびに 15 → 30 → 45 → 60 → 90 分 → Off。時間が来たら、[FADE_MS] かけて音を少しずつ小さくしてから一時停止し、
 * 音量を元に戻す（次に鳴らしたとき、いつもの大きさで鳴るように）。
 * 時刻は [SystemClock.elapsedRealtime]（画面が消えても進む。鳴っている間はアプリも眠らない）
 */
internal object SleepTimer {
    val PRESETS = listOf(15, 30, 45, 60, 90)

    /** 止める時刻。動いていなければ 0 */
    val endAt = mutableLongStateOf(0L)
    /** いま選んでいる [PRESETS] の番号。Off は -1 */
    val preset = mutableIntStateOf(-1)

    /** 止めるとき（一時停止）。WheelActivity が入れる */
    var pause: (() -> Unit)? = null
    var isPlaying: () -> Boolean = { false }
    var audio: AudioManager? = null
    /** 時間が来たら起こしてもらう（画面が消えていても。Handler の時刻は眠っている間止まるので使わない） */
    var alarms: AlarmManager? = null

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val fire = AlarmManager.OnAlarmListener { fadeOut() }

    val running get() = endAt.longValue != 0L

    /** 次の長さ（最後の次は Off = -1） */
    fun nextPreset(current: Int): Int = if (current + 1 >= PRESETS.size) -1 else current + 1

    /** 残りの分（切り上げ） */
    fun minutesLeft(endAt: Long, now: Long): Int = if (endAt == 0L) 0 else ((endAt - now + MINUTE_MS - 1) / MINUTE_MS).toInt().coerceAtLeast(0)

    /** Settings の行の右に出す文字 */
    fun label(endAt: Long, now: Long): String = if (endAt == 0L) "Off" else "${minutesLeft(endAt, now)} min left"

    /** Settings で押したとき: 次の長さで、今から数え直す */
    fun next() {
        val i = nextPreset(preset.intValue)
        if (i < 0) { cancel(); return }
        preset.intValue = i
        endAt.longValue = SystemClock.elapsedRealtime() + PRESETS[i] * MINUTE_MS
        alarms?.cancel(fire)
        runCatching {
            alarms?.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP, endAt.longValue, "wheel:sleep", fire, handler)
        }.onFailure { EventLog.log("sleep", "could not set: ${it.message}") }
        EventLog.log("sleep", "timer ${PRESETS[i]} min")
    }

    fun cancel() {
        alarms?.cancel(fire)
        endAt.longValue = 0L
        preset.intValue = -1
    }

    /** 少しずつ小さくして止め、音量を戻す */
    private fun fadeOut() {
        cancel()
        val a = audio
        if (!isPlaying() || a == null) return
        val start = a.getStreamVolume(AudioManager.STREAM_MUSIC)
        EventLog.log("sleep", "fading out from $start")
        if (start <= 0) { pause?.invoke(); return }
        val step = FADE_MS / start
        for (k in 1..start) {
            handler.postDelayed({ a.setStreamVolume(AudioManager.STREAM_MUSIC, start - k, 0) }, step * k)
        }
        handler.postDelayed({
            pause?.invoke()
            // 止まりきってから戻す（戻した音が一瞬鳴らないように）
            handler.postDelayed({ a.setStreamVolume(AudioManager.STREAM_MUSIC, start, 0) }, RESTORE_DELAY_MS)
            EventLog.log("sleep", "paused")
        }, step * start + STEP_PAUSE_MS)
    }

    private const val MINUTE_MS = 60_000L
    /** 小さくしていく長さ */
    private const val FADE_MS = 30_000L
    private const val STEP_PAUSE_MS = 300L
    private const val RESTORE_DELAY_MS = 700L
}
