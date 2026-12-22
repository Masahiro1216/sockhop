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
package llm.slop.sockhop.wheel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.media3.common.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import llm.slop.sockhop.plugins.Lrc
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.ui.TagReader
import java.io.File

/**
 * 端末のメモリ（nubia S2 は約6 GB）を使って、待たせないための置き場。
 * - ジャケット（再生画面などの大きい絵）: アルバムごとに覚える。背景の色も一緒に。次と前の曲の分は先に読んでおく
 * - ジャケットの小さい絵（一覧のタイル）: 全部のアルバムの分を、曲を読み込んだあと裏で作って覚える。本体にも保存して、
 *   電源を入れ直したあとも microSD を読まずに出す
 * - 歌詞: 曲ごとに覚える（先に読んでおく）
 * - 次の曲のファイル: 先に一度読んで、端末のメモリ（ページキャッシュ）に乗せておく
 *
 * 絵は「画面用のメモリ」（HARDWARE の Bitmap）に置く。アプリの Java ヒープ（上限 512 MB）には数えられないので、
 * 数百枚でも上限に当たらない。使う量は端末のメモリの 1/6（最大 1 GB）まで。端末が苦しいと言ったら手放す。
 */
object ArtStore {
    /** 大きい絵と、再生画面の背景の色（上と下） */
    class Full(val image: ImageBitmap, val top: Color, val bottom: Color)

    /** 使ってよい量: 端末のメモリの 1/6（64 MB〜1 GB）。大きい絵と小さい絵で半分ずつ（少し余らせる） */
    internal fun budgets(totalMem: Long): Pair<Int, Int> {
        val total = (totalMem / 6).coerceIn(64L shl 20, 1L shl 30)
        val each = (total * 45 / 100).toInt()
        return each to each
    }

    /** 大きい絵の長い辺（画面の幅 1080 px まで） */
    internal const val FULL_PX = 1080
    /** 小さい絵の長い辺（タイルは幅 300 px ほど。くっきり見えるように少し大きめ） */
    internal const val THUMB_PX = 480
    /** 次の曲のファイルを先に読む上限（長いライブ録音などで読みすぎないように） */
    private const val WARM_MAX = 256L shl 20

    private fun bytesOf(i: ImageBitmap) = i.width * i.height * 4
    @Volatile private var full = fullCache(16 shl 20)
    @Volatile private var thumbs = thumbCache(16 shl 20)
    private val lyrics = Memo<Lrc.Lyrics?>(64)

    private fun fullCache(max: Int) = object : android.util.LruCache<String, Full>(max) {
        override fun sizeOf(key: String, value: Full) = bytesOf(value.image)
    }
    private fun thumbCache(max: Int) = object : android.util.LruCache<String, ImageBitmap>(max) {
        override fun sizeOf(key: String, value: ImageBitmap) = bytesOf(value)
    }

    /** 端末のメモリの量に合わせて、置き場の大きさを決める（画面を作る前に1回） */
    fun init(ctx: Context) {
        val mi = android.app.ActivityManager.MemoryInfo()
        ctx.getSystemService(android.app.ActivityManager::class.java)?.getMemoryInfo(mi)
        val (f, t) = budgets(mi.totalMem)
        if (full.maxSize() != f) full = fullCache(f)
        if (thumbs.maxSize() != t) thumbs = thumbCache(t)
    }

    /** 端末のメモリが足りない: 大きい絵は手放す（小さい絵は本体から読み直せるが、一覧の見た目のため残す）。ひどければ全部 */
    fun trim(critical: Boolean) {
        full.evictAll()
        if (critical) thumbs.evictAll()
    }

    // ---------- アルバムの見分け ----------

    @Volatile private var keys: Pair<Any, Map<String, String>>? = null

    /** 曲の id から、その曲のアルバム（タイルと同じ: アルバム名のタグがあればアルバム、なければフォルダ） */
    fun albumOf(trackId: String): String {
        val src = llm.slop.sockhop.ui.db.TagDb.tracks
        val m = keys?.takeIf { it.first === src }?.second
            ?: Catalog.rows(null).associate { it.id to Catalog.tileOf(it).id }.also { keys = src to it }
        return m[trackId] ?: "track:$trackId"
    }

    // ---------- 大きい絵 ----------

    fun cachedFull(trackId: String): Full? = full.get(albumOf(trackId))

