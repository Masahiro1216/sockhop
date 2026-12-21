// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.ui.Doc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** テスト用の記録: 表だけ。[known] にない曲は付けられない */
class FakeHearts(private val known: Set<String>) : SongHearts {
    val on = mutableSetOf<String>()
    override fun isOn(id: String) = id in on
    override fun knows(id: String) = id in known
    override fun set(ids: List<String>, on: Boolean) {
        if (on) this.on += ids else this.on -= ids.toSet()
    }
}

class HeartTest {
    private fun row(id: String, album: String, dir: String = "d") = Catalog.Row(id, "$id.mp3", dir, dir, "A", "", album, 0, 0)
    private val rows = listOf(row("a1", "Alpha"), row("a2", "Alpha"), row("b1", "Beta", dir = "e"))
    private val store = FakeHearts(rows.map { it.id }.toSet())
    private val book = HeartBook(rows, store)
    private val alpha = Doc(Catalog.albumIdOf(rows[0]), "Alpha", isDir = true)

    @Test fun songToggles() {
        val h = book.of(Doc("a1", "a1.mp3", isDir = false))!!
        assertEquals(true, h.toggle())
        assertTrue(h.isOn)
        assertEquals(false, h.toggle())
        assertFalse(h.isOn)
    }

    @Test fun unknownSongCannotBeAdded() {
        assertNull(Heart.Song("x", store).toggle())
    }

    @Test fun albumFollowsItsSongs() {
        val h = book.of(alpha)!!
        assertFalse(h.isOn)
        store.on += "a1"
        assertFalse(h.isOn) // 1曲だけでは ♡
        store.on += "a2"
        assertTrue(h.isOn) // 全部 ♥ ならアルバムも ♥
    }

    @Test fun albumTogglesAllItsSongs() {
        store.on += "a1"
        assertEquals(true, book.of(alpha)!!.toggle()) // 一部だけなら、全部付ける
        assertEquals(setOf("a1", "a2"), store.on)
        assertEquals(false, book.of(alpha)!!.toggle())
        assertEquals(emptySet<String>(), store.on)
    }

    @Test fun foldersAndArtistsHaveNoHeart() {
        assertNull(book.of(Doc("primary:Music/x", "x", isDir = true)))
        assertNull(book.of(Doc(Catalog.ARTIST + "A", "A", isDir = true)))
    }

    @Test fun lovedAlbums() {
        store.on += listOf("a1", "a2")
        val beta = Doc(Catalog.albumIdOf(rows[2]), "Beta", isDir = true)
        assertEquals(listOf(alpha), book.lovedAlbums(listOf(alpha, beta)))
        assertEquals(setOf("a1", "a2"), book.songsInLovedAlbums())
    }
}
