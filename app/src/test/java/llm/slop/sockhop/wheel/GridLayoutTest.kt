// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class GridLayoutTest {
    private fun row(name: String, artist: String, album: String) =
        Catalog.Row(name, name, "d", "D", artist, "", album, 0, 0)

    @Test fun albumsPageIsSortedByArtistThenAlbum() {
        val rows = listOf(row("1", "Zebra", "Alpha"), row("2", "", "Beta"), row("3", "Abba", "Gold"),
            row("4", "Abba", "Arrival"), row("5", "Zebra", "Omega"))
        val got = Catalog.albumsByArtist(rows).map { Catalog.artistOf(it.id) + "/" + it.name }
        assertEquals(listOf("Abba/Arrival", "Abba/Gold", "Zebra/Alpha", "Zebra/Omega", "Unknown Artist/Beta"), got)
    }

    @Test fun eachArtistStartsANewRowWithItsName() {
        val rows = listOf(row("1", "Abba", "Arrival"), row("2", "Abba", "Gold"), row("3", "Abba", "Waterloo"),
            row("4", "Zebra", "Alpha"))
        val ids = Catalog.albumsByArtist(rows).map { it.id }
        val l = GridLayout(GridLayout.byArtist(ids), others = 0, blockHalves = 0)
        // Abba: 2つ + 1つ、Zebra: 1つ（Abba の残りの隣には入れない）
        assertEquals(listOf(0 to 2, 2 to 1, 3 to 1), l.tiles.map { it.first to it.count })
        assertEquals(listOf("Abba", null, "Zebra"), l.tiles.map { it.title })
        // ホイールの番号（0, 1 はボタン）→ 画面の項目（0 は上のボタン）
        assertEquals(listOf(0, 0, 1, 1, 2, 3), (0..5).map { l.itemOf(it) })
    }

    @Test fun withoutSectionsItIsTheOldTwoColumnGrid() {
        val l = GridLayout(listOf(null to 5), others = 2, blockHalves = 0)
        assertEquals(listOf(null, null, null), l.tiles.map { it.title })
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 4, 5), (0..8).map { l.itemOf(it) })
        assertEquals(4, GridLayout(listOf(null to 5), others = 2, blockHalves = 1).itemOf(8))
    }
}
