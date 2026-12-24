// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class GridLayoutTest {
    private fun row(name: String, artist: String, album: String) =
        Catalog.Row(name, name, "d", "D", artist, "", album, 0, 0)

    @Test fun albumsPageIsSortedByAlbumTitleNotByArtist() {
        // アーティストでまとめずに、アルバム名のあいうえお順（ひらがな・カタカナは混ぜて五十音、英字は前、「Unknown Album」は後ろ）
        val rows = listOf(row("1", "Zebra", "さくら"), row("2", "Abba", "カレーの歌"), row("3", "Zebra", "あおぞら"),
            row("4", "Abba", "Arrival"), row("5", "Moon", "いつもの道"), row("6", "", ""), row("7", "Abba", "うみ"),
            row("8", "Zebra", "Abbey Road"))
        val got = Catalog.albums(rows).map { it.name }
        assertEquals(listOf("Abbey Road", "Arrival", "あおぞら", "いつもの道", "うみ", "カレーの歌", "さくら", "Unknown Album"), got)
    }

    @Test fun sameTitleIsOrderedByArtist() {
        val rows = listOf(row("1", "Zebra", "Greatest Hits"), row("2", "Abba", "Greatest Hits"))
        assertEquals(listOf("Abba", "Zebra"), Catalog.albums(rows).map { Catalog.artistOf(it.id) })
    }

    @Test fun twoAlbumsInEachRow() {
        val l = GridLayout(albums = 5, others = 2, blockRows = 0)
        assertEquals(listOf(0 to 2, 2 to 2, 4 to 1), l.tiles.map { it.first to it.count })
        // ホイールの番号（0, 1 はボタン）→ 画面の項目（0 は上のボタン）
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 4, 5), (0..8).map { l.itemOf(it) })
        assertEquals(4, GridLayout(albums = 5, others = 2, blockRows = 1).itemOf(8))
    }

    @Test fun tallScreenHoldsThreeRows() {
        // ホイールなしの本体: 561dp の画面に 189dp の段。ホイールありは2段に足りなくても2段
        assertEquals(3, GridLayout.rowsPerScreen(561f / 189f))
        assertEquals(3, GridLayout.rowsPerScreen(2.77f)) // エミュレーター（上の帯が太い）
        assertEquals(2, GridLayout.rowsPerScreen(2.7f))
        assertEquals(2, GridLayout.rowsPerScreen(1.5f))
    }

    @Test fun foldersAtTheBottomFillWholeRows() {
        assertEquals(0, GridLayout.blockRows(others = 0, rows = 0f, perScreen = 3))
        assertEquals(1, GridLayout.blockRows(others = 1, rows = 0.3f, perScreen = 3))
        assertEquals(2, GridLayout.blockRows(others = 6, rows = 1.7f, perScreen = 3))
        assertEquals(3, GridLayout.blockRows(others = 9, rows = 2.5f, perScreen = 3))
        assertEquals(0, GridLayout.blockRows(others = 9, rows = 2.5f, perScreen = 2))
    }
}
