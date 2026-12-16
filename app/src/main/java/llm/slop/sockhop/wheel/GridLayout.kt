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

/**
 * アルバムの画面の項目の並び: 見出し（ボタン2つ）、ジャケット2つで1段、一番下のフォルダ（箱1つか1行ずつ）。
 * [sections] はジャケットのまとまり（見出しの文字と、アルバムの数）。見出しが null なら見出しなし。
 * 見出しはまとまりの最初の段に付け、まとまりごとに段を改める（Albums のアーティストごと。2026-12-16）。
 * [blockHalves] は一番下のフォルダの箱の高さ（画面の半分がいくつ分か。0 なら箱にしない）
 */
internal class GridLayout(sections: List<Pair<String?, Int>>, val others: Int, val blockHalves: Int) {
    /** ジャケットの1段: [first] 番目（アルバムの中の番号）から [count] 個。[title] があれば段の上に見出し */
    class Tiles(val first: Int, val count: Int, val title: String?)

    val tiles: List<Tiles> = buildList {
        var at = 0
        for ((title, n) in sections) {
            var k = 0
            while (k < n) {
                add(Tiles(at + k, minOf(2, n - k), title.takeIf { k == 0 }))
                k += 2
            }
            at += n
        }
    }
    val albums = sections.sumOf { it.second }

    /** ホイールで選んでいる番号 → 画面の項目の番号（0 は上のボタンの見出し） */
    fun itemOf(sel: Int): Int {
        val a = sel - 2
        return when {
            sel < 2 -> 0
            a < albums -> 1 + tiles.indexOfFirst { a < it.first + it.count }
            blockHalves > 0 -> 1 + tiles.size
            else -> 1 + tiles.size + (a - albums)
        }
    }

    companion object {
        /** 一番下のフォルダの行の高さの合計が、画面の半分の [halves] 倍のとき、箱の高さ。画面1つに収まらなければ 0 */
        fun blockHalves(others: Int, halves: Float): Int = when {
            others == 0 -> 0
            halves <= 1f -> 1
            halves <= 2f -> 2
            else -> 0
        }

        /** 並んだアルバムを、続けて同じアーティストのまとまりに分ける（見出しはアーティスト名） */
        fun byArtist(albumIds: List<String>): List<Pair<String?, Int>> = buildList {
            for (id in albumIds) {
                val who = Catalog.artistOf(id)
                val last = lastOrNull()
                if (last != null && last.first == who) set(size - 1, who to last.second + 1) else add(who to 1)
            }
        }
    }
}
