// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchBarTest {
    private val d = 3f // 端末の密度（nubia S2 は約 3）
    private val w = 1000f // 画面の幅（px）

    @Test fun releasingPastAThirdGoesBack() {
        assertTrue(EdgeSwipe.commits(offset = 400f, width = w, velocity = 0f, density = d))
    }

    @Test fun releasingEarlySlowlyStays() {
        assertFalse(EdgeSwipe.commits(offset = 200f, width = w, velocity = 100f, density = d))
    }

    @Test fun aQuickFlickGoesBackEvenIfShort() {
        assertTrue(EdgeSwipe.commits(offset = 100f, width = w, velocity = 900f * d, density = d))
    }

    @Test fun notMovedIsNotBack() {
        assertFalse(EdgeSwipe.commits(offset = 0f, width = w, velocity = 5000f, density = d))
    }

    @Test fun rightwardMoveStartsVerticalOrLeftwardGivesUp() {
        assertEquals(true, EdgeSwipe.starts(dx = 30f, dy = 5f, slop = 20f))
        assertEquals(false, EdgeSwipe.starts(dx = 10f, dy = 30f, slop = 20f))
        assertEquals(false, EdgeSwipe.starts(dx = -30f, dy = 0f, slop = 20f))
        assertEquals(null, EdgeSwipe.starts(dx = 10f, dy = 5f, slop = 20f))
    }
}
