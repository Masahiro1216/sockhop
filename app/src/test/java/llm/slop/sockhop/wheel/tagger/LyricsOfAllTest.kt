// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tagger

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class LyricsOfAllTest {
    private val tracks = (1..12).map { Track(1, it, "Song $it", "Band", "", 200) }
    private val lyric = """{"plainLyrics":"la"}""".toByteArray()

    /** [answer] は何回目の通信か（1 から）で答える。返すのは（最後まで聞けたか, 見つかった曲, 通信の回数） */
    private fun ask(answer: (Int) -> Net.Response): Triple<Boolean, List<Int>, Int> = runBlocking {
        var calls = 0
        val api = Api(Net("t", null, clock = { 0L }, sleep = {}) { _, _ -> answer(++calls) }, "")
        val got = mutableListOf<Int>()
        val lost = api.lyricsOfAll(tracks, "Album", {}) { k, _ -> got += k }
        Triple(lost == null, got, calls)
    }

    @Test fun lostConnectionSkipsTheRest() {
        val (done, got, calls) = ask { if (it <= 2) Net.Response(200, lyric, null) else throw UnknownHostException("x") }
        assertFalse(done)
        assertEquals(listOf(0, 1), got) // 取れた分は残る
        assertEquals(2 + Net.RETRIES, calls) // やり直すのは1曲分だけ
    }

    @Test fun serverDownSkipsTheRest() {
        val (done, _, calls) = ask { Net.Response(503, ByteArray(0), null) }
        assertFalse(done)
        assertEquals(Net.RETRIES, calls)
    }

    @Test fun missingLyricsKeepGoing() {
        val (done, got, calls) = ask { if (it == 1 || it == 2) Net.Response(404, ByteArray(0), null) else Net.Response(200, lyric, null) }
        assertTrue(done)
        assertEquals((1..11).toList(), got)
        assertEquals(13, calls)
    }

    @Test fun onlyOutagesStopTheRest() {
        assertTrue(Net.Failed("network: x").outage)
        assertTrue(Net.Failed("busy", 503).outage)
        assertFalse(Net.Failed("HTTP 400", 400).outage)
    }
}
