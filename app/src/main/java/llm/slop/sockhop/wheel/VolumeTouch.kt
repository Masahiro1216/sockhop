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
 * 再生画面の音量のバーを指で触ったときの、新しい音量の段（0〜max）。
 * 触ったところへは飛ばさない（右端を触っただけで最大にならないように。イヤホンで聴いているとき危ない）。
 */
internal object VolumeTouch {
    /** タップ: 今の段から、タップした側へ1段 */
    fun stepToward(now: Int, x: Float, width: Float, max: Int): Int {
        if (width <= 0f || max <= 0) return now.coerceIn(0, max.coerceAtLeast(0))
        val at = x / width * max
        return when {
            at > now + 0.5f -> now + 1
            at < now - 0.5f -> now - 1
            else -> now
        }.coerceIn(0, max)
    }

    /** なぞる: なぞり始めの段から、指が動いた分だけ（バーの幅で最小から最大まで） */
    fun dragged(start: Int, dx: Float, width: Float, max: Int): Int {
        if (width <= 0f || max <= 0) return start.coerceIn(0, max.coerceAtLeast(0))
        return (start + dx / width * max).roundToInt().coerceIn(0, max)
    }
}
