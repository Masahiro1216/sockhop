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
import llm.slop.sockhop.SettingsStore
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.db.TagDb

/**
 * 聴いた回数とお気に入り。どちらも Sockhop のデータベース（TagDb。Rockbox の tagcache と同じ考え）に
 * 入っている記録を使う。端末の中（アプリのファイル）に残り、カードを抜き差ししても消えない。
 * - 聴いた回数: Rockbox の playcount。15秒以上聴いたか、最後まで行って次へ進んだら1回（数えるのは再生の部品）
 * - お気に入り: Rockbox の rating が 1 以上の曲。付けると 10、外すと 0
 * データベースに入っていない曲（まだ読み込み中など）には付けられない。
 */
object Favorites {
    class Row(val id: String, val name: String, val dirId: String, val dirName: String, val plays: Int, val fav: Boolean)

    const val MOST_PLAYED = 25

    /** お気に入りの曲。名前の自然順 */
    fun favorites(rows: List<Row>): List<Row> = rows.filter { it.fav }.sortedWith(compareBy(NaturalOrder) { it.name })

    /** よく聴く曲。回数の多い順（同じ回数なら名前の順）に [MOST_PLAYED] 曲まで */
    fun mostPlayed(rows: List<Row>, limit: Int = MOST_PLAYED): List<Row> = rows.filter { it.plays > 0 }
        .sortedWith(compareByDescending<Row> { it.plays }.thenBy(NaturalOrder) { it.name }).take(limit)

    /** データベースの曲。[present] があれば、今のカードにある曲だけ */
    fun rows(present: Set<String>?): List<Row> = TagDb.tracks.filter { (present == null || it.id in present) && Catalog.isSong(it.name) }.map {
        val st = TagDb.statsOf(it.id)
        Row(it.id, it.name, it.dir, it.dirName, st.playcount, st.rating > 0)
    }

    /** 一覧に出すための Doc（曲）と、その曲があるフォルダ */
    fun docs(rows: List<Row>): Pair<List<Doc>, List<Doc>> =
        rows.map { Doc(it.id, it.name, isDir = false) } to rows.map { Doc(it.dirId, it.dirName, isDir = true) }

    fun isFavorite(id: String) = TagDb.statsOf(id).rating > 0
    fun plays(id: String) = TagDb.statsOf(id).playcount

    /** お気に入りを付け外しする。付けたら true、外したら false、データベースにない曲は null */
    fun toggle(ctx: Context, id: String): Boolean? {
        if (!TagDb.contains(id)) return null
        val fav = !isFavorite(id)
        TagDb.setRating(ctx, id, if (fav) 10 else 0)
        return fav
    }

    /** 聴いた回数を数えるのは Rockbox の「Gather Runtime Data」。初期値はオフなので、オンにしておく */
    fun enableCounting(ctx: Context) {
        val store = SettingsStore.get(ctx)
        val s = store.catalog.byCfg["gather runtime data"] ?: return
        if (store.int(s) == 0) store.set(s, 1)
    }
}
