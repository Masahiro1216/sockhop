// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import java.security.MessageDigest
import java.util.Base64

/** CD の1曲（目次の1行）。[lba] は始まりのセクター、[audio] は音楽の曲か（データの曲ではないか） */
data class TocTrack(val number: Int, val lba: Int, val audio: Boolean)

/**
 * CD の目次（READ TOC の答え）。[leadout] は最後の曲の終わりのセクター。
 * 1セクターは 2352 バイト（44.1 kHz・16 bit・2ch の 1/75 秒）
 */
data class Toc(val tracks: List<TocTrack>, val leadout: Int) {
    val audioTracks get() = tracks.filter { it.audio }

    /** 曲の終わり（次の曲の始まり）。音楽の後ろにデータの曲がある CD（エンハンスド CD）は、間の 11400 セクターを除く */
    fun end(t: TocTrack): Int {
        val next = tracks.firstOrNull { it.number > t.number } ?: return leadout
        return if (t.audio && !next.audio) next.lba - DATA_GAP else next.lba
    }

    fun sectors(t: TocTrack): Int = end(t) - t.lba

    /** 長さ（ミリ秒） */
    fun lengthMs(t: TocTrack): Long = sectors(t).toLong() * 1000 / SECTORS_PER_SECOND

    /**
     * MusicBrainz の Disc ID（https://musicbrainz.org/doc/Disc_ID_Calculation）。
     * 最初と最後の音楽の曲の番号、終わりの位置、99 曲分の始まりの位置（どれも +150）を16進の文字にして SHA-1、
     * それを Base64 にして「+ / =」を「. _ -」に替える
     */
    fun discId(): String? {
        val audio = audioTracks.takeIf { it.isNotEmpty() } ?: return null
        val last = audio.last()
        val sb = StringBuilder()
        sb.append("%02X".format(audio.first().number)).append("%02X".format(last.number))
        sb.append("%08X".format(end(last) + PREGAP))
        for (n in 1..MAX_TRACKS) {
            val t = audio.firstOrNull { it.number == n }
            sb.append("%08X".format(if (t != null) t.lba + PREGAP else 0))
        }
        val sha = MessageDigest.getInstance("SHA-1").digest(sb.toString().toByteArray(Charsets.US_ASCII))
        return Base64.getEncoder().encodeToString(sha).replace('+', '.').replace('/', '_').replace('=', '-')
    }

    /**
     * まだこの CD が入っているか（ドライブのボタンで入れ替えられることがある）。[read] で目次を読み直して比べる。
     * 続けて読めなければ、抜かれた（入れ替えたばかり）とみなす
     */
    fun isStillIn(read: () -> Toc?): Boolean {
        repeat(READ_TRIES) { runCatching(read).getOrNull()?.let { now -> return now == this } }
        return false
    }

    companion object {
        private const val READ_TRIES = 3
        const val SECTOR_BYTES = 2352
        const val SECTORS_PER_SECOND = 75
        const val PREGAP = 150
        const val DATA_GAP = 11400
        private const val MAX_TRACKS = 99
        private const val LEADOUT = 0xAA
        private const val DESCRIPTOR = 8
        private const val DATA_TRACK = 0x04

        /** READ TOC（形式 0、LBA）の答えを読む */
        fun parse(b: ByteArray): Toc? {
            if (b.size < 4) return null
            val len = ((b[0].toInt() and 0xFF) shl 8 or (b[1].toInt() and 0xFF)) + 2
            val tracks = mutableListOf<TocTrack>()
            var leadout: Int? = null
            var i = 4
            while (i + DESCRIPTOR <= minOf(len, b.size)) {
                val control = b[i + 1].toInt() and 0x0F
                val number = b[i + 2].toInt() and 0xFF
                val lba = int32(b, i + 4)
                if (number == LEADOUT) leadout = lba else tracks += TocTrack(number, lba, control and DATA_TRACK == 0)
                i += DESCRIPTOR
            }
            return leadout?.takeIf { tracks.isNotEmpty() }?.let { Toc(tracks.sortedBy { t -> t.number }, it) }
        }

        private fun int32(b: ByteArray, at: Int) =
            (b[at].toInt() and 0xFF shl 24) or (b[at + 1].toInt() and 0xFF shl 16) or
                (b[at + 2].toInt() and 0xFF shl 8) or (b[at + 3].toInt() and 0xFF)
    }
}
