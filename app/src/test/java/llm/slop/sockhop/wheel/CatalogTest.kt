// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import llm.slop.sockhop.ui.Doc
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogTest {
    private fun row(name: String, artist: String, album: String, disc: Int = 0, track: Int = 0, albumArtist: String = "",
                    title: String = "", genre: String = "", added: Long = 0) =
        Catalog.Row(name, name, "d", "D", artist, albumArtist, album, disc, track, title, genre, added)

    private val rows = listOf(
        row("b.mp3", "YOASOBI", "THE BOOK", track = 2, title = "怪物", genre = "J-Pop", added = 2),
        row("a.mp3", "YOASOBI", "THE BOOK", track = 1, title = "夜に駆ける", genre = "J-Pop", added = 1),
        row("x.mp3", "", ""),
        row("c.mp3", "あいみょん", "瞬間的シックスセンス", disc = 1, track = 3, genre = "J-Pop", added = 3),
        row("d.mp3", "Guest", "Best", albumArtist = "Various", title = "Zebra", genre = "Rock"),
        row("e.mp3", "Other", "Best", albumArtist = "Various", title = "Apple", genre = "Rock"),
        row("f.mp3", "Someone", "Best"),
        row("g.mp3", "YOASOBI", "Single", title = "アイドル", genre = "J-Pop", added = 5),
    )

    @Test fun artistsUseAlbumArtistAndPutUnknownLast() {
        assertEquals(listOf("Someone", "Various", "YOASOBI", "あいみょん", "Unknown Artist"), Catalog.artists(rows).map { it.name })
    }

    @Test fun artistPageHasAllSongsThenAlbums() {
        val page = Catalog.listing(rows, Catalog.artists(rows).first { it.name == "YOASOBI" })
        assertEquals(listOf("All Songs", "Single", "THE BOOK"), page.folders.map { it.name })
        val all = Catalog.listing(rows, page.folders[0])
        assertEquals(listOf("アイドル", "夜に駆ける", "怪物"), all.tracks.map { all.names[it.id] })
    }

    @Test fun sameAlbumNameByDifferentArtistsStaysApart() {
        val albums = Catalog.albums(rows)
        assertEquals(listOf("Best", "Best", "Single", "THE BOOK", "瞬間的シックスセンス", "Unknown Album"), albums.map { it.name })
        val l = Catalog.albumListing(Doc("x", "Albums", true), albums)
        assertEquals(listOf("Someone", "Various"), albums.take(2).map { l.subs[it.id] })
    }

    @Test fun albumTracksInTrackOrderWithTitles() {
        val id = Catalog.albums(rows, "YOASOBI").first { it.name == "THE BOOK" }.id
        val l = Catalog.listing(rows, Doc(id, "THE BOOK", true))
        assertEquals(listOf("夜に駆ける", "怪物"), l.tracks.map { l.names[it.id] })
        assertEquals("c", Catalog.listing(rows, Catalog.albums(rows).first { it.name.startsWith("瞬間") }).names["c.mp3"])
    }

    @Test fun songsGenresAndRecent() {
        assertEquals("Apple", Catalog.songs(rows).first().label)
        assertEquals(listOf("J-Pop", "Rock", "Unknown Genre"), Catalog.genres(rows).map { it.name })
        val rock = Catalog.listing(rows, Catalog.genres(rows)[1])
        assertEquals(listOf("Best"), rock.folders.map { it.name })
        assertEquals(listOf("アイドル", "c", "怪物"), Catalog.recent(rows, 3).map { it.label })
    }

    @Test fun recentAlbumsNewestFirstWithoutUnknown() {
        assertEquals(listOf("Single", "瞬間的シックスセンス"), Catalog.recentAlbums(rows, 2).map { it.name })
        assertEquals(false, Catalog.recentAlbums(rows, 10).any { it.name == "Unknown Album" })
    }

    @Test fun recentlyPlayedAndLast() {
        fun r(name: String, album: String, played: Long) = Catalog.Row(name, name, "d", "D", "A", "", album, 0, 0, played = played)
        val rs = listOf(r("1", "X", 5), r("2", "Y", 9), r("3", "X", 2), r("4", "Z", -1), r("5", "", 12))
        // アルバム名のない曲はフォルダ（D）として出す。聴いていない Z は出さない
        assertEquals(listOf("D", "Y", "X"), Catalog.recentlyPlayedAlbums(rs, 5).map { it.name })
        assertEquals("d", Catalog.recentlyPlayedAlbums(rs, 5).first().id)
        assertEquals(listOf("5"), Catalog.tileTracks(rs, "d").filter { it.albumName == Catalog.UNKNOWN_ALBUM }.map { it.id })
        assertEquals("A", Catalog.tileArtist(rs, "d"))
        assertEquals("5", Catalog.lastPlayed(rs)?.id)
        assertEquals(null, Catalog.lastPlayed(listOf(r("4", "Z", -1))))
    }

    @Test fun artistPageIsAlbumGridAndPlaysAlbumsInOrder() {
        val page = Catalog.listing(rows, Catalog.artists(rows).first { it.name == "YOASOBI" })
        assertEquals(true, Catalog.isAlbumGrid(rows, page))
        assertEquals(listOf("g.mp3", "a.mp3", "b.mp3"), Catalog.gridTracks(rows, page).map { it.id })
        // 曲が並ぶ画面と、アルバムでないフォルダがある画面はジャケットにしない
        assertEquals(false, Catalog.isAlbumGrid(rows, Catalog.listing(rows, page.folders[0])))
        val real = llm.slop.sockhop.wheel.Listing(Doc("m", "Music", true), listOf(Doc("d", "D", true), Doc("nested", "N", true)), emptyList())
        assertEquals(false, Catalog.isAlbumGrid(rows, real))
        val albums = llm.slop.sockhop.wheel.Listing(Doc("m", "Music", true), listOf(Doc("d", "D", true)), emptyList())
        assertEquals(true, Catalog.isAlbumGrid(rows, albums))
        assertEquals(false, Catalog.isAlbumGrid(rows, llm.slop.sockhop.wheel.Listing(Doc("m", "M", true), emptyList(), emptyList())))
    }
}
