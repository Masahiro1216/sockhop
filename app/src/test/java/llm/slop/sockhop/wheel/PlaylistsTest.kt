/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistsTest {
    private val a = "/Music/The Strokes/Is This It/01 Is This It.mp3"
    private val b = "/Music/The Strokes/Is This It/02 The Modern Age.mp3"
    private val c = "/Music/Soma/03 Soma.mp3"

    @Test fun addingSkipsSongsAlreadyThere() {
        assertEquals(listOf(a, b, c), Playlists.added(listOf(a, b), listOf(b, c, c)))
        assertEquals(listOf(a), Playlists.added(listOf(a), listOf(a)))
    }

    @Test fun removeTakesOutOnlyThatRow() {
        assertEquals(listOf(a, c), Playlists.removed(listOf(a, b, c), 1))
        assertEquals(listOf(a, b), Playlists.removed(listOf(a, b), 5))
    }

    @Test fun moveSwapsWithTheNeighbourAndStopsAtTheEnds() {
        assertEquals(listOf(b, a, c), Playlists.moved(listOf(a, b, c), 1, -1))
        assertEquals(listOf(a, c, b), Playlists.moved(listOf(a, b, c), 1, 1))
        assertEquals(listOf(a, b, c), Playlists.moved(listOf(a, b, c), 0, -1))
        assertEquals(listOf(a, b, c), Playlists.moved(listOf(a, b, c), 2, 1))
    }

    @Test fun renamedSongsKeepTheirPlace() {
        val renamed = "/Music/The Strokes/Is This It/02 The Modern Age (Live).mp3"
        assertEquals(listOf(a, renamed, c), listOf(a, b, c).map(SongMoves(listOf(b to renamed))::now))
    }

    @Test fun fileNamesAreSafeAndDoNotCollide() {
        assertEquals("ドライブ.m3u8", Playlists.fileName("ドライブ", emptyList()))
        assertEquals("ドライブ (2).m3u8", Playlists.fileName("ドライブ", listOf("ドライブ.m3u8")))
        // SD カードは大文字小文字を区別しないので、「MIX」があれば「mix」はぶつかる
        assertEquals("mix (2).m3u8", Playlists.fileName("mix", listOf("MIX.m3u8")))
        assertEquals("A_B.m3u8", Playlists.fileName("A/B", emptyList()))
        assertEquals("Playlist.m3u8", Playlists.fileName("  ", emptyList()))
    }

    @Test fun messageAfterAdding() {
        assertEquals("Added to Drive", Playlists.addedMessage(listOf("Drive" to 1)))
        assertEquals("Added 14 songs to Drive", Playlists.addedMessage(listOf("Drive" to 14)))
        assertEquals("Added to 2 playlists", Playlists.addedMessage(listOf("Drive" to 1, "聴き流し" to 1)))
        // 片方にはもう入っていた: 足せたほうだけ
        assertEquals("Added to 聴き流し", Playlists.addedMessage(listOf("Drive" to 0, "聴き流し" to 1)))
        assertEquals("Already in Drive", Playlists.addedMessage(listOf("Drive" to 0)))
        assertEquals("Already in those playlists", Playlists.addedMessage(listOf("Drive" to 0, "聴き流し" to 0)))
        assertEquals("Couldn't change the playlist", Playlists.addedMessage(listOf("Drive" to -1, "聴き流し" to 1)))
    }
}
