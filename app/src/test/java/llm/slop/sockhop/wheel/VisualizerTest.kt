// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualizerTest {
    @Test fun energiesSplitBarsIntoBassMidHigh() {
        // 16本: 0〜3 が低音、4〜9 が中音、10〜15 が高音
        val bass = FloatArray(16) { if (it < 4) 1f else 0.3f }
        val e = Visualizer.energies(bass)
        assertEquals(1f, e[0], 1e-4f)
        assertEquals(0f, e[1], 1e-4f)
        assertEquals(0f, e[2], 1e-4f)
        val high = FloatArray(16) { if (it >= 10) 0.65f else 0f }
        val h = Visualizer.energies(high)
        assertEquals(0f, h[0], 1e-4f)
        assertEquals(0.5f, h[2], 1e-4f)
    }

    @Test fun energiesOfSilenceOrNothingAreZero() {
        assertTrue(Visualizer.energies(FloatArray(16)).all { it == 0f })
        assertEquals(3, Visualizer.energies(FloatArray(0)).size)
    }

    @Test fun followMovesPartWayAndNeverOvershoots() {
        assertEquals(0.5f, Visualizer.follow(0f, 1f, 50, 100f), 1e-4f)
        assertEquals(1f, Visualizer.follow(0f, 1f, 500, 100f), 1e-4f)
    }

    @Test fun kickIsOnlyASuddenRiseInBass() {
        assertEquals(0f, Visualizer.kick(0.5f, 0.5f), 1e-4f)
        assertEquals(0f, Visualizer.kick(0.3f, 0.5f), 1e-4f)
        assertEquals(0.4f, Visualizer.kick(0.6f, 0.5f), 1e-4f)
        assertEquals(1f, Visualizer.kick(1f, 0.2f), 1e-4f)
    }
}

class PlayingBarsTest {
    @Test fun heightKeepsADotAndReachesFull() {
        assertEquals(0.22f, playingBarHeight(0f), 1e-4f)
        assertEquals(0.22f, playingBarHeight(0.3f), 1e-4f)
        assertEquals(1f, playingBarHeight(1f), 1e-4f)
        assertTrue(playingBarHeight(0.65f) in 0.5f..0.7f)
    }
}
