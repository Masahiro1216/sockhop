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
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 目覚ましを鳴らす日 */
internal enum class AlarmRepeat(val label: String) {
    Daily("Every Day"),
    Weekdays("Weekdays"),
    /** 1回鳴ったら Off に戻る */
    Once("Once");

    fun next(): AlarmRepeat = entries[(ordinal + 1) % entries.size]
}

/**
 * 目覚まし（Settings → Alarm）。好きな曲で起こす。
 * - 鳴らす曲: お気に入りの曲を混ぜて（初めの値）か、長押しのメニューの「Use for Alarm」で選んだ曲・アルバム・プレイリスト
 * - 本体のスピーカーから鳴らす（イヤホンからは鳴らさない: [AlarmPlayer]）
 * - 音は小さく始めて、[RAMP_MS] かけて [TARGET_SHARE] まで少しずつ大きくする
 * - Snooze で [SNOOZE_MIN] 分後にもう一度。Stop で止める。だれも触らなければ [AUTO_STOP_MS] で止める
 * - 鳴らすのは端末の目覚まし（[AlarmManager.setAlarmClock]）。画面が消えていても、アプリが凍っていても起こしてもらえる
 */
internal object Alarm {
    val enabled = mutableStateOf(false)
    val hour = mutableIntStateOf(DEFAULT_HOUR)
    val minute = mutableIntStateOf(0)
    val repeat = mutableStateOf(AlarmRepeat.Daily)
    /** 選んだ曲（空ならお気に入りを混ぜて） */
    val songIds = mutableStateOf<List<String>>(emptyList())
    val songLabel = mutableStateOf("")
    /** true: 選んだ曲で鳴らす。false: お気に入り */
    val useChosen = mutableStateOf(false)
    /** スヌーズで次に鳴らす時刻（ミリ秒、端末の時計）。なければ 0 */
    val snoozeUntil = mutableLongStateOf(0L)
    /** いま鳴っている */
    val ringing = mutableStateOf(false)

