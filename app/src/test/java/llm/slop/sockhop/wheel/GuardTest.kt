// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardTest {
    @Test fun nearIsCloserThanMaxRangeOr5cm() {
        // 「近い・遠い」だけを返すセンサー（0 か 最大の距離）
        assertTrue(Guard.isNear(0f, 5f))
        assertFalse(Guard.isNear(5f, 5f))
        // 距離を返すセンサーは 5 cm で分ける
        assertTrue(Guard.isNear(3f, 10f))
        assertFalse(Guard.isNear(8f, 10f))
    }
}

class GuardSleepTest {
    @org.junit.Test fun sleepsAfterScreenTimeout() {
        org.junit.Assert.assertEquals(62_000L, Guard.sleepAfterMs(60_000))
        org.junit.Assert.assertEquals(32_000L, Guard.sleepAfterMs(30_000))
        org.junit.Assert.assertEquals(62_000L, Guard.sleepAfterMs(null))
        org.junit.Assert.assertEquals(62_000L, Guard.sleepAfterMs(0))
    }
}
