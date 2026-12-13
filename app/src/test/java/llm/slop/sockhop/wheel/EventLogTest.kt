// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventLogTest {
    private val t0 = 1_765_600_000_000L

    @Test fun lineHasSortableStampTagAndOneLine() {
        val l = EventLog.line("play", "a\nb", t0)
        assertTrue(Regex("""^\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.\d{3} play a b\n$""").matches(l))
    }

    @Test fun afterCursorAndSizeLimit() {
        val text = (0 until 5).joinToString("") { EventLog.line("e", "n$it", t0 + it * 1000L) }
        val cur = EventLog.lastStamp(EventLog.line("e", "x", t0 + 2000L))
        val rest = EventLog.after(text, cur, 10_000)
        assertEquals(listOf("n3", "n4"), rest.lines().filter { it.isNotEmpty() }.map { it.substringAfterLast(' ') })
        assertEquals(5, EventLog.after(text, null, 10_000).lines().count { it.isNotEmpty() })
        // 多すぎるときは新しい方を残す
        val one = EventLog.after(text, null, text.lines()[0].length + 2)
        assertEquals("n4", one.trim().substringAfterLast(' '))
    }
}
