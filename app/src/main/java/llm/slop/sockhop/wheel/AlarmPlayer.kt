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

import android.app.Activity
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import llm.slop.sockhop.ui.db.TagDb
import java.io.IOException

/**
 * 目覚ましの音。いつも本体のスピーカーから鳴らす（イヤホン・Bluetooth からは鳴らさない。寝ている耳に大きな音を
 * 出さないためと、外して寝ていても聞こえるように。Masahiro の希望。2026-12-22）。
 * 音楽の再生（Sockhop のエンジン）は出力先を選べないので、端末の [MediaPlayer] で、目覚ましの音として鳴らす。
 * [songs] を順に繰り返す。鳴らせない曲は飛ばし、[MAX_FAILED] 曲続いたら端末の目覚まし音
 */
class AlarmPlayer(private val context: Context, private val songs: List<Uri>) {
    private val speaker = context.getSystemService(AudioManager::class.java)
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
    private var player: MediaPlayer? = null
    private var index = 0
    /** 続けて鳴らせなかった曲の数 */
    private var failed = 0

    /** 音の大きさ（0〜1。端末の目覚ましの音量に掛ける） */
    var gain = 0f
        set(value) { field = value; player?.setVolume(value, value) }

    /** いま音が出ている先（記録用） */
    val route: String get() = when (val d = player?.routedDevice) {
        null -> "none"
        else -> if (d.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) "speaker" else "${d.productName} (type ${d.type})"
    }

    fun start() {
        val own = failed < minOf(songs.size, MAX_FAILED)
        val uri = if (own) songs[index % songs.size] else RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getValidRingtoneUri(context) ?: return EventLog.log("alarm", "no alarm tone")
        release()
        val p = MediaPlayer()
        player = p
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        p.setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
        p.setOnPreparedListener { failed = 0; it.setPreferredDevice(speaker); it.setVolume(gain, gain); it.start() }
        p.setOnCompletionListener { next() }
        p.setOnErrorListener { _, what, extra -> skip(own, "error $what/$extra"); true }
        try {
            p.setDataSource(context, uri)
            p.setPreferredDevice(speaker)
            p.prepareAsync()
        } catch (e: IOException) {
            skip(own, e.message)
        } catch (e: SecurityException) { // カードが抜かれた・フォルダの許可が切れた
            skip(own, e.message)
        }
    }

    private fun next() { index++; start() }

    private fun skip(own: Boolean, why: String?) {
        EventLog.log("alarm", "can't play ${if (own) "song $index" else "the alarm tone"}: $why")
        if (!own) return
        failed++
        next()
    }

    fun release() {
        player?.release()
        player = null
    }
}

/**
 * 目覚ましが鳴っている間（[Alarm.ringing]）、[songs] を小さな音から少しずつ大きくして鳴らす。聴いていた音楽は止める。
 * Stop・Snooze・[Alarm.AUTO_STOP_MS] で止まる。[ready] は曲の一覧が読めたか
 */
@Composable
internal fun AlarmRinger(controller: Player?, ready: Boolean, songs: () -> List<Uri>) {
    val context = LocalContext.current
    val ringing = Alarm.ringing.value
    val music by rememberUpdatedState(controller)
    val listed by rememberUpdatedState(ready)
    val choose by rememberUpdatedState(songs)
    LaunchedEffect(ringing) {
        if (!ringing) return@LaunchedEffect
        val audio = context.getSystemService(AudioManager::class.java)
        val activity = context as? Activity
        val stream = AudioManager.STREAM_ALARM
        val before = audio.getStreamVolume(stream)
        val target = Alarm.targetVolume(audio.getStreamMaxVolume(stream))
        val begin = SystemClock.elapsedRealtime()
        var player: AlarmPlayer? = null
        try {
            music?.pause()
            while (!(listed && TagDb.loaded) && SystemClock.elapsedRealtime() - begin < WAIT_MS) delay(WAIT_STEP_MS)
            val list = if (listed) choose() else emptyList()
            EventLog.log("alarm", "playing ${list.size} songs")
            audio.setStreamVolume(stream, target, 0)
            activity?.volumeControlStream = stream // 横のボタンは、鳴っている間は目覚ましの音量
            player = AlarmPlayer(context, list).also { it.gain = Alarm.rampGain(0); it.start() }
            ring(player, audio, target) { music }
            Alarm.stop(context)
        } finally {
            player?.release()
            audio.setStreamVolume(stream, before, 0)
            activity?.volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE
            (activity as? WheelActivity)?.alarmDone()
        }
    }
}

/** 少しずつ大きくする。横のボタンで音量を変えたら、そこからは上げない */
private suspend fun ring(player: AlarmPlayer, audio: AudioManager, target: Int, music: () -> Player?) {
    val begin = SystemClock.elapsedRealtime()
    var tick = 0
    while (SystemClock.elapsedRealtime() - begin < Alarm.AUTO_STOP_MS) {
        music()?.let { if (it.isPlaying) it.pause() }
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == target) {
            player.gain = Alarm.rampGain(SystemClock.elapsedRealtime() - begin)
        }
        if (tick++ == ROUTE_TICK) EventLog.log("alarm", "sound goes to ${player.route}")
        delay(STEP_MS)
    }
}

/** 続けてこれだけ鳴らせなければ、端末の目覚まし音にする */
private const val MAX_FAILED = 5
private const val WAIT_MS = 10_000L
private const val WAIT_STEP_MS = 200L
private const val STEP_MS = 1_000L
/** 鳴り始めてから数えて、出ている先を記録する */
private const val ROUTE_TICK = 3
