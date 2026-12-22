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

    @Test fun albumGridNeedsTwoAlbumsAndPlaysThemInOrder() {
        val page = Catalog.listing(rows, Catalog.artists(rows).first { it.name == "YOASOBI" })
        val albums = Catalog.albumIds(rows, page)
        assertEquals(listOf("Single", "THE BOOK"), page.folders.filter { it.id in albums }.map { it.name })
        assertEquals(true, Catalog.isAlbumGrid(page, albums))
        assertEquals(listOf("g.mp3", "a.mp3", "b.mp3"), Catalog.gridTracks(rows, albums).map { it.id })
        // アルバムが1つだけの画面と、曲が並ぶ画面は一覧のまま
        val one = Catalog.listing(rows, Catalog.artists(rows).first { it.name == "あいみょん" })
        assertEquals(false, Catalog.isAlbumGrid(one, Catalog.albumIds(rows, one)))
        val songs = Catalog.listing(rows, page.folders[0])
        assertEquals(false, Catalog.isAlbumGrid(songs, Catalog.albumIds(rows, songs)))
        // アルバムでないフォルダが混ざっていても、アルバムが2つ以上ならジャケット（混ざったフォルダはアルバムに数えない）
        val mixed = Listing(Doc("m", "Music", true), Catalog.albums(rows).take(2) + Doc("nested", "N", true), emptyList())
        val mixedAlbums = Catalog.albumIds(rows, mixed)
        assertEquals(2, mixedAlbums.size)
        assertEquals(true, Catalog.isAlbumGrid(mixed, mixedAlbums))
    }

    @Test
    fun artistCoverIsTheNewestAlbumByYearThenAdded() {
        val years = HashMap<String, Int>()
        fun r(name: String, album: String, year: Int, added: Long, who: String = "A") =
            Catalog.Row(name, name, "d", "D", who, "", album, 0, 0, added = added).also { years[name] = year }
        val rows = listOf(
            r("1", "Old", 1999, added = 50), r("2", "New", 2005, added = 1), r("3", "New", 0, added = 2),
            r("4", "NoYearLatest", 0, added = 99),
            r("5", "X", 0, added = 1, who = "B"), r("6", "Y", 0, added = 7, who = "B"),
        )
        val year = { row: Catalog.Row -> years.getValue(row.id) }
        val covers = Catalog.artistCovers(rows, year)
        assertEquals(Catalog.albumIdOf(rows[1]), covers["A"]) // 年のあるいちばん新しいアルバム
        assertEquals(Catalog.albumIdOf(rows[5]), covers["B"]) // 年がなければ、入った新しさ
        val l = Catalog.artistListing(llm.slop.sockhop.ui.Doc("wheel:artists", "Artists", isDir = true), rows, "R:Music", year)
        assertEquals(covers["A"], l.arts[Catalog.ARTIST + "A"]?.album)
    }

    @Test
    fun artistPhotoIsLookedForInTheArtistFolderThenTheSongFolder() {
        fun r(name: String, dir: String, who: String) = Catalog.Row(name, name, dir, "D", who, "", "Al", 0, 0)
        val root = "R:Music"
        val rows = listOf(
            r("1", "R:Music/Band/Album1", "Band"), r("2", "R:Music/Band/Album2", "Band"),
            r("3", "R:Music/Solo", "Solo"), // 曲がアーティストのフォルダに直接
            r("4", "R:Music", "Loose"), // 音楽フォルダに直接（探さない）
            r("5", "R:Music/X/Y", Catalog.UNKNOWN_ARTIST),
        )
        val d = Catalog.artistPhotoDirs(rows, root)
        assertEquals(listOf("R:Music/Band", "R:Music/Band/Album1", "R:Music/Band/Album2"), d["Band"])
        assertEquals(listOf("R:Music/Solo"), d["Solo"])
        assertEquals(null, d["Loose"])
        assertEquals(null, d[Catalog.UNKNOWN_ARTIST])
    }

    @Test
    fun aFolderSharedWithOtherArtistsIsNotUsedForThePhoto() {
        fun r(name: String, dir: String, who: String) = Catalog.Row(name, name, dir, "D", who, "", "Al", 0, 0)
        val rows = listOf(
            r("1", "R:Music/Various/A1", "A"), r("2", "R:Music/Various/B1", "B"),
            r("3", "R:Music/Mix", "A"), r("4", "R:Music/Mix", "C"), // 1つのフォルダに2人
        )
        val d = Catalog.artistPhotoDirs(rows, "R:Music")
        // Various には B もいるので、A の写真は A1 にだけ置く。Mix は C もいるので使わない
        assertEquals(listOf("R:Music/Various/A1"), d["A"])
        assertEquals(listOf("R:Music/Various/B1"), d["B"])
        assertEquals(null, d["C"])
    }
}
