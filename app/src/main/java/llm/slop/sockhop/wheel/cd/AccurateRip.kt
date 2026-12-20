// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * AccurateRip: 世界中の人が取り込んだ CD のチェックサムの集まり。自分の取り込みと同じ値が載っていれば、
 * ビット単位で正しく取れたと言える（XLD・EAC・dBpoweramp と同じ確かめ方）。
 * - 盤の ID は目次から作る（[ids]）。データは https://www.accuraterip.com/accuraterip/…/dBAR-….bin
 * - 曲のチェックサムは v1 と v2 の2種類（[Crc]）。最初の曲の頭と最後の曲のお尻の 5 セクター分は数えない
 */
object AccurateRip {
    const val SAMPLES_PER_SECTOR = 588
    /** 最初の曲の頭・最後の曲のお尻で数えないサンプル数（5 セクター） */
    const val SKIP = 5 * SAMPLES_PER_SECTOR
    private const val MASK = 0xFFFF_FFFFL
    private const val HEADER = 13
    private const val ENTRY = 9

    data class Ids(val id1: Long, val id2: Long, val cddb: Long, val tracks: Int) {
        val url get() = "https://$HOST/accuraterip/%x/%x/%x/dBAR-%03d-%08x-%08x-%08x.bin"
            .format(id1 and 0xF, id1 shr 4 and 0xF, id1 shr 8 and 0xF, tracks, id1, id2, cddb)
    }

    /** 載っていた値: 曲ごとに（チェックサム → 何人が同じだったか） */
    data class Entry(val crc: Long, val confidence: Int)

    const val HOST = "www.accuraterip.com"

    /** 盤の ID（音楽の曲だけで。CDDB の ID は全部の曲で） */
    fun ids(toc: Toc): Ids {
        val audio = toc.audioTracks
        val leadout = toc.end(audio.last()).toLong()
        var id1 = 0L
        var id2 = 0L
        audio.forEachIndexed { i, t ->
            id1 += t.lba
            id2 += maxOf(t.lba, 1).toLong() * (i + 1)
        }
        id1 += leadout
        id2 += leadout * (audio.size + 1)
        return Ids(id1 and MASK, id2 and MASK, cddb(toc), audio.size)
    }

    /** freedb（CDDB）の ID */
    fun cddb(toc: Toc): Long {
        fun digits(n: Int) = n.toString().sumOf { it - '0' }
        val n = toc.tracks.sumOf { digits((it.lba + Toc.PREGAP) / Toc.SECTORS_PER_SECOND) }
        val t = (toc.leadout + Toc.PREGAP) / Toc.SECTORS_PER_SECOND - (toc.tracks.first().lba + Toc.PREGAP) / Toc.SECTORS_PER_SECOND
        return ((n % 255).toLong() shl 24 or (t.toLong() shl 8) or toc.tracks.size.toLong()) and MASK
    }

    /** dBAR ファイルを読む: 曲の番号（0 から）ごとに、載っている値の一覧。盤の ID が違う塊は除く */
    fun parse(b: ByteArray, ids: Ids): List<List<Entry>> {
        val out = List(ids.tracks) { mutableListOf<Entry>() }
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        var i = 0
        while (i + HEADER <= b.size) {
            val n = b[i].toInt() and 0xFF
            val same = n == ids.tracks && (bb.getInt(i + 1).toLong() and MASK) == ids.id1 &&
                (bb.getInt(i + 5).toLong() and MASK) == ids.id2
            i += HEADER
            if (i + n * ENTRY > b.size) break
            if (same) for (k in 0 until n) {
                val at = i + k * ENTRY
                out[k] += Entry(bb.getInt(at + 1).toLong() and MASK, b[at].toInt() and 0xFF)
            }
            i += n * ENTRY
        }
        return out
    }

    /** [crc] が載っていれば、同じだった人数（合計）。なければ 0 */
    fun confidence(entries: List<Entry>, crc: Long): Int = entries.filter { it.crc == crc }.sumOf { it.confidence }

    /**
     * 1曲のチェックサム（v1・v2）を、音を順に入れながら出す。[samples] は曲のサンプル数（1サンプル = 左右で 4 バイト）。
     * 最初の曲は頭の 5 セクター − 1 サンプル、最後の曲はお尻の 5 セクターを数えない
     */
    class Crc(private val samples: Long, first: Boolean, last: Boolean) {
        private val from = if (first) SKIP.toLong() else 1L
        private val to = if (last) samples - SKIP else samples
        private var mult = 1L
        var v1 = 0L
            private set
        var v2 = 0L
            private set

        /** CD の音（リトルエンディアン、左右交互）を入れる */
        fun update(pcm: ByteArray, length: Int = pcm.size) {
            var i = 0
            while (i + 3 < length) {
                val w = (pcm[i].toLong() and 0xFF) or ((pcm[i + 1].toLong() and 0xFF) shl 8) or
                    ((pcm[i + 2].toLong() and 0xFF) shl 16) or ((pcm[i + 3].toLong() and 0xFF) shl 24)
                if (mult in from..to) {
                    // 積は 2^64 より小さいので、Long の 64 ビットにそのまま収まる（符号は気にしない）
                    val p = w * mult
                    v1 = (v1 + p) and MASK
                    // v2: 64 ビットの積の下と上の 32 ビットを足す
                    v2 = (v2 + (p and MASK) + (p ushr 32)) and MASK
                }
                mult++
                i += 4
            }
        }
    }

    /**
     * 読み取り位置のずれ（オフセット）を探す: [words] は曲の前後に [margin] サンプルずつ余分に読んだ音（32 ビットずつ）。
     * ずれ o ごとの v1 を、1つ前のずれの値から順に出し（足し引きだけで済む）、[wanted] に載っている値と同じになる o を返す。
     * [first]・[last] は最初・最後の曲か（数えない範囲が変わる）
     */
    fun findOffset(words: IntArray, margin: Int, samples: Int, first: Boolean, last: Boolean, wanted: Set<Long>): Int? {
        val a = if (first) SKIP.toLong() else 1L
        val b = if (last) samples.toLong() - SKIP else samples.toLong()
        // k = o + margin。ずれ o のときの m 番目のサンプルは words[k + m - 1]。まず k = 0 の値と、範囲の合計
        var f = 0L
        var s = 0L
        for (m in a..b) {
            val w = words[(m - 1).toInt()].toLong() and MASK
            f = (f + w * m) and MASK
            s = (s + w) and MASK
        }
        for (k in 0..2 * margin) {
            if (f in wanted) return k - margin
            if (k == 2 * margin) break
            val out = words[(k + a - 1).toInt()].toLong() and MASK
            val inn = words[(k + b).toInt()].toLong() and MASK
            f = (f - (a - 1) * out + b * inn - s) and MASK
            s = (s - out + inn) and MASK
        }
        return null
    }
}
