// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import llm.slop.sockhop.wheel.tagger.MbJson
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CdTest {
    /** READ TOC（形式 0）の答えを作る: [tracks] は（番号, LBA, データか） */
    private fun tocBytes(tracks: List<Triple<Int, Int, Boolean>>, leadout: Int): ByteArray {
        val all = tracks + Triple(0xAA, leadout, false)
        val b = ByteArray(4 + all.size * 8)
        val len = b.size - 2
        b[0] = (len shr 8).toByte(); b[1] = len.toByte(); b[2] = 1; b[3] = tracks.size.toByte()
        all.forEachIndexed { i, (n, lba, data) ->
            val at = 4 + i * 8
            b[at + 1] = (0x10 or if (data) 0x04 else 0).toByte()
            b[at + 2] = n.toByte()
            b[at + 4] = (lba shr 24).toByte(); b[at + 5] = (lba shr 16).toByte(); b[at + 6] = (lba shr 8).toByte(); b[at + 7] = lba.toByte()
        }
        return b
    }

    // MusicBrainz の説明（Disc ID Calculation）にある例: 6 曲、終わり 95462
    @Test fun discIdMatchesMusicBrainzExample() {
        val offsets = listOf(150, 15363, 32314, 46592, 63414, 80489)
        val toc = Toc.parse(tocBytes(offsets.mapIndexed { i, o -> Triple(i + 1, o - 150, false) }, 95462 - 150))!!
        assertEquals(6, toc.audioTracks.size)
        assertEquals("49HHV7Eb8UKF3aQiNmu1GR8vKTY-", toc.discId())
    }

    @Test fun trackLengths() {
        val toc = Toc.parse(tocBytes(listOf(Triple(1, 0, false), Triple(2, 7500, false)), 15000))!!
        assertEquals(7500, toc.sectors(toc.tracks[0]))
        assertEquals(100_000L, toc.lengthMs(toc.tracks[1]))
    }

    // 音楽の後ろにデータの曲がある CD（エンハンスド CD）: 最後の音楽の曲は 11400 セクター手前で終わり、データの曲は取り込まない
    @Test fun enhancedCdLeavesOutTheDataTrack() {
        val toc = Toc.parse(tocBytes(listOf(Triple(1, 0, false), Triple(2, 10000, false), Triple(3, 40000, true)), 60000))!!
        assertEquals(listOf(1, 2), toc.audioTracks.map { it.number })
        assertEquals(40000 - 11400, toc.end(toc.tracks[1]))
        assertEquals(40000 - 11400 + 150, Integer.parseInt(discIdInput(toc).substring(4, 12), 16))
    }

    /** Disc ID の元の文字（確かめる用に、同じ作り方で） */
    private fun discIdInput(toc: Toc): String {
        val a = toc.audioTracks
        return "%02X%02X%08X".format(a.first().number, a.last().number, toc.end(a.last()) + 150)
    }

    // 「Choose Cover」は、名前が分かっていてジャケットがない CD だけに出す
    @Test fun coverIsAskedOnlyForKnownAlbumsWithoutOne() {
        val toc = Toc.parse(tocBytes(listOf(Triple(1, 0, false)), 7500))!!
        val unknown = CdAlbum.unknown(toc, "id")
        assertFalse(unknown.needsCover)
        val known = CdAlbum(toc, "id", unknown.release, 1, null, known = true)
        assertTrue(known.needsCover)
        val chosen = known.withCover(byteArrayOf(1))
        assertFalse(chosen.needsCover)
        assertEquals(known.release, chosen.release)
        assertEquals(1, chosen.cover!!.size)
    }

    @Test fun badTocIsNull() {
        assertNull(Toc.parse(ByteArray(2)))
        assertNull(Toc.parse(tocBytes(emptyList(), 100)))
    }

    @Test fun flacHeaderGetsLengthAndMd5() {
        val info = FlacHeader.defaultStreamInfo(44100, 2, 16)
        assertEquals(44100, FlacHeader.sampleRate(info))
        val md5 = ByteArray(16) { it.toByte() }
        val total = 0x1_2345_6789L // 36 ビットに収まる大きな数
        val p = FlacHeader.patch(info, total, md5)
        assertEquals(total, FlacHeader.totalSamples(p))
        assertEquals(44100, FlacHeader.sampleRate(p)) // 周りのビットを壊していない
        assertEquals(p[12], info[12])
        assertEquals(p[13].toInt() and 0xF0, info[13].toInt() and 0xF0)
        assertArrayEquals(md5, p.copyOfRange(18, 34))
        val file = FlacHeader.fileHeader(p)
        assertEquals(FlacHeader.FILE_HEADER_BYTES, file.size)
        assertEquals("fLaC", String(file, 0, 4))
        assertEquals(0x80, file[4].toInt() and 0xFF) // 最後のブロック
        assertArrayEquals(p, FlacHeader.streamInfoOf(file))
        assertArrayEquals(p, FlacHeader.streamInfoOf(p))
        assertNull(FlacHeader.streamInfoOf(ByteArray(10)))
    }

    @Test fun discLookupPrefersJapaneseRelease() {
        val json = JSONObject("""{"releases":[
            {"id":"us","country":"US","media":[{"position":1,"discs":[{"id":"D"}]}]},
            {"id":"other","country":"JP","media":[{"position":1,"discs":[{"id":"X"}]}]},
            {"id":"jp","country":"JP","media":[{"position":1,"discs":[{"id":"Y"}]},{"position":2,"discs":[{"id":"D"}]}]}]}""")
        assertEquals(listOf("jp" to 2, "us" to 1), MbJson.discReleases(json, "D"))
    }

    @Test fun unknownCdNames() {
        val toc = Toc.parse(tocBytes(listOf(Triple(1, 0, false), Triple(2, 7500, false)), 15000))!!
        val a = CdAlbum.unknown(toc, "id", LocalDate.parse("2026-12-20"))
        assertFalse(a.known)
        assertEquals("Unknown Artist", a.artistFolder)
        assertEquals("Audio CD 2026-12-20", a.albumFolder)
        assertEquals(listOf("01 Track 01.flac", "02 Track 02.flac"), a.tracks.map { a.fileName(it) })
        assertTrue(a.tracks.all { it.lengthSec == 100 })
    }
}
