// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class WheelAccelTest {
    @Test fun slowTurnIsOneRowEvenIfLong() {
        assertEquals(1, WheelAccel.of(3f, 10_000))
    }

    @Test fun keepTurningFastGetsFaster() {
        assertEquals(2, WheelAccel.of(6f, 0))
        assertEquals(4, WheelAccel.of(6f, 1500))
        assertEquals(16, WheelAccel.of(6f, 5000))
        assertEquals(64, WheelAccel.of(20f, 5000))
    }

    @Test fun capFollowsListSize() {
        assertEquals(1, WheelAccel.cap(30))   // 短い一覧は1行ずつ
        assertEquals(4, WheelAccel.cap(100))
        assertEquals(120, WheelAccel.cap(3000))
    }

    @Test fun initials() {
        assertEquals("C", initialOf("city lights.mp3"))
        assertEquals("#", initialOf("02 City Lights.mp3"))
        assertEquals("夜", initialOf("夜に駆ける.flac"))
        assertEquals(null, initialOf("  "))
    }
}

class IntroSeasonTest {
    @Test fun winterIsDecemberAndJanuary() {
        assertEquals(listOf(1, 12), (1..12).filter { Intro.isWinter(it) })
    }
}
