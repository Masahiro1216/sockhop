// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.ui.Doc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteAlbumsTest {
    @Test fun roundTrip() {
        val docs = listOf(Doc("primary:Music/Night Owls", "Night Owls", true), Doc(Catalog.ALBUM + "YOASOBI\u0001THE BOOK", "THE BOOK", true))
        assertEquals(docs, FavoriteAlbums.parse(FavoriteAlbums.format(docs)))
    }

    @Test fun brokenLinesAndDuplicatesAreSkipped() {
        assertEquals(listOf("a"), FavoriteAlbums.parse("a\tA\nnotab\n\ta\na\tA again\n").map { it.id })
    }

    @Test fun artistsCannotBeFavorited() {
        assertTrue(FavoriteAlbums.canFavorite(Doc("primary:Music/x", "x", true)))
        assertTrue(FavoriteAlbums.canFavorite(Doc(Catalog.ALBUM + "a\u0001b", "b", true)))
        assertFalse(FavoriteAlbums.canFavorite(Doc(Catalog.ARTIST + "a", "a", true)))
        assertFalse(FavoriteAlbums.canFavorite(Doc("song", "song.mp3", false)))
    }
}
