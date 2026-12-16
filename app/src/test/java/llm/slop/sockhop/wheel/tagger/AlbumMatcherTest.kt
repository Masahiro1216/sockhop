// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tagger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** アルバムの決め方。fixtures は src/test/resources/tagger/make_fixtures.py が作る */
class AlbumMatcherTest {
    private class Scenario(val files: List<FileMatch>, val releases: Map<String, ReleaseDetail>)

    private fun load(name: String): Scenario {
        val text = javaClass.getResourceAsStream("/tagger/$name.json")!!.bufferedReader().readText()
        val o = JSONObject(text)
        val folder = o.getJSONArray("folder")
        val files = (0 until folder.length()).map { i ->
            val f = folder.getJSONObject(i)
            FileMatch(f.getString("name"), f.getInt("duration"), MbJson.hits(f.getJSONObject("acoustid")))
        }
        val rels = o.getJSONObject("releases")
        return Scenario(files, rels.keySet().associateWith { MbJson.release(rels.getJSONObject(it)) })
    }

    /** 1位の候補を、日本盤らしいものを選んで、割り当てる（アプリの流れと同じ） */
    private fun decide(s: Scenario): Triple<List<AlbumCandidate>, ReleaseDetail?, List<Proposal>> {
        val ranked = AlbumMatcher.rank(s.files)
        val edition = ranked.firstOrNull()?.let { c -> AlbumMatcher.chooseEdition(c.releaseIds.mapNotNull { s.releases[it] }) }
        val proposals = edition?.let { AlbumMatcher.assign(s.files, it) } ?: emptyList()
        return Triple(ranked, edition, proposals)
    }

    @Test fun simpleAlbum() {
        val (ranked, ed, p) = decide(load("simple"))
        assertEquals("rel-simple", ed!!.id)
        assertFalse(AlbumMatcher.needsChoice(ranked))
        assertEquals((1..10).toList(), p.map { it.track!!.number })
        assertTrue(p.all { it.enabled })
        assertEquals("simple-rec-03", p[2].track!!.recordingId)
    }

    @Test fun bestOfsDoNotScatterTheAlbum() {
        val (ranked, ed, p) = decide(load("scatter"))
        assertEquals("rel-scatter", ed!!.id)
        assertFalse(AlbumMatcher.needsChoice(ranked))
        assertEquals(12, ranked[0].matchedFiles)
        assertTrue(p.all { it.enabled && it.track!!.title.startsWith("scatter") })
    }

    @Test fun japaneseEditionWins() {
        val (ranked, ed, p) = decide(load("jp_vs_overseas"))
        assertEquals("same album, one row", 1, ranked.size)
        assertEquals(listOf("rel-jp-jp", "rel-jp-us"), ranked[0].releaseIds)
        assertEquals("rel-jp-jp", ed!!.id)
        assertEquals("はじまりの朝", ed.title)
        assertEquals("朝のうた", p[0].track!!.title)
        assertEquals(2004, ranked[0].year) // 一覧には一番古い年を出す
    }

    @Test fun scriptAndLanguageBreakTiesWithoutCountry() {
        val base = ReleaseDetail("a", "t", "x", 2000, null, "Latn", "eng", "g", emptyList())
        val jpan = base.copy(id = "b", script = "Jpan", language = "jpn", year = 2003)
        val country = base.copy(id = "c", country = "JP", year = 2010)
        assertEquals("b", AlbumMatcher.chooseEdition(listOf(base, jpan))!!.id)
        assertEquals("c", AlbumMatcher.chooseEdition(listOf(base, jpan, country))!!.id)
        assertEquals("older wins a tie", "a", AlbumMatcher.chooseEdition(listOf(base.copy(id = "z", year = 2005), base))!!.id)
    }

    @Test fun trackCountPicksTheMatchingEdition() {
        val (r10, e10, p10) = decide(load("count_10"))
        assertEquals("rel-bonus-us", e10!!.id)
        assertFalse(AlbumMatcher.needsChoice(r10))
        assertTrue(p10.all { it.enabled })
        val (r12, e12, p12) = decide(load("count_12"))
        assertEquals("rel-bonus-jp", e12!!.id)
        assertFalse(AlbumMatcher.needsChoice(r12))
        assertEquals((1..12).toList(), p12.map { it.track!!.number })
    }

    @Test fun nothingMatches() {
        val (ranked, ed, p) = decide(load("none"))
        assertTrue(ranked.isEmpty())
        assertNull(ed)
        assertTrue(p.isEmpty())
    }

    @Test fun duplicatesLowMatchAndLengthAreOff() {
        val s = load("duplicate")
        val (_, ed, p) = decide(s)
        assertEquals("rel-dup", ed!!.id)
        val byName = p.associateBy { it.file }
        assertEquals("same track as another file", byName["track03.mp3"]!!.reason)
        assertEquals("same track as another file", byName["track03 (copy).mp3"]!!.reason)
        assertEquals("low match", byName["track05.mp3"]!!.reason)
        assertEquals("length differs", byName["track06.mp3"]!!.reason)
        assertEquals(listOf("track01.mp3", "track02.mp3", "track04.mp3", "track07.mp3", "track08.mp3"),
            p.filter { it.enabled }.map { it.file })
    }

