// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import llm.slop.sockhop.wheel.tagger.FileNames
import llm.slop.sockhop.wheel.tagger.ReleaseDetail
import llm.slop.sockhop.wheel.tagger.Track
import java.time.LocalDate

/**
 * 入っている CD: 目次と、MusicBrainz で分かった曲名など（分からなければ「Track 01」など）。
 * [release] はタグを書くための形（分からなかったときも同じ形で作る）
 */
class CdAlbum(val toc: Toc, val discId: String?, val release: ReleaseDetail, val disc: Int, val cover: ByteArray?, val known: Boolean) {
    /** この CD の曲（音楽の曲だけ。目次の順） */
    val tracks: List<Track> = toc.audioTracks.map { t ->
        release.tracks.firstOrNull { it.disc == disc && it.number == t.number }
            ?: Track(disc, t.number, unknownTitle(t.number), release.artist, "", (toc.lengthMs(t) / 1000).toInt())
    }

    /** ジャケットだけ [cover] にしたもの */
    fun withCover(cover: ByteArray) = CdAlbum(toc, discId, release, disc, cover, known)

    /** 名前は分かったが、ジャケットがない（「Choose Cover」を出す） */
    val needsCover get() = known && cover == null

    /** カードの中の置き場: Music/アーティスト/アルバム */
    val artistFolder get() = FileNames.clean(release.artist.ifEmpty { UNKNOWN_ARTIST })
    val albumFolder get() = FileNames.clean(release.title.ifEmpty { UNKNOWN_ALBUM })

    /** 曲のファイル名（「01 曲名.flac」） */
    fun fileName(t: Track): String = FileNames.of(t, release.mediumCount, "flac")

    companion object {
        const val UNKNOWN_ARTIST = "Unknown Artist"
        const val UNKNOWN_ALBUM = "Unknown Album"

        fun unknownTitle(n: Int) = "Track %02d".format(n)

        /** MusicBrainz で見つからなかった（通信できなかった）CD: 「Audio CD 2026-12-20」の「Track 01」… */
        fun unknown(toc: Toc, discId: String?, today: LocalDate = LocalDate.now()): CdAlbum {
            val tracks = toc.audioTracks.map { Track(1, it.number, unknownTitle(it.number), "", "", (toc.lengthMs(it) / 1000).toInt()) }
            val r = ReleaseDetail("", "Audio CD $today", UNKNOWN_ARTIST, null, null, null, null, null, tracks)
            return CdAlbum(toc, discId, r, 1, null, known = false)
        }
    }
}
