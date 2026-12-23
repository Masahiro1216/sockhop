/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekTouchTest {
    private val w = 600f
    private val song = 240_000L // 4分

    @Test fun movesByHowFarTheFingerWent() {
        assertEquals(60_000L, SeekTouch.dragged(0, 150f, w, song)) // 幅の4分の1 → 1分
        assertEquals(60_000L, SeekTouch.dragged(120_000, -150f, w, song)) // 戻すのも同じ
        assertEquals(120_000L, SeekTouch.dragged(120_000, 0f, w, song)) // 動かさなければそのまま
    }

    @Test fun staysInsideTheSong() {
        assertEquals(song, SeekTouch.dragged(200_000, 600f, w, song))
        assertEquals(0L, SeekTouch.dragged(30_000, -600f, w, song))
    }

    @Test fun unknownLengthDoesNotMove() {
        // 立ち上げ直して、まだ鳴らしていない曲は長さが 0
        assertEquals(5_000L, SeekTouch.dragged(5_000, 300f, w, 0))
        assertEquals(5_000L, SeekTouch.dragged(5_000, 300f, 0f, song))
    }
}
