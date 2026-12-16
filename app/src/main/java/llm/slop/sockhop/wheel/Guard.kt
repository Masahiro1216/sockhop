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
    /** 最後に触ってから画面をつけておく時間 */
    const val SCREEN_ON_MS = 5 * 60_000L

    /** 画面をつけておくか。ポケットの中（[near]）ではつけない。ビジュアライザーを出していて鳴っている間はつけておく */
    fun keepScreenOn(sinceTouchMs: Long, playing: Boolean, pocketGuard: Boolean, near: Boolean, visualizer: Boolean = false) =
        !near && (sinceTouchMs < SCREEN_ON_MS || (playing && (!pocketGuard || visualizer)))

    /**
     * ロックを掛けた・外したときのブルっ。掛けた = しっかり1回（ブーッ）、外した = 2回（ブルブル）。
     * 振動の設定が Off でも鳴らす（ポケットの中で、掛かったか分かるように）
     */
    fun buzz(c: android.content.Context, locked: Boolean) {
        val v = if (android.os.Build.VERSION.SDK_INT >= 31)
            c.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        else c.getSystemService(android.os.Vibrator::class.java)
        if (v == null || !v.hasVibrator()) return
        val amp = v.hasAmplitudeControl()
        val effect = if (locked) {
            android.os.VibrationEffect.createOneShot(250, if (amp) 255 else android.os.VibrationEffect.DEFAULT_AMPLITUDE)
        } else {
            android.os.VibrationEffect.createWaveform(longArrayOf(0, 110, 110, 110),
                if (amp) intArrayOf(0, 200, 0, 200) else intArrayOf(0, -1, 0, -1), -1)
        }
        v.vibrate(effect)
    }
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
private const val WAKELOCK_MAX_MS = 12 * 60 * 60_000L
private const val RELEASE_AFTER_MS = 1_000L

class PocketSensor(private val context: Context) : SensorEventListener {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    /** 近いままが長く続いた: 画面を消す仕組みを手放して、ふつうに眠らせる */
    private val sleep = Runnable { letSleep("covered too long") }
    /**
     * 同じことを目覚まし（AlarmManager）でも。nubia S2 は、近接で画面が消えていて再生していないアプリを凍らせる
     * （凍るとこちらの時計もセンサーも止まり、眠らせられない）。目覚ましは端末が届けるので、届くときに解かれる
     */
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val sleepAlarm = AlarmManager.OnAlarmListener { letSleep("covered too long (alarm)") }

    private fun sleepLater() {
        main.removeCallbacks(sleep)
        main.postDelayed(sleep, timeoutMs())
        val exactOk = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
            alarms?.canScheduleExactAlarms() == true
        if (alarms != null && exactOk) {
            alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                android.os.SystemClock.elapsedRealtime() + timeoutMs(), "wheelplayer:pocket", sleepAlarm, main)
        }
    }

    private fun cancelSleep() {
        main.removeCallbacks(sleep)
        alarms?.cancel(sleepAlarm)
    }

    /**
     * 近い・遠いが変わったら、すぐ呼ぶ（画面をつけておく印を、その場で付け直してもらう）。
     * 数秒ごとの見回りを待つと、その前に nubia S2 がプレーヤーを凍らせたとき、印が付いたまま残る
     */
    var onNearChanged: (() -> Unit)? = null
    /** 眠らせる前に呼ぶ（画面をつけておく印を外してもらう。外さないと、手放したとたんに画面が点く） */
    var beforeSleep: (() -> Unit)? = null
    private var offSince = 0L
    /** 近接で画面が消されている（センサーの知らせが来なくても） */
    val heldOff get() = offSince != 0L

    /** 近接の仕組みを手放すのは、管理役が画面を消してから（[RELEASE_AFTER_MS] 後。眠るとその前に stop で手放す） */
    private val release = Runnable { releasing = false; if (wakeLock?.isHeld == true) wakeLock.release() }
    /** 眠らせている途中（時計と目覚ましの両方から呼ばれるので、1回だけにする） */
    private var releasing = false

    /**
     * 近接の仕組みを手放すだけだと、端末は「遠くなった」とみなして画面を点け、端末の設定の時間（1分）光ったまま
     * になる（実機の記録、2026-12-15）。先に管理役に画面を消してもらい、少し待ってから手放す。
     * 管理役が受けなかったときも、手放せば前と同じく1分後には眠る
     */
    private fun letSleep(why: String) {
        if (wakeLock?.isHeld != true) return
        if (releasing) return
        releasing = true
        EventLog.log("pocket", "$why; letting the phone sleep")
        cancelSleep()
        beforeSleep?.invoke()
        AdminLink.sleep(context)
        main.removeCallbacks(release)
        main.postDelayed(release, RELEASE_AFTER_MS)
    }

    private fun timeoutMs() = Guard.sleepAfterMs(runCatching {
        android.provider.Settings.System.getInt(context.contentResolver, android.provider.Settings.System.SCREEN_OFF_TIMEOUT)
    }.getOrNull())

    /**
     * 画面に出ている間、数秒ごとに呼ぶ。センサーの知らせは画面が消えていると届かないことがある（nubia S2 で、
     * 覆われたまま5分以上点かず眠りもしなかった）ので、端末の画面そのものが「起きているのに消えている」
     * （＝近接で消している）時間でも数える
     */
    fun check() {
        if (wakeLock?.isHeld != true) { offSince = 0L; return }
        val off = runCatching {
            context.getSystemService(android.hardware.display.DisplayManager::class.java)
                .getDisplay(android.view.Display.DEFAULT_DISPLAY).state == android.view.Display.STATE_OFF
        }.getOrDefault(false)
        val now = android.os.SystemClock.elapsedRealtime()
        if (!off) { offSince = 0L; return }
        if (offSince == 0L) {
            offSince = now
            EventLog.log("pocket", "screen held off by the sensor")
        } else if (now - offSince >= timeoutMs()) {
            offSince = 0L
            letSleep("screen held off too long")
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
        // 画面に出ている間だけ持つ（stop で離す）。離し忘れても半日で切れるように時間を付ける
        wakeLock?.acquire(WAKELOCK_MAX_MS)
    }

    fun stop() {
        cancelSleep()
        main.removeCallbacks(release)
        releasing = false
        offSince = 0L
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
            if (near) sleepLater() else cancelSleep()
            Guard.near.value = near
            onNearChanged?.invoke()
        }
        Guard.near.value = near
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
}
