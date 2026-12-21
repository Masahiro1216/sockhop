// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayHistoryTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun fileRoundTripsOneYear() {
        val days = mapOf(d("2026-12-18") to 12, d("2026-01-02") to 1, d("2027-01-01") to 5)
        val text = PlayDiary.format(days, 2026)
        assertEquals("date,plays\n2026-01-02,1\n2026-12-18,12\n", text)
        assertEquals(mapOf(d("2026-01-02") to 1, d("2026-12-18") to 12), PlayDiary.parse(text))
        assertEquals("plays-2026.csv", PlayDiary.fileName(2026))
    }

    @Test fun badLinesAreSkipped() {
        assertEquals(mapOf(d("2026-12-18") to 3), PlayDiary.parse("date,plays\r\n2026-12-18,3\r\nnope\n2026-13-40,2\n2026-12-19,x\n"))
    }

    // 本体とカードに同じ記録があるので、足さずに多い方
    @Test fun phoneAndCardMergeByTheLarger() {
        val phone = mapOf(d("2026-12-18") to 12, d("2026-12-19") to 1)
        val card = mapOf(d("2026-12-18") to 10, d("2026-12-01") to 4)
        assertEquals(mapOf(d("2026-12-18") to 12, d("2026-12-19") to 1, d("2026-12-01") to 4), PlayDiary.merge(phone, card))
    }

    @Test fun levels() {
        assertEquals(0, PlayDiary.level(0, 20))
        assertEquals(1, PlayDiary.level(1, 20))
        assertEquals(2, PlayDiary.level(6, 20))
        assertEquals(4, PlayDiary.level(20, 20))
        assertEquals(1, PlayDiary.level(3, 0))
    }

    @Test fun labels() {
        assertEquals("Not played yet", PlayDiary.timesLabel(0))
        assertEquals("Played once", PlayDiary.timesLabel(1))
        assertEquals("Played 12 times", PlayDiary.timesLabel(12))
        assertEquals("No plays", History.playsLabel(0))
        assertEquals("1 play", History.playsLabel(1))
        assertEquals("1,284 plays", History.playsLabel(1284))
        assertEquals("Fri, Dec 18, 2026", History.dayLabel(d("2026-12-18")))
    }

    @Test fun calendarShape() {
        val today = d("2026-12-19")
        assertEquals(d("2026-01-01"), History.start(null, today))
        assertEquals(d("2025-01-01"), History.start(d("2025-06-03"), today))
        val first = History.weekStart(d("2026-01-01")) // 2026-01-01 は木曜。週は日曜から
        assertEquals(d("2025-12-28"), first)
        assertEquals(0, History.weekIndex(first, d("2026-01-03"))) // 土曜までが同じ週
        assertEquals(1, History.weekIndex(first, d("2026-01-04"))) // 日曜から次の週
        assertEquals("2026", History.weekLabel(first))
        assertEquals("Feb", History.weekLabel(d("2026-02-01")))
        assertEquals("", History.weekLabel(d("2026-01-12")))
    }

    @Test fun wheelStaysBetweenStartAndToday() {
        val start = d("2026-01-01"); val today = d("2026-12-19")
        assertEquals(today, History.step(today, 1, start, today))
        assertEquals(d("2026-12-12"), History.step(today, -7, start, today))
        assertEquals(start, History.step(d("2026-01-02"), -7, start, today))
    }

    // その日の曲目: 曲名も残すので、あとで名前を変えた曲も記録には残る
    @Test fun songsOfTheDayRoundTrip() {
        var day = emptyMap<String, SongPlay>()
        day = SongLog.add(day, "/Music/A/01 x.m4a", "Reptilia", "The Strokes")
        day = SongLog.add(day, "/Music/A/01 x.m4a", "Reptilia", "The Strokes")
        day = SongLog.add(day, "/Music/B/02 y.mp3", "Tab\tName", "")
        val all = mapOf(d("2026-12-19") to day, d("2027-01-01") to day)
        val text = SongLog.format(all, 2026)
        assertEquals("date\tplays\tpath\ttitle\tartist\n" +
            "2026-12-19\t2\t/Music/A/01 x.m4a\tReptilia\tThe Strokes\n" +
            "2026-12-19\t1\t/Music/B/02 y.mp3\tTab Name\t\n", text)
        val back = SongLog.parse(text)
        assertEquals(listOf("Reptilia", "Tab Name"), SongLog.ordered(back.getValue(d("2026-12-19"))).map { it.title })
        assertEquals(2, back.getValue(d("2026-12-19")).getValue("/Music/A/01 x.m4a").count)
        assertEquals("songs-2026.tsv", SongLog.fileName(2026))
    }

    @Test fun songsMergeByTheLarger() {
        val a = mapOf(d("2026-12-19") to mapOf("/p" to SongPlay("/p", "T", "A", 3)))
        val b = mapOf(d("2026-12-19") to mapOf("/p" to SongPlay("/p", "T", "A", 2), "/q" to SongPlay("/q", "U", "", 1)))
        val m = SongLog.merge(a, b).getValue(d("2026-12-19"))
        assertEquals(3, m.getValue("/p").count)
        assertEquals(1, m.getValue("/q").count)
    }
}
