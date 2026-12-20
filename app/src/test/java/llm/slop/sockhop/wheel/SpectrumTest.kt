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
        assertTrue(low.max() > 0.7f) // 100 Hz は 1 kHz より 3 オクターブ余り下なので、10 dB ほど下がる
        // 同じ大きさなら、高い音のバーの方が高い（1 オクターブ 3 dB の持ち上げ）
        assertTrue(high.max() > low.max())
        // 20 dB 小さい音は、60 dB の幅の 1/3 ほど低い
        val quiet = s.levels(tone(1000.0, 0.1), 44100).max()
        assertEquals(s.levels(tone(1000.0, 1.0), 44100).max() - 1f / 3, quiet, 0.05f)
    }

    /** 細かいバー: 低い音のバーが1目盛りより狭くても、同じ高さが階段のように続かない */
    @Test fun fineBarsDoNotStair() {
        val s = Spectrum(48)
        val pcm = ShortArray(Spectrum.N) {
            (32767 * (0.3 * sin(2 * PI * 70.0 * it / 44100) + 0.3 * sin(2 * PI * 300.0 * it / 44100))).toInt().toShort()
        }
        val low = s.levels(pcm, 44100).take(8)
        assertEquals(low.size, low.distinct().size)
    }

    @Test fun fineSizeFindsTheBassTone() {
        val s = Spectrum(96, Spectrum.FINE_N)
        val pcm = ShortArray(Spectrum.FINE_N) { (32767 * sin(2 * PI * 80.0 * it / 44100)).toInt().toShort() }
        val l = s.levels(pcm, 44100)
        // 60 Hz〜16 kHz を 96 本: 80 Hz は 5 本目あたり
        assertTrue(l.indices.maxBy { l[it] } in 4..6)
    }

    /** 大きな表示は 20 Hz〜20 kHz: 18 kHz の音は右の端のほうのバー */
    @Test fun wideRangeReachesTwentyKilohertz() {
        val s = Spectrum(96, Spectrum.FINE_N, 20.0, 20000.0)
        val pcm = ShortArray(Spectrum.FINE_N) { (32767 * sin(2 * PI * 18000.0 * it / 44100)).toInt().toShort() }
        val l = s.levels(pcm, 44100)
        assertTrue(l.indices.maxBy { l[it] } >= 92)
    }

    @Test fun glideRisesSmoothlyAndFallsSlowly() {
        val up = Spectrum.glide(0f, 1f, 16)
        assertTrue(up > 0.2f && up < 0.5f) // 一瞬では跳ねない
        assertEquals(1f, Spectrum.glide(0f, 1f, 1000), 0.01f)
        assertEquals(0.5f, Spectrum.glide(1f, 0f, 450), 0.01f)
    }

    @Test fun barsFallSlowly() {
        assertEquals(0.9f, Spectrum.fall(0.5f, 0.9f, 16), 0f)
        assertEquals(0.5f, Spectrum.fall(1f, 0f, 300), 0.001f)
    }
}
