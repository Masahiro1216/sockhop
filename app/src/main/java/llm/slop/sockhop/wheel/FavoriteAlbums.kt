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
import androidx.compose.runtime.mutableIntStateOf
import java.io.File
import llm.slop.sockhop.ui.Doc

/**
 * お気に入りのアルバム（とフォルダ）。曲のお気に入りは Sockhop のデータベースに入れるが、
 * アルバムやフォルダはデータベースに場所がないので、アプリのファイル（files/wheel-favorite-albums）に
 * 「id<TAB>名前」を1行ずつ書く。端末の中に残り、カードを抜き差ししても消えない。
 * id は、フォルダならその文書の id、タグから作ったアルバムなら Catalog の「wheel:album…」。
 */
object FavoriteAlbums {
    private const val FILE = "wheel-favorite-albums"
    private val list = mutableListOf<Doc>()
    /** 変わったら増える（Compose で描き直すため） */
    val revision = mutableIntStateOf(0)

    fun load(ctx: Context) = synchronized(list) {
        list.clear()
        list += parse(runCatching { File(ctx.filesDir, FILE).readText() }.getOrDefault(""))
        revision.intValue++
    }

    fun all(): List<Doc> = synchronized(list) { list.toList() }
    fun contains(id: String) = synchronized(list) { list.any { it.id == id } }

    /** 付けたら true、外したら false */
    fun toggle(ctx: Context, doc: Doc): Boolean = synchronized(list) {
        val fav = list.none { it.id == doc.id }
        if (fav) list += Doc(doc.id, doc.name, isDir = true) else list.removeAll { it.id == doc.id }
        val f = File(ctx.filesDir, FILE)
        val tmp = File(ctx.filesDir, "$FILE.tmp")
        tmp.writeText(format(list))
        tmp.renameTo(f)
        revision.intValue++
        fav
    }

    /** フォルダを動かした（[pairs] は 古い id → 新しい id）: お気に入りのフォルダの id も書き換える */
    fun relocate(ctx: Context, pairs: List<Pair<String, String>>) = synchronized(list) {
        val next = list.map { it.copy(id = Mover.relocate(it.id, pairs)) }
        if (next == list) return@synchronized
        list.clear()
        list += next
        val tmp = File(ctx.filesDir, "$FILE.tmp")
        tmp.writeText(format(list))
        tmp.renameTo(File(ctx.filesDir, FILE))
        revision.intValue++
    }

    /** 付けられるのはフォルダとアルバム（アーティストの仮のフォルダは付けない） */
    fun canFavorite(doc: Doc) = doc.isDir && !doc.id.startsWith(Catalog.ARTIST)

    internal fun parse(text: String): List<Doc> = text.lineSequence().mapNotNull { line ->
        val tab = line.indexOf('\t')
        if (tab <= 0) null else Doc(line.substring(0, tab), line.substring(tab + 1), isDir = true)
    }.distinctBy { it.id }.toList()

    internal fun format(docs: List<Doc>): String =
        docs.joinToString("") { it.id.replace('\t', ' ').replace('\n', ' ') + "\t" + it.name.replace('\n', ' ') + "\n" }
}
