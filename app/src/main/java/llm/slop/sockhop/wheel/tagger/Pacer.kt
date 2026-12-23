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
 * 問い合わせの間隔を守る（相手ごとに1つ）。時計は差し替えられる（JVM でテストする）。
 * - [minGapMs]: 次の問い合わせまでに空ける時間（AcoustID は 1 秒に 3 回まで → 334 ms、MusicBrainz は 1 秒に 1 回まで → 1000 ms）
 * - 混んでいる・つながらないときは間隔を倍にする（指数バックオフ。[maxGapMs] まで）。うまくいったら元に戻す
 */
class Pacer(private val minGapMs: Long, private val maxGapMs: Long = MAX_GAP_MS, private val clock: () -> Long) {
    private var next = 0L
    var gapMs = minGapMs
        private set

    /** 次の問い合わせの枠を取る。返すのは、それまで待つ時間（ms） */
    @Synchronized fun reserve(): Long {
        val now = clock()
        val at = maxOf(now, next)
        next = at + gapMs
        return at - now
    }

    /** 混んでいると言われた（503・429）: 間隔を広げ、今から間隔を空ける */
    @Synchronized fun backoff() {
        gapMs = (gapMs * 2).coerceAtMost(maxGapMs)
        next = maxOf(next, clock() + gapMs)
    }

    @Synchronized fun ok() { gapMs = minGapMs }

    companion object {
        /** 広げる間隔の上限。相手が数十秒止まっても待てるように */
        const val MAX_GAP_MS = 32_000L
    }
}
