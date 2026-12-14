// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusStripTest {
    @Test fun percentFromLevelAndScale() {
        assertEquals(85, StatusStrip.percent(85, 100))
        assertEquals(50, StatusStrip.percent(128, 256))
        assertEquals(100, StatusStrip.percent(120, 100))
        assertNull(StatusStrip.percent(-1, 100))
        assertNull(StatusStrip.percent(50, 0))
    }

    @Test fun lowOnlyWhenNotCharging() {
        assertTrue(StatusStrip.low(15, charging = false))
        assertFalse(StatusStrip.low(16, charging = false))
        assertFalse(StatusStrip.low(5, charging = true))
    }
}
