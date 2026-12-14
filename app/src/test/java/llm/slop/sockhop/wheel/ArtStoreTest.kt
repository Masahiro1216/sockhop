// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtStoreTest {
    private val mb = 1L shl 20

    @Test fun budgetIsASixthOfMemoryUpTo1GB() {
        // nubia S2: 約 5.6 GB → 約 930 MB、大きい絵と小さい絵で 45% ずつ
        val (full, thumbs) = ArtStore.budgets(5_579_728L * 1024)
        assertEquals(full, thumbs)
        assertTrue(full / mb in 400..430)
        // 大きい端末でも 1 GB まで
        assertEquals((1024 * mb * 45 / 100).toInt(), ArtStore.budgets(64L shl 30).first)
        // 小さい端末でも 64 MB は使う
        assertEquals((64 * mb * 45 / 100).toInt(), ArtStore.budgets(128 * mb).first)
    }

    @Test fun fileNamesAreStableAndSafe() {
        val a = ArtStore.nameOf("album:Night Owls/Neon")
        assertEquals(a, ArtStore.nameOf("album:Night Owls/Neon"))
        assertNotEquals(a, ArtStore.nameOf("album:Night Owls/Neon 2"))
        assertTrue(a.matches(Regex("[0-9a-f]{40}")))
    }
}
