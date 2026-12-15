/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation; either version 2 of the License, or (at your option)
 * any later version.
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel.tagger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFilesTest {
    private val names = listOf("01 Song.mp3", "01 song.LRC", "01 Song.txt", "01 Song 2.lrc", "02 Other.mp3", "cover.jpg", "01 Song.lrc8")

    @Test fun findsOnlyTheSameBaseName() {
        assertEquals(listOf("01 song.LRC", "01 Song.txt", "01 Song.lrc8"), LyricsFiles.of("01 Song.mp3", names))
        assertTrue(LyricsFiles.of("02 Other.mp3", names).isEmpty())
    }

    @Test fun renamedKeepsTheExtension() {
        assertEquals("01 Hello.LRC", LyricsFiles.renamed("01 song.LRC", "01 Hello.mp3"))
        assertEquals("01 Hello.lrc8", LyricsFiles.renamed("01 Song.lrc8", "01 Hello.m4a"))
    }

    @Test fun lyricsNames() {
        assertTrue(LyricsFiles.isLyrics("a.lrc"))
        assertTrue(LyricsFiles.isLyrics("a.TXT"))
        assertFalse(LyricsFiles.isLyrics("a.mp3"))
        assertFalse(LyricsFiles.isLyrics("cover.jpg"))
    }
}
