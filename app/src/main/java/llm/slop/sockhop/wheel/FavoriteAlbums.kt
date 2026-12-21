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
import java.io.File
import llm.slop.sockhop.ui.Doc

/**
 * 前の版（3.0.0 (127) まで）のお気に入りのアルバム・フォルダ。アプリのファイル（files/wheel-favorite-albums）に
 * 「id<TAB>名前」を1行ずつ書いていた。今はハートの記録は曲だけ（[Heart]）なので、中の曲のハートに移して消す。
 */
object FavoriteAlbums {
    private const val FILE = "wheel-favorite-albums"

    /**
     * 残っていれば、中の曲にハートを付けて消す。曲がまだ見つからない（データベースを作っている途中など）ものは
     * ファイルに残して、次に回す。[rows] はデータベースの全部の曲
     */
    fun migrate(ctx: Context, rows: List<Catalog.Row>, store: SongHearts) {
        val f = File(ctx.filesDir, FILE)
        if (!f.exists()) return
        val left = migrate(parse(runCatching { f.readText() }.getOrDefault("")), rows, store)
        if (left.isEmpty()) {
            f.delete()
        } else {
            val tmp = File(ctx.filesDir, "$FILE.tmp")
            tmp.writeText(format(left))
            tmp.renameTo(f)
        }
        EventLog.log("favorites", "moved old album hearts to songs, ${left.size} left")
    }

    /** [docs] の中の曲にハートを付ける。返すのは、曲が見つからずに残ったもの */
    internal fun migrate(docs: List<Doc>, rows: List<Catalog.Row>, store: SongHearts): List<Doc> = docs.filter { d ->
        val ids = Catalog.tileTracks(rows, d.id).map { it.id }
        if (ids.isNotEmpty()) store.set(ids, true)
        ids.isEmpty()
    }

    internal fun parse(text: String): List<Doc> = text.lineSequence().mapNotNull { line ->
        val tab = line.indexOf('\t')
        if (tab <= 0) null else Doc(line.substring(0, tab), line.substring(tab + 1), isDir = true)
    }.distinctBy { it.id }.toList()

    internal fun format(docs: List<Doc>): String =
        docs.joinToString("") { it.id.replace('\t', ' ').replace('\n', ' ') + "\t" + it.name.replace('\n', ' ') + "\n" }
}
