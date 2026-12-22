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
import androidx.media3.common.MediaItem
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree
import java.text.Collator
import java.util.Locale

/** 一覧の1画面ぶん：フォルダが先、曲が後。どちらも自然順。 */
/** 行の左の丸い絵のもと: 写真（[photoDirs] のフォルダの artist.jpg）、なければ [album] のジャケット */
data class RowArtSource(val album: String, val photoDirs: List<String>)

class Listing(
    val dir: Doc, val folders: List<Doc>, val tracks: List<Doc>, val trackDirs: List<Doc>? = null,
    /** 行に出す名前（id → 名前）。ないものは Doc の名前（曲は拡張子を除く） */
    val names: Map<String, String> = emptyMap(),
    /** 行の下に小さく出す副題（id → 副題）。アルバムのアーティストなど */
    val subs: Map<String, String> = emptyMap(),
) {
    /** 行の左に出す丸い絵（id → 絵のもと）。Artists の一覧だけ（[withArts] で付ける） */
    var arts: Map<String, RowArtSource> = emptyMap()
        private set

    fun withArts(a: Map<String, RowArtSource>): Listing = apply { arts = a }

    val size get() = folders.size + tracks.size

    /**
     * このフォルダの曲を [start] から鳴らすための MediaItem の列（Sockhop の再生部品にそのまま渡す）。
     * お気に入りのように曲ごとにフォルダが違う一覧では [trackDirs] を使う。
     */
    fun items(tree: Uri): List<MediaItem> = tracks.mapIndexed { i, d -> MusicTree.item(tree, d, trackDirs?.getOrNull(i) ?: dir) }
}

/**
 * フォルダの読み込みは Sockhop の MusicTree（SAF）を使う。
 * ここで足すのは、自然順の並べ替えと、入口の1階層だけのフォルダ（Music など）を飛ばす処理。
 */
object WheelLibrary {
    /** 親が選んだ音楽フォルダ（SAF の木）。未選択・許可切れ・カードが抜かれた場合は null */
    fun tree(ctx: Context): Uri? = MusicTree.root(ctx)

    fun rootDoc(tree: Uri) = Doc(MusicTree.rootId(tree), "Music", isDir = true)

    /**
     * フォルダの木を丸ごと読んだもの（フォルダの id → 中身）。
     * 起動したときと、カードの抜き差し・フォルダの選び直しのときに [scan] で作り直す。
     * 一覧はここから出すので、フォルダを開くたびにカードを読みに行かない。
     */
    class Index(val tree: Uri, val dirs: Map<String, List<Doc>>, val signature: String, val count: Int) {
        /** 全部のファイルとフォルダの id（小文字。カードは大文字小文字を区別しないので） */
        val ids: Set<String> by lazy { dirs.values.flatMapTo(HashSet()) { d -> d.map { it.id.lowercase() } } }
    }

    /** そのファイルがカードにあるか。木をまだ読んでいなければ null（分からない） */
    fun exists(tree: Uri, id: String): Boolean? = index?.takeIf { it.tree == tree }?.let { id.lowercase() in it.ids }

