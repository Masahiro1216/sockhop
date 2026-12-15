// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tagger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AcoustID の本物の答え（meta=recordings+releases+releasegroups+tracks、2026-12-15 にエミュレータの指紋で取ったものを小さくした）。
 * 盤は録音の直下ではなく、アルバム（releasegroups）の中に入って返る
 */
class MbJsonRealTest {
    private fun load() = JSONObject(javaClass.getResource("/tagger/acoustid_real_grouped.json")!!.readText())

    @Test fun releasesInsideReleaseGroupsAreRead() {
        val hits = MbJson.hits(load())
        assertEquals(1, hits.size)
        val h = hits.first()
        assertTrue(h.score > 0.9)
        assertEquals(4, h.releases.size)
        // 盤には、入っていたアルバムの id が付く
        assertEquals(setOf("efea26d1-a016-30f6-b8e2-bc8c02336b0a", "e07f47b4-598a-4750-b45e-bc7efeb3274d"),
            h.releases.mapNotNull { it.releaseGroupId }.toSet())
        assertTrue(h.releases.all { it.trackCount > 0 })
    }

    @Test fun rankFindsTheAlbum() {
        val f = FileMatch("Track01.mp3", 152, MbJson.hits(load()))
        val ranked = AlbumMatcher.rank(listOf(f))
        assertTrue(ranked.isNotEmpty())
    }
}

/** 本物の答え（meta に sources を付けた、2026-12-15）。誤って付けられた別の曲は、使う基準を下回る */
class MbJsonSourcesTest {
    @Test fun rarelySubmittedRecordingsFallBelowTheCut() {
        val o = JSONObject(javaClass.getResource("/tagger/acoustid_real_sources.json")!!.readText())
        val hits = MbJson.hits(o)
        // 同じ曲の録音が4つ（登録 1049・6・4 回）。一番多いものはそのまま、少ないものは下がる
        val right = hits.filter { it.title == "Is This It" }.sortedByDescending { it.score }
        assertTrue(right.first().score > 0.9)
        assertTrue(right.drop(1).all { it.score < AlbumMatcher.MIN_HIT })
        val wrong = hits.single { it.artist == "The Blues Notions" }
        assertTrue(wrong.score < AlbumMatcher.MIN_HIT)
    }
}
