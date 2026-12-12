// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SpectrumTest {
    private fun tone(hz: Double, amp: Double, rate: Int = 44100) =
        ShortArray(Spectrum.N) { (amp * 32767 * sin(2 * PI * hz * it / rate)).toInt().toShort() }

    @Test fun silenceIsFlat() {
        assertTrue(Spectrum().levels(ShortArray(Spectrum.N), 44100).all { it == 0f })
    }

    @Test fun toneLightsItsBand() {
        val s = Spectrum(16)
        val low = s.levels(tone(100.0, 1.0), 44100)
        val high = s.levels(tone(8000.0, 1.0), 44100)
        assertEquals(low.indices.maxBy { low[it] }, low.indices.maxBy { low[it] }.coerceAtMost(3))
        assertTrue(high.indices.maxBy { high[it] } >= 12)
        assertTrue(low.max() > 0.9f)
        // 20 dB 小さい音は、60 dB の幅の 1/3 ほど低い
        val quiet = s.levels(tone(1000.0, 0.1), 44100).max()
        assertEquals(s.levels(tone(1000.0, 1.0), 44100).max() - 1f / 3, quiet, 0.05f)
    }

    @Test fun barsFallSlowly() {
        assertEquals(0.9f, Spectrum.fall(0.5f, 0.9f, 16), 0f)
        assertEquals(0.5f, Spectrum.fall(1f, 0f, 300), 0.001f)
    }
}
