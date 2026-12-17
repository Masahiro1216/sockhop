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
import java.io.File
import java.io.IOException

/**
 * 1曲の名前を手で変える: 曲名のタグ（TITLE）とファイル名の両方。ファイル名の頭の番号（「07 」「1-07 」）は残す。
 * タグを読めない形式なら、ファイル名だけを変える。置き換えは [SafeRewrite] で行うので、途中で止まっても戻り、
 * Undo Last Change で元に戻せる
 */
class Rename(private val ctx: Context, private val tree: Uri) {
    /** 名前を変えた。[fileName] は新しいファイル名 */
    class Result(val fileName: String)

    suspend fun apply(dirId: String, song: Lookup.Song, title: String): Result {
        val work = File(ctx.cacheDir, "rename").apply { deleteRecursively(); mkdirs() }
        try {
            val ext = song.doc.name.substringAfterLast('.', "")
            val copy = File(work, "r.$ext")
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(song.uri)?.use { s -> copy.outputStream().use { s.copyTo(it) } }
                    ?: throw IOException("can't read ${song.doc.name}")
                retitle(copy, title)
            }
            val rewrite = SafeRewrite(ctx, tree)
            val children = rewrite.children(dirId)
            val taken = (children.keys - song.doc.name).toMutableSet()
            val name = FileNames.unique(fileName(song.doc.name, title), taken)
            taken += name
            // 歌詞のファイルも曲と同じ名前にする（そうしないと歌詞が出なくなる）
            val lyrics = withContext(Dispatchers.IO) { rewrite.lyricsSteps(work, children, taken, song.doc.name, name) }
            rewrite.run(dirId, listOf(SafeRewrite.Step(song.doc.id, song.doc.name, name, copy)) + lyrics, null,
                keepAsUndo = true, title = title) { _, _ -> }
            return Result(name)
        } finally {
            work.deleteRecursively()
        }
    }

    companion object {
        private val NUMBER = Regex("^(\\d{1,3}(?:-\\d{1,3})?)[ ._-]+")

        /**
         * 新しいファイル名: 今の名前の頭の番号 + 新しい曲名 + 今の拡張子。曲名がもう同じ番号で始まっていたら足さない
         * （タグのない曲では、ファイル名「01 Song」が曲名として入っているので、そのまま Save すると「01 01 Song」になった）
         */
        fun fileName(old: String, title: String): String {
            val dot = old.lastIndexOf('.')
            val base = if (dot > 0) old.substring(0, dot) else old
            val ext = if (dot > 0) old.substring(dot).lowercase() else ""
            val num = NUMBER.find(base)?.groupValues?.get(1)
            val numbered = num == null || NUMBER.find(title)?.groupValues?.get(1) == num
            return FileNames.clean(if (numbered) title else "$num $title") + ext
        }

        /** TITLE だけを変える（ほかのタグと絵はそのまま）。タグを読めない形式なら何もしない */
        private fun retitle(file: File, title: String) {
            val tags = Native.tags(file.path)?.toMutableMap() ?: return
            tags["TITLE"] = listOf(title)
            if (!Native.write(file.path, tags, null)) throw IOException("TagLib can't save ${file.name}")
            if (Native.tags(file.path)?.get("TITLE")?.firstOrNull() != title) throw IOException("title differs after writing ${file.name}")
        }
    }
}
