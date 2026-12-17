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
        val l = GridLayout(albums = 5, others = 2, blockHalves = 0)
        assertEquals(listOf(0 to 2, 2 to 2, 4 to 1), l.tiles.map { it.first to it.count })
        // ホイールの番号（0, 1 はボタン）→ 画面の項目（0 は上のボタン）
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 4, 5), (0..8).map { l.itemOf(it) })
        assertEquals(4, GridLayout(albums = 5, others = 2, blockHalves = 1).itemOf(8))
    }
}
