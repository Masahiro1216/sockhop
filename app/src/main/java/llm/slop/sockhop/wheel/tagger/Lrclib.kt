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

import java.net.URLEncoder
import java.text.Normalizer
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/**
 * 歌詞を LRCLIB（https://lrclib.net、無料・API キーなし）から取る。
 * 曲が特定できたあと（MusicBrainz の曲名・アーティスト・アルバム・長さ）に使う。
 * 1. /api/get に4つを渡す（LRCLIB 側で長さ ±2 秒まで合わせてくれる）
 * 2. なければ /api/search で探し直し、[pick] で選ぶ
 * 時刻つきの歌詞は .lrc、時刻のない歌詞は .txt にする。インスト曲は取らない。
 * 通信と間隔の管理は呼ぶ側（待ち行列）。ここは URL と選び方だけ（JVM でテストする）。
 */
object Lrclib {
    const val HOST = "lrclib.net"
    /** 探し直しで、曲の長さがこれ（秒）より違うものは選ばない */
    const val MAX_DURATION_DIFF = 3.0

    class Found(val synced: Boolean, val text: String) {
        /** 保存するときの拡張子（曲と同じ名前で横に置く） */
        val ext get() = if (synced) ".lrc" else ".txt"
    }

    fun getUrl(t: Track, album: String): String =
        "https://$HOST/api/get?" + query(
            "track_name" to t.title, "artist_name" to t.artist, "album_name" to album,
            "duration" to (t.lengthSec?.toString() ?: ""))

    fun searchUrl(t: Track): String =
        "https://$HOST/api/search?" + query("track_name" to t.title, "artist_name" to t.artist)

    /** /api/get の答え（1件）から歌詞を取り出す。インスト曲・歌詞なしは null */
    fun fromGet(o: JSONObject): Found? {
        if (o.optBoolean("instrumental")) return null
        o.str("syncedLyrics")?.let { return Found(true, it) }
        return o.str("plainLyrics")?.let { Found(false, it) }
    }

    /**
     * /api/search の答えから1件選ぶ。長さが [MAX_DURATION_DIFF] 秒以内で、曲名とアーティストが合うもの。
     * その中で: 時刻つき > アルバム名が合う > 長さが近い の順。
     */
    fun pick(results: JSONArray, t: Track, album: String): Found? {
        val want = t.lengthSec?.toDouble()
        val candidates = (0 until results.length()).mapNotNull { results.optJSONObject(it) }.filter { o ->
            !o.optBoolean("instrumental") &&
                same(o.optString("trackName"), t.title) &&
                artistMatches(o.optString("artistName"), t.artist) &&
                (want == null || abs(o.optDouble("duration", -100.0) - want) <= MAX_DURATION_DIFF) &&
                (o.str("syncedLyrics") != null || o.str("plainLyrics") != null)
        }
        val best = candidates.minWithOrNull(
            compareByDescending<JSONObject> { it.str("syncedLyrics") != null }
                .thenByDescending { same(it.optString("albumName"), album) }
                .thenBy { if (want == null) 0.0 else abs(it.optDouble("duration") - want) }
                .thenBy { it.optLong("id") }) ?: return null
        return fromGet(best)
    }

    /** 大文字小文字・全角半角・前後の空白の違いは同じとみなす */
    internal fun norm(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).trim().lowercase()
    private fun same(a: String, b: String) = norm(a) == norm(b)
    /** 「YOASOBI, Ayase」のように連名でも、求めるアーティストが入っていればよい */
    private fun artistMatches(got: String, want: String) =
        norm(got) == norm(want) || norm(got).split(",", "&", " feat. ", " x ", "、").map { it.trim() }.contains(norm(want))

    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).takeIf { it.isNotBlank() }

    private fun query(vararg kv: Pair<String, String>) =
        kv.filter { it.second.isNotEmpty() }.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8").replace("+", "%20") }
}
