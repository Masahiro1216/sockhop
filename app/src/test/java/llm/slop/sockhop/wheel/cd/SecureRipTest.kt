// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

class SecureRipTest {
    private val sps = AccurateRip.SAMPLES_PER_SECTOR

    /** 作り物の音: サンプル i（1 から）の 32 ビット */
    private fun word(i: Long) = (i * 2654435761L + 12345) and 0xFFFF_FFFFL

    private fun pcm(n: Int, from: Long = 1): ByteArray {
        val bb = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (k in 0 until n) bb.putInt(word(from + k).toInt())
        return bb.array()
    }

    /** 実際の盤（MusicBrainz の Is This It の1つ。AccurateRip に載っている）から、URL が同じになる */
    @Test fun accurateRipIdsOfARealDisc() {
        val offs = listOf(150, 11730, 27685, 39520, 57380, 71415, 85840, 100655, 117737, 133945, 149512)
        val toc = Toc(offs.mapIndexed { i, o -> TocTrack(i + 1, o - 150, true) }, 164222 - 150)
        val ids = AccurateRip.ids(toc)
        assertEquals("https://www.accuraterip.com/accuraterip/7/2/e/dBAR-011-000e9e27-00800147-a3088b0b.bin", ids.url)
    }

    /** v1・v2 の値が、別に書いた計算（Python）と同じ */
    @Test fun checksumsMatchReference() {
        val first = AccurateRip.Crc(10L * sps, first = true, last = true).apply { update(pcm(10 * sps)) }
        assertEquals("93960DAC 93960DE6", RipLog.hex(first.v1) + " " + RipLog.hex(first.v2))
        // 小分けに入れても同じ
        val all = pcm(10 * sps)
        val middle = AccurateRip.Crc(10L * sps, first = false, last = false)
        all.toList().chunked(4 * 1000).forEach { middle.update(it.toByteArray()) }
        assertEquals("14ACFF70 1530CA87", RipLog.hex(middle.v1) + " " + RipLog.hex(middle.v2))
    }

    @Test fun parsesDbarAndKeepsOnlyThisDisc() {
        val ids = AccurateRip.Ids(0x11, 0x22, 0x33, 2)
        val bb = ByteBuffer.allocate(2 * (13 + 2 * 9)).order(ByteOrder.LITTLE_ENDIAN)
        fun chunk(id1: Int, c: Int, crcs: List<Int>) {
            bb.put(2).putInt(id1).putInt(0x22).putInt(0x33)
            crcs.forEach { bb.put(c.toByte()).putInt(it).putInt(0) }
        }
        chunk(0x11, 7, listOf(0xAAAA, 0xBBBB))
        chunk(0x99, 9, listOf(0xCCCC, 0xDDDD))
        val got = AccurateRip.parse(bb.array(), ids)
        assertEquals(listOf(AccurateRip.Entry(0xAAAA, 7)), got[0])
        assertEquals(7, AccurateRip.confidence(got[1], 0xBBBB))
        assertEquals(0, AccurateRip.confidence(got[1], 0xDDDD))
    }

