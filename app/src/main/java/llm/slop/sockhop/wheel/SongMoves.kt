/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import android.content.Context
import android.net.Uri
import llm.slop.sockhop.wheel.tag.SafeRewrite

/**
 * 曲やフォルダの場所が変わった（[moves] は 古い id → 新しい id。フォルダならその中の曲も）。
 * 名前の変更（Get Song Info・Rename・Undo）も移動（Move…）もここを通り、曲の場所を覚えているもの全部に知らせる:
 * プレイリスト、目覚ましの曲、Undo Last Change の控え。
 * ハートと聴いた回数は、データベースを読み直すときに引き継がれる（TagDb の resurrect）
 */
class SongMoves(private val moves: List<Pair<String, String>>) {
    /** 新しい場所（動いていなければそのまま） */
    fun now(id: String): String {
        for ((a, b) in moves) {
            if (id == a) return b
            if (id.startsWith("$a/")) return b + id.substring(a.length)
        }
        return id
    }

    /** プレイリストに書く場所（「/Music/…」）で */
    val asPaths: SongMoves get() = SongMoves(moves.map { (a, b) -> Playlists.pathOf(a) to Playlists.pathOf(b) })

    /** 知らせる。どれかが失敗しても、ほかには知らせる */
    suspend fun tell(ctx: Context, tree: Uri) {
        if (moves.isEmpty()) return
        runCatching { Playlists.follow(ctx, tree, asPaths) }
        runCatching { Alarm.follow(ctx, this) }
        runCatching { SafeRewrite(ctx, tree).follow(this) }
    }
}
