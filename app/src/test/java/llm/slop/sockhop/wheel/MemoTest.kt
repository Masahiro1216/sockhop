/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MemoTest {
    @Test fun remembersNothingFoundUntilTheLibraryChanges() {
        val m = Memo<String?>(64)
        // Get Song Info の前に鳴らした曲: 歌詞なしを覚える
        assertNull(m.get("01 Is This It.mp3", "before"))
        m.put("01 Is This It.mp3", "before", null)
        val hit = m.get("01 Is This It.mp3", "before")
        assertNotNull(hit)
        assertNull(hit!!.value)
        // 書き換えて一覧を読み直した（指紋が変わった）: 忘れて、もう一度探す
        assertNull(m.get("01 Is This It.mp3", "after"))
        m.put("01 Is This It.mp3", "after", "lyrics")
        assertEquals("lyrics", m.get("01 Is This It.mp3", "after")?.value)
    }

    @Test fun aResultFoundWithAnOldLibraryIsNotKept() {
        val m = Memo<String?>(64)
        assertNull(m.get("a", "before"))
        // 探している間に一覧が読み直された
        assertNull(m.get("b", "after"))
        m.put("a", "before", null)
        assertNull(m.get("a", "after"))
    }

    @Test fun keepsOnlyTheNewestEntries() {
        val m = Memo<Int>(2)
        m.put("a", null, 1)
        m.put("b", null, 2)
        assertEquals(1, m.get("a", null)?.value) // a を使ったので、いちばん古いのは b
        m.put("c", null, 3)
        assertNull(m.get("b", null))
        assertEquals(1, m.get("a", null)?.value)
        assertEquals(3, m.get("c", null)?.value)
    }
}
