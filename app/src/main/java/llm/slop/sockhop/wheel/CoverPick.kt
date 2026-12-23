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

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.coroutines.cancellation.CancellationException
import llm.slop.sockhop.wheel.cd.CdAlbum
import llm.slop.sockhop.wheel.tag.CoverFetch

/** 取り込む前の CD のジャケットを選ぶ（CD の画面の「Choose Cover」）。選んだものは、取り込む曲に入る */
class CoverPick(val album: CdAlbum) {
    /** 候補。null は探しているところ */
    var covers by mutableStateOf<List<CoverFetch.Cover>?>(null)
        private set
    /** 候補がないときに出す文 */
    var problem by mutableStateOf("")
        private set
    var selected by mutableIntStateOf(0)
        private set

    /** 選んでいるジャケット（「No Cover」や、候補がなければ null） */
    val chosen get() = covers?.getOrNull(selected)

    /** 候補を集める（画面を開いたとき。閉じたら止まる） */
    suspend fun load(ctx: Context) {
        covers = runCatching { CoverFetch(ctx).find(album.release).also { problem = "No covers found" } }.getOrElse { e ->
            if (e is CancellationException) throw e
            EventLog.log("cover", "${album.release.title}: ${e.message}")
            problem = "Couldn't look for covers.\nCheck Wi-Fi and try again"
            emptyList()
        }
    }

    /** 回す（変わったら true） */
    fun scroll(dir: Int): Boolean {
        val next = (selected + dir).coerceIn(0, covers?.size ?: 0)
        if (next == selected) return false
        selected = next
        return true
    }
}

/** CD のジャケットを選ぶ画面（探し中・見つからない・候補） */
@Composable
internal fun CdCoverScreen(pick: CoverPick, touch: Boolean, onMove: (Int) -> Unit, onUse: () -> Unit,
                           titleBar: @Composable (String) -> Unit, message: @Composable (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(pick) { if (pick.covers == null) pick.load(context) }
    val covers = pick.covers
    Column(Modifier.fillMaxSize()) {
        titleBar(if (covers.isNullOrEmpty()) "" else "${pick.selected + 1} / ${covers.size + 1}")
        when {
            covers == null -> message("Looking for a cover…")
            covers.isEmpty() -> message(pick.problem)
            else -> CoverPickScreen(covers, pick.selected, touch, onMove, onUse, message)
        }
    }
}

/** ジャケットの候補を1枚ずつ見せる画面（Get Song Info の途中と、CD の「Choose Cover」）。[selected] が候補の数と同じなら「付けない」 */
@Composable
internal fun CoverPickScreen(covers: List<CoverFetch.Cover>, selected: Int, touch: Boolean, onMove: (Int) -> Unit, onUse: () -> Unit,
                             message: @Composable (String) -> Unit) {
    val theme = ThemeStore.current
    val key = if (touch) "Use" else "Center"
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val c = covers.getOrNull(selected)
            if (c == null) message("No Cover\n\n${if (touch) "Skip" else "Center"}: go on\nwithout adding a cover")
            else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(c.image, null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                Text(c.about, color = theme.subText, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center)
                Text("$key: use this cover", color = theme.accent, fontSize = 14.sp)
            }
        }
        if (touch) PickKeys(canBack = selected > 0, canNext = selected < covers.size,
            useLabel = if (selected < covers.size) "Use" else "Skip", onMove = onMove, onUse = onUse)
    }
}
