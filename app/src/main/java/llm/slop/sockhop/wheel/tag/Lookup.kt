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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.BuildConfig
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.wheel.tagger.AlbumCandidate
import llm.slop.sockhop.wheel.tagger.AlbumMatcher
import llm.slop.sockhop.wheel.tagger.Api
import llm.slop.sockhop.wheel.tagger.FileMatch
import llm.slop.sockhop.wheel.tagger.Lrclib
import llm.slop.sockhop.wheel.tagger.LyricsFiles
import llm.slop.sockhop.wheel.tagger.Net
import llm.slop.sockhop.wheel.tagger.Proposal
import llm.slop.sockhop.wheel.tagger.ReleaseDetail
import llm.slop.sockhop.wheel.tagger.WikiCovers
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 1つのフォルダ（＝1枚のアルバム）の曲を調べる: 音の指紋 → AcoustID → 盤の候補 → MusicBrainz の曲順 → ジャケット。
 * 書き込みはしない（[Writer] がする）
 */
class Lookup(private val ctx: Context, private val tree: Uri) {
    /** フォルダの1曲 */
    class Song(val doc: Doc, val uri: Uri)

    /** 調べた結果。[matches] は [songs] と同じ順 */
    class Scan(val songs: List<Song>, val matches: List<FileMatch>, val unreadable: Int, val candidates: List<AlbumCandidate>)

    /** 書き換えの案。[lyrics] は [proposals] と同じ順（取れなかった曲・もう歌詞のファイルがある曲は null） */
    class Plan(val songs: List<Song>, val release: ReleaseDetail, val proposals: List<Proposal>, val cover: ByteArray?,
               val lyrics: List<Lrclib.Found?> = proposals.map { null }) {
        /** ジャケットだけ [cover] にしたもの */
        fun withCover(cover: ByteArray) = Plan(songs, release, proposals, cover, lyrics)
    }

    /** Wikipedia で見つけたジャケットの候補。[jpeg] は書き込める形 */
    class CoverFound(val about: String, val jpeg: ByteArray)

    private val net = Net(USER_AGENT, File(ctx.cacheDir, "tagger"))
    private val api = Api(net, BuildConfig.ACOUSTID_KEY)

    /** フォルダの中の曲（サブフォルダは見ない） */
    suspend fun songs(dir: Doc): List<Song> =
        MusicTree.list(ctx, tree, dir.id).filter { it.isTrack }.map { Song(it, MusicTree.docUri(tree, it.id)) }

    /** 全部の曲の指紋を取って AcoustID に聞く。[progress] は（調べ終えた数, 全部の数） */
    suspend fun scan(songs: List<Song>, progress: (Int, Int) -> Unit): Scan {
        var unreadable = 0
        val matches = songs.mapIndexed { i, s ->
            progress(i, songs.size)
            val fp = Fingerprint.of(ctx, s.uri)
            if (fp == null) unreadable++
            val hits = fp?.let { api.lookup(it.fingerprint, it.durationSec) }.orEmpty()
            android.util.Log.i("WheelTag", "${s.doc.name}: fp ${fp?.fingerprint?.length ?: -1} chars, " +
                "${fp?.durationSec} s, ${hits.size} recordings, ${hits.sumOf { it.releases.size }} releases, best ${hits.maxOfOrNull { it.score }}")
            FileMatch(s.doc.name, fp?.durationSec, hits)
        }
        progress(songs.size, songs.size)
        return Scan(songs, matches, unreadable, AlbumMatcher.rank(matches))
    }

    /**
     * 選んだアルバムで、曲順・各ファイルへの割り当て・ジャケット・歌詞を決める。
     * 歌詞は、見つかった曲のうち、まだ歌詞のファイルが横にない曲だけ取る（自分で置いた歌詞は上書きしない）。
     * [names] はフォルダの中の名前。[progress] は歌詞を取っている間の（取り終えた数, 全部の数）
     */
    suspend fun plan(scan: Scan, album: AlbumCandidate, names: Set<String>, progress: (Int, Int) -> Unit): Plan? {
        val details = album.releaseIds.take(MAX_EDITIONS).mapNotNull { api.release(it) }
        val release = AlbumMatcher.chooseEdition(details) ?: return null
        val proposals = AlbumMatcher.assign(scan.matches, release)
        val cover = api.cover(release.id, release.releaseGroupId)?.let { toJpeg(it) }
        val want = proposals.indices.filter { i ->
            proposals[i].track != null && LyricsFiles.of(scan.songs[i].doc.name, names).isEmpty()
        }
        val lyrics = MutableList<Lrclib.Found?>(proposals.size) { null }
        want.forEachIndexed { k, i ->
            progress(k, want.size)
            lyrics[i] = api.lyrics(proposals[i].track!!, release.title)
        }
        return Plan(scan.songs, release, proposals, cover, lyrics)
    }

    /** Cover Art Archive にないときの、ジャケットの候補（[WikiCovers]）。なければ空。通信できなければ [Net.Failed] */
    suspend fun covers(release: ReleaseDetail): List<CoverFound> {
        val answer = net.get(WikiCovers.searchUrl(release.title, release.artist)) ?: return emptyList()
        return WikiCovers.covers(JSONObject(String(answer, Charsets.UTF_8)), release.artist).mapNotNull { c ->
            net.get(c.url)?.let { toJpeg(it) }?.let { CoverFound("${c.title}\n${c.about}", it) }
        }
    }

    companion object {
        const val USER_AGENT = "WheelPlayer/2.0.0 ( ${BuildConfig.TAGGER_CONTACT} )"
        /** まとめた再発盤のうち、詳しく聞く数（MusicBrainz は 1 秒に 1 回なので多くしない） */
        private const val MAX_EDITIONS = 5
        private const val COVER_PX = 500
        private const val JPEG_QUALITY = 90

        /** ジャケットを 500 px までの JPEG にする（Cover Art Archive の front-500 は大抵そのまま） */
        suspend fun toJpeg(b: ByteArray): ByteArray? = withContext(Dispatchers.Default) {
            val bmp = BitmapFactory.decodeByteArray(b, 0, b.size) ?: return@withContext null
            val isJpeg = b.size > 2 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte()
            if (isJpeg && maxOf(bmp.width, bmp.height) <= COVER_PX) return@withContext b
            val long = maxOf(bmp.width, bmp.height)
            val s = if (long > COVER_PX) Bitmap.createScaledBitmap(bmp, bmp.width * COVER_PX / long, bmp.height * COVER_PX / long, true) else bmp
            ByteArrayOutputStream().also { s.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }.toByteArray()
        }
    }
}
