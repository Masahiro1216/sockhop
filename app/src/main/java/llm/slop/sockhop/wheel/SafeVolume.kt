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
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlin.math.ceil

/**
 * いきなり爆音にならないように。
 * プレーヤーが起動したときと、出力先が変わったとき（イヤホンを挿した・抜いた、Bluetooth）に、
 * 音楽の音量が LIMIT を超えていたら LIMIT まで下げる。下げるだけで、上げはしない。
 * 画面を点け直したときには何もしない（ポケットで聴いている途中に小さくならないように）。
 */
object SafeVolume {
    /** 最大音量に対する割合。nubia S2 は 0〜15 段なので 6 段 */
    const val LIMIT = 0.4f

    fun clamp(c: Context) {
        val am = c.getSystemService(AudioManager::class.java) ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val limit = ceil(max * LIMIT).toInt()
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) > limit)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, limit, 0)
    }

    private fun hasOutput(devices: Array<out AudioDeviceInfo>) = devices.any { it.isSink }

    /** 出力先が変わったら下げる。戻り値は止めるときに unwatch に渡す */
    fun watch(c: Context): AudioDeviceCallback {
        val app = c.applicationContext
        val am = app.getSystemService(AudioManager::class.java)
        var first = true // 登録した直上に今つながっている全部が「追加」として来る。それは起動時の clamp と同じなので数えない
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                if (first) { first = false; return }
                if (hasOutput(added)) clamp(app)
            }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                if (hasOutput(removed)) clamp(app)
            }
        }
        am.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
        return cb
    }

    fun unwatch(c: Context, cb: AudioDeviceCallback) =
        c.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(cb)
}
