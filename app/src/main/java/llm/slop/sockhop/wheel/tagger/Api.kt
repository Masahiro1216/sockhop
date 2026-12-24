/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation; either version 2 of the License, or (at your option)
 * any later version.
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel.tagger

import org.json.JSONArray
import org.json.JSONObject

/** AcoustID・MusicBrainz・Cover Art Archive に聞く（URL の組み立てと答えの読み替え） */
class Api(private val net: Net, private val acoustIdKey: String) {
    /** 指紋から録音の候補 */
    suspend fun lookup(fingerprint: String, durationSec: Int): List<Hit> {
        val body = net.get(lookupUrl(acoustIdKey, fingerprint, durationSec)) ?: return emptyList()
        val o = JSONObject(String(body, Charsets.UTF_8))
        if (o.optString("status") != "ok") throw Net.Failed("AcoustID: " + (o.optJSONObject("error")?.optString("message") ?: "error"))
        return MbJson.hits(o)
    }

    /** CD の Disc ID から、その CD が入っている盤（盤の id と、何枚目か）。見つからなければ空 */
    suspend fun discReleases(discId: String): List<Pair<String, Int>> =
        net.get(discIdUrl(discId))?.let { MbJson.discReleases(JSONObject(String(it, Charsets.UTF_8)), discId) }.orEmpty()

    /** 盤の詳しい情報（曲順つき）。なければ null */
    suspend fun release(id: String): ReleaseDetail? =
        net.get(releaseUrl(id))?.let { MbJson.release(JSONObject(String(it, Charsets.UTF_8))) }

    /** ジャケット（500 px）。盤になければ、同じアルバム（release group）のもの。どちらもなければ null */
    suspend fun cover(releaseId: String, releaseGroupId: String?): ByteArray? =
        net.get(coverUrl("release", releaseId))
            ?: releaseGroupId?.let { net.get(coverUrl("release-group", it)) }

    /**
     * 歌詞（[Lrclib]）。まず曲名・アーティスト・アルバム・長さで聞き、なければ探し直す。なければ null。
     * この曲だけの失敗（400 など・読めない答え）も null。サーバーに届かない・混んだままのときは [Net.Failed]
     */
    suspend fun lyrics(t: Track, album: String): Lrclib.Found? = try {
        net.get(Lrclib.getUrl(t, album))?.let { Lrclib.fromGet(JSONObject(String(it, Charsets.UTF_8))) }
            ?: net.get(Lrclib.searchUrl(t))?.let { Lrclib.pick(JSONArray(String(it, Charsets.UTF_8)), t, album) }
    } catch (e: Net.Failed) {
        if (e.outage) throw e
        android.util.Log.w("WheelTag", "lyrics ${t.title}: ${e.message}")
        null
    } catch (e: org.json.JSONException) {
        android.util.Log.w("WheelTag", "lyrics ${t.title}: $e")
        null
    }

    /**
     * [tracks] の歌詞を順に聞き、見つかった曲だけ [found] に（何番目か, 歌詞）で渡す。[progress] は聞く前の（何番目か）。
     * サーバーに届かなくなったら、残りの曲は聞かずにその失敗を返す。最後まで聞けたら null（1曲ごとに [Net.RETRIES] 回ずつ待つと、アルバム1枚で30分を超えるため）
     */
    suspend fun lyricsOfAll(
        tracks: List<Track>, album: String, progress: (Int) -> Unit, found: suspend (Int, Lrclib.Found) -> Unit,
    ): Net.Failed? {
        tracks.forEachIndexed { k, t ->
            progress(k)
            val f = try {
                lyrics(t, album)
            } catch (e: Net.Failed) {
                return e
            }
            if (f != null) found(k, f)
        }
        return null
    }

    companion object {
        fun lookupUrl(key: String, fingerprint: String, durationSec: Int) =
            "https://${Net.ACOUSTID}/v2/lookup?client=$key&meta=recordings+releases+releasegroups+tracks+sources" +
                "&duration=$durationSec&fingerprint=$fingerprint&format=json"

        fun releaseUrl(id: String) = "https://${Net.MUSICBRAINZ}/ws/2/release/$id?inc=recordings+artist-credits+release-groups&fmt=json"

        fun discIdUrl(id: String) = "https://${Net.MUSICBRAINZ}/ws/2/discid/$id?cdstubs=no&fmt=json"
        fun coverUrl(kind: String, id: String) = "https://${Net.COVERART}/$kind/$id/front-500"
    }
}
