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

/*
 * 曲情報の取得（2.0.0）の、判断に使うデータの形。Android の型には触れない（JVM でテストする）。
 * AcoustID の答え（Hit / ReleaseRef）と、MusicBrainz の盤の詳しい情報（ReleaseDetail）。
 */

/** AcoustID の答えに出てくる「この録音が載っている盤」と、その盤での曲の位置 */
data class ReleaseRef(
    val id: String,
    val title: String,
    val country: String?,
    val year: Int?,
    /** 盤全体の曲数（全部のディスクの合計） */
    val trackCount: Int,
    val mediumCount: Int,
    val releaseGroupId: String?,
)

/** 1つのファイルについて、AcoustID が返した録音の候補 1つ */
data class Hit(
    /** 指紋の一致度 0〜1 */
    val score: Double,
    val recordingId: String,
    val title: String,
    val artist: String,
    val releases: List<ReleaseRef>,
)

/** フォルダの中の1ファイルと、その指紋の照合結果 */
data class FileMatch(
    val name: String,
    /** 曲の長さ（秒）。分からなければ null */
    val durationSec: Int?,
    val hits: List<Hit>,
)

/** MusicBrainz の盤の詳しい情報（曲順つき） */
data class ReleaseDetail(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int?,
    val country: String?,
    /** text-representation の文字の種類（"Jpan" など） */
    val script: String?,
    /** text-representation の言語（"jpn" など） */
    val language: String?,
    val releaseGroupId: String?,
    val tracks: List<Track>,
) {
    val mediumCount get() = tracks.maxOfOrNull { it.disc } ?: 1
}

data class Track(
    val disc: Int,
    val number: Int,
    val title: String,
    val artist: String,
    val recordingId: String,
    /** 長さ（秒）。分からなければ null */
    val lengthSec: Int?,
)

/** アルバムの候補（同じアルバムの再発盤はまとめてある）。一覧に出す1行 */
data class AlbumCandidate(
    /** まとめた盤の id。日本盤らしいもの、古いものの順 */
    val releaseIds: List<String>,
    val title: String,
    val year: Int?,
    val country: String?,
    val trackCount: Int,
    /** このフォルダの何ファイルがこの盤に載っているか */
    val matchedFiles: Int,
    val points: Double,
)

/** 1ファイルへの割り当ての案（変更の一覧の1行） */
data class Proposal(
    val file: String,
    val track: Track?,
    /** 最初からチェックを入れるか */
    val enabled: Boolean,
    /** チェックを外した理由（一覧には出さず、ログとテストで使う） */
    val reason: String?,
    val score: Double,
)
