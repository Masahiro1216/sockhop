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
import androidx.compose.runtime.mutableStateOf
import llm.slop.sockhop.wheel.cd.Cd

/**
 * ポケット対策と軽いロック（iPod のホールドのように）。
 * - ロック: ▶❚❚ を [PLAY_HOLD_MS] 押し続けると掛かる・外れる。掛かっている間は、ホイールも画面も効かない
 *   （▶❚❚ の長押しだけ効く）。Auto Lock が On なら、画面が消えるたびに掛かる。
 * - ポケット: 近接センサーが「近い」間は、触っても効かない。近いままが [POCKET_SLEEP_MS] 続いたら
 *   （ポケットに入れた・服が乗った）、管理役に眠らせてもらう。眠るとロックが掛かり、どけただけでは画面が点かない。
 *   一瞬手が近づいただけでは、画面は消えない。
 */
/**
 * 画面をつけておく印（FLAG_KEEP_SCREEN_ON）を、いま付けているか。変わるときだけ付け外しする。
 * 画面を離れたら（onPause で外したら）[forget] で忘れる。v69 まで、忘れずに「付いている」と思ったままで、
 * 戻ったときに付け直さず、端末の設定の1分で画面が消えていた
 */
class KeepOnFlag {
    private var kept: Boolean? = null

    /** [on] にしたい。付け外しが要れば true */
    fun change(on: Boolean): Boolean = (on != kept).also { kept = on }

    /** 外した（画面を離れた） */
    fun forget() { kept = null }

    /** 外したと分かっている（眠らせる前） */
    fun markOff() { kept = false }

    /** いま外しているか（触ったらすぐ付け直す） */
    val isOff get() = kept == false
}

object Guard {
    /** 最後に触ってから画面をつけておく時間 */
    const val SCREEN_ON_MS = 5 * 60_000L

    /**
     * 画面が消えたあとのロック。Auto Lock が On なら掛け、Off なら今のまま（自分で掛けたものは残す）。
     * 2026-12-17: Off にしても画面が消えるたびに掛かってはいけない
     */
    fun lockedAfterScreenOff(autoLock: Boolean, locked: Boolean) = autoLock || locked

    /**
     * 画面をつけておくか。ポケットの中（[near]）ではつけない。ビジュアライザーを出していて鳴っている間はつけておく。
     * 横にした画面（[clock]: 置き時計・タイマー）は、鳴っていなくてもつけておく。
     * CD の取り込み中と目覚ましが鳴っている間（[busy]）は、覆われていてもつけておく（消えると、端末がアプリを止めることがある）
     */
    fun keepScreenOn(sinceTouchMs: Long, playing: Boolean, pocketGuard: Boolean, near: Boolean, visualizer: Boolean = false,
                     clock: Boolean = false, busy: Boolean = false) =
        busy || !near && (sinceTouchMs < SCREEN_ON_MS || clock || (playing && (!pocketGuard || visualizer)))

    /** いま眠らせてはいけない: CD の取り込み中・目覚ましが鳴っている */
    val busy get() = Cd.importing || Alarm.ringing.value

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

    /** 近いままこれだけ続いたら眠らせる（一瞬手が近づいただけでは眠らせない） */
    const val POCKET_SLEEP_MS = 3_000L

    /** 近接センサーの値から「近い」か（センサーの最大の距離より手前、ただし 5 cm まで） */
    fun isNear(distance: Float, maxRange: Float): Boolean = distance < minOf(maxRange, 5f)

    /**
     * 画面を上にして平らに置いているか（加速度 [x]・[y]・[z]、m/s²）。机に置いて上に何か載せただけで、
     * ポケットではない。ポケットの中では立っているか、傾いている（Masahiro の希望。2026-12-21）
     */
    fun isLyingFaceUp(x: Float, y: Float, z: Float): Boolean {
        val g = kotlin.math.sqrt(x * x + y * y + z * z)
        return g > 0f && z / g > FACE_UP_COS
    }

    /** 真上から [FACE_UP_COS] の角度（約 25°）まで傾いていても、平らとみなす */
    private const val FACE_UP_COS = 0.9f
}
/**
 * 近接センサーを見る。画面に出ている間だけ動かす（[start]・[stop]）。
 * 近くなっても、すぐには画面を消さない（前面カメラに手が近づいただけで消えて、つらかった。2026-12-16）。
 * 近い間は触っても効かず（画面側で捨てる）、[Guard.POCKET_SLEEP_MS] 続いたら管理役に眠らせてもらう。
 * ただし画面を上にして平らに置いているときは、上に何か載っていても近いとみなさない（[Guard.isLyingFaceUp]）
 */
class PocketSensor(private val context: Context) : SensorEventListener {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val sleep = Runnable { letSleep("covered") }
    /**
     * 同じことを目覚まし（AlarmManager）でも。nubia S2 は、裏に回ったアプリを凍らせることがある
     * （凍るとこちらの時計が止まる）。目覚ましは端末が届けるので、届くときに解かれる
     */
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val sleepAlarm = AlarmManager.OnAlarmListener { letSleep("covered (alarm)") }

    /** 近い・遠いが変わったら、すぐ呼ぶ（画面をつけておく印を、その場で付け直してもらう） */
    var onNearChanged: (() -> Unit)? = null
    /** 眠らせる前に呼ぶ（画面をつけておく印を外してもらう。管理役が受けなかったときも、端末の設定の時間で眠る） */
    var beforeSleep: (() -> Unit)? = null
    /** 眠らせた（覆われたまま、もう一度は頼まない。遠くなったら戻す） */
    private var asked = false

    private fun sleepLater() {
        cancelSleep()
        main.postDelayed(sleep, Guard.POCKET_SLEEP_MS)
        val exactOk = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
            alarms?.canScheduleExactAlarms() == true
        if (alarms != null && exactOk) {
            alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                android.os.SystemClock.elapsedRealtime() + Guard.POCKET_SLEEP_MS, "wheelplayer:pocket", sleepAlarm, main)
        }
    }

    private fun cancelSleep() {
        main.removeCallbacks(sleep)
        alarms?.cancel(sleepAlarm)
    }

    private fun letSleep(why: String) {
        if (asked || !Guard.near.value || Guard.busy) return
        asked = true
        cancelSleep()
        EventLog.log("pocket", "$why; letting the phone sleep")
        beforeSleep?.invoke()
        AdminLink.sleep(context)
    }

    private val sm = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val gravity: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    /** 近接センサーが近いと言っている */
    private var covered = false
    /** 画面を上にして平らに置いている */
    private var faceUp = false

    fun start() {
        if (!Guard.pocket.value || sensor == null) return
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        gravity?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() {
        cancelSleep()
        asked = false
        sm?.unregisterListener(this)
        covered = false
        faceUp = false
        Guard.near.value = false
    }

    fun restart() { stop(); start() }

    override fun onSensorChanged(e: SensorEvent) {
        val s = sensor ?: return
        when (e.sensor.type) {
            Sensor.TYPE_PROXIMITY -> covered = Guard.isNear(e.values.firstOrNull() ?: s.maximumRange, s.maximumRange)
            Sensor.TYPE_ACCELEROMETER -> if (e.values.size >= 3) faceUp = Guard.isLyingFaceUp(e.values[0], e.values[1], e.values[2])
            else -> return
        }
        val near = covered && !faceUp
        if (near == Guard.near.value) return
        EventLog.log("pocket", if (near) "covered" else if (covered) "covered, lying face up" else "uncovered")
        Guard.near.value = near
        if (near) sleepLater() else { cancelSleep(); asked = false }
        onNearChanged?.invoke()
    }

    override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
}
