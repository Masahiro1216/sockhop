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

import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.db.TagDb

/**
 * アーティストごと・アルバムごとの一覧。曲のタグ（Sockhop のデータベース TagDb）から作る。
 * - アーティスト: アルバムアーティストがあればそれ、なければアーティスト（同じアルバムがばらけないように）
 * - アルバム: アルバム名とアーティストの組で1つ（同じ名前の別のアルバムを混ぜない）
 * - アルバムの中は ディスク → 曲番号 → ファイル名 の順
 * タグのない曲は「Unknown Artist」「Unknown Album」にまとめて、いちばん後ろに置く。
 * 一覧の行はフォルダと同じ形（Doc）で出し、id を「wheel:artist…」「wheel:album…」にして見分ける。
 */
object Catalog {
    const val UNKNOWN_ARTIST = "Unknown Artist"
    const val UNKNOWN_ALBUM = "Unknown Album"
    private const val SEP = '\u0001'
    const val ARTIST = "wheel:artist$SEP"
    const val ALBUM = "wheel:album$SEP"

    class Row(val id: String, val name: String, val dirId: String, val dirName: String,
              val artist: String, val albumArtist: String, val album: String, val disc: Int, val track: Int) {
        val who get() = albumArtist.trim().ifEmpty { artist.trim() }.ifEmpty { UNKNOWN_ARTIST }
        val albumName get() = album.trim().ifEmpty { UNKNOWN_ALBUM }
    }

    fun isVirtual(id: String) = id.startsWith(ARTIST) || id.startsWith(ALBUM)

    /** 名前の自然順。「Unknown …」は後ろ */
    private fun order(unknown: String) = compareBy<String> { it == unknown }.then(NaturalOrder)

    fun artists(rows: List<Row>): List<Doc> = rows.map { it.who }.distinct().sortedWith(order(UNKNOWN_ARTIST))
        .map { Doc(ARTIST + it, it, isDir = true) }

    /** アルバムの一覧。[artist] があればそのアーティストのアルバムだけ */
    fun albums(rows: List<Row>, artist: String? = null): List<Doc> = rows.filter { artist == null || it.who == artist }
        .map { it.who to it.albumName }.distinct()
        .sortedWith(compareBy<Pair<String, String>, String>(order(UNKNOWN_ALBUM)) { it.second }.thenBy(NaturalOrder) { it.first })
        .map { (who, album) -> Doc(ALBUM + who + SEP + album, album, isDir = true) }

    /** アルバムの曲（ディスク → 曲番号 → ファイル名） */
    fun tracks(rows: List<Row>, albumId: String): List<Row> {
        val (who, album) = albumId.removePrefix(ALBUM).split(SEP, limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        return rows.filter { it.who == who && it.albumName == album }
            .sortedWith(compareBy<Row>({ it.disc }, { it.track }).thenBy(NaturalOrder) { it.name })
    }

    /** 仮のフォルダ（アーティスト・アルバム）を開いたときの一覧 */
    fun listing(rows: List<Row>, dir: Doc): Listing = when {
        dir.id.startsWith(ARTIST) -> Listing(dir, albums(rows, dir.id.removePrefix(ARTIST)), emptyList())
        else -> {
            val t = tracks(rows, dir.id)
            Listing(dir, emptyList(), t.map { Doc(it.id, it.name, isDir = false) }, t.map { Doc(it.dirId, it.dirName, isDir = true) })
        }
    }

    /** データベースの曲。[present] があれば、今のカードにある曲だけ */
    fun rows(present: Set<String>?): List<Row> = TagDb.tracks.filter { present == null || it.id in present }.map {
        Row(it.id, it.name, it.dir, it.dirName, it.artist, it.albumArtist, it.album, it.discNum, it.trackNum)
    }
}