    /** ずれ o で読んだ曲の値を作り、前後に余分に読んだ音から o を見つける */
    @Test fun findsTheReadOffset() {
        val margin = 700
        val samples = 6 * sps
        val words = IntArray(samples + 2 * margin) { word(it.toLong() + 1).toInt() }
        for (o in listOf(-613, 0, 6, 48, 667)) for ((first, last) in listOf(false to false, true to false, false to true)) {
            val bytes = ByteBuffer.allocate(samples * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (k in 0 until samples) bytes.putInt(words[o + margin + k])
            val c = AccurateRip.Crc(samples.toLong(), first, last).apply { update(bytes.array()) }
            assertEquals(o, AccurateRip.findOffset(words, margin, samples, first, last, setOf(c.v1)))
        }
        assertNull(AccurateRip.findOffset(words, margin, samples, false, false, setOf(1L)))
    }

    /** 作り物のドライブ: セクター s の音はサンプル s*588+1 から。[bad] は何回読んでも読めない */
    private class FakeDrive(private val bad: Set<Int> = emptySet(), private var flaky: Int = 0) : SectorSource {
        var reads = 0
        override fun read(lba: Int, count: Int): ByteArray {
            reads++
            if ((lba until lba + count).any { it in bad }) throw IOException("bad")
            if (flaky > 0) { flaky--; throw IOException("flaky") }
            val bb = ByteBuffer.allocate(count * Toc.SECTOR_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            val first = lba.toLong() * AccurateRip.SAMPLES_PER_SECTOR + 1
            for (k in 0 until count * AccurateRip.SAMPLES_PER_SECTOR) bb.putInt(((first + k) * 2654435761L + 12345).toInt())
            return bb.array()
        }
    }

    @Test fun offsetShiftsTheSamplesAndPadsOutsideTheDisc() {
        val r = TrackReader(FakeDrive(), discEnd = 100, offset = 30)
        val (got, bad) = r.samples(10L * sps + 30, 50)
        assertArrayEquals(pcm(50, 10L * sps + 31), got)
        assertEquals(0, bad)
        // 先頭より前・終わりより後は無音
        val (before, _) = r.samples(-10, 20)
        assertArrayEquals(ByteArray(40) + pcm(10, 1), before)
        val (after, _) = r.samples(100L * sps - 5, 10)
        assertArrayEquals(pcm(5, 100L * sps - 4) + ByteArray(20), after)
    }

    @Test fun readsATrackRetryingAndCountingBadSectors(): Unit = withTemp { dir ->
        val out = File(dir, "a.pcm")
        val ok = TrackReader(FakeDrive(flaky = 2), 200, 0).pass(10, 70, out)
        assertEquals(0, ok.unreadable)
        assertArrayEquals(pcm(60 * sps, 10L * sps + 1), out.readBytes())
        val broken = TrackReader(FakeDrive(bad = setOf(20, 21)), 200, 0).pass(10, 70, File(dir, "b.pcm"))
        assertEquals(2, broken.unreadable)
        assertTrue(broken.crc32 != ok.crc32)
    }

    @Test fun majorityPicksTheSectorReadTwice(): Unit = withTemp { dir ->
        val good = pcm(3 * sps)
        fun spoil(at: Int) = good.copyOf().also { it[at] = (it[at] + 1).toByte() }
        val a = File(dir, "a").apply { writeBytes(spoil(10)) } // セクター 0 が違う
        val b = File(dir, "b").apply { writeBytes(good) }
        val c = File(dir, "c").apply { writeBytes(spoil(Toc.SECTOR_BYTES * 2 + 5).also { it[10] = (it[10] + 2).toByte() }) }
        val out = File(dir, "o")
        // セクター 0: a・b・c が全部違う → あやしい（a を使う）。セクター 2: b と a が同じ
        assertEquals(1, TrackReader.majority(a, b, c, out))
        val want = good.copyOf().also { it[10] = (it[10] + 1).toByte() }
        assertArrayEquals(want, out.readBytes())
    }

    @Test fun verdictAndLog() {
        assertEquals(RipResult.Verdict.ACCURATE, RipResult.verdict(12, 0, 0))
        assertEquals(RipResult.Verdict.SECURE, RipResult.verdict(0, 0, 0))
        assertEquals(RipResult.Verdict.SUSPICIOUS, RipResult.verdict(12, 0, 1))
        val r = RipResult(1, "Song", "01 Song.flac", 0, 75 * 61, 0xABCDEF, null, 1, 2, 12, 0, 0, RipResult.Verdict.ACCURATE)
        val log = RipLog.text(RipLog.Setup("App", "2026-12-20 10:00", "A", "B", "DRIVE X", 6, "found with AccurateRip",
            "id-", "dBAR-001.bin", true), listOf(r))
        assertTrue(log.contains("Read offset correction: +6 samples"))
        assertTrue(log.contains("Range: 00:00.00 - 01:01.00"))
        assertTrue(log.contains("AccurateRip v1: 00000001  v2: 00000002  -> match (confidence 12)"))
        assertTrue(log.contains("Summary: 1 accurate, 0 secure, 0 suspicious, of 1 tracks"))
    }

    private fun withTemp(block: (File) -> Unit) {
        val dir = kotlin.io.path.createTempDirectory("rip").toFile()
        try { block(dir) } finally { dir.deleteRecursively() }
    }
}
