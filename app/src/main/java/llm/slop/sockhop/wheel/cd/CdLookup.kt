// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.content.Context
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.tag.Lookup
import llm.slop.sockhop.wheel.tagger.Api
import llm.slop.sockhop.wheel.tagger.Net
import java.io.File

/**
 * CD の曲名・アルバム名・ジャケットを調べる（MusicBrainz の Disc ID と Cover Art Archive。通信は曲情報の取得と同じ [Net]）。
 * 見つからない・通信できないときは「Track 01」…の名前にする（あとで Get Song Info で直せる）
 */
class CdLookup(ctx: Context) {
    private val net = Net(Lookup.USER_AGENT, File(ctx.cacheDir, "tagger"))
    private val api = Api(net, acoustIdKey = "")

    /** AccurateRip の盤の ID と、曲ごとの載っている値（載っていない・通信できないときは、どの曲も空） */
    suspend fun accurateRip(toc: Toc): Pair<AccurateRip.Ids, List<List<AccurateRip.Entry>>> {
        val ids = AccurateRip.ids(toc)
        val none = List(ids.tracks) { emptyList<AccurateRip.Entry>() }
        return try {
            ids to (net.get(ids.url, cache = false)?.let { AccurateRip.parse(it, ids) } ?: none)
        } catch (e: java.io.IOException) {
            EventLog.log("cd", "accuraterip failed: ${e.message}")
            ids to none
        }
    }

    suspend fun album(toc: Toc): CdAlbum {
        val id = toc.discId() ?: return CdAlbum.unknown(toc, null)
        return try {
            val (releaseId, disc) = api.discReleases(id).firstOrNull() ?: run {
                EventLog.log("cd", "disc $id not in MusicBrainz")
                return CdAlbum.unknown(toc, id)
            }
            val release = api.release(releaseId) ?: return CdAlbum.unknown(toc, id)
            val cover = runCatching { api.cover(release.id, release.releaseGroupId)?.let { Lookup.toJpeg(it) } }.getOrNull()
            EventLog.log("cd", "found ${release.artist} / ${release.title} (disc $disc, cover ${cover != null})")
            CdAlbum(toc, id, release, disc, cover, known = true)
        } catch (e: java.io.IOException) { // 通信の失敗（Net.Failed も）
            EventLog.log("cd", "lookup failed: ${e.message}")
            CdAlbum.unknown(toc, id)
        } catch (e: org.json.JSONException) {
            EventLog.log("cd", "lookup failed: ${e.message}")
            CdAlbum.unknown(toc, id)
        }
    }
}
