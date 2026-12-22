// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/** 取り込みの前や途中で、ドライブのボタンで CD を抜いた・入れ替えたとき */
class DiscSwapTest {
    private val a = Toc(listOf(TocTrack(1, 0, true), TocTrack(2, 7500, true)), 15000)
    private val b = Toc(listOf(TocTrack(1, 0, true), TocTrack(2, 8000, true)), 15000)

    @Test fun sameDiscIsStillIn() {
        assertTrue(a.isStillIn { a.copy() })
        var n = 0
        assertTrue(a.isStillIn { if (n++ == 0) throw IOException("unit attention") else a }) // 1回目だけ失敗
    }

    @Test fun anotherDiscOrNoneIsNot() {
        assertFalse(a.isStillIn { b })
        assertFalse(a.isStillIn { null })
        assertFalse(a.isStillIn { throw IOException("no disc") })
    }

    private fun pass(sense: Mmc.Sense): TrackReader.Pass {
        val out = File.createTempFile("disc", ".pcm")
        try {
            return TrackReader({ lba, n -> if (lba >= 26) throw Mmc.Failed("read", sense) else ByteArray(n * Toc.SECTOR_BYTES) }, 100, 0)
                .pass(0, 30, out)
        } finally {
            out.delete()
        }
    }

    // 抜かれた・入れ替えられた: 無音の曲を作らずに止まる
    @Test fun takingTheDiscOutStopsTheRead() {
        assertThrows(IOException::class.java) { pass(Mmc.Sense(2, 0x3A, 0)) }
        assertThrows(IOException::class.java) { pass(Mmc.Sense(6, 0x28, 0)) }
    }

    // 傷で読めないだけなら、今までどおり数えて続ける
    @Test fun scratchesAreStillCounted() {
        assertEquals(4, pass(Mmc.Sense(3, 0x11, 5)).unreadable)
    }
}