    /**
     * 曲のジャケット（アルバムで覚えたもの、なければ読む）。曲に絵がなければ、アルバムのタイルの絵
     * （一覧に絵が出ているのに、アルバムの画面・下の帯では出ない、を避ける。2026-12-16）。どちらもなければ null
     */
    /**
     * 曲の絵、なければアルバムのタイルの絵（曲の絵があればタイルは読まない）。
     * 2026-12-16: 一覧には絵が出るのに、アルバムの画面・再生中・下の帯では ♪ になるアルバムがあった
     */
    internal inline fun <T> songOrTile(song: () -> T?, tile: () -> T?): T? = song() ?: tile()

    suspend fun full(ctx: Context, item: MediaItem): Full? {
        val key = albumOf(item.mediaId)
        full.get(key)?.let { return it }
        val read = songOrTile(
            { runCatching { TagReader.read(ctx, item, withArt = true).art }.getOrNull() },
            { thumb(ctx, key)?.let(::software) },
        ) ?: return null
        val made = withContext(Dispatchers.Default) {
            val small = shrink(read, FULL_PX)
            val (top, bottom) = backgroundOf(small)
            Full(hardware(small), top, bottom)
        }
        full.put(key, made)
        return made
    }

    // ---------- 小さい絵 ----------

    fun cachedThumb(albumId: String): ImageBitmap? = thumbs.get(albumId)

    /** アルバムのタイルの絵: 覚えたもの → 本体に保存したもの → 曲から読む（読んだら本体にも保存） */
    suspend fun thumb(ctx: Context, albumId: String): ImageBitmap? {
        val made = thumbs.get(albumId) ?: thumbFromDisk(ctx, albumId) ?: thumbFromSong(ctx, albumId) ?: return null
        thumbs.put(albumId, made)
        return made
    }