    /** 今カードにあるか（読んである木ではなく、カードに聞く） */
    fun onCard(ctx: Context, tree: Uri, id: String): Boolean = runCatching {
        ctx.contentResolver.query(MusicTree.docUri(tree, id), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    @Volatile var index: Index? = null
        private set

    /** 1つのフォルダの中身（大きさも読む。大きさは差分の判定だけに使う） */
    private fun query(ctx: Context, tree: Uri, dirId: String): List<Pair<Doc, Long>>? {
        val out = mutableListOf<Pair<Doc, Long>>()
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        return try {
            ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId), cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(".")) continue // MusicTree.list と同じく隠しファイルは出さない
                    val mime = c.getString(2) ?: ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    out += Doc(c.getString(0), name, isDir, c.getLong(3), !isDir && mime.startsWith("audio/")) to
                        (if (c.isNull(4)) -1L else c.getLong(4))
                }
            }
            out
        } catch (e: Exception) {
            android.util.Log.w("WheelLibrary", "list $dirId failed", e)
            null
        }
    }

    /**
     * 木を丸ごと読んで [index] を作り直す。戻り値は作ったもの。
     * 指紋（signature）は、全部のファイルとフォルダの「場所・大きさ・更新日時」を場所の順に並べた MD5。
     * 名前の変更・追加・削除・同じ名前での差し替えのどれでも変わる。中身そのものは読まない
     * （3000曲だと数 GB で、毎回は読めない）
     */
    suspend fun scan(ctx: Context, tree: Uri): Index = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val dirs = HashMap<String, List<Doc>>()
        val lines = ArrayList<String>()
        var n = 0
        fun go(id: String, path: String, depth: Int) {
            if (depth > 32 || id in dirs) return // 念のため、深すぎる木や輪になった木で止まる
            val all = query(ctx, tree, id) ?: emptyList()
            dirs[id] = all.map { it.first }
            for ((e, size) in all) {
                val p = "$path/${e.name}"
                if (e.isDir) { lines += dirLine(p, e.modified); go(e.id, p, depth + 1) }
                else {
                    lines += fileLine(p, size, e.modified)
                    if (e.isTrack) n++
                }
            }
        }
        go(MusicTree.rootId(tree), "", 0)
        val idx = Index(tree, dirs, signature(lines), n)
        index = idx
        if (keepsSaved(n)) save(ctx, idx)
        idx
    }

    internal fun dirLine(path: String, modified: Long) = "d\t$path\t$modified"
    internal fun fileLine(path: String, size: Long, modified: Long) = "f\t$path\t$size\t$modified"

    /** 指紋: 行を場所の順に並べた MD5（読んだ順には左右されない） */
    internal fun signature(lines: List<String>): String {
        val md = java.security.MessageDigest.getInstance("MD5")
        for (l in lines.sorted()) md.update((l + "\n").toByteArray())
        return hex(md.digest())
    }

    /** 読んだ木を保存するか。カードが抜かれている・空（0曲）のときは前のを残す */
    internal fun keepsSaved(songs: Int) = songs > 0

    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    /*
     * 起動をすぐにするため、読んだ木をファイルにも置く（files/library-index）。
     * 起動したらまずこれで一覧を出し、裏で scan して、指紋（MD5）が違っていたら差し替える。
     * ファイル自体も最後の行に本文の MD5 を書き、読むときに確かめる（壊れていたら使わない）
     */
    private const val SEP = '\u0001'
    private fun file(ctx: Context) = java.io.File(ctx.filesDir, "library-index")

    private fun save(ctx: Context, idx: Index) = runCatching {
        val body = StringBuilder()
        body.append("2$SEP${idx.tree}$SEP${idx.signature}$SEP${idx.count}\n")
        for ((dir, docs) in idx.dirs) for (d in docs)
            body.append("$dir$SEP${d.id}$SEP${d.name}$SEP${if (d.isDir) 1 else 0}$SEP${d.modified}$SEP${if (d.audioMime) 1 else 0}\n")
        val bytes = body.toString().toByteArray()
        val sum = hex(java.security.MessageDigest.getInstance("MD5").digest(bytes))
        val tmp = java.io.File(ctx.filesDir, "library-index.tmp")
        java.io.FileOutputStream(tmp).use { o ->
            o.write(bytes)
            o.write("end$SEP$sum\n".toByteArray())
            o.fd.sync()
        }
        tmp.renameTo(file(ctx))
    }

    /** 保存した木を読む。[tree] と違う・MD5 が合わない（壊れている）ときは null */
    suspend fun load(ctx: Context, tree: Uri): Index? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val text = file(ctx).readText()
            val cut = text.lastIndexOf("end$SEP")
            if (cut < 0) return@runCatching null
            val body = text.substring(0, cut)
            val sum = text.substring(cut + 4).trim()
            if (hex(java.security.MessageDigest.getInstance("MD5").digest(body.toByteArray())) != sum) {
                android.util.Log.w("WheelLibrary", "saved list is damaged (MD5 mismatch), ignoring it")
                return@runCatching null
            }
            val lines = body.trimEnd('\n').split('\n')
            val head = lines.first().split(SEP)
            if (head[0] != "2" || head[1] != tree.toString()) return@runCatching null
            val dirs = HashMap<String, MutableList<Doc>>()
            dirs[MusicTree.rootId(tree)] = mutableListOf()
            for (l in lines.drop(1)) {
                val f = l.split(SEP)
                val d = Doc(f[1], f[2], f[3] == "1", f[4].toLong(), f[5] == "1")
                dirs.getOrPut(f[0]) { mutableListOf() } += d
                if (d.isDir) dirs.getOrPut(d.id) { mutableListOf() }
            }
            Index(tree, dirs, head[2], head[3].toInt())
        }.getOrNull()?.also { index = it }
    }

    suspend fun list(ctx: Context, tree: Uri, dir: Doc): Listing {
        val all = index?.takeIf { it.tree == tree }?.dirs?.get(dir.id) ?: MusicTree.list(ctx, tree, dir.id)
        return Listing(
            dir,
            all.filter { it.isDir }.sortedWith(compareBy(NaturalOrder) { it.name }),
            all.filter { it.isTrack }.sortedWith(compareBy(NaturalOrder) { it.name }),
        )
    }

    /**
     * 入口: 選んだフォルダの中身を、実際のフォルダの並びのまま。題は「Music」。
     * カードそのもの（中に Music フォルダだけ）を選んだときだけ、その Music の中へ進む。
     * 2026-12-18 まで、曲がなくフォルダが1つの段を何段でも飛ばしていて、アーティストが1組だとその段も消え、
     * 2組目を入れると入口の形が変わっていた
     */
    suspend fun root(ctx: Context, tree: Uri): Listing {
        var l = list(ctx, tree, rootDoc(tree))
        if (intoMusic(l.folders.map { it.name }, l.tracks.size)) l = list(ctx, tree, l.folders[0])
        return Listing(l.dir.copy(name = "Music"), l.folders, l.tracks)
    }

    /** 曲がなく、フォルダが「Music」1つだけ（カードそのものを選んだ）なら、その中へ進む */
    internal fun intoMusic(folders: List<String>, tracks: Int) =
        tracks == 0 && folders.size == 1 && folders[0].equals("Music", ignoreCase = true)

    /** Folders に出さないフォルダを除く（プレイリストの置き場。プレイリストは Playlists から開く） */
    internal fun withoutPlaylistDir(folders: List<Doc>, playlistDirId: String?) =
        if (playlistDirId == null) folders else folders.filterNot { it.id == playlistDirId }
}

/** "2.mp3" < "10.mp3" になる自然順。数字以外は日本語の照合順。 */
object NaturalOrder : Comparator<String> {
    private val collator = Collator.getInstance(Locale.JAPANESE)
    private val chunk = Regex("\\d+|\\D+")

    override fun compare(a: String, b: String): Int {
        val ca = chunk.findAll(a).map { it.value }.toList()
        val cb = chunk.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(ca.size, cb.size)) {
            val x = ca[i]
            val y = cb[i]
            val r = if (x[0].isDigit() && y[0].isDigit()) {
                val xs = x.trimStart('0')
                val ys = y.trimStart('0')
                if (xs.length != ys.length) xs.length - ys.length else xs.compareTo(ys)
            } else {
                collator.compare(x, y)
            }
            if (r != 0) return r
        }
        return ca.size - cb.size
    }
}
