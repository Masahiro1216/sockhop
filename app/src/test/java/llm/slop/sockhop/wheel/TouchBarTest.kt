// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchBarTest {
    private val d = 3f // 端末の密度（nubia S2 は約 3）

    @Test fun swipeRightFromTheLeftEdgeGoesBack() {
        assertTrue(EdgeSwipe.isBack(startX = 10f * d, dx = 80f * d, dy = 10f * d, density = d))
    }

    @Test fun startingAwayFromTheEdgeDoesNot() {
        assertFalse(EdgeSwipe.isBack(startX = 60f * d, dx = 200f * d, dy = 0f, density = d))
    }

    @Test fun shortOrLeftwardMovesDoNot() {
        assertFalse(EdgeSwipe.isBack(startX = 5f * d, dx = 40f * d, dy = 0f, density = d))
        assertFalse(EdgeSwipe.isBack(startX = 5f * d, dx = -100f * d, dy = 0f, density = d))
    }

    @Test fun anywhereOnPagesWithoutSideways() {
        assertTrue(EdgeSwipe.isBack(startX = 200f * d, dx = 80f * d, dy = 5f * d, density = d, anywhere = true))
        assertFalse(EdgeSwipe.isBack(startX = 200f * d, dx = 30f * d, dy = 0f, density = d, anywhere = true))
    }

    @Test fun mostlyVerticalScrollIsNotBack() {
        assertFalse(EdgeSwipe.isBack(startX = 5f * d, dx = 70f * d, dy = 120f * d, density = d))
    }
}
