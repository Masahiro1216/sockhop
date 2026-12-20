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

/**
 * AcoustID と MusicBrainz の JSON を、判断に使う形（Model.kt）に読み替える。
 * AcoustID: /v2/lookup?meta=recordings+releases+releasegroups+tracks+sources
 * MusicBrainz: /ws/2/release/{mbid}?inc=recordings+artist-credits+release-groups&fmt=json
 */
object MbJson {
    fun hits(acoustId: JSONObject): List<Hit> {
        val out = mutableListOf<Hit>()
        val results = acoustId.optJSONArray("results") ?: return out
        for (r in results.objects()) {
            val score = r.optDouble("score", 0.0)
            val recs = r.optJSONArray("recordings")?.objects() ?: continue
            // 1つの指紋の塊に付いた録音は、全部同じ一致度で返る。誤って付けられた別の曲も混ざるので、
            // 登録された回数（meta=sources）が塊の中で一番多い録音に比べて少ないほど、一致度を下げる（最大で半分）
            val most = recs.maxOfOrNull { it.optInt("sources", 0) } ?: 0
            for (rec in recs) {
                val support = if (most > 0) rec.optInt("sources", 0).toDouble() / most else 1.0
                // meta に releasegroups を付けると、盤はアルバム（release group）の中に入って返る。付けなければ録音の直下
                val grouped = rec.optJSONArray("releasegroups")?.objects().orEmpty().flatMap { rg ->
                    rg.optJSONArray("releases")?.objects().orEmpty().map { releaseRef(it, rg.optString("id").ifEmpty { null }) }
                }
                val direct = rec.optJSONArray("releases")?.objects().orEmpty().map {
                    releaseRef(it, it.optJSONObject("releasegroup")?.optString("id")?.ifEmpty { null })
                }
                val weighted = score * (1 - SOURCE_WEIGHT + SOURCE_WEIGHT * support)
                out += Hit(weighted, rec.getString("id"), rec.optString("title"), artists(rec.optJSONArray("artists")), grouped + direct)
            }
        }
        return out
    }

    /** 登録の回数が一致度に効く割合（回数が一番多い録音は 1 倍、ほとんどない録音は 1 - これ） */
    private const val SOURCE_WEIGHT = 0.5

    private fun releaseRef(rel: JSONObject, groupId: String?): ReleaseRef {
        val mediums = rel.optJSONArray("mediums")?.objects().orEmpty()
        return ReleaseRef(
            id = rel.getString("id"),
            title = rel.optString("title"),
            country = rel.optString("country").ifEmpty { null },
            year = rel.optJSONObject("date")?.optInt("year", 0)?.takeIf { it > 0 },
            trackCount = rel.optInt("track_count", mediums.sumOf { it.optInt("track_count") }),
            mediumCount = rel.optInt("medium_count", mediums.size.coerceAtLeast(1)),
            releaseGroupId = groupId,
        )
    }

    /**
     * Disc ID で引いた答え（/ws/2/discid）から、その CD が入っている盤と、盤の中の何枚目か。
     * 日本盤を先に（ほかは答えの順）
     */
    fun discReleases(mb: JSONObject, discId: String): List<Pair<String, Int>> =
        (mb.optJSONArray("releases") ?: JSONArray()).objects().mapNotNull { r ->
            val medium = (r.optJSONArray("media") ?: JSONArray()).objects().firstOrNull { m ->
                (m.optJSONArray("discs") ?: JSONArray()).objects().any { it.optString("id") == discId }
            } ?: return@mapNotNull null
            Triple(r.optString("id"), medium.optInt("position", 1), r.optString("country") == "JP")
        }.filter { it.first.isNotEmpty() }.sortedByDescending { it.third }.map { it.first to it.second }

    fun release(mb: JSONObject): ReleaseDetail {
        val tracks = mutableListOf<Track>()
        for (m in (mb.optJSONArray("media") ?: JSONArray()).objects()) {
            val disc = m.optInt("position", 1)
            for (t in (m.optJSONArray("tracks") ?: continue).objects()) {
                val rec = t.optJSONObject("recording")
                tracks += Track(
                    disc = disc,
                    number = t.optInt("position", 0),
                    title = t.optString("title").ifEmpty { rec?.optString("title").orEmpty() },
                    artist = credit(t.optJSONArray("artist-credit") ?: rec?.optJSONArray("artist-credit")),
                    recordingId = rec?.optString("id").orEmpty(),
                    lengthSec = (if (t.isNull("length")) null else t.optLong("length", -1).takeIf { it >= 0 })?.let { ((it + 500) / 1000).toInt() },
                )
            }
        }
        val tr = mb.optJSONObject("text-representation")
        return ReleaseDetail(
            id = mb.getString("id"),
            title = mb.optString("title"),
            artist = credit(mb.optJSONArray("artist-credit")),
            year = mb.optString("date").take(4).toIntOrNull(),
            country = mb.optString("country").ifEmpty { null },
            script = tr?.optString("script")?.ifEmpty { null },
            language = tr?.optString("language")?.ifEmpty { null },
            releaseGroupId = mb.optJSONObject("release-group")?.optString("id")?.ifEmpty { null },
            tracks = tracks,
        )
    }

    /** MusicBrainz の artist-credit を「A feat. B」のような1つの名前にする */
    private fun credit(a: JSONArray?): String =
        a?.objects()?.joinToString("") { it.optString("name") + it.optString("joinphrase") }.orEmpty()

    private fun artists(a: JSONArray?): String =
        a?.objects()?.joinToString("") { it.optString("name") + it.optString("joinphrase") }.orEmpty()

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
}
