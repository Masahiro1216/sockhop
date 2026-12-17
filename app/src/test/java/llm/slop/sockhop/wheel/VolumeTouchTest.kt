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
    // バーの幅は 600 px とする。nubia S2 は 0〜150（ホイールの1目盛り 10 段）、エミュレーターは 0〜15
    private val w = 600f

    @Test fun wheelStepMatchesTheDevice() {
        assertEquals(10, VolumeTouch.stepOf(150))
        assertEquals(1, VolumeTouch.stepOf(15))
        assertEquals(1, VolumeTouch.stepOf(7))
    }

    @Test fun tapGoesOneStepTowardTheTap() {
        // 実機で、音量 2 のときに左端あたりを触ったら上がってしまった（2026-12-17）: 半目盛り以内はそのまま
        assertEquals(0, VolumeTouch.direction(2, 10f, w, 150))
        assertEquals(1, VolumeTouch.direction(60, 590f, w, 150)) // 右端を触っても1目盛りだけ（呼んだ側が上げる）
        assertEquals(-1, VolumeTouch.direction(60, 10f, w, 150))
        assertEquals(0, VolumeTouch.direction(60, 240f, w, 150)) // 今の位置あたり
        assertEquals(1, VolumeTouch.direction(6, 590f, w, 15))
        assertEquals(-1, VolumeTouch.direction(6, 10f, w, 15))
    }

    @Test fun dragMovesByTheDistanceInWheelSteps() {
        assertEquals(60, VolumeTouch.dragged(60, 10f, w, 150)) // 少し動かしただけでは変わらない
        assertEquals(90, VolumeTouch.dragged(60, 120f, w, 150)) // 幅の 1/5 で 30 段
        assertEquals(30, VolumeTouch.dragged(60, -120f, w, 150))
        assertEquals(150, VolumeTouch.dragged(60, 2000f, w, 150))
        assertEquals(0, VolumeTouch.dragged(60, -2000f, w, 150))
        assertEquals(9, VolumeTouch.dragged(6, 120f, w, 15))
        assertEquals(0, VolumeTouch.dragged(47, 0f, w, 150) % 10) // 目盛りにそろう
    }

    @Test fun beforeLayoutNothingChanges() {
        assertEquals(0, VolumeTouch.direction(6, 100f, 0f, 15))
        assertEquals(6, VolumeTouch.dragged(6, 100f, 0f, 15))
    }
}
