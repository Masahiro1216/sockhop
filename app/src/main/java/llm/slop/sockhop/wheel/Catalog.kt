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
 * タグ（Sockhop のデータベース TagDb）から作る一覧。並びは Apple Music のライブラリに合わせる。
 * - Artists → アーティスト → 「All Songs」とアルバム → 曲
 * - Albums（副題にアーティスト）→ 曲
 * - Songs: 全部の曲を曲名の順（副題にアーティスト）
 * - Genres → ジャンル → アルバム → 曲
 * - Recently Added: 新しく入った曲から [RECENT] 曲
 * アーティストはアルバムアーティストがあればそれ、なければアーティスト（同じアルバムがばらけないように）。
 * アルバムはアルバム名とアーティストの組で1つ。アルバムの中は ディスク → 曲番号 → ファイル名 の順。
 * 曲の行は、タグの曲名があればそれ（なければファイル名）を出す。
 * タグのない曲は「Unknown Artist」「Unknown Album」「Unknown Genre」にまとめて、いちばん後ろに置く。
 * 一覧の行はフォルダと同じ形（Doc）で出し、id を「wheel:…」にして見分ける。
 */
object Catalog {
    const val UNKNOWN_ARTIST = "Unknown Artist"
    const val UNKNOWN_ALBUM = "Unknown Album"
    const val UNKNOWN_GENRE = "Unknown Genre"
    const val ALL_SONGS = "All Songs"
    const val RECENT = 50
    private const val SEP = '\u0001'
    const val ARTIST = "wheel:artist$SEP"
    const val ALBUM = "wheel:album$SEP"
    const val ARTIST_SONGS = "wheel:artistsongs$SEP"
    const val GENRE = "wheel:genre$SEP"

    class Row(val id: String, val name: String, val dirId: String, val dirName: String,
              val artist: String, val albumArtist: String, val album: String, val disc: Int, val track: Int,
              val title: String = "", val genre: String = "", val added: Long = 0,
              /** 最後に聴いた順番（新しいほど大きい）。聴いたことがなければ -1 */
              val played: Long = -1) {
        val who get() = albumArtist.trim().ifEmpty { artist.trim() }.ifEmpty { UNKNOWN_ARTIST }
        val albumName get() = album.trim().ifEmpty { UNKNOWN_ALBUM }
        val genreName get() = genre.trim().ifEmpty { UNKNOWN_GENRE }
        /** 一覧に出す曲名 */
        val label get() = title.trim().ifEmpty { name.substringBeforeLast('.') }
        /** 曲の副題（アーティスト） */
        val byline get() = artist.trim().ifEmpty { who }
    }

    fun isVirtual(id: String) = id.startsWith("wheel:") && listOf(ARTIST, ALBUM, ARTIST_SONGS, GENRE).any { id.startsWith(it) }

    /** 名前の自然順。「Unknown …」は後ろ */
    private fun order(unknown: String) = compareBy<String> { it == unknown }.then(NaturalOrder)
    private val inAlbum = compareBy<Row>({ it.disc }, { it.track }).thenBy(NaturalOrder) { it.name }

    fun artists(rows: List<Row>): List<Doc> = rows.map { it.who }.distinct().sortedWith(order(UNKNOWN_ARTIST))
        .map { Doc(ARTIST + it, it, isDir = true) }

    /**
     * Artists の一覧。行の左に、アーティストの写真（フォルダに置いた artist.jpg）、なければ
     * いちばん新しいアルバムのジャケットを出す。[rootId] は音楽フォルダ（そこに置いた写真は使わない）
     */
    fun artistListing(dir: Doc, rows: List<Row>, rootId: String, year: (Row) -> Int = ::yearOf): Listing {
        val covers = artistCovers(rows, year)
        val photos = artistPhotoDirs(rows, rootId)
        return Listing(dir, artists(rows), emptyList())
            .withArts(covers.entries.associate { (who, album) -> ARTIST + who to RowArtSource(album, photos[who].orEmpty()) })
    }

