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

/**
 * 再生画面の曲の位置のバーを指でなぞったときの動き。
 * 音量と同じく、触ったところへは飛ばさない（触っただけで曲が飛ばないように）。なぞった分だけ動かして、離したら移る
 */
internal object SeekTouch {
    /** なぞり始めの位置 [startMs] から、指が動いた分だけ（バーの幅で曲の頭から終わり） */
    fun dragged(startMs: Long, dx: Float, width: Float, durationMs: Long): Long {
        if (durationMs <= 0) return startMs.coerceAtLeast(0)
        if (width <= 0f) return startMs.coerceIn(0, durationMs)
        return (startMs + (dx / width * durationMs).toLong()).coerceIn(0, durationMs)
    }
}
