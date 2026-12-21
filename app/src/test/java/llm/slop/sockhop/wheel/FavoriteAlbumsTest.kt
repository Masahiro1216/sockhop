// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.ui.Doc
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoriteAlbumsTest {
    @Test fun roundTrip() {
        val docs = listOf(Doc("primary:Music/Night Owls", "Night Owls", true), Doc(Catalog.ALBUM + "YOASOBI\u0001THE BOOK", "THE BOOK", true))
        assertEquals(docs, FavoriteAlbums.parse(FavoriteAlbums.format(docs)))
    }

    @Test fun brokenLinesAndDuplicatesAreSkipped() {
        assertEquals(listOf("a"), FavoriteAlbums.parse("a\tA\nnotab\n\ta\na\tA again\n").map { it.id })
    }

    @Test fun migrateMovesHeartsToSongs() {
        fun row(id: String, album: String, dir: String) = Catalog.Row(id, "$id.mp3", dir, dir, "A", "", album, 0, 0)
        val rows = listOf(row("a1", "Alpha", "d"), row("a2", "Alpha", "d"), row("f1", "Other", "folder"))
        val store = FakeHearts(rows.map { it.id }.toSet())
        val missing = Doc("primary:Music/gone", "gone", true)
        val docs = listOf(Doc(Catalog.albumIdOf(rows[0]), "Alpha", true), Doc("folder", "folder", true), missing)
        assertEquals(listOf(missing), FavoriteAlbums.migrate(docs, rows, store))
        assertEquals(setOf("a1", "a2", "f1"), store.on)
    }
}
