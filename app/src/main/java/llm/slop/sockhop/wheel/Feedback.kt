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
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import llm.slop.sockhop.R

/**
 * ホイールの手応え。1刻みごとにカチッと鳴らし、短く強めに震わせる。
 * 音はシステム音（USAGE_ASSISTANCE_SONIFICATION）として鳴らす。
 */
// VibrationEffect.Composition.PRIMITIVE_* は数の定数で、使うのは API 30 以上（primitives）のときだけ
@android.annotation.SuppressLint("InlinedApi")
class Feedback(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val clickId = pool.load(context, R.raw.wheel_click, 1)
    private val vibrator: Vibrator =
        if (android.os.Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    private var lastAt = 0L

    /**
     * 振動は iPhone のように「短く1発」。
     * nubia S2 の振動モーターは強さを変えられず（hasAmplitudeControl = false）、用意された振動
     * （TICK・CLICK・HEAVY_CLICK）はどれも 33〜60ms と長く、ブルッとした感じになる（実機の記録で確認）。
     * そこで用意された振動は使わず、長さだけで差をつけたごく短いパルスにする。
     * 部品ごとの「カチッ」（PRIMITIVE_CLICK など）が使える端末ではそちらを使う。
     * 長さの調整はここ（ms）
     */
    private val tickMs = 7L
    private val tapMs = 9L
    private val buttonMs = 9L
    private val centerMs = 12L
    private val clickVolume = 0.35f

    private val primitives = android.os.Build.VERSION.SDK_INT >= 30 && vibrator.areAllPrimitivesSupported(
        VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK)

    /** 短い1発。scale は部品の振動を使うときの強さ（0〜1） */
    @android.annotation.SuppressLint("NewApi") // primitives は API 30 以上のときだけ true
    private fun pulse(ms: Long, amp: Int, primitive: Int, scale: Float) {
        if (!FeedbackSettings.vibration.value || !vibrator.hasVibrator()) return
        val effect = when {
            primitives ->
                VibrationEffect.startComposition().addPrimitive(primitive, scale).compose()
            vibrator.hasAmplitudeControl() -> VibrationEffect.createOneShot(ms, amp)
            else -> VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        vibrator.vibrate(effect)
    }

    fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < 12) return // 速く回しすぎたときに音が詰まらないように
        lastAt = now
        if (FeedbackSettings.sound.value) pool.play(clickId, clickVolume, clickVolume, 1, 0, 1f)
        pulse(tickMs, 120, VibrationEffect.Composition.PRIMITIVE_TICK, 0.6f)
    }

    /** 真ん中のボタン。押した瞬間に低めの音としっかりめの1発、離したときは音だけ（振動は1回にする） */
    fun centerDown() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.6f, 0.6f, 2, 0, 0.75f)
        pulse(centerMs, 255, VibrationEffect.Composition.PRIMITIVE_CLICK, 1f)
    }
    fun centerUp() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.25f, 0.25f, 2, 0, 1.1f)
    }

    /** MENU・前・次・再生のボタン */
    fun buttonDown() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.45f, 0.45f, 2, 0, 0.9f)
        pulse(buttonMs, 200, VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f)
    }

    /** 画面の行をタップしたとき */
    fun tap() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.35f, 0.35f, 2, 0, 1f)
        pulse(tapMs, 160, VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f)
    }

    fun release() = pool.release()
}