    /**
     * アーティストの写真（artist.jpg）を探すフォルダ: 曲が入ったフォルダの親（Music/アーティスト/アルバム なら
     * Music/アーティスト）、次に曲が入ったフォルダ。音楽フォルダそのもの（[rootId]）とその外は見ない
     * （そこに置くと全員が同じ写真になる）。「Unknown Artist」は探さない。
     * ほかのアーティストの曲も入っているフォルダ（Compilations など）も使わない（そこに置くと、その全員が同じ写真になる）
     */
    fun artistPhotoDirs(rows: List<Row>, rootId: String): Map<String, List<String>> {
        val owners = folderOwners(rows, rootId)
        return rows.filter { it.who != UNKNOWN_ARTIST }.groupBy { it.who }.mapValues { (who, songs) ->
            val dirs = songs.map { it.dirId }.distinct().filter { it.startsWith(rootId) && it != rootId }
            val parents = dirs.map { it.substringBeforeLast('/', "") }
                .filter { it.length > rootId.length && it.startsWith(rootId) }
            (parents + dirs).distinct().filter { owners[it] == setOf(who) }
        }.filterValues { it.isNotEmpty() }
    }

    /** フォルダ（音楽フォルダより下）ごとの、その中（下のフォルダも）の曲のアーティスト */
    private fun folderOwners(rows: List<Row>, rootId: String): Map<String, Set<String>> {
        val owners = HashMap<String, MutableSet<String>>()
        for (r in rows) {
            var dir = r.dirId
            while (dir.length > rootId.length && dir.startsWith(rootId)) {
                owners.getOrPut(dir) { HashSet() } += r.who
                dir = dir.substringBeforeLast('/', "")
            }
        }
        return owners
    }

    /**
     * アーティストごとの、いちばん新しいアルバム（ジャケットの id。[tileOf] の id）。
     * 新しさは年のタグ（アルバムの曲でいちばん大きい年）、同じ年や年がないときは本体に入った新しさ。
     * 年のあるアルバムは、年のないアルバムより先に選ぶ
     */
    fun artistCovers(rows: List<Row>, year: (Row) -> Int = ::yearOf): Map<String, String> = rows.groupBy { it.who }.mapValues { (_, songs) ->
        songs.groupBy { tileOf(it).id }.maxWith(compareBy<Map.Entry<String, List<Row>>> { e -> e.value.maxOf(year) }
            .thenBy { e -> e.value.maxOf { it.added } }).key
    }

    fun genres(rows: List<Row>): List<Doc> = rows.map { it.genreName }.distinct().sortedWith(order(UNKNOWN_GENRE))
        .map { Doc(GENRE + it, it, isDir = true) }

    /** アルバムの一覧（アルバム名の自然順・日本語の照合順。同じ名前はアーティストの順）。[filter] で絞る */
    fun albums(rows: List<Row>, filter: (Row) -> Boolean = { true }): List<Doc> = rows.filter(filter)
        .map { it.who to it.albumName }.distinct()
        .sortedWith(compareBy<Pair<String, String>, String>(order(UNKNOWN_ALBUM)) { it.second }.thenBy(NaturalOrder) { it.first })
        .map { (who, album) -> Doc(albumId(who, album), album, isDir = true) }

    private fun albumId(who: String, album: String) = ALBUM + who + SEP + album

    /** 曲が入っているアルバムの id（Albums の行の id） */
    fun albumIdOf(row: Row): String = albumId(row.who, row.albumName)

    /** そのアーティストのアルバム（アーティストのページ） */
    fun albums(rows: List<Row>, artist: String): List<Doc> = albums(rows) { it.who == artist }

    /** アルバムの id からアーティスト（副題に出す） */
    fun artistOf(albumId: String): String = albumId.removePrefix(ALBUM).substringBefore(SEP)

