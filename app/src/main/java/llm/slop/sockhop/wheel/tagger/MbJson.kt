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
 * AcoustID: /v2/lookup?meta=recordings+releases+releasegroups+tracks
 * MusicBrainz: /ws/2/release/{mbid}?inc=recordings+artist-credits+release-groups&fmt=json
 */
object MbJson {
    fun hits(acoustId: JSONObject): List<Hit> {
        val out = mutableListOf<Hit>()
        val results = acoustId.optJSONArray("results") ?: return out
        for (r in results.objects()) {
            val score = r.optDouble("score", 0.0)
            for (rec in (r.optJSONArray("recordings") ?: continue).objects()) {
                val releases = (rec.optJSONArray("releases") ?: JSONArray()).objects().map { rel ->
                    val mediums = rel.optJSONArray("mediums")?.objects().orEmpty()
                    ReleaseRef(
                        id = rel.getString("id"),
                        title = rel.optString("title"),
                        country = rel.optString("country").ifEmpty { null },
                        year = rel.optJSONObject("date")?.optInt("year", 0)?.takeIf { it > 0 },
                        trackCount = rel.optInt("track_count", mediums.sumOf { it.optInt("track_count") }),
                        mediumCount = rel.optInt("medium_count", mediums.size.coerceAtLeast(1)),
                        releaseGroupId = rel.optJSONObject("releasegroup")?.optString("id")?.ifEmpty { null },
                    )
                }
                out += Hit(score, rec.getString("id"), rec.optString("title"), artists(rec.optJSONArray("artists")), releases)
            }
        }
        return out
    }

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
