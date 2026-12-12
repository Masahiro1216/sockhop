// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tagger

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** LRCLIB の URL と選び方。lrclib_search_yoru.json は本物の検索結果の形（歌詞の本文は置き換えてある） */
class LrclibTest {
    private fun track(title: String, artist: String, len: Int?) = Track(1, 1, title, artist, "rec", len)
    private val search = JSONArray(javaClass.getResourceAsStream("/tagger/lrclib_search_yoru.json")!!.bufferedReader().readText())

    @Test fun urlsAreEncoded() {
        val t = track("夜に駆ける", "YOASOBI", 261)
        assertEquals("https://lrclib.net/api/get?track_name=%E5%A4%9C%E3%81%AB%E9%A7%86%E3%81%91%E3%82%8B" +
            "&artist_name=YOASOBI&album_name=A%20B&duration=261", Lrclib.getUrl(t, "A B"))
        assertEquals("https://lrclib.net/api/search?track_name=%E5%A4%9C%E3%81%AB%E9%A7%86%E3%81%91%E3%82%8B&artist_name=YOASOBI",
            Lrclib.searchUrl(t))
        assertFalse("no duration when unknown", Lrclib.getUrl(track("a", "b", null), "c").contains("duration"))
    }

    @Test fun picksSyncedWithinDuration() {
        val f = Lrclib.pick(search, track("夜に駆ける", "YOASOBI", 261), "夜に駆ける")
        assertTrue(f!!.synced)
        assertEquals(".lrc", f.ext)
    }

    @Test fun durationTooFarIsRejected() {
        assertNull(Lrclib.pick(search, track("夜に駆ける", "YOASOBI", 200), "夜に駆ける"))
    }

    @Test fun otherArtistIsRejected() {
        assertNull(Lrclib.pick(search, track("夜に駆ける", "Someone Else", 261), "夜に駆ける"))
    }

    @Test fun jointCreditMatches() {
        // 「YOASOBI, Ayase」は YOASOBI として合う
        assertTrue(Lrclib.norm("ＹＯＡＳＯＢＩ") == "yoasobi")
        val one = JSONArray().put(JSONObject().put("id", 1).put("trackName", "夜に駆ける").put("artistName", "YOASOBI, Ayase")
            .put("albumName", "x").put("duration", 259.0).put("instrumental", false).put("syncedLyrics", "[00:01.00]a").put("plainLyrics", "a"))
        assertTrue(Lrclib.pick(one, track("夜に駆ける", "YOASOBI", 260), "y") != null)
    }

    @Test fun plainOnlyBecomesTxtAndInstrumentalIsSkipped() {
        val plain = JSONObject().put("instrumental", false).put("syncedLyrics", JSONObject.NULL).put("plainLyrics", "a\nb")
        val f = Lrclib.fromGet(plain)!!
        assertFalse(f.synced)
        assertEquals(".txt", f.ext)
        assertNull(Lrclib.fromGet(JSONObject().put("instrumental", true).put("plainLyrics", "x")))
        assertNull(Lrclib.fromGet(JSONObject().put("instrumental", false).put("syncedLyrics", JSONObject.NULL).put("plainLyrics", "")))
    }
}
