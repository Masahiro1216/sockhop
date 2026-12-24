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
 * [blockRows] は一番下のフォルダの箱の高さ（ジャケットの段がいくつ分か。0 なら箱にしない）。
 * 2026-12-16 に Albums をアーティストごとの見出しで区切ったが、アルバム名の順のほうがよい、と Masahiro（12-17）。区切りはやめた
 */
internal class GridLayout(val albums: Int, val others: Int, val blockRows: Int) {
    /** ジャケットの1段: [first] 番目（アルバムの中の番号）から [count] 個 */
    class Tiles(val first: Int, val count: Int)

    val tiles: List<Tiles> = (0 until albums step 2).map { Tiles(it, minOf(2, albums - it)) }

    /** ホイールで選んでいる番号 → 画面の項目の番号（0 は上のボタンの見出し） */
    fun itemOf(sel: Int): Int {
        val a = sel - 2
        return when {
            sel < 2 -> 0
            a < albums -> 1 + a / 2
            blockRows > 0 -> 1 + tiles.size
            else -> 1 + tiles.size + (a - albums)
        }
    }

    companion object {
        /** 1画面の段の数。[fit] は、すき間なしの段がいくつ入るか。少し足りないだけ（1段の4分の1まで）なら、縮めて入れる。最低2段 */
        fun rowsPerScreen(fit: Float): Int = (fit + 0.25f).toInt().coerceAtLeast(2)

        /** 一番下のフォルダの行の高さの合計が [rows] 段分のとき、箱の高さ。画面1つ（[perScreen] 段）に収まらなければ 0 */
        fun blockRows(others: Int, rows: Float, perScreen: Int): Int = when {
            others == 0 || rows > perScreen -> 0
            else -> kotlin.math.ceil(rows).toInt()
        }
    }
}
