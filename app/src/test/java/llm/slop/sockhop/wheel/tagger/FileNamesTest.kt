// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.tagger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileNamesTest {
    private fun t(n: Int, title: String, disc: Int = 1) = Track(disc, n, title, "A", "r$n", null)

    @Test fun numberAndTitle() {
        assertEquals("01 Reptilia.m4a", FileNames.of(t(1, "Reptilia"), 1, "M4A"))
        assertEquals("2-03 夜に駆ける.flac", FileNames.of(t(3, "夜に駆ける", disc = 2), 2, "flac"))
    }

    @Test fun badCharactersAreReplaced() {
        assertEquals("01 AC_DC_ What_ _Live_.mp3", FileNames.of(t(1, "AC/DC: What? \"Live\""), 1, "mp3"))
        assertEquals("01 a_b_c_d.mp3", FileNames.of(t(1, "a<b>c|d"), 1, "mp3"))
        assertEquals("01 tab_x.mp3", FileNames.of(t(1, "tab\u0007x"), 1, "mp3"))
    }

    @Test fun trailingDotsAndSpacesGo() {
        assertEquals("01 Wait", FileNames.clean("01 Wait... "))
        assertEquals("_", FileNames.clean("..."))
    }

    @Test fun longNamesAreCutByCharacters() {
        val long = "あ".repeat(300)
        val n = FileNames.clean(long)
        assertEquals(FileNames.MAX_BASE, n.codePointCount(0, n.length))
        // 絵文字（サロゲートペア）の途中で切らない
        val emoji = "😀".repeat(200)
        val e = FileNames.clean(emoji)
        assertEquals(FileNames.MAX_BASE, e.codePointCount(0, e.length))
        assertTrue(!Character.isHighSurrogate(e.last()))
    }

    @Test fun fullWidthSymbolsAndEmojiStay() {
        assertEquals("01 ハロー／グッバイ☆🎄.mp3", FileNames.of(t(1, "ハロー／グッバイ☆🎄"), 1, "mp3"))
    }

    @Test fun clashesGetANumber() {
        assertEquals("01 Song (2).mp3", FileNames.unique("01 Song.mp3", setOf("01 song.MP3")))
        assertEquals("01 Song (3).mp3", FileNames.unique("01 Song.mp3", setOf("01 Song.mp3", "01 Song (2).mp3")))
        assertEquals("01 Song.mp3", FileNames.unique("01 Song.mp3", setOf("02 Song.mp3")))
    }
}
