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
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.PlaylistFiles
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.wheel.tagger.FileNames

/**
 * 自分で作るプレイリスト（2026-12-17）。カードの音楽フォルダの Playlists/ に、Rockbox と同じ .m3u8 で置く
 * （カードを差し替えても残り、パソコンでも開ける。読み書きは Sockhop の [PlaylistFiles]）。
 * 1行に1曲、音楽フォルダの外から数えた場所（「/Music/アーティスト/アルバム/01 曲.mp3」）。
 * 曲の名前が変わったら（Get Song Info・Rename・Undo）、[followRenames] で中の場所も書き換える
 */
object Playlists {
    /** 自分で作ったプレイリストの一覧（Playlists/ の .m3u8・.m3u。並びは Rockbox の「Sort Playlists」、ふつうは名前の順） */
    fun all(ctx: Context, tree: Uri): List<Doc> = runCatching { PlaylistFiles.catalog(ctx, tree).map { it.first } }.getOrDefault(emptyList())

    /** 一覧に出す名前（拡張子を除く） */
    fun nameOf(doc: Doc) = doc.name.substringBeforeLast('.')

    /** プレイリストの曲の場所（ファイルの順） */
    suspend fun paths(ctx: Context, tree: Uri, doc: Doc): List<String> =
        PlaylistFiles.load(ctx, tree, doc.id, doc.name).map { PlaylistFiles.pathOf(it.mediaId) }

    /** 曲の id（SAF の文書 id）から、プレイリストに書く場所 */
    fun pathOf(trackId: String) = PlaylistFiles.pathOf(trackId)

    /** プレイリストの場所から、曲とその曲のフォルダ */
    fun docsOf(tree: Uri, path: String): Pair<Doc, Doc> {
        val dir = path.substringBeforeLast('/', "")
        return Doc(PlaylistFiles.docIdOf(tree, path), path.substringAfterLast('/'), isDir = false) to
            Doc(PlaylistFiles.docIdOf(tree, dir), dir.substringAfterLast('/'), isDir = true)
    }

