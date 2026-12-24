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
package llm.slop.sockhop.wheel.tag

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.cd.CdFiles
import llm.slop.sockhop.wheel.tagger.Api
import llm.slop.sockhop.wheel.tagger.LyricsFiles
import llm.slop.sockhop.wheel.tagger.Net
import llm.slop.sockhop.wheel.tagger.Track
import java.io.File
import java.io.IOException

/**
 * 歌詞だけを LRCLIB（[llm.slop.sockhop.wheel.tagger.Lrclib]）から取って、曲の横に同じ名前で置く。
 * 曲のファイルとタグには触らない。もう歌詞のファイルがある曲は飛ばす（自分で置いた歌詞は上書きしない）。
 * 長押しの「Get Lyrics」と、CD の取り込みの最後に使う。
 */
class LyricsFetch(ctx: Context) {
    private val work = File(ctx.cacheDir, "lyrics").apply { mkdirs() }
    private val api = Api(Net(Lookup.USER_AGENT, File(ctx.cacheDir, "tagger")), acoustIdKey = "")
    private val files = CdFiles(ctx)

    /** フォルダの中の1曲: ファイル名と、聞くときに使うタグ（曲名・アーティスト・長さ） */
    class Song(val fileName: String, val track: Track)

    /** [added] 新しく置いた数、[wanted] 歌詞がなくて探した数、[had] もとから歌詞があった数、[cut] 通信に失敗して途中でやめた */
    class Result(val added: Int, val wanted: Int, val had: Int, val cut: Boolean = false) {
        /** 終わったときに出す言葉 */
        fun message(): String = when {
            wanted == 0 -> "Already has lyrics"
            cut && added == 0 -> "Couldn't get lyrics"
            cut -> "Connection lost. Added lyrics for $added of $wanted"
            added == 0 -> "No lyrics found"
            else -> "Added lyrics for $added of $wanted"
        }
    }

    /** フォルダ [dirId] の [songs] の歌詞を取る。[album] は聞くときのアルバム名。[progress] は（探し終えた数, 探す数） */
    suspend fun run(dirId: String, album: String, songs: List<Song>, progress: (Int, Int) -> Unit = { _, _ -> }): Result {
        val names = withContext(Dispatchers.IO) { files.names(dirId) }
        val want = songs.filter { LyricsFiles.of(it.fileName, names).isEmpty() }
        var added = 0
        val lost = api.lyricsOfAll(want.map { it.track }, album, { progress(it, want.size) }) { k, found ->
            val name = LyricsFiles.renamed("x" + found.ext, want[k].fileName)
            val f = File(work, "l$k${found.ext}").apply { writeText(found.text.trimEnd() + "\n") }
            try {
                withContext(Dispatchers.IO) { files.put(dirId, name, f) }
                added++
            } catch (e: IOException) {
                EventLog.log("lyrics", "can't save $name: ${e.message}")
            } finally {
                f.delete()
            }
        }
        progress(want.size, want.size)
        EventLog.log("lyrics", "$album: added $added of ${want.size} (had ${songs.size - want.size})" +
            lost?.let { ", stopped early: ${it.message}" }.orEmpty())
        return Result(added, want.size, songs.size - want.size, cut = lost != null)
    }
}