    private suspend fun thumbFromDisk(ctx: Context, albumId: String): ImageBitmap? = withContext(Dispatchers.IO) {
        val file = thumbFile(ctx, albumId)
        if (!file.exists()) null
        else runCatching {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.HARDWARE })
                ?.asImageBitmap()
        }.getOrNull()
    }

    /** アルバムの最初の曲からジャケットを読んで縮め、本体に保存する */
    private suspend fun thumbFromSong(ctx: Context, albumId: String): ImageBitmap? {
        val tree = WheelLibrary.tree(ctx) ?: return null
        val row = Catalog.tileTracks(Catalog.rows(null), albumId).firstOrNull() ?: return null
        val item = MusicTree.item(tree, Doc(row.id, row.name, isDir = false), Doc(row.dirId, row.dirName, isDir = true))
        val read = runCatching { TagReader.read(ctx, item, withArt = true).art }.getOrNull() ?: return null
        val small = withContext(Dispatchers.Default) { shrink(read, THUMB_PX) }
        val file = thumbFile(ctx, albumId)
        withContext(Dispatchers.IO) {
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.path + ".tmp")
                tmp.outputStream().use { small.asAndroidBitmap().compress(Bitmap.CompressFormat.JPEG, 90, it) }
                tmp.renameTo(file)
            }
        }
        return hardware(small)
    }

    /**
     * 全部のアルバムの小さい絵を作って覚える（曲を読み込んだあと、裏で1回）。もうないアルバムの保存は消す。
     * 呼んだ側が止めたら（画面が閉じた・曲が入れ替わった）そこでやめる
     */
    suspend fun warmThumbs(ctx: Context, rows: List<Catalog.Row>) {
        val ids = rows.map { Catalog.tileOf(it).id }.distinct()
        for (id in ids) {
            if (!currentCoroutineContext().isActive) return
            if (thumbs.get(id) == null) thumb(ctx, id)
        }
        val keep = ids.map { thumbFile(ctx, it).name }.toSet()
        withContext(Dispatchers.IO) {
            File(ctx.filesDir, THUMB_DIR).listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
        }
        EventLog.log("memory", "album art ready: ${ids.size} albums, ${thumbs.size() shr 20} MB")
    }

    // ---------- アーティストの写真 ----------

    /** アーティストのフォルダに置く写真の名前（大文字・小文字は問わない） */
    internal val PHOTO_NAMES = listOf("artist.jpg", "artist.jpeg", "artist.png")
    /** 写真がなかったフォルダの並び（同じ画面で何度も探さない。プレーヤーを開き直すと探し直す） */
    private val noPhoto = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun photoKey(dirs: List<String>) = "photo:" + dirs.joinToString("|")

    /** 写真を置き換えたら増える（一覧の丸い絵を読み直す） */
    val photoRevision = androidx.compose.runtime.mutableIntStateOf(0)

    /** [dirs] の写真を忘れる（「Choose Photo」で置き換えたあと） */
    fun forgetPhoto(dirs: List<String>) {
        val key = photoKey(dirs)
        thumbs.remove(key)
        noPhoto -= key
        photoRevision.intValue++
    }

    /** 覚えている写真、写真がないと分かっていればジャケット、どちらもまだなら null */
    fun cachedPhotoOr(dirs: List<String>, albumId: String): ImageBitmap? {
        val key = photoKey(dirs)
        return thumbs.get(key) ?: if (dirs.isEmpty() || key in noPhoto) thumbs.get(albumId) else null
    }

    /** [dirs] の順に artist.jpg を探して、小さい絵にする（本体には保存しない。差し替えたら開き直すと出る） */
    suspend fun artistPhoto(ctx: Context, dirs: List<String>): ImageBitmap? {
        val key = photoKey(dirs)
        val tree = WheelLibrary.tree(ctx)
        if (dirs.isEmpty() || key in noPhoto || tree == null) return thumbs.get(key)
        val made = thumbs.get(key) ?: withContext(Dispatchers.IO) {
            dirs.firstNotNullOfOrNull { dir -> runCatching { photoIn(ctx, tree, dir) }.getOrNull() }
        }
        if (made == null) noPhoto += key else thumbs.put(key, made)
        return made
    }

    private fun photoIn(ctx: Context, tree: Uri, dir: String): ImageBitmap? {
        val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir)
        val cols = arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val byName = HashMap<String, String>()
        ctx.contentResolver.query(children, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) byName[c.getString(1).lowercase()] = c.getString(0)
        }
        val id = PHOTO_NAMES.firstNotNullOfOrNull { byName[it] } ?: return null
        val bytes = ctx.contentResolver.openInputStream(MusicTree.docUri(tree, id))?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= THUMB_PX && bounds.outHeight / (sample * 2) >= THUMB_PX) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        return hardware(shrink(bmp.asImageBitmap(), THUMB_PX))
    }

    private const val THUMB_DIR = "art"
    private fun thumbFile(ctx: Context, albumId: String) = File(File(ctx.filesDir, THUMB_DIR), nameOf(albumId) + ".jpg")

    /** 保存するファイルの名前（アルバムの id はスラッシュなどを含むので、ハッシュにする） */
    internal fun nameOf(albumId: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(albumId.toByteArray()).joinToString("") { "%02x".format(it) }

    // ---------- 歌詞 ----------

    /** 曲の歌詞（なければ null）。曲目が変わるまで覚える（[Memo]） */
    suspend fun lyrics(ctx: Context, uri: Uri): Lrc.Lyrics? {
        val key = uri.toString()
        val at = WheelLibrary.index?.signature
        lyrics.get(key, at)?.let { return it.value }
        val l = WheelLyrics.find(ctx, uri)
        lyrics.put(key, at, l)
        return l
    }

    // ---------- 次の曲 ----------

    /** 曲のファイルを一度読んで捨てる（端末がページキャッシュに残すので、鳴らすときに microSD を待たない） */
    suspend fun warmFile(ctx: Context, uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            ctx.contentResolver.openInputStream(uri)?.use { s ->
                val buf = ByteArray(1 shl 20)
                var total = 0L
                while (isActive && total < WARM_MAX) {
                    val n = s.read(buf)
                    if (n < 0) break
                    total += n
                }
            }
        }
    }

    // ---------- 絵の下ごしらえ ----------

    /** 長い辺を [maxPx] までに縮める */
    internal fun shrink(art: ImageBitmap, maxPx: Int): ImageBitmap {
        val long = maxOf(art.width, art.height)
        if (long <= maxPx) return art
        return Bitmap.createScaledBitmap(art.asAndroidBitmap(), art.width * maxPx / long, art.height * maxPx / long, true).asImageBitmap()
    }

    /** 画面用のメモリへ移す（移せなければそのまま）。移したあとは色を読めないので、色は先に取る */
    /** 色を読めるようにする（タイルの絵は HARDWARE で、そのままでは背景の色を取れない） */
    private fun software(i: ImageBitmap): ImageBitmap? =
        runCatching { i.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)?.asImageBitmap() }.getOrNull()

    private fun hardware(i: ImageBitmap): ImageBitmap =
        runCatching { i.asAndroidBitmap().copy(Bitmap.Config.HARDWARE, false)?.asImageBitmap() }.getOrNull() ?: i
}
