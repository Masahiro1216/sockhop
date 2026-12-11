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

    fun rootDoc(tree: Uri) = Doc(MusicTree.rootId(tree), "ミュージック", isDir = true)

    suspend fun list(ctx: Context, tree: Uri, dir: Doc): Listing {
        val all = MusicTree.list(ctx, tree, dir.id)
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
        return Listing(l.dir.copy(name = "ミュージック"), l.folders, l.tracks)
    }

    /** カードの中身が変わったかを見るための指紋と曲数（フォルダの木をたどる） */
    suspend fun signature(ctx: Context, tree: Uri): Pair<Int, Int> {
        val all = MusicTree.walk(ctx, tree, rootDoc(tree), limit = Int.MAX_VALUE)
        var h = 17
        for ((f, d) in all) h = h * 31 + (d.id + "/" + f.name + ":" + f.modified).hashCode()
        return h to all.size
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