    /** 新しいプレイリストを作る（空）。名前は FAT で使える形にし、同じ名前があれば「 (2)」…。作れなければ null */
    suspend fun create(ctx: Context, tree: Uri, name: String): Doc? = withContext(Dispatchers.IO) {
        val file = fileName(name, all(ctx, tree).map { it.name })
        val (uri, id) = PlaylistFiles.create(ctx, tree, file) ?: return@withContext null
        // 端末が名前を変えることがある（拡張子を足すなど）ので、付いた名前を読み直す
        val real = runCatching {
            ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: file
        if (!PlaylistFiles.write(ctx, uri, real, emptyList())) return@withContext null
        EventLog.log("playlist", "created $real")
        Doc(id, real, isDir = false)
    }

    /** 曲を書き直す。できなければ false */
    suspend fun save(ctx: Context, tree: Uri, doc: Doc, paths: List<String>): Boolean = withContext(Dispatchers.IO) {
        PlaylistFiles.write(ctx, MusicTree.docUri(tree, doc.id), doc.name, paths)
    }

    /** 曲を後ろに足す（もう入っている曲は足さない）。足した曲の数。書けなければ -1 */
    suspend fun add(ctx: Context, tree: Uri, doc: Doc, newPaths: List<String>): Int {
        val now = paths(ctx, tree, doc)
        val next = added(now, newPaths)
        if (next.size == now.size) return 0
        return if (save(ctx, tree, doc, next)) next.size - now.size else -1
    }

    /** プレイリストを消す（曲は消さない） */
    suspend fun delete(ctx: Context, tree: Uri, doc: Doc): Boolean = withContext(Dispatchers.IO) {
        runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, MusicTree.docUri(tree, doc.id)) }.getOrDefault(false)
            .also { if (it) EventLog.log("playlist", "deleted ${doc.name}") }
    }

    /** プレイリストの名前を変える。変えたあとの Doc（できなければ null） */
    suspend fun rename(ctx: Context, tree: Uri, doc: Doc, name: String): Doc? = withContext(Dispatchers.IO) {
        val ext = doc.name.substringAfterLast('.', "m3u8")
        val file = fileName(name, all(ctx, tree).map { it.name } - doc.name, ext)
        // 大文字小文字だけの変更は、SD カード（FAT）で「 (1)」が付かないように別の名前を経由する（曲の名前と同じ）
        var id = doc.id
        for (step in FileNames.renameSteps(doc.name, file)) {
            id = runCatching {
                DocumentsContract.renameDocument(ctx.contentResolver, MusicTree.docUri(tree, id), step)
            }.getOrNull()?.let { DocumentsContract.getDocumentId(it) } ?: return@withContext null
        }
        EventLog.log("playlist", "renamed ${doc.name} to $file")
        Doc(id, file, isDir = false)
    }

    /**
     * 曲の名前が変わった（[changes] は 古い場所 → 新しい場所）: 全部のプレイリストの中の場所を書き換える。
     * 書き換えたプレイリストの数
     */
    suspend fun followRenames(ctx: Context, tree: Uri, changes: Map<String, String>): Int {
        if (changes.isEmpty()) return 0
        var n = 0
        for (doc in all(ctx, tree)) {
            val now = paths(ctx, tree, doc)
            val next = renamed(now, changes)
            if (next != now && save(ctx, tree, doc, next)) n++
        }
        if (n > 0) EventLog.log("playlist", "followed ${changes.size} renames in $n playlists")
        return n
    }

    /**
     * 曲やフォルダを動かした（[moves] は 古い場所 → 新しい場所。フォルダならその中の曲も）: 全部のプレイリストを書き換える
     */
    suspend fun followMoves(ctx: Context, tree: Uri, moves: List<Pair<String, String>>): Int {
        if (moves.isEmpty()) return 0
        var n = 0
        for (doc in all(ctx, tree)) {
            val now = paths(ctx, tree, doc)
            val next = now.map { Mover.relocate(it, moves) }
            if (next != now && save(ctx, tree, doc, next)) n++
        }
        if (n > 0) EventLog.log("playlist", "followed ${moves.size} moves in $n playlists")
        return n
    }

    // ---------- 並びの計算（端末なしで試せる） ----------

    /** 後ろに足す。もう入っている曲と、足す中の2つ目以降は足さない */
    internal fun added(now: List<String>, more: List<String>): List<String> {
        val seen = now.toMutableSet()
        return now + more.filter { seen.add(it) }
    }

    /** [i] 番目を抜く */
    internal fun removed(now: List<String>, i: Int): List<String> =
        if (i in now.indices) now.filterIndexed { k, _ -> k != i } else now

    /** [i] 番目を [dir]（-1 上・1 下）へ1つ動かす。端ならそのまま */
    internal fun moved(now: List<String>, i: Int, dir: Int): List<String> {
        val j = i + dir
        if (i !in now.indices || j !in now.indices) return now
        return now.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x }
    }

    /**
     * 足したあとの知らせ。[done] は プレイリストの名前 → 足した曲の数（-1 は書けなかった）
     */
    internal fun addedMessage(done: List<Pair<String, Int>>): String {
        val failed = done.count { it.second < 0 }
        val added = done.filter { it.second > 0 }
        val songs = added.maxOfOrNull { it.second } ?: 0
        val what = if (songs == 1) "" else "$songs songs "
        return when {
            failed > 0 -> "Couldn't write to the card"
            added.isEmpty() -> if (done.size == 1) "Already in ${done[0].first}" else "Already in those playlists"
            added.size == 1 -> "Added ${what}to ${added[0].first}"
            else -> "Added ${what}to ${added.size} playlists"
        }
    }

    /** 名前が変わった曲の場所を書き換える */
    internal fun renamed(now: List<String>, changes: Map<String, String>): List<String> = now.map { changes[it] ?: it }

    /** プレイリストのファイル名: FAT で使える形 + 拡張子。[taken] とぶつかれば「 (2)」…（大文字小文字は同じとみなす） */
    internal fun fileName(name: String, taken: Collection<String>, ext: String = "m3u8"): String =
        FileNames.unique(FileNames.clean(name.ifBlank { "Playlist" }) + "." + ext, taken.toSet())

    /**
     * ファイルが見つからない曲を飛ばして鳴らす: 残す曲の番号と、その中で [start] が何番目か。
     * 2026-12-18: 消えた曲は黙って次へ飛ばされていた（一覧でも見分けがつかなかった）
     */
    fun skipMissing(size: Int, missing: (Int) -> Boolean, start: Int): Pair<List<Int>, Int> {
        val kept = (0 until size).filterNot(missing)
        return kept to kept.indexOf(start).coerceAtLeast(0)
    }

    /** 飛ばしたことの案内 */
    fun skippedMessage(n: Int) = if (n == 1) "Skipping 1 missing song" else "Skipping $n missing songs"

    /** 消えた曲の行の副題と、選んだときの案内 */
    const val NOT_FOUND = "File not found"
    const val CANT_FIND = "Can't find this song's file"
}
