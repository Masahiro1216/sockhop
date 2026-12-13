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
    private val vibrator: Vibrator = context.getSystemService(Vibrator::class.java)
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

    /** 短い1発。click は部品の振動を使うとき「カチッ」（でなければ「チッ」）、scale はその強さ（0〜1） */
    private fun pulse(ms: Long, amp: Int, click: Boolean, scale: Float) {
        if (!FeedbackSettings.vibration.value || !vibrator.hasVibrator()) return
        val effect = composed(click, scale)
            ?: if (vibrator.hasAmplitudeControl()) VibrationEffect.createOneShot(ms, amp)
            else VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
        vibrator.vibrate(effect)
    }

    /** 部品の振動（API 30 以上で、端末が対応しているときだけ）。使えなければ null */
    private fun composed(click: Boolean, scale: Float): VibrationEffect? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return null
        val primitive = if (click) VibrationEffect.Composition.PRIMITIVE_CLICK else VibrationEffect.Composition.PRIMITIVE_TICK
        if (!vibrator.areAllPrimitivesSupported(primitive)) return null
        return VibrationEffect.startComposition().addPrimitive(primitive, scale).compose()
    }

    fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < 12) return // 速く回しすぎたときに音が詰まらないように
        lastAt = now
        if (FeedbackSettings.sound.value) pool.play(clickId, clickVolume, clickVolume, 1, 0, 1f)
        pulse(tickMs, 120, false, 0.6f)
    }

    /** 真ん中のボタン。押した瞬間に低めの音としっかりめの1発、離したときは音だけ（振動は1回にする） */
    fun centerDown() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.6f, 0.6f, 2, 0, 0.75f)
        pulse(centerMs, 255, true, 1f)
    }
    fun centerUp() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.25f, 0.25f, 2, 0, 1.1f)
    }

    /** MENU・前・次・再生のボタン */
    fun buttonDown() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.45f, 0.45f, 2, 0, 0.9f)
        pulse(buttonMs, 200, true, 0.7f)
    }

    /** 画面の行をタップしたとき */
    fun tap() {
        if (FeedbackSettings.sound.value) pool.play(clickId, 0.35f, 0.35f, 2, 0, 1f)
        pulse(tapMs, 160, false, 0.7f)
    }

    fun release() = pool.release()
}
