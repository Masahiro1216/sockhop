// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VisPatternsTest {
    @Test fun waveIsThinnedToPoints() {
        val pcm = ShortArray(8) { (it * 4096).toShort() }
        val out = FloatArray(4)
        waveOf(pcm, pcm.size, out)
        assertArrayEquals(floatArrayOf(0f, 0.25f, 0.5f, 0.75f), out, 1e-6f)
    }

    @Test fun noSoundIsAFlatLine() {
        val out = FloatArray(4) { 1f }
        waveOf(ShortArray(8), 2, out)
        assertArrayEquals(FloatArray(4), out, 0f)
    }

    @Test fun patternsKeepStepping() {
        // 描かない模様の進め方だけ（描くのは端末で確かめる）。大きな音と無音を交互に
        val st = SceneState()
        val loud = FloatArray(16) { 1f }
        for (kind in listOf(VisKind.STARS, VisKind.RIPPLES, VisKind.BARS)) {
            val p = kind.make()
            repeat(600) { i ->
                st.step(16, if (i % 40 < 20) loud else FloatArray(16))
                p.step(st, 16)
            }
        }
        assertEquals(6, VisKind.entries.size)
    }
}

class VisMixTest {
    @Test fun autoTurnCountsOnlyPlayingTime() {
        val a = AutoTurn(1000)
        assertEquals(false, a.tick(5000, playing = false))
        assertEquals(false, a.tick(600, playing = true))
        assertEquals(true, a.tick(500, playing = true))
        assertEquals(false, a.tick(500, playing = true)) // 数え直し
        a.reset()
        assertEquals(false, a.tick(900, playing = true))
    }

    @Test fun newPatternFadesInOverTheOld() {
        val m = PatternMixer(VisKind.STARS)
        val st = SceneState()
        assertEquals(null, m.previous)
        m.show(VisKind.BARS)
        assertEquals(0f, m.mix, 0f)
        repeat(100) { m.step(st, 16) } // 1.6 秒: まだ重ねている
        assertEquals(true, m.previous != null && m.mix in 0.1f..0.9f)
        repeat(100) { m.step(st, 16) } // 3.2 秒: 替わり終わった
        assertEquals(null, m.previous)
        assertEquals(1f, m.mix, 0f)
        assertEquals(VisKind.BARS, m.kind)
    }
}
