// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.ui.db.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCardTest {
    private val a = StatsCard.Song("C:Music/A/1.flac", "/A/1.flac", 1000)
    private val b = StatsCard.Song("C:Music/A/2.flac", "/A/2.flac", 2000)
    private fun saved(s: StatsCard.Song, plays: Int, rating: Int) = StatsCard.Saved(s.path, s.lengthMs, Stats(plays, rating, 5000, 7))
    private fun lines(m: StatsCard.Merged) = m.toCard.map { Triple(it.path, it.stats.playcount, it.stats.rating) }

    // 入れ直したあと: 本体は空。控えから戻し、控えも消えない
    @Test fun emptyBodyTakesTheCard() {
        val m = StatsCard.merge(listOf(a, b), emptyMap(), listOf(saved(a, 12, 10)))
        assertEquals(setOf(a.id), m.toBody.keys)
        assertEquals(12, m.toBody.getValue(a.id).playcount)
        assertEquals(10, m.toBody.getValue(a.id).rating)
        assertEquals(listOf(Triple("/A/1.flac", 12, 10)), lines(m))
    }

    // ふだん: 正は本体。外したハートは控えから戻らない
    @Test fun bodyWinsOverTheCard() {
        val m = StatsCard.merge(listOf(a), mapOf(a.id to Stats(3, 0)), listOf(saved(a, 12, 10)))
        assertTrue(m.toBody.isEmpty())
        assertEquals(listOf(Triple("/A/1.flac", 3, 0)), lines(m))
    }

    // 今見えない曲の控えは残す。同じ場所の別の曲（長さが違う）には付けない
    @Test fun unseenSongsStayAndOtherSongsAreNotMistaken() {
        val m = StatsCard.merge(listOf(b), emptyMap(), listOf(saved(a, 1, 10), StatsCard.Saved(b.path, 9999, Stats(5, 10))))
        assertTrue(m.toBody.isEmpty())
        assertEquals(listOf("/A/1.flac", "/A/2.flac"), m.toCard.map { it.path })
    }

    @Test fun textRoundTripSkipsBrokenLines() {
        val text = StatsCard.format(listOf(saved(a, 12, 10)))
        assertEquals("path\tlength\tplays\trating\tplaytime\tlastplayed\n/A/1.flac\t1000\t12\t10\t5000\t7\n", text)
        val back = StatsCard.parse(text + "/A/2.flac\t20").single()
        assertEquals("/A/1.flac", back.path)
        assertEquals(1000L, back.lengthMs)
        assertEquals(12, back.stats.playcount)
        assertEquals(10, back.stats.rating)
        assertEquals(5000L, back.stats.playtime)
        assertEquals(7L, back.stats.lastplayed)
    }
}
