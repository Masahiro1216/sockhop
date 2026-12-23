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
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.tagger.Net
import llm.slop.sockhop.wheel.tagger.ReleaseDetail
import llm.slop.sockhop.wheel.tagger.WikiCovers
import org.json.JSONObject
import java.io.File

/** Cover Art Archive にジャケットがないアルバムの候補を集める（[WikiCovers]）。Get Song Info と CD の「Choose Cover」で使う */
class CoverFetch(ctx: Context) {
    private val net = Net(Lookup.USER_AGENT, File(ctx.cacheDir, "tagger"))

    /** ジャケットの候補1つ: 説明、書き込める形の [jpeg]、画面に出す絵 */
    class Cover(val about: String, val jpeg: ByteArray, val image: ImageBitmap)

    /** [release] のジャケットの候補（なければ空）。通信できなければ [Net.Failed] */
    suspend fun find(release: ReleaseDetail): List<Cover> {
        val answer = net.get(WikiCovers.searchUrl(release.title, release.artist)) ?: return emptyList()
        return WikiCovers.covers(JSONObject(String(answer, Charsets.UTF_8)), release.artist).mapNotNull { c ->
            net.get(c.url)?.let { Lookup.toJpeg(it) }?.let { cover("${c.title}\n${c.about}", it) }
        }.also { EventLog.log("cover", "${release.title}: ${it.size} candidates") }
    }

    private suspend fun cover(about: String, jpeg: ByteArray): Cover? = withContext(Dispatchers.Default) {
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)?.let { Cover(about, jpeg, it.asImageBitmap()) }
    }
}
