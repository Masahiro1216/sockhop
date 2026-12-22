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
 * アーティストの写真の候補（「Choose Photo」）を探すための、URL の組み立てと答えの読み替え。
 * 名前で Wikidata の音楽のアーティストを探し → 日本語版・英語版 Wikipedia の記事の先頭の画像、
 * Wikidata の代表の画像とロゴ。画像は Wikimedia Commons にあるもの（自由に使えるライセンス）だけ。
 * フェアユースの画像（Wikipedia にだけ置かれたもの）は、Wikipedia には自由なものだけを聞き、Commons にないものは落とす。
 */
object WikiPhotos {
    const val WIKIDATA = "www.wikidata.org"
    const val JA_WIKI = "ja.wikipedia.org"
    const val EN_WIKI = "en.wikipedia.org"
    const val COMMONS = "commons.wikimedia.org"
    /** 縮めた画像の置き場 */
    val IMAGE_HOSTS = setOf("upload.wikimedia.org", "thumb.wikimedia.org")
    /** 候補の画像の幅 */
    const val THUMB_PX = 500
    /** 使う人数（同じ名前の人を、選ぶ画面で見分けられるように2人まで） */
    const val MAX_ARTISTS = 2
    /** 名前で探す件数（言語ごと） */
    private const val SEARCH_LIMIT = 7

    /** Wikidata の項目から取れたもの: 説明、記事名、画像の名前（Commons の File: を除いた名前）とその出どころ、音楽のアーティストか */
    class Entity(val about: String, val wikiTitles: Map<String, String>, val images: List<Pair<Source, String>>, val musician: Boolean)

    /** 画像の出どころ（画面に出す） */
    enum class Source(val label: String) {
        JA_WIKIPEDIA("Japanese Wikipedia"), EN_WIKIPEDIA("English Wikipedia"), WIKIDATA("Wikidata"), LOGO("Wikidata logo")
    }

    /** Commons の画像の詳しいこと: 縮めた画像の URL、ライセンス、撮った人（文字だけ） */
    class Image(val file: String, val thumbUrl: String, val license: String, val author: String, val page: String)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /**
     * 名前で Wikidata の項目を探す（英語と日本語の名前で）。2026-12-22: 初めは MusicBrainz の検索を使ったが、
     * 混んでいると半分ほど 503 になり、候補が出なかった
     */
    fun searchUrl(name: String, lang: String) = "https://$WIKIDATA/w/api.php?action=wbsearchentities&search=" + enc(name) +
        "&language=$lang&type=item&limit=$SEARCH_LIMIT&format=json"

    fun entitiesUrl(ids: List<String>) = "https://$WIKIDATA/w/api.php?action=wbgetentities&ids=" + ids.joinToString("%7C") +
        "&props=claims%7Csitelinks%7Cdescriptions&languages=ja%7Cen&sitefilter=jawiki%7Cenwiki&format=json"

    fun pageImageUrl(host: String, title: String) = "https://$host/w/api.php?action=query&titles=" + enc(title) +
        "&prop=pageimages&piprop=name&pilicense=free&redirects=1&format=json"

    fun imageInfoUrl(files: List<String>) = "https://$COMMONS/w/api.php?action=query&titles=" +
        enc(files.joinToString("|") { "File:$it" }) +
        "&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=$THUMB_PX" +
        "&iiextmetadatafilter=LicenseShortName%7CArtist&format=json"

    /** 探した答えの項目（Q…）の並び */
    fun searchIds(o: JSONObject): List<String> {
        val a = o.optJSONArray("search") ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id")?.takeIf { q -> q.startsWith("Q") } }
    }

    /**
     * Wikidata の項目: 説明（日本語、なければ英語）、日本語版・英語版の記事名、代表の画像（P18）とロゴ（P154）。
     * 音楽のアーティストか = MusicBrainz のアーティストの ID（P434）があるか
     */
    fun entity(o: JSONObject, q: String): Entity? {
        val e = o.optJSONObject("entities")?.optJSONObject(q) ?: return null
        val d = e.optJSONObject("descriptions")
        val about = listOf("ja", "en").firstNotNullOfOrNull { d?.optJSONObject(it)?.optString("value")?.takeIf(String::isNotEmpty) }.orEmpty()
        val links = e.optJSONObject("sitelinks")
        val titles = listOf("jawiki" to JA_WIKI, "enwiki" to EN_WIKI).mapNotNull { (site, host) ->
            links?.optJSONObject(site)?.optString("title")?.takeIf(String::isNotEmpty)?.let { host to it }
        }.toMap()
        val claims = e.optJSONObject("claims")
        fun first(p: String): String? = claims?.optJSONArray(p)?.optJSONObject(0)?.optJSONObject("mainsnak")
            ?.optJSONObject("datavalue")?.optString("value")?.takeIf(String::isNotEmpty)
        val images = listOfNotNull(first("P18")?.let { Source.WIKIDATA to it }, first("P154")?.let { Source.LOGO to it })
        return Entity(about, titles, images, claims?.has("P434") == true)
    }

    /** 記事の先頭の画像（自由なものだけ聞いている）。なければ null */
    fun pageImage(o: JSONObject): String? {
        val pages = o.optJSONObject("query")?.optJSONObject("pages") ?: return null
        return pages.keys().asSequence().firstNotNullOfOrNull { pages.optJSONObject(it)?.optString("pageimage")?.takeIf(String::isNotEmpty) }
    }

    /** Commons の画像の詳しいこと（Commons にないもの＝Wikipedia にだけ置かれた画像は入らない） */
    fun images(o: JSONObject): Map<String, Image> {
        val pages = o.optJSONObject("query")?.optJSONObject("pages") ?: return emptyMap()
        return pages.keys().asSequence().mapNotNull { pages.optJSONObject(it) }.mapNotNull { p ->
            val info = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: return@mapNotNull null
            val thumb = info.optString("thumburl").takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val meta = info.optJSONObject("extmetadata")
            fun meta(k: String) = meta?.optJSONObject(k)?.optString("value").orEmpty()
            val file = p.optString("title").removePrefix("File:")
            Image(file, thumb, meta("LicenseShortName"), plain(meta("Artist")), info.optString("descriptionurl"))
        }.associateBy { norm(it.file) }
    }

    /** 画像の名前を比べる形に（空白と _ は同じ、先頭は大文字） */
    fun norm(file: String) = file.replace('_', ' ').trim().replaceFirstChar { it.uppercaseChar() }

    /** HTML の文字だけ（撮った人の欄はリンクのタグや、見えない（display: none）重複を含む） */
    fun plain(html: String) = html.replace(Regex("<span[^>]*display:\\s*none[^>]*>.*?</span>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<[^>]*>"), "").replace("&amp;", "&").replace("&quot;", "\"")
        .replace("&#039;", "'").replace(Regex("\\s+"), " ").trim()
}
