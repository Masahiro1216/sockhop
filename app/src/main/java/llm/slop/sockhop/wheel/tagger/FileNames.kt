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
package llm.slop.sockhop.wheel.tagger

import java.text.Normalizer

/** 書き換えたあとのファイル名: 「NN 曲名.拡張子」（FAT・exFAT で使える名前にする） */
object FileNames {
    /** 拡張子を除いた部分の最大の長さ（文字） */
    const val MAX_BASE = 120
    /**
     * 同じく、UTF-8 のバイト数で。Android はファイル名を 255 バイトで切る（かな・漢字は1文字3バイト）。
     * 切られると「付けた名前と違う」と失敗するので、拡張子・「 (2)」・付け替えの途中の名前の分を残す
     */
    const val MAX_BYTES = 230
    private val BAD = Regex("[\\\\/:*?\"<>|\\p{Cntrl}]")

    fun of(track: Track, discs: Int, ext: String): String {
        val num = if (discs > 1) "${track.disc}-%02d".format(track.number) else "%02d".format(track.number)
        return clean("$num ${track.title}") + ext(ext)
    }

    /** 使えない文字を「_」に、続く空白を1つに、末尾の「.」と空白を消し、長さを切る */
    fun clean(name: String): String {
        val s = Normalizer.normalize(name, Normalizer.Form.NFC).replace(BAD, "_").replace(Regex("\\s+"), " ").trim()
        return shorten(s).trimEnd('.', ' ').ifEmpty { "_" }
    }

    /** [MAX_BASE] 文字と [MAX_BYTES] バイトに収まるところまで（文字の途中では切らない） */
    private fun shorten(s: String): String {
        var end = 0
        var bytes = 0
        repeat(minOf(s.codePointCount(0, s.length), MAX_BASE)) {
            val next = s.offsetByCodePoints(end, 1)
            bytes += s.substring(end, next).toByteArray().size
            if (bytes > MAX_BYTES) return s.substring(0, end)
            end = next
        }
        return s.substring(0, end)
    }

    /**
     * 名前を [from] から [to] に付け替える手順（付ける名前を順に）。大文字小文字だけが違うときは、
     * SD カード（FAT・exFAT）が同じ名前とみなして「 (1)」を足してしまうので、いったん別の名前を経由する
     * （「Hard To Explain」→「Hard to Explain」が「Hard to Explain (1)」になり、歌詞と名前がずれた。2026-12-17）
     */
    fun renameSteps(from: String, to: String): List<String> = when {
        from == to -> emptyList()
        from.equals(to, ignoreCase = true) -> listOf(renaming(to), to)
        else -> listOf(to)
    }

    /** 付け替えの途中の名前（隠しファイルなので一覧には出ない） */
    fun renaming(name: String) = ".$name.renaming"

    /** 同じフォルダの名前とぶつかったら「 (2)」「 (3)」…を足す（大文字小文字は同じとみなす） */
    fun unique(name: String, taken: Set<String>): String {
        val lower = taken.map { it.lowercase() }.toSet()
        if (name.lowercase() !in lower) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        var i = 2
        while ("$base ($i)$ext".lowercase() in lower) i++
        return "$base ($i)$ext"
    }

    private fun ext(e: String) = if (e.isEmpty()) "" else "." + e.trimStart('.').lowercase()
}
