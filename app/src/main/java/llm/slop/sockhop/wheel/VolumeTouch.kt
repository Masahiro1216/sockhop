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

import kotlin.math.roundToInt

/**
 * 再生画面の音量のバーを指で触ったときの動き。
 * 触ったところへは飛ばさない（右端を触っただけで最大にならないように。イヤホンで聴いているとき危ない）。
 * 端末によって段の数が違う（nubia S2 は 0〜150 で、ホイールの1目盛りは10段。エミュレーターは 0〜15 で1段）。
 * タップはホイールの1目盛りと同じ動き（端末に任せる）、なぞるのもホイールの目盛りにそろえる
 */
internal object VolumeTouch {
    /** ホイールの1目盛りの段の数（Android は最大を15目盛りに分ける） */
    fun stepOf(max: Int): Int = (max / 15).coerceAtLeast(1)

    /** タップ: 上げる（1）・下げる（-1）・そのまま（0）。今の位置から半目盛りより離れた側へ */
    fun direction(now: Int, x: Float, width: Float, max: Int): Int {
        if (width <= 0f || max <= 0) return 0
        val at = x / width * max
        val half = stepOf(max) / 2f
        return when {
            at > now + half -> 1
            at < now - half -> -1
            else -> 0
        }
    }

    /** なぞる: なぞり始めの段から、指が動いた分だけ（バーの幅で最小から最大）。ホイールの目盛りにそろえる */
    fun dragged(start: Int, dx: Float, width: Float, max: Int): Int {
        if (width <= 0f || max <= 0) return start.coerceIn(0, max.coerceAtLeast(0))
        val step = stepOf(max)
        val target = start + dx / width * max
        return ((target / step).roundToInt() * step).coerceIn(0, max)
    }
}
