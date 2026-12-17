/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeTouchTest {
    // nubia S2 は 0〜15 段。バーの幅は 600 px とする
    private val max = 15
    private val w = 600f

    @Test fun tapMovesOneStepTowardTheTap() {
        assertEquals(7, VolumeTouch.stepToward(6, 590f, w, max)) // 右端を触っても最大にはならない
        assertEquals(5, VolumeTouch.stepToward(6, 10f, w, max))
        assertEquals(6, VolumeTouch.stepToward(6, 240f, w, max)) // 今の位置あたりなら変えない
    }

    @Test fun tapStaysInRange() {
        assertEquals(15, VolumeTouch.stepToward(15, 600f, w, max))
        assertEquals(0, VolumeTouch.stepToward(0, 0f, w, max))
    }

    @Test fun dragMovesByTheDistance() {
        assertEquals(6, VolumeTouch.dragged(6, 10f, w, max)) // 少し動かしただけでは変わらない
        assertEquals(9, VolumeTouch.dragged(6, 120f, w, max)) // 幅の 1/5 で 3 段
        assertEquals(3, VolumeTouch.dragged(6, -120f, w, max))
        assertEquals(15, VolumeTouch.dragged(6, 2000f, w, max))
        assertEquals(0, VolumeTouch.dragged(6, -2000f, w, max))
    }

    @Test fun beforeLayoutNothingChanges() {
        assertEquals(6, VolumeTouch.stepToward(6, 100f, 0f, max))
        assertEquals(6, VolumeTouch.dragged(6, 100f, 0f, max))
    }
}
