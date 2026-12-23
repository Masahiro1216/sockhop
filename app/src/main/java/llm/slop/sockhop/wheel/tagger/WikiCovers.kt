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
import java.net.URLEncoder

/**
 * Cover Art Archive にジャケットがないアルバムの、候補を探すための URL の組み立てと答えの読み替え。
 * 英語版 Wikipedia を「アルバム名 アーティスト名」で1回探し、アルバムの記事の先頭の画像を候補にする。
 * 日本語版はジャケットを載せない決まりなので見ない。
 * ジャケットは自由なライセンスの画像ではない（Cover Art Archive のものと同じ）。このアプリには入れず、使う人の端末が取りに行くだけ。
 */
object WikiCovers {
    /** 選ぶ画面に出す数 */
    const val MAX = 4
    private const val SEARCH_LIMIT = 10
    private val ALBUM = Regex("\\b(album|EP|mixtape|soundtrack)\\b.*? by (.+)$", RegexOption.IGNORE_CASE)

    /** 候補1つ: 記事の名前、短い説明（「1994 studio album by Mr. Children」）、縮めた画像の URL */
    class Cover(val title: String, val about: String, val url: String)

    fun searchUrl(album: String, artist: String) = "https://${WikiPhotos.EN_WIKI}/w/api.php?action=query&generator=search&gsrsearch=" +
        URLEncoder.encode("$album $artist", "UTF-8").replace("+", "%20") +
        "&gsrlimit=$SEARCH_LIMIT&prop=pageimages%7Cdescription&piprop=thumbnail&pithumbsize=${WikiPhotos.THUMB_PX}&pilicense=any&format=json"

    /** 探した答えから、[artist] のアルバムの記事で画像のあるもの（探した順） */
    fun covers(o: JSONObject, artist: String): List<Cover> {
        val pages = o.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        return pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }.sortedBy { it.optInt("index") }.mapNotNull { p ->
            val about = p.optString("description")
            val by = ALBUM.find(about)?.groupValues?.get(2) ?: return@mapNotNull null
            val url = p.optJSONObject("thumbnail")?.optString("source")?.substringBefore('?')?.takeIf(String::isNotEmpty)
            if (url == null || !sameArtist(by, artist)) null else Cover(p.optString("title"), about, url)
        }.take(MAX).toList()
    }

    /** 名前の書き方の違い（「Mr.Children」と「Mr. Children」）は同じとみなす。英字のない名前は比べられないので通す（人が選ぶ） */
    private fun sameArtist(by: String, artist: String): Boolean {
        val a = key(artist)
        val b = key(by)
        return a.none { it in 'a'..'z' } || a in b || b in a
    }

    private fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
}
