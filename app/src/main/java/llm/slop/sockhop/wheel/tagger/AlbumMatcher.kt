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

import kotlin.math.abs

/**
 * フォルダ＝1アルバムとみなして、どの盤かを決め、各ファイルに曲を割り当てる。
 * 1曲ずつ一番合う録音を選ぶと、同じ曲が入ったベスト盤などに散らばるので、盤の単位で決める。
 * どれも純粋な関数（JVM でテストする: AlbumMatcherTest）。
 */
object AlbumMatcher {
    /** これより低い一致度の録音は、盤の数え上げに使わない */
    const val MIN_HIT = 0.5
    /** これより低い一致度の行は、最初からチェックを外す */
    const val MIN_ENABLED = 0.8
    /** ファイルの長さと曲の長さがこれ（秒）より離れていたら、チェックを外す */
    const val MAX_LENGTH_DIFF = 7
    /** 1ファイル分の重み。曲数の差1つは MISMATCH_COST 分の減点 */
    private const val PER_FILE = 10.0
    private const val MISMATCH_COST = 3.0
    /** 曲数の差のうち、MISMATCH_COST で減点するのはここまで。その先は MISMATCH_TAIL で軽く減点する */
    private const val MISMATCH_FULL = 2
    private const val MISMATCH_TAIL = 1.0
    private const val JP_BONUS = 0.5
    /** 1位と2位の差がこれより小さければ、候補の一覧で選んでもらう（半ファイル分） */
    const val CLOSE = PER_FILE / 2
    /** 録音は違うが曲名が同じ曲に当てたときの、一致度の掛け目 */
    private const val TITLE_ONLY = 0.99

    /**
     * 盤ごとに「このフォルダの何ファイルを含むか（一致度つき）」と「曲数の差」で点を付け、
     * 同じアルバムの再発盤をまとめて、点の高い順に返す。
     */
    fun rank(files: List<FileMatch>): List<AlbumCandidate> {
        class Agg(val ref: ReleaseRef) { val files = HashSet<String>(); var sum = 0.0 }
        val byRelease = LinkedHashMap<String, Agg>()
        for (f in files) {
            // ファイルごとに、盤ごとの一番高い一致度だけを数える
            val best = HashMap<String, Pair<ReleaseRef, Double>>()
            for (h in f.hits) {
                if (h.score < MIN_HIT) continue
                for (r in h.releases) {
                    val cur = best[r.id]
                    if (cur == null || h.score > cur.second) best[r.id] = r to h.score
                }
            }
            for ((id, p) in best) {
                val a = byRelease.getOrPut(id) { Agg(p.first) }
                if (a.files.add(f.name)) a.sum += p.second
            }
        }
        val n = files.size
        // 同じアルバムの再発盤（同じ release group・同じ曲数・同じファイルを含む）は1つにまとめる
        val groups = byRelease.values.groupBy { Triple(it.ref.releaseGroupId ?: it.ref.id, it.ref.trackCount, it.files.toSortedSet().toList()) }
        return groups.values.map { members ->
            val ordered = members.sortedWith(
                compareByDescending<Agg> { it.ref.country == "JP" }
                    .thenBy { it.ref.year ?: Int.MAX_VALUE }
                    .thenBy { it.ref.id })
            val top = ordered.first()
            AlbumCandidate(
                releaseIds = ordered.map { it.ref.id },
                title = top.ref.title,
                year = ordered.mapNotNull { it.ref.year }.minOrNull(),
                country = top.ref.country,
                trackCount = top.ref.trackCount,
                matchedFiles = top.files.size,
                points = ordered.maxOf { points(it.sum, it.ref, n) },
            )
        }.sortedWith(compareByDescending<AlbumCandidate> { it.points }.thenBy { it.releaseIds.first() })
    }

    /** 盤の点: 載っているファイルの一致度の合計から、曲数の差の分を引く（日本盤は少し足す） */
    private fun points(sum: Double, ref: ReleaseRef, files: Int) =
        sum * PER_FILE - mismatch(abs(ref.trackCount - files)) + (if (ref.country == "JP") JP_BONUS else 0.0)

    /**
     * 曲数の差の減点。差が大きくなると軽くする。フォルダにアルバムの一部しかなくても、
     * その曲が入ったシングルに負けず、曲数がずっと多いベスト盤にはやはり勝つ
     */
    private fun mismatch(d: Int) = minOf(d, MISMATCH_FULL) * MISMATCH_COST + maxOf(d - MISMATCH_FULL, 0) * MISMATCH_TAIL

    /** 1位と2位が近く、使う人に選んでもらうべきか */
    fun needsChoice(ranked: List<AlbumCandidate>): Boolean =
        ranked.size >= 2 && ranked[0].points - ranked[1].points < CLOSE

    /** まとめた盤の中から、日本盤らしいものを選ぶ（国 JP、文字 Jpan、言語 jpn の順に重い。同点なら古いもの） */
    fun chooseEdition(details: List<ReleaseDetail>): ReleaseDetail? = details.minWithOrNull(
        compareByDescending<ReleaseDetail> {
            (if (it.country == "JP") 4 else 0) + (if (it.script == "Jpan") 2 else 0) + (if (it.language == "jpn") 1 else 0)
        }.thenBy { it.year ?: Int.MAX_VALUE }.thenBy { it.id })

    /**
     * 決まった盤の曲順で、各ファイルに曲を割り当てる。
     * - どの曲にも当てはまらないファイルは、曲なし・チェックなし
     * - 同じ曲に2つ以上のファイルが当たったら、その全部をチェックなし
     * - 一致度が低い・長さが合わない行は、チェックなし
     */
    fun assign(files: List<FileMatch>, release: ReleaseDetail): List<Proposal> {
        val byRecording = release.tracks.groupBy { it.recordingId }
        val byTitle = release.tracks.groupBy { Lrclib.norm(it.title) }
        val first = files.map { f ->
            // 同じ録音がこの盤に載っていればそれ。なければ同じ曲名の曲（同じ歌の別の録音として登録されていることがある）。
            // 曲名だけで当てたものは、少しだけ低く数える
            val candidates = f.hits.filter { it.score >= MIN_HIT }.flatMap { h ->
                byRecording[h.recordingId]?.map { it to h.score }
                    ?: byTitle[Lrclib.norm(h.title)].orEmpty().map { it to h.score * TITLE_ONLY }
            }
            val best = candidates.maxByOrNull { it.second }
            Triple(f, best?.first, best?.second ?: 0.0)
        }
        val dup = first.mapNotNull { it.second }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        return first.map { (f, track, score) ->
            val reason = when {
                track == null -> "not found on this album"
                track in dup -> "same track as another file"
                score < MIN_ENABLED -> "low match"
                f.durationSec != null && track.lengthSec != null &&
                    abs(f.durationSec - track.lengthSec) > MAX_LENGTH_DIFF -> "length differs"
                else -> null
            }
            Proposal(f.name, track, reason == null, reason, score)
        }
    }
}
