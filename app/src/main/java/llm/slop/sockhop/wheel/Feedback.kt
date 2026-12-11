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

    /** 強さの調整はここ（振動の長さ ms と強さ 1〜255、音量 0〜1） */
    private val vibMs = 12L
    private val vibAmp = 180
    private val clickVolume = 0.35f

    fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < 12) return // 速く回しすぎたときに音が詰まらないように
        lastAt = now
        if (FeedbackSettings.sound.value) {
            pool.play(clickId, clickVolume, clickVolume, 1, 0, 1f)
        }
        if (FeedbackSettings.vibration.value && vibrator.hasVibrator()) {
            val effect = when {
                vibrator.hasAmplitudeControl() -> VibrationEffect.createOneShot(vibMs, vibAmp)
                android.os.Build.VERSION.SDK_INT >= 29 -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                else -> VibrationEffect.createOneShot(vibMs, VibrationEffect.DEFAULT_AMPLITUDE)
            }
            vibrator.vibrate(effect)
        }
    }

    fun release() = pool.release()
}
