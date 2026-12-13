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
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import androidx.compose.runtime.mutableStateOf

/**
 * ポケット対策と軽いロック（iPod のホールドのように）。
 * - ロック: ▶❚❚ を [PLAY_HOLD_MS] 押し続けると掛かる・外れる。掛かっている間は、ホイールも画面も効かない
 *   （▶❚❚ の長押しだけ効く）。Auto Lock が On なら、画面が消えるたびに掛かる。
 * - ポケット: 近接センサーが「近い」間は、画面を消して（通話中の電話と同じ仕組み）、触っても効かない。
 *   近いままが画面の消える時間（端末の設定）より長く続いたら（服が乗りっぱなし・ポケットに入れっぱなし）、
 *   その仕組みを手放して、ふつうに眠らせる。眠るとロックが掛かり、どけただけでは画面が点かない。
 */
object Guard {
    /** 右上のボタンでロックを掛けた・外した時刻（画面に知らせを出すため） */
    val lockToggledAt = androidx.compose.runtime.mutableLongStateOf(0L)
    val locked = mutableStateOf(false)
    val near = mutableStateOf(false)
    val autoLock = mutableStateOf(true)
    val pocket = mutableStateOf(true)
    /** Pocket Guard を切り替えたときに、画面側がセンサーを付け直す */
    var onPocketChanged: (() -> Unit)? = null

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        autoLock.value = p.getBoolean("autoLock", true)
        pocket.value = p.getBoolean("pocket", true)
    }

    fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("autoLock", autoLock.value)
            .putBoolean("pocket", pocket.value)
            .apply()
    }

    /** 近いままこれだけ続いたら、ふつうに眠らせる: 画面が消える時間（端末の設定）＋少し。設定が読めなければ1分 */
    fun sleepAfterMs(screenOffTimeoutMs: Int?): Long = (screenOffTimeoutMs?.takeIf { it > 0 } ?: 60_000).toLong() + 2_000

    /** 近接センサーの値から「近い」か（センサーの最大の距離より手前、ただし 5 cm まで） */
    fun isNear(distance: Float, maxRange: Float): Boolean = distance < minOf(maxRange, 5f)
}

/** 近接センサーを見る。画面に出ている間だけ動かす（[start]・[stop]） */
class PocketSensor(private val context: Context) : SensorEventListener {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    /** 近いままが長く続いた: 画面を消す仕組みを手放して、ふつうに眠らせる */
    private val sleep = Runnable {
        if (wakeLock?.isHeld == true) {
            EventLog.log("pocket", "covered too long; letting the phone sleep")
            wakeLock.release()
        }
    }
    private val sm = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val wakeLock: PowerManager.WakeLock? = context.getSystemService(PowerManager::class.java)
        ?.takeIf { it.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) }
        ?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "wheelplayer:pocket")
        ?.apply { setReferenceCounted(false) }

    fun start() {
        if (!Guard.pocket.value || sensor == null) return
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        // 近いと画面を消す（時間がたつと消える、ふつうの消え方はそのまま）
        @Suppress("WakelockTimeout") // 画面に出ている間だけ持つ。stop で離す
        wakeLock?.acquire()
    }

    fun stop() {
        main.removeCallbacks(sleep)
        sm?.unregisterListener(this)
        if (wakeLock?.isHeld == true) wakeLock.release()
        Guard.near.value = false
    }

    fun restart() { stop(); start() }

    override fun onSensorChanged(e: SensorEvent) {
        val s = sensor ?: return
        val near = Guard.isNear(e.values.firstOrNull() ?: s.maximumRange, s.maximumRange)
        if (near != Guard.near.value) {
            EventLog.log("pocket", if (near) "covered" else "uncovered")
            main.removeCallbacks(sleep)
            if (near) {
                val timeout = runCatching {
                    android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT)
                }.getOrNull()
                main.postDelayed(sleep, Guard.sleepAfterMs(timeout))
            }
        }
        Guard.near.value = near
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
}