    /**
     * 実際にあったこと（The Strokes「Is This It」、2026-12-15）: 7 曲目のファイルに AcoustID が返した「Last Nite」の録音は、
     * 選んだ盤に載っている録音と別の id だった。曲名で当てないと、一致度の低い別の曲（9 曲目）に当たり、9 曲目とぶつかる
     */
    @Test fun sameTitleOnAnotherRecordingStillMatches() {
        val tracks = listOf(
            Track(1, 7, "Last Nite", "The Strokes", "rec-ln-album", 197),
            Track(1, 9, "New York City Cops", "The Strokes", "rec-nyc", 216),
        )
        val ed = ReleaseDetail("rel", "Is This It", "The Strokes", 2001, "JP", "Latn", "eng", "rg", tracks)
        val ref = ReleaseRef("rel", "Is This It", "JP", 2001, 2, 1, "rg")
        val other = ReleaseRef("single", "Last Nite", "GB", 2001, 2, 1, "rg2")
        val files = listOf(
            FileMatch("Track07.mp3", 198, listOf(
                Hit(0.98, "rec-ln-single", "Last Nite", "The Strokes", listOf(other)),
                Hit(0.6, "rec-nyc", "New York City Cops", "The Strokes", listOf(ref)))),
            FileMatch("Track09.mp3", 216, listOf(Hit(0.99, "rec-nyc", "New York City Cops", "The Strokes", listOf(ref)))),
        )
        val p = AlbumMatcher.assign(files, ed)
        assertEquals(listOf(7, 9), p.map { it.track?.number })
        assertTrue(p.all { it.enabled })
    }

    @Test fun fileWithoutMatchIsOffButOthersStay() {
        val s = load("simple")
        val files = s.files + FileMatch("unknown.mp3", 200, emptyList())
        val ed = s.releases.getValue("rel-simple")
        val p = AlbumMatcher.assign(files, ed)
        assertEquals("not found on this album", p.last().reason)
        assertNull(p.last().track)
        assertEquals(10, p.count { it.enabled })
    }

    @Test fun partOfAnAlbumBeatsSingleAndBestOf() {
        // フォルダに Room on Fire（11曲）の3曲だけ。Reptilia はシングル（3曲）にも、3曲ともベスト盤（46曲）にも載っている
        val album = ReleaseRef("rel-album", "Room on Fire", "GB", 2003, 11, 1, "rg-album")
        val single = ReleaseRef("rel-single", "Reptilia", "GB", 2004, 3, 1, "rg-single")
        val best = ReleaseRef("rel-best", "The Collection", "US", 2013, 46, 5, "rg-best")
        fun file(name: String, vararg on: ReleaseRef) = FileMatch(name, 200, listOf(Hit(0.95, "rec-$name", name, "The Strokes", on.toList())))
        val ranked = AlbumMatcher.rank(listOf(file("Reptilia", album, single, best), file("12:51", album, best), file("Automatic Stop", album, best)))
        assertEquals(listOf("Room on Fire", "Reptilia", "The Collection"), ranked.map { it.title })
        assertFalse(AlbumMatcher.needsChoice(ranked))
    }

    @Test fun wholeAlbumBeatsABestOfWithOneMoreMatch() {
        // 11曲のフォルダ。1曲だけ指紋がベスト盤（46曲）にしか結びつかなくても、アルバムを選ぶ
        val album = ReleaseRef("rel-album", "Room on Fire", "GB", 2003, 11, 1, "rg-album")
        val best = ReleaseRef("rel-best", "The Collection", "US", 2013, 46, 5, "rg-best")
        val files = (1..11).map { i ->
            val on = if (i == 11) listOf(best) else listOf(album, best)
            FileMatch("t$i", 200, listOf(Hit(0.95, "rec-$i", "song $i", "The Strokes", on)))
        }
        val ranked = AlbumMatcher.rank(files)
        assertEquals("Room on Fire", ranked[0].title)
        assertFalse(AlbumMatcher.needsChoice(ranked))
    }

    @Test fun closeAlbumsAskTheUser() {
        val (ranked, _, _) = decide(load("close"))
        assertEquals(2, ranked.size)
        assertTrue(AlbumMatcher.needsChoice(ranked))
    }

    @Test fun releaseJsonIsRead() {
        val d = load("jp_vs_overseas").releases.getValue("rel-jp-jp")
        assertEquals("Jpan", d.script)
        assertEquals("jpn", d.language)
        assertEquals("JP", d.country)
        assertEquals(2005, d.year)
        assertEquals("あおぞらバンド", d.artist)
        assertEquals(11, d.tracks.size)
        assertEquals(187, d.tracks[0].lengthSec)
    }
}
