/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StudyTimerTest {
    private val min = StudyTimer.MINUTE_MS

    @Before fun fresh() {
        StudyTimer.minutes.intValue = StudyTimer.DEFAULT_MIN
        StudyTimer.reset()
    }

    @Test fun countsDownPausesAndResumes() {
        StudyTimer.toggle(1_000)
        assertTrue(StudyTimer.running)
        assertEquals(25 * min - 60_000, StudyTimer.remaining(61_000))
        StudyTimer.toggle(61_000) // Pause
        assertFalse(StudyTimer.running)
        assertEquals(24 * min, StudyTimer.remaining(999_999))
        StudyTimer.toggle(100_000) // Resume
        assertEquals(24 * min - 1_000, StudyTimer.remaining(101_000))
        assertEquals(0L, StudyTimer.remaining(100_000 + 30 * min))
    }

    @Test fun lengthChangesOnlyWhileStoppedAndStaysInRange() {
        StudyTimer.add(5)
        assertEquals(30, StudyTimer.minutes.intValue)
        assertEquals(30 * min, StudyTimer.remaining(0))
        StudyTimer.toggle(0)
        StudyTimer.add(5)
        assertEquals(30, StudyTimer.minutes.intValue)
        StudyTimer.reset()
        repeat(10) { StudyTimer.add(-5) }
        assertEquals(1, StudyTimer.minutes.intValue)
        repeat(50) { StudyTimer.add(5) }
        assertEquals(StudyTimer.MAX_MIN, StudyTimer.minutes.intValue)
    }

    @Test fun afterTimesUpStartBeginsAgainFromTheFullLength() {
        StudyTimer.toggle(0)
        StudyTimer.finish()
        assertTrue(StudyTimer.done.value)
        StudyTimer.toggle(5_000)
        assertFalse(StudyTimer.done.value)
        assertEquals(25 * min, StudyTimer.remaining(5_000))
    }

    @Test fun showsMinutesAndSecondsRoundingUp() {
        assertEquals("25:00", StudyTimer.format(25 * min))
        assertEquals("00:01", StudyTimer.format(200))
        assertEquals("00:00", StudyTimer.format(0))
        assertEquals("1:05:00", StudyTimer.format(65 * min))
    }
}