    const val ACTION = "llm.slop.sockhop.wheel.ALARM"

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        enabled.value = p.getBoolean("alarm", false)
        hour.intValue = p.getInt("alarm_hour", DEFAULT_HOUR)
        minute.intValue = p.getInt("alarm_minute", 0)
        repeat.value = AlarmRepeat.entries.firstOrNull { it.name == p.getString("alarm_repeat", null) } ?: AlarmRepeat.Daily
        songIds.value = p.getString("alarm_songs", "").orEmpty().split('\n').filter { it.isNotEmpty() }
        songLabel.value = p.getString("alarm_label", "").orEmpty()
        useChosen.value = p.getBoolean("alarm_chosen", false) && songIds.value.isNotEmpty()
        snoozeUntil.longValue = p.getLong("alarm_snooze", 0L)
    }

    fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("alarm", enabled.value)
            .putInt("alarm_hour", hour.intValue)
            .putInt("alarm_minute", minute.intValue)
            .putString("alarm_repeat", repeat.value.name)
            .putString("alarm_songs", songIds.value.joinToString("\n"))
            .putString("alarm_label", songLabel.value)
            .putBoolean("alarm_chosen", useChosen.value)
            .putLong("alarm_snooze", snoozeUntil.longValue)
            .apply()
    }

    /** 変えたら: 覚えて、端末の目覚ましを付け直す */
    fun changed(c: Context) { save(c); schedule(c) }

    /** 「7:00」 */
    fun timeLabel(h: Int = hour.intValue, m: Int = minute.intValue) = "%d:%02d".format(h, m)

    /** Settings の行の右 */
    fun summary(): String = if (enabled.value) timeLabel() else "Off"

    /** 鳴らす曲の名前 */
    fun musicLabel(): String = if (useChosen.value && songIds.value.isNotEmpty()) songLabel.value else "Favorites (Shuffle)"

    /** 長押しのメニューの「Use for Alarm」 */
    fun choose(c: Context, label: String, ids: List<String>) {
        if (ids.isEmpty()) return
        songIds.value = ids
        songLabel.value = label
        useChosen.value = true
        save(c)
        EventLog.log("alarm", "music: $label (${ids.size} songs)")
    }

    /** 選んだ曲の名前や場所が変わった: 新しい場所で覚え直す（見失うと、お気に入りで鳴ってしまう） */
    fun follow(c: Context, moves: SongMoves) {
        val next = songIds.value.map(moves::now)
        if (next == songIds.value) return
        songIds.value = next
        save(c)
    }

    /** [now] のあとで、次に鳴る時刻。鳴らす日が来なければ null */
    fun nextAt(now: LocalDateTime, h: Int, m: Int, rep: AlarmRepeat): LocalDateTime? {
        return generateSequence(now.toLocalDate().atTime(h, m)) { it.plusDays(1) }.take(DAYS_TO_LOOK)
            .firstOrNull { it.isAfter(now) && (rep != AlarmRepeat.Weekdays || it.dayOfWeek !in WEEKEND) }
    }

    /** 端末の目覚ましを、次に鳴らす時刻に付け直す（スヌーズが先ならそちら） */
    fun schedule(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(c)
        am.cancel(pi)
        val nowMs = System.currentTimeMillis()
        val snooze = snoozeUntil.longValue.takeIf { it > nowMs }
        val next = if (enabled.value) nextAt(LocalDateTime.now(), hour.intValue, minute.intValue, repeat.value)
            ?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() else null
        val at = listOfNotNull(snooze, next).minOrNull() ?: return
        // 時計の画面を開くと（あれば）プレーヤーが出る
        runCatching { am.setAlarmClock(AlarmManager.AlarmClockInfo(at, pi), pi) }
            .onSuccess { EventLog.log("alarm", "set for ${java.time.Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime()}") }
            .onFailure { EventLog.log("alarm", "could not set: ${it.message}") }
    }

    private fun pending(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, WheelActivity::class.java).setAction(ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** 端末の目覚ましが来たとき */
    fun fire(c: Context) {
        val nowMs = System.currentTimeMillis()
        val wasSnooze = snoozeUntil.longValue in 1..nowMs + EARLY_MS
        if (!wasSnooze && !enabled.value) { schedule(c); return }
        snoozeUntil.longValue = 0L
        if (!wasSnooze && repeat.value == AlarmRepeat.Once) enabled.value = false
        ringing.value = true
        EventLog.log("alarm", if (wasSnooze) "ringing (snooze)" else "ringing")
        changed(c)
    }

    fun snooze(c: Context) {
        ringing.value = false
        snoozeUntil.longValue = System.currentTimeMillis() + SNOOZE_MIN * MINUTE_MS
        EventLog.log("alarm", "snooze $SNOOZE_MIN min")
        changed(c)
    }

    fun stop(c: Context) {
        ringing.value = false
        snoozeUntil.longValue = 0L
        EventLog.log("alarm", "stopped")
        changed(c)
    }

    /**
     * 鳴り始めてから [elapsedMs] のときの音の大きさ（0〜1。端末の目覚ましの音量に掛ける）。[RAMP_MS] かけて 1 まで。
     * 耳にはまっすぐ大きくなって聞こえるように、2乗で上げる
     */
    fun rampGain(elapsedMs: Long): Float {
        val share = (elapsedMs.toFloat() / RAMP_MS).coerceIn(0f, 1f)
        return (share * share).coerceAtLeast(MIN_GAIN)
    }

    /** 端末の目覚ましの音量: 最大の [TARGET_SHARE]（大きすぎて驚かないように） */
    fun targetVolume(max: Int): Int = (max * TARGET_SHARE).toInt().coerceIn(1, max.coerceAtLeast(1))

    const val SNOOZE_MIN = 9
    const val RAMP_MS = 60_000L
    const val AUTO_STOP_MS = 15 * 60_000L
    private const val MIN_GAIN = 0.02f
    private const val TARGET_SHARE = 0.6f
    private const val DEFAULT_HOUR = 7
    private const val MINUTE_MS = 60_000L
    private const val DAYS_TO_LOOK = 8
    /** 端末の目覚ましは少し早く来ることがある */
    private const val EARLY_MS = 5_000L
    private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
}

/** 鳴っている間の画面: 大きな時刻、Snooze と Stop。ロック中でも押せる（上にかぶせる） */
@Composable
internal fun AlarmOverlay(onSnooze: () -> Unit, onStop: () -> Unit) {
    if (!Alarm.ringing.value) return
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B0C0E))
            // 後ろの画面に触らせない
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            Text("Alarm", color = Color.White.copy(alpha = 0.7f), fontSize = 20.sp)
            Text(now.format(DateTimeFormatter.ofPattern("H:mm", Locale.ENGLISH)), color = Color.White, fontSize = 88.sp,
                fontWeight = FontWeight.Light, style = TextStyle(fontFeatureSettings = "tnum"))
            Text(Alarm.musicLabel(), color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(36.dp))
            AlarmKey("Snooze · ${Alarm.SNOOZE_MIN} min", Color(0xFFFF9F0A), Color.Black, onSnooze)
            Spacer(Modifier.height(14.dp))
            AlarmKey("Stop", Color.White.copy(alpha = 0.18f), Color.White, onStop)
        }
    }
}

@Composable
private fun AlarmKey(label: String, bg: Color, ink: Color, onTap: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(bg).clickable(onClick = onTap)
            .padding(vertical = 18.dp, horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
