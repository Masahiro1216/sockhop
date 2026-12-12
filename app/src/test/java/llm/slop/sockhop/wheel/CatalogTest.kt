// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogTest {
    private fun row(name: String, artist: String, album: String, disc: Int = 0, track: Int = 0, albumArtist: String = "") =
        Catalog.Row(name, name, "d", "D", artist, albumArtist, album, disc, track)

    private val rows = listOf(
        row("b.mp3", "YOASOBI", "THE BOOK", track = 2),
        row("a.mp3", "YOASOBI", "THE BOOK", track = 1),
        row("x.mp3", "", ""),
        row("c.mp3", "あいみょん", "瞬間的シックスセンス", disc = 1, track = 3),
        row("d.mp3", "Guest", "Best", albumArtist = "Various"),
        row("e.mp3", "Other", "Best", albumArtist = "Various"),
        row("f.mp3", "Someone", "Best"),
    )

    @Test fun artistsUseAlbumArtistAndPutUnknownLast() {
        assertEquals(listOf("Someone", "Various", "YOASOBI", "あいみょん", "Unknown Artist"), Catalog.artists(rows).map { it.name })
    }

    @Test fun sameAlbumNameByDifferentArtistsStaysApart() {
        assertEquals(listOf("Best", "Best", "THE BOOK", "瞬間的シックスセンス", "Unknown Album"), Catalog.albums(rows).map { it.name })
        assertEquals(listOf("Best"), Catalog.albums(rows, "Various").map { it.name })
    }

    @Test fun albumTracksInTrackOrder() {
        val id = Catalog.albums(rows, "YOASOBI").single().id
        assertEquals(listOf("a.mp3", "b.mp3"), Catalog.tracks(rows, id).map { it.name })
        val various = Catalog.albums(rows, "Various").single()
        assertEquals(listOf("d.mp3", "e.mp3"), Catalog.listing(rows, various).tracks.map { it.name })
    }
}
