// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.plugins.Lrc
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsTest {
    private val lrc = Lrc.parseLrc("[00:02.00]一行目\n[00:05.50]二行目\n[00:09.00]三行目\n")

    @Test fun syncedLineFollowsTime() {
        assertEquals(-1, currentLine(lrc, 1_000, 20_000))
        assertEquals(0, currentLine(lrc, 2_000, 20_000))
        assertEquals(0, currentLine(lrc, 5_499, 20_000))
        assertEquals(1, currentLine(lrc, 5_500, 20_000))
        assertEquals(2, currentLine(lrc, 19_000, 20_000))
    }

    @Test fun unsyncedLinesSpreadOverTheSong() {
        val txt = Lrc.parseTxt("a\nb\nc\nd")
        assertEquals(0, currentLine(txt, 0, 20_000))
        assertEquals(2, currentLine(txt, 10_000, 20_000))
        assertEquals(3, currentLine(txt, 20_000, 20_000))
        assertEquals(0, currentLine(txt, 5_000, 0)) // 長さが分からないうちは先頭
    }

    @Test fun unsyncedBlankEdgesAreDropped() {
        assertEquals(listOf("a", "", "b"), WheelLyrics.trim(Lrc.parseTxt("\n\na\n\nb\n\n")).lines.map { it.text })
        val synced = Lrc.parseLrc("[00:01.00]a\n[00:05.00]\n")
        assertEquals(2, WheelLyrics.trim(synced).lines.size)
    }

    @Test fun charsetIsUtf8OrShiftJis() {
        assertEquals(Charsets.UTF_8, WheelLyrics.charsetOf("[00:01.00]夜の街".toByteArray(Charsets.UTF_8)))
        assertEquals(charset("Shift_JIS"), WheelLyrics.charsetOf("[00:01.00]夜の街".toByteArray(charset("Shift_JIS"))))
        assertEquals(Charsets.UTF_8, WheelLyrics.charsetOf("[00:01.00]plain".toByteArray()))
    }
}
