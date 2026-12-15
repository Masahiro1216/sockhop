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
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.wheel.tagger.FileNames
import llm.slop.sockhop.wheel.tagger.LyricsFiles
import llm.slop.sockhop.wheel.tagger.ReleaseDetail
import llm.slop.sockhop.wheel.tagger.Track
import java.io.File
import java.io.IOException

/**
 * 取得した曲情報を書く: OK の付いた曲ごとに、アプリの中で写しを作って TagLib でタグとジャケットを書き、
 * 読み直して確かめてから、[SafeRewrite] で元のファイルと置き換え、名前を「NN 曲名.拡張子」にする。
 * フォルダには cover.jpg も置く（Rockbox が読む）
 */
class Retag(private val ctx: Context, private val tree: Uri) {
    /** [lyrics] は新しく保存した歌詞の数 */
    class Result(val written: Int, val skipped: Int, val lyrics: Int)

    suspend fun write(dirId: String, plan: Lookup.Plan, enabled: Set<Int>, progress: (Int, Int) -> Unit): Result {
        val work = File(ctx.cacheDir, "retag").apply { deleteRecursively(); mkdirs() }
        val rewrite = SafeRewrite(ctx, tree)
        val children = rewrite.children(dirId)
        val taken = children.keys.toMutableSet()
        val steps = mutableListOf<SafeRewrite.Step>()
        val created = mutableListOf<SafeRewrite.NewFile>()
        try {
            val chosen = plan.proposals.indices.filter { it in enabled && plan.proposals[it].track != null }
            // 名前を付ける前に、置き換える曲の今の名前は空くものとして扱う
            chosen.forEach { taken.remove(plan.songs[it].doc.name) }
            chosen.forEachIndexed { k, i ->
                progress(k, chosen.size * 2)
                val song = plan.songs[i]
                val track = plan.proposals[i].track!!
                val ext = song.doc.name.substringAfterLast('.', "")
                val copy = File(work, "w$k.$ext")
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(song.uri)?.use { s -> copy.outputStream().use { s.copyTo(it) } }
                        ?: throw IOException("can't read ${song.doc.name}")
                    stamp(copy, plan.release, track, plan.cover)
                }
                val name = FileNames.unique(FileNames.of(track, plan.release.mediumCount, ext), taken)
                taken += name
                steps += SafeRewrite.Step(song.doc.id, song.doc.name, name, copy)
                steps += withContext(Dispatchers.IO) { rewrite.lyricsSteps(work, children, taken, song.doc.name, name) }
                plan.lyrics.getOrNull(i)?.let { found ->
                    val lyricsName = LyricsFiles.renamed("x" + found.ext, name)
                    if (lyricsName !in taken && LyricsFiles.of(song.doc.name, children.keys).isEmpty()) {
                        taken += lyricsName
                        val f = File(work, "l$k${found.ext}").apply { writeText(found.text.trimEnd() + "\n") }
                        created += SafeRewrite.NewFile(lyricsName, f)
                    }
                }
            }
            rewrite.run(dirId, steps, plan.cover, keepAsUndo = true, title = plan.release.title, created = created) { d, n ->
                progress(chosen.size + d, chosen.size + n)
            }
            return Result(chosen.size, plan.proposals.size - chosen.size, created.size)
        } finally {
            work.deleteRecursively()
        }
    }

    companion object {
        /** 今のタグに、取得した項目を上書きする（ほかの項目は残す）。書いたあと読み直して確かめる */
        fun stamp(file: File, release: ReleaseDetail, track: Track, cover: ByteArray?) {
            val tags = (Native.tags(file.path) ?: throw IOException("TagLib can't open ${file.name}")).toMutableMap()
            fun set(k: String, v: String?) { if (v.isNullOrEmpty()) tags.remove(k) else tags[k] = listOf(v) }
            val count = release.tracks.count { it.disc == track.disc }
            set("TITLE", track.title)
            set("ARTIST", track.artist)
            set("ALBUM", release.title)
            set("ALBUMARTIST", release.artist)
            set("TRACKNUMBER", "${track.number}/$count")
            set("DISCNUMBER", if (release.mediumCount > 1) "${track.disc}/${release.mediumCount}" else null)
            set("DATE", release.year?.toString())
            set("MUSICBRAINZ_TRACKID", track.recordingId)
            set("MUSICBRAINZ_ALBUMID", release.id)
            set("MUSICBRAINZ_RELEASEGROUPID", release.releaseGroupId)
            val pic = cover?.let { Native.Picture(it) }
            if (!Native.write(file.path, tags, pic)) throw IOException("TagLib can't save ${file.name}")
            verify(file, release, track, cover)
        }

        /** 書いたタグとジャケットを読み直して確かめる */
        private fun verify(file: File, release: ReleaseDetail, track: Track, cover: ByteArray?) {
            val back = Native.tags(file.path).orEmpty()
            val ok = back["TITLE"]?.firstOrNull() == track.title && back["ALBUM"]?.firstOrNull() == release.title &&
                (cover == null || Native.readPicture(file.path)?.size == cover.size)
            if (!ok) throw IOException("tags differ after writing ${file.name}")
        }
    }
}
