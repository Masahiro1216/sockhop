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
package llm.slop.sockhop.wheel.tag

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.wheel.CardFolder
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.WheelLibrary
import llm.slop.sockhop.wheel.cd.CdFiles
import llm.slop.sockhop.wheel.tagger.Net
import llm.slop.sockhop.wheel.tagger.WikiPhotos
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * アーティストの写真の候補を集め（[WikiPhotos]）、選んだものをカードのアーティストのフォルダに artist.jpg として置く。
 * 撮った人とライセンスは Music/.wheelplayer/artist-photos.tsv に1行ずつ残す。長押しの「Choose Photo」で使う。
 */
class ArtistPhotoFetch(private val ctx: Context) {
    private val net = Net(Lookup.USER_AGENT, File(ctx.cacheDir, "tagger"))

    /** 候補1つ: 出どころ、そのアーティストの説明（同じ名前の人を見分ける）、画像の詳しいこと、縮めた画像 */
    class Found(val source: WikiPhotos.Source, val about: String, val image: WikiPhotos.Image, val bytes: ByteArray)

    private suspend fun json(url: String): JSONObject? = net.get(url)?.let { JSONObject(String(it, Charsets.UTF_8)) }

    /** [name] の写真の候補（見つからなければ空）。通信できなければ [Net.Failed] */
    suspend fun find(name: String): List<Found> {
        val ids = listOf("en", "ja").flatMap { json(WikiPhotos.searchUrl(name, it))?.let(WikiPhotos::searchIds).orEmpty() }
            .distinct().take(MAX_IDS)
        if (ids.isEmpty()) return emptyList()
        val entities = json(WikiPhotos.entitiesUrl(ids))
        val unique = ids.mapNotNull { q -> entities?.let { WikiPhotos.entity(it, q) } }.filter { it.musician }
            .take(WikiPhotos.MAX_ARTISTS).flatMap { wantedFor(it) }.distinctBy { WikiPhotos.norm(it.file) }
        if (unique.isEmpty()) return emptyList()
        val infos = json(WikiPhotos.imageInfoUrl(unique.map { it.file }))?.let(WikiPhotos::images).orEmpty()
        val found = unique.mapNotNull { w ->
            val info = infos[WikiPhotos.norm(w.file)] ?: return@mapNotNull null
            net.get(info.thumbUrl)?.let { Found(w.source, w.about, info, it) }
        }
        EventLog.log("photo", "$name: ${found.size} candidates")
        return found
    }

    /** 欲しい画像: 出どころ・アーティストの説明・画像の名前 */
    private class Wanted(val source: WikiPhotos.Source, val about: String, val file: String)

    /** アーティスト1人から: 日本語版・英語版の記事の画像、代表の画像とロゴ */
    private suspend fun wantedFor(e: WikiPhotos.Entity): List<Wanted> {
        val articles = ARTICLES.mapNotNull { (host, source) ->
            e.wikiTitles[host]?.let { title -> json(WikiPhotos.pageImageUrl(host, title))?.let(WikiPhotos::pageImage) }
                ?.let { Wanted(source, e.about, it) }
        }
        return articles + e.images.map { (source, file) -> Wanted(source, e.about, file) }
    }

    /** [found] を [dirId]（アーティストのフォルダ）に artist.jpg として置き、撮った人とライセンスを残す */
    suspend fun save(artist: String, dirId: String, found: Found) = withContext(Dispatchers.IO) {
        val tmp = File(ctx.cacheDir, "artist-photo.jpg")
        try {
            val ok = tmp.outputStream().use { out -> jpeg(found.bytes).compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out) }
            if (!ok) throw IOException("can't encode")
            CdFiles(ctx).put(dirId, NAME, tmp)
        } finally {
            tmp.delete()
        }
        val tree = WheelLibrary.tree(ctx) ?: return@withContext
        runCatching {
            val card = CardFolder(ctx, tree)
            val line = listOf(artist, dirId, found.image.file, found.image.license, found.image.author, found.image.page)
                .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
            card.write(CREDITS, credits(card.read(CREDITS), dirId, line), "text/tab-separated-values")
        }.onFailure { EventLog.log("photo", "can't write credits: ${it.message}") }
        EventLog.log("photo", "$artist: saved ${found.image.file} (${found.image.license})")
    }

    /** 画像を JPEG にできる形に（透明なところ（ロゴ）は白に） */
    private fun jpeg(bytes: ByteArray): Bitmap {
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("not an image")
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(src, 0f, 0f, null) }
        return out
    }

    companion object {
        const val NAME = "artist.jpg"
        const val CREDITS = "artist-photos.tsv"
        private const val JPEG_QUALITY = 90
        /** 確かめる項目の数（英語と日本語で探した分を合わせて） */
        private const val MAX_IDS = 12
        private val ARTICLES = listOf(WikiPhotos.JA_WIKI to WikiPhotos.Source.JA_WIKIPEDIA,
            WikiPhotos.EN_WIKI to WikiPhotos.Source.EN_WIKIPEDIA)
        private const val HEADER = "artist\tfolder\tfile\tlicense\tauthor\tpage"

        /** 写真の記録を書き換える: 同じフォルダの行は新しい行に置き換え、ほかの行は残す */
        internal fun credits(old: String?, dirId: String, line: String): String {
            val rows = old?.lines()?.drop(1)?.filter { it.isNotBlank() && it.split('\t').getOrNull(1) != dirId }.orEmpty()
            return (listOf(HEADER) + rows + line).joinToString("\n") + "\n"
        }
    }
}
