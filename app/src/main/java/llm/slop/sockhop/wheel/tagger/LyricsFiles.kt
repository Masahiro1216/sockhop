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

/**
 * 曲の横に置く歌詞のファイル（曲と同じ名前の .lrc・.lrc8・.snc・.txt。再生画面の歌詞はここから読む）。
 * 曲の名前を変えるときは、歌詞のファイルも同じ名前に変える（変えないと歌詞が出なくなる）
 */
object LyricsFiles {
    val EXTS = listOf(".lrc", ".lrc8", ".snc", ".txt")

    private fun base(name: String) = name.substringBeforeLast('.')

    /** 歌詞のファイルの名前か */
    fun isLyrics(name: String) = EXTS.any { name.endsWith(it, ignoreCase = true) }

    /** フォルダの中の名前 [names] のうち、曲 [song] の歌詞のファイル（大文字小文字は区別しない） */
    fun of(song: String, names: Collection<String>): List<String> {
        val b = base(song)
        return names.filter { n -> n != song && EXTS.any { n.equals(b + it, ignoreCase = true) } }
    }

    /** 曲の名前が [newSong] になったときの、歌詞のファイル [lyrics] の新しい名前（拡張子はそのまま） */
    fun renamed(lyrics: String, newSong: String): String = base(newSong) + lyrics.substring(lyrics.lastIndexOf('.'))
}
