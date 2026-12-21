// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TiltTest {
    @Test fun uprightIsPortrait() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Tilt.target(10))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Tilt.target(350))
    }

    @Test fun sidewaysIsLandscape() {
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Tilt.target(270))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE, Tilt.target(90))
    }

    @Test fun inBetweenOrFlatKeepsTheCurrent() {
        assertNull(Tilt.target(45))
        assertNull(Tilt.target(200))
        assertNull(Tilt.target(-1))
    }
}
