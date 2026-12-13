// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventLogTest {
    private val t0 = 1_765_600_000_000L
    private fun names(s: String) = s.lines().filter { it.isNotEmpty() }.map { it.substringAfterLast(' ') }

    @Test fun lineHasSortableStampTagAndOneLine() {
        val l = EventLog.line("play", "a\nb", t0)
        assertTrue(Regex("""^\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.\d{3} play a b\n$""").matches(l))
    }

    @Test fun afterCursorOldestFirstWithSizeLimit() {
        val text = (0 until 5).joinToString("") { EventLog.line("e", "n$it", t0 + it * 1000L) }
        val cur = EventLog.lastStamp(EventLog.line("e", "x", t0 + 2000L))
        assertEquals(listOf("n3", "n4"), names(EventLog.after(text, cur, 10_000)))
        assertEquals(5, names(EventLog.after(text, null, 10_000)).size)
        // 多すぎるときは古い方から。続きは次の回に
        val first = EventLog.after(text, null, text.lines()[0].length * 2 + 2)
        assertEquals(listOf("n0", "n1"), names(first))
        assertEquals(listOf("n2", "n3", "n4"), names(EventLog.after(text, EventLog.lastStamp(first), 10_000)))
    }

    @Test fun cutDoesNotSplitLinesWithTheSameStamp() {
        val text = EventLog.line("e", "a", t0) + EventLog.line("e", "b", t0 + 1) + EventLog.line("e", "c", t0 + 1)
        val one = text.lines()[0].length + 1
        val first = EventLog.after(text, null, one * 2)
        assertEquals(listOf("a"), names(first))
        assertEquals(listOf("b", "c"), names(EventLog.after(text, EventLog.lastStamp(first), 10_000)))
    }

    @Test fun splitsFilesAndDropsOldestPastTheTotal() {
        val d = kotlin.io.path.createTempDirectory("evlog").toFile()
        EventLog.useDirForTest(d)
        EventLog.segmentBytes = 300; EventLog.totalBytes = 1000; EventLog.minFreeBytes = 0
        try {
            repeat(100) { EventLog.writeNow(EventLog.line("e", "n$it", t0 + it * 1000L)) }
            val files = d.listFiles()!!.filter { it.name.startsWith("events-") }
            assertTrue(files.size in 3..5)
            assertTrue(files.sumOf { it.length() } <= 1000)
            // 残っているのは新しい方で、続けて読める
            val all = names(EventLog.since(null, 100_000))
            assertEquals("n99", all.last())
            assertEquals(all, all.sortedBy { it.removePrefix("n").toInt() })
            val cur = EventLog.lastStamp(EventLog.line("e", "x", t0 + 97_000L))
            assertEquals(listOf("n98", "n99"), names(EventLog.since(cur, 100_000)))
        } finally {
            EventLog.segmentBytes = EventLog.SEGMENT_BYTES; EventLog.totalBytes = EventLog.TOTAL_BYTES
            EventLog.minFreeBytes = EventLog.MIN_FREE_BYTES
            d.deleteRecursively()
        }
    }
}
