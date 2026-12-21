/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class AlarmTest {
    // 2026-12-21 は月曜日
    private val monday = LocalDateTime.of(2026, 12, 21, 6, 30)

    @Test fun ringsLaterTodayOrTomorrow() {
        assertEquals(LocalDateTime.of(2026, 12, 21, 7, 0), Alarm.nextAt(monday, 7, 0, AlarmRepeat.Daily))
        assertEquals(LocalDateTime.of(2026, 12, 22, 6, 0), Alarm.nextAt(monday, 6, 0, AlarmRepeat.Daily))
        // ちょうど今の時刻は、明日
        assertEquals(LocalDateTime.of(2026, 12, 22, 6, 30), Alarm.nextAt(monday, 6, 30, AlarmRepeat.Once))
    }

    @Test fun weekdaysSkipTheWeekend() {
        val friday = LocalDateTime.of(2026, 12, 25, 8, 0)
        assertEquals(LocalDateTime.of(2026, 12, 28, 7, 0), Alarm.nextAt(friday, 7, 0, AlarmRepeat.Weekdays))
        assertEquals(LocalDateTime.of(2026, 12, 26, 7, 0), Alarm.nextAt(friday, 7, 0, AlarmRepeat.Daily))
    }

    @Test fun volumeStartsQuietAndRisesToTheTarget() {
        val target = Alarm.targetVolume(25)
        assertEquals(15, target)
        assertEquals(1, Alarm.rampVolume(0, target))
        assertEquals(8, Alarm.rampVolume(Alarm.RAMP_MS / 2, target))
        assertEquals(target, Alarm.rampVolume(Alarm.RAMP_MS, target))
        assertEquals(target, Alarm.rampVolume(Alarm.RAMP_MS * 5, target))
        assertEquals(1, Alarm.targetVolume(1))
    }

    @Test fun sleepTimerStepsThroughThePresetsThenOff() {
        var i = -1
        val seen = mutableListOf<Int>()
        repeat(SleepTimer.PRESETS.size + 1) { i = SleepTimer.nextPreset(i); seen += i }
        assertEquals(listOf(0, 1, 2, 3, 4, -1), seen)
        assertEquals("Off", SleepTimer.label(0L, 123L))
        assertEquals("15 min left", SleepTimer.label(15 * 60_000L, 0L))
        assertEquals("1 min left", SleepTimer.label(1_000L, 0L)) // 残り1秒でも「1 min」
    }
}
