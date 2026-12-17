/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel.tag

import org.junit.Assert.assertEquals
import org.junit.Test

class RenameTest {
    @Test fun keepsTheNumberAndExtension() =
        assertEquals("07 My Song.mp3", Rename.fileName("07 Last Nite.mp3", "My Song"))

    @Test fun keepsDiscAndTrackNumber() =
        assertEquals("1-07 My Song.m4a", Rename.fileName("1-07 Last Nite.M4A", "My Song"))

    @Test fun numberWithOtherSeparators() =
        assertEquals("03 Soma.flac", Rename.fileName("03_track.flac", "Soma"))

    @Test fun noNumberJustTheTitle() =
        assertEquals("Soma.mp3", Rename.fileName("Track.mp3", "Soma"))

    @Test fun trackWordIsNotANumber() =
        assertEquals("Soma.mp3", Rename.fileName("Track01.mp3", "Soma"))

    @Test fun badCharactersAreReplaced() =
        assertEquals("02 AC_DC_ Yes_.mp3", Rename.fileName("02 x.mp3", "AC/DC: Yes?"))

    @Test fun japaneseTitle() =
        assertEquals("05 夜に駆ける.mp3", Rename.fileName("05 x.mp3", "夜に駆ける"))

    // タグのない曲: 曲名の欄にファイル名「01 Hard To Explain」が入っている。番号を二重にしない
    @Test fun titleThatAlreadyHasTheNumber() {
        assertEquals("01 Hard to Explain.wav", Rename.fileName("01 Hard To Explain.wav", "01 Hard to Explain"))
        assertEquals("1-07 Soma.m4a", Rename.fileName("1-07 x.m4a", "1-07 Soma"))
    }

    // 番号が違えば、曲名の一部として残す
    @Test fun titleWithAnotherNumber() =
        assertEquals("03 12 Monkeys.mp3", Rename.fileName("03 x.mp3", "12 Monkeys"))
}
