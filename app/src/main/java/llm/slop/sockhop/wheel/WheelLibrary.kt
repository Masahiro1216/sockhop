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
import androidx.media3.common.MediaItem
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree
import java.text.Collator
import java.util.Locale

/** 一覧の1画面ぶん：フォルダが先、曲が後。どちらも自然順。 */
class Listing(val dir: Doc, val folders: List<Doc>, val tracks: List<Doc>) {
    val size get() = folders.size + tracks.size

    /** このフォルダの曲を [start] から鳴らすための MediaItem の列（Sockhop の再生部品にそのまま渡す） */
    fun items(tree: Uri): List<MediaItem> = tracks.map { MusicTree.item(tree, it, dir) }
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
    class Index(val tree: Uri, val dirs: Map<String, List<Doc>>, val signature: Int, val count: Int)

    @Volatile var index: Index? = null
        private set

    /** 木を丸ごと読んで [index] を作り直す。戻り値は作ったもの */
    suspend fun scan(ctx: Context, tree: Uri): Index {
        val dirs = HashMap<String, List<Doc>>()
        var h = 17
        var n = 0
        suspend fun go(id: String, depth: Int) {
            if (depth > 32 || id in dirs) return // 念のため、深すぎる木や輪になった木で止まる
            val all = MusicTree.list(ctx, tree, id)
            dirs[id] = all
            for (e in all) {
                if (e.isDir) go(e.id, depth + 1)
                else if (e.isTrack) { h = h * 31 + (id + "/" + e.name + ":" + e.modified).hashCode(); n++ }
            }
        }
        go(MusicTree.rootId(tree), 0)
        val idx = Index(tree, dirs, h, n)
        index = idx
        if (n > 0) save(ctx, idx) // カードが抜かれているとき（0曲）は前のを残す
        return idx
    }

    /*
     * 起動をすぐにするため、読んだ木をファイルにも置く（files/library-index）。
     * 起動したらまずこれで一覧を出し、裏で scan して、違っていたら差し替える。
     */
    private const val SEP = '\u0001'
    private fun file(ctx: Context) = java.io.File(ctx.filesDir, "library-index")

    private fun save(ctx: Context, idx: Index) = runCatching {
        val tmp = java.io.File(ctx.filesDir, "library-index.tmp")
        tmp.bufferedWriter().use { w ->
            w.write("1$SEP${idx.tree}$SEP${idx.signature}$SEP${idx.count}\n")
            for ((dir, docs) in idx.dirs) for (d in docs)
                w.write("$dir$SEP${d.id}$SEP${d.name}$SEP${if (d.isDir) 1 else 0}$SEP${d.modified}$SEP${if (d.audioMime) 1 else 0}\n")
            w.write("end\n")
        }
        tmp.renameTo(file(ctx))
    }

    /** 保存した木を読む。[tree] と違う・壊れているときは null */
    suspend fun load(ctx: Context, tree: Uri): Index? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val lines = file(ctx).readLines()
            if (lines.lastOrNull() != "end") return@runCatching null
            val head = lines.first().split(SEP)
            if (head[0] != "1" || head[1] != tree.toString()) return@runCatching null
            val dirs = HashMap<String, MutableList<Doc>>()
            dirs[MusicTree.rootId(tree)] = mutableListOf()
            for (l in lines.subList(1, lines.size - 1)) {
                val f = l.split(SEP)
                val d = Doc(f[1], f[2], f[3] == "1", f[4].toLong(), f[5] == "1")
                dirs.getOrPut(f[0]) { mutableListOf() } += d
                if (d.isDir) dirs.getOrPut(d.id) { mutableListOf() }
            }
            Index(tree, dirs, head[2].toInt(), head[3].toInt())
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

    /** 入口：曲がなくフォルダが1つだけなら、その中へ進む（"Music" だけ、のような階層を飛ばす） */
    suspend fun root(ctx: Context, tree: Uri): Listing {
        var l = list(ctx, tree, rootDoc(tree))
        var guard = 0
        while (l.tracks.isEmpty() && l.folders.size == 1 && guard++ < 8) l = list(ctx, tree, l.folders[0])
        return Listing(l.dir.copy(name = "Music"), l.folders, l.tracks)
    }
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
