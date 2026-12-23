// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioInfoTest {
    /** STREAMINFO: 44.1 kHz または 96 kHz、ステレオ、[bits] ビット */
    private fun flac(bits: Int, hz: Int = 44100, id3: Int = 0): ByteArray {
        val si = ByteArray(34)
        // 20 bits 周波数, 3 bits チャンネル-1, 5 bits ビット数-1
        si[10] = (hz shr 12).toByte(); si[11] = (hz shr 4).toByte()
        si[12] = (((hz and 0xf) shl 4) or (1 shl 1) or ((bits - 1) shr 4)).toByte()
        si[13] = (((bits - 1) and 0xf) shl 4).toByte()
        val pre = if (id3 == 0) ByteArray(0) else byteArrayOf('I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0, 0, 0, 0, id3.toByte()) + ByteArray(id3)
        return pre + "fLaC".toByteArray() + byteArrayOf(0x80.toByte(), 0, 0, 34) + si
    }

    private fun wav(bits: Int): ByteArray {
        fun le(v: Int, n: Int) = ByteArray(n) { (v shr (8 * it)).toByte() }
        val fmt = le(1, 2) + le(2, 2) + le(48000, 4) + le(48000 * 2 * bits / 8, 4) + le(2 * bits / 8, 2) + le(bits, 2)
        val list = "LIST".toByteArray() + le(3, 4) + byteArrayOf(1, 2, 3, 0) // 奇数の長さ（埋め草つき）
        return "RIFF".toByteArray() + le(0, 4) + "WAVE".toByteArray() + list + "fmt ".toByteArray() + le(16, 4) + fmt
    }

    @Test fun bitsFromFlacAndWav() {
        assertEquals(16, AudioInfo.bitsFromHeader(flac(16)))
        assertEquals(24, AudioInfo.bitsFromHeader(flac(24, 96000)))
        assertEquals(24, AudioInfo.bitsFromHeader(flac(24, id3 = 20)))
        assertEquals(24, AudioInfo.bitsFromHeader(wav(24)))
        assertEquals(0, AudioInfo.bitsFromHeader(ByteArray(100)))
    }

    @Test fun formatLines() {
        assertEquals("FLAC · 44.1 kHz / 16-bit", AudioInfo.format(AudioInfo.Info("FLAC", 44100, 900, 16)))
        assertEquals("MP3 · 320 kbps · 44.1 kHz", AudioInfo.format(AudioInfo.Info("MP3", 44100, 320, 0)))
        assertEquals("WAV · 48 kHz", AudioInfo.format(AudioInfo.Info("WAV", 48000, 1536, 0)))
        assertEquals("Lossless", AudioInfo.badge(AudioInfo.Info("FLAC", 44100, 900, 16)))
        assertEquals("Hi-Res Lossless", AudioInfo.badge(AudioInfo.Info("flac", 96000, 3000, 24)))
        assertNull(AudioInfo.badge(AudioInfo.Info("AAC", 44100, 256, 0)))
    }

    @Test fun albumLineShowsRangesWhenSongsDiffer() {
        fun mp3(kbps: Int, hz: Long = 44100) = AudioInfo.Info("MP3", hz, kbps, 0)
        assertEquals("MP3 · 320 kbps · 44.1 kHz", AudioInfo.format(listOf(mp3(320), mp3(320))))
        assertEquals("MP3 · 192–320 kbps · 44.1 kHz", AudioInfo.format(listOf(mp3(320), mp3(192), mp3(256))))
        assertEquals("MP3 · 128 kbps · 44.1–48 kHz", AudioInfo.format(listOf(mp3(128, 48000), mp3(128))))
        assertEquals("MP3 / AAC", AudioInfo.format(listOf(mp3(320), AudioInfo.Info("aac", 44100, 256, 0), mp3(192))))
        val cd = AudioInfo.Info("FLAC", 44100, 900, 16)
        val hiRes = AudioInfo.Info("FLAC", 96000, 3000, 24)
        assertEquals("FLAC · 44.1–96 kHz / 16–24-bit", AudioInfo.format(listOf(cd, hiRes)))
        assertEquals("Lossless", AudioInfo.badge(listOf(hiRes, cd)))
        assertEquals("Hi-Res Lossless", AudioInfo.badge(listOf(hiRes, hiRes)))
        assertNull(AudioInfo.badge(listOf(cd, mp3(320))))
        assertEquals("MP3 · 44.1 kHz", AudioInfo.format(listOf(mp3(0)))) // ビットレートが分からない
    }
}
