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
     * 通信の失敗も null（歌詞が取れなくても、曲の情報とジャケットは書けるように）
     */
    suspend fun lyrics(t: Track, album: String): Lrclib.Found? = try {
        net.get(Lrclib.getUrl(t, album))?.let { Lrclib.fromGet(JSONObject(String(it, Charsets.UTF_8))) }
            ?: net.get(Lrclib.searchUrl(t))?.let { Lrclib.pick(JSONArray(String(it, Charsets.UTF_8)), t, album) }
    } catch (e: Net.Failed) {
        android.util.Log.w("WheelTag", "lyrics ${t.title}: ${e.message}")
        null
    } catch (e: org.json.JSONException) {
        android.util.Log.w("WheelTag", "lyrics ${t.title}: $e")
        null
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
