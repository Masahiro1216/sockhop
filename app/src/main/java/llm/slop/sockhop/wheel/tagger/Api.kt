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

    /** 盤の詳しい情報（曲順つき）。なければ null */
    suspend fun release(id: String): ReleaseDetail? =
        net.get(releaseUrl(id))?.let { MbJson.release(JSONObject(String(it, Charsets.UTF_8))) }

    /** ジャケット（500 px）。盤になければ、同じアルバム（release group）のもの。どちらもなければ null */
    suspend fun cover(releaseId: String, releaseGroupId: String?): ByteArray? =
        net.get(coverUrl("release", releaseId))
            ?: releaseGroupId?.let { net.get(coverUrl("release-group", it)) }

    companion object {
        fun lookupUrl(key: String, fingerprint: String, durationSec: Int) =
            "https://${Net.ACOUSTID}/v2/lookup?client=$key&meta=recordings+releases+releasegroups+tracks+sources" +
                "&duration=$durationSec&fingerprint=$fingerprint&format=json"

        fun releaseUrl(id: String) = "https://${Net.MUSICBRAINZ}/ws/2/release/$id?inc=recordings+artist-credits+release-groups&fmt=json"

        fun coverUrl(kind: String, id: String) = "https://${Net.COVERART}/$kind/$id/front-500"
    }
}