    /** アルバムの曲（ディスク → 曲番号 → ファイル名） */
    fun tracks(rows: List<Row>, albumId: String): List<Row> {
        val (who, album) = albumId.removePrefix(ALBUM).split(SEP, limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        return rows.filter { it.who == who && it.albumName == album }.sortedWith(inAlbum)
    }

    /** アーティストの全部の曲（アルバムの順、アルバムの中は曲順） */
    fun artistSongs(rows: List<Row>, artist: String): List<Row> = rows.filter { it.who == artist }
        .sortedWith(compareBy<Row, String>(order(UNKNOWN_ALBUM)) { it.albumName }.then(inAlbum))

    /** 全部の曲（曲名の順） */
    fun songs(rows: List<Row>): List<Row> = rows.sortedWith(compareBy(NaturalOrder) { it.label })

    /** 新しく入った曲（データベースに入った順の新しいほうから） */
    fun recent(rows: List<Row>, limit: Int = RECENT): List<Row> =
        rows.sortedWith(compareByDescending<Row> { it.added }.thenBy(NaturalOrder) { it.label }).take(limit)

    /** 最近聴いたアルバム（アルバムの中で最後に聴いた曲の新しい順）。トップのジャケットの並びに使う */
    fun recentlyPlayedAlbums(rows: List<Row>, limit: Int): List<Doc> = rows.filter { it.played >= 0 }
        .groupBy { tileOf(it).id }.values.sortedByDescending { g -> g.maxOf { it.played } }.take(limit)
        .map { tileOf(it.first()) }

    /** トップのジャケット1つ分: アルバム名のタグがあればそのアルバム、なければ曲の入ったフォルダ */
    fun tileOf(r: Row): Doc = if (r.albumName != UNKNOWN_ALBUM) Doc(ALBUM + r.who + SEP + r.albumName, r.albumName, isDir = true)
        else Doc(r.dirId, r.dirName, isDir = true)

    /** ジャケットの曲（アルバムか、フォルダ） */
    fun tileTracks(rows: List<Row>, id: String): List<Row> =
        if (id.startsWith(ALBUM)) tracks(rows, id) else rows.filter { it.dirId == id }.sortedWith(inAlbum)

    /** ジャケットの下に出すアーティスト（分からなければ空） */
    fun tileArtist(rows: List<Row>, id: String): String =
        (if (id.startsWith(ALBUM)) artistOf(id) else rows.firstOrNull { it.dirId == id }?.byline.orEmpty())
            .takeIf { it != UNKNOWN_ARTIST }.orEmpty()

    /** 最後に聴いた曲（下の再生中の帯に、何も鳴っていないときに出す） */
    /**
     * 再生の並びを、カードにある最後に聴いた曲の並びへ差し替えるか。止まっていて、今の曲が最後に聴いた曲でなく、
     * カードから消えているときだけ（鳴っている曲は触らない）。
     * v59: 消えた曲が並びに残ったままで、▶ やイヤホンのボタンで何も鳴らなかった
     */
    fun replaceStaleQueue(playing: Boolean, currentId: String?, lastId: String, gone: Boolean): Boolean =
        !playing && currentId != null && currentId != lastId && gone

    fun lastPlayed(rows: List<Row>): Row? = rows.filter { it.played >= 0 }.maxByOrNull { it.played }

    /** 最近入ったアルバム（アルバムの中でいちばん新しい曲の順）。トップのジャケットの並びに使う */
    fun recentAlbums(rows: List<Row>, limit: Int): List<Doc> = rows.groupBy { tileOf(it).id }
        .values.sortedByDescending { g -> g.maxOf { it.added } }.take(limit)
        .map { tileOf(it.first()) }

    /** 曲の一覧にする。曲名と副題（アーティスト）も付ける */
    fun songListing(dir: Doc, t: List<Row>, byline: Boolean = true) = Listing(dir, emptyList(),
        t.map { Doc(it.id, it.name, isDir = false) }, t.map { Doc(it.dirId, it.dirName, isDir = true) },
        names = t.associate { it.id to it.label },
        subs = if (byline) t.filter { it.byline != UNKNOWN_ARTIST }.associate { it.id to it.byline } else emptyMap())

    /** アルバムの一覧にする（副題にアーティスト） */
    fun albumListing(dir: Doc, albums: List<Doc>, front: List<Doc> = emptyList()) =
        Listing(dir, front + albums, emptyList(),
        subs = albums.filter { artistOf(it.id) != UNKNOWN_ARTIST }.associate { it.id to artistOf(it.id) }) // 「Unknown Artist」は副題に出さない

    /** 一覧の中のフォルダのうち、アルバムのもの（タグのアルバムか、曲が直接入ったフォルダ）の id */
    fun albumIds(rows: List<Row>, l: Listing): Set<String> {
        val dirs = rows.mapTo(HashSet()) { it.dirId }
        return l.folders.filter { it.id.startsWith(ALBUM) || it.id in dirs }.mapTo(LinkedHashSet()) { it.id }
    }

    /**
     * ジャケットを2列で並べる画面にするか（Apple Music のアーティストの画面のように）: 曲がなく、アルバムが2つ以上。
     * アルバムでないフォルダ（アーティストの「All Songs」、アーティストのフォルダなど）は、ジャケットの上に1行ずつ
     */
    fun isAlbumGrid(l: Listing, albums: Set<String>): Boolean = l.tracks.isEmpty() && albums.size >= 2

    /** ジャケットを並べる画面の「再生」で鳴らす曲: 並んだアルバムを順に、それぞれ曲順で */
    fun gridTracks(rows: List<Row>, albums: Set<String>): List<Row> = albums.flatMap { tileTracks(rows, it) }

    /** 仮のフォルダ（アーティスト・アルバム・ジャンル・All Songs）を開いたときの一覧 */
    fun listing(rows: List<Row>, dir: Doc): Listing = when {
        dir.id.startsWith(ARTIST) -> {
            val who = dir.id.removePrefix(ARTIST)
            // Apple Music と同じく、アーティストの中は「All Songs」とアルバム
            Listing(dir, listOf(Doc(ARTIST_SONGS + who, ALL_SONGS, isDir = true)) + albums(rows, who), emptyList())
        }
        dir.id.startsWith(ARTIST_SONGS) -> songListing(dir.copy(name = dir.id.removePrefix(ARTIST_SONGS)),
            artistSongs(rows, dir.id.removePrefix(ARTIST_SONGS)), byline = false)
        dir.id.startsWith(GENRE) -> { val g = dir.id.removePrefix(GENRE); albumListing(dir, albums(rows) { it.genreName == g }) }
        else -> songListing(dir, tracks(rows, dir.id), byline = false)
    }

    /**
     * 曲として出すファイルか。Sockhop のデータベースは「音声」の種類のファイルを全部入れるので、
     * 種類が audio/x-mpegurl のプレイリスト（.m3u8・.m3u）も入る。それは曲の一覧に出さない
     */
    internal fun isSong(name: String) = !llm.slop.sockhop.PlaylistFiles.isPlaylist(name)

    /** データベースの曲。[present] があれば、今のカードにある曲だけ */
    fun rows(present: Set<String>?): List<Row> =
        TagDb.tracks.filter { (present == null || it.id in present) && isSong(it.name) }.map(::rowOf)

    /** データベースの1曲（なければ null） */
    fun row(id: String): Row? = TagDb.tracks.firstOrNull { it.id == id }?.let(::rowOf)

    private fun rowOf(it: llm.slop.sockhop.ui.db.Track) =
        Row(it.id, it.name, it.dir, it.dirName, it.artist, it.albumArtist, it.album, it.discNum, it.trackNum,
            it.title, it.genre,
            // 新しさ: 入ったときの読み込みの回（新しい回ほど大きい）、同じ回ならファイルの日付
            (it.commitId.toLong() shl 42) + (it.modified / 1000).coerceIn(0, (1L shl 42) - 1),
            TagDb.statsOf(it.id).let { st -> if (st.playcount > 0) st.lastplayed else -1L })

    /** 曲の年のタグ（なければ 0） */
    private fun yearOf(r: Row): Int = TagDb.track(r.id)?.year?.coerceAtLeast(0) ?: 0
}
