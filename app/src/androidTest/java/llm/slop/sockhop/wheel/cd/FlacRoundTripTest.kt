// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** 端末の FLAC 書き出し部品で書いて、読み戻すと同じ音になる（CD の取り込みの確かめと同じ流れ） */
@RunWith(AndroidJUnit4::class)
class FlacRoundTripTest {
    @Test fun encodeThenDecodeGivesTheSameSound() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val frames = 44_100 * 3 + 123
        val pcm = ByteArray(frames * 4)
        var x = 12345L
        for (i in pcm.indices) { x = x * 1103515245 + 12345; pcm[i] = (x shr 16).toByte() }
        // 音らしく: 半分は静か
        for (i in 0 until pcm.size / 2) pcm[i] = (pcm[i].toInt() shr 4).toByte()
        val out = File(ctx.cacheDir, "rt.flac")
        val enc = FlacEncoder(out, frames.toLong())
        pcm.toList().chunked(26 * 2352).forEach { enc.write(it.toByteArray()) }
        enc.finish()
        // 調べやすいように、外にも置く
        out.copyTo(File(ctx.getExternalFilesDir(null), "rt.flac"), overwrite = true)
        val back = FlacCheck.decode(out)
        assertNotNull("can't read back", back)
        assertEquals(pcm.size.toLong(), back!!.second)
        assertArrayEquals(MessageDigest.getInstance("MD5").digest(pcm), back.first)
    }
}
