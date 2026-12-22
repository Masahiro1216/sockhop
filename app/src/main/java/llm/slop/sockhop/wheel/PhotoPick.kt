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
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.wheel.tag.ArtistPhotoFetch
import kotlin.coroutines.cancellation.CancellationException

/**
 * アーティストの写真を選ぶ（長押しの「Choose Photo」）。候補（Wikipedia・Wikidata の画像）を1枚ずつ大きく出し、
 * 回してめくる。真ん中で、その写真をアーティストのフォルダ（[dirs] の最初）に artist.jpg として置く。
 * 最後の行は「Keep Current」（何も変えずに戻る）。
 */
class PhotoPick(val artist: String, val dirs: List<String>) {
    sealed interface State
    object Loading : State
    class Failed(val message: String) : State
    class Ready(val photos: List<Shown>) : State
    class Saving : State

    /** 候補1つと、画面に出す絵 */
    class Shown(val found: ArtistPhotoFetch.Found, val image: ImageBitmap)

    var state by mutableStateOf<State>(Loading)
        private set
    var selected by mutableIntStateOf(0)
        private set
    private var photos: List<Shown> = emptyList()

    /** 行の数（候補と「Keep Current」） */
    val rows get() = if (state is Ready) photos.size + 1 else 0

    /** 選んでいるのが「Keep Current」か */
    val keepSelected get() = selected >= photos.size

    /** 候補を集める（画面を開いたとき。閉じたら止まる） */
    suspend fun load(ctx: Context) {
        // 通信・答えの形・カードのどれで失敗しても落ちないように、全部受け止める（閉じたときの止める合図だけは通す）
        state = runCatching {
            val found = ArtistPhotoFetch(ctx).find(artist)
            photos = withContext(Dispatchers.Default) {
                found.mapNotNull { f -> BitmapFactory.decodeByteArray(f.bytes, 0, f.bytes.size)?.let { Shown(f, it.asImageBitmap()) } }
            }
            Ready(photos)
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            EventLog.log("photo", "$artist: ${e.message}")
            Failed("Couldn't look for photos.\nCheck Wi-Fi and try again")
        }
    }

    /** 回す（変わったら true） */
    fun scroll(dir: Int): Boolean {
        val next = (selected + dir).coerceIn(0, (rows - 1).coerceAtLeast(0))
        if (next == selected) return false
        selected = next
        return true
    }

    /** 選んでいる写真を置く。終わったときに出す言葉 */
    suspend fun save(ctx: Context): String {
        val shown = photos.getOrNull(selected) ?: return ""
        state = Saving()
        // カードが抜かれた・フォルダが消えたときは、SAF が IOException 以外も投げる
        return runCatching {
            ArtistPhotoFetch(ctx).save(artist, dirs.first(), shown.found)
            ArtStore.forgetPhoto(dirs)
            "Photo set for $artist"
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            EventLog.log("photo", "$artist: can't save: ${e.message}")
            state = Ready(photos)
            "Couldn't save the photo"
        }
    }
}

/** 写真を選ぶ画面 */
@Composable
internal fun PhotoPickScreen(pick: PhotoPick, titleBar: @Composable (String) -> Unit, message: @Composable (String) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(pick) { if (pick.state is PhotoPick.Loading) pick.load(context) }
    Column(Modifier.fillMaxSize()) {
        val s = pick.state
        titleBar(if (s is PhotoPick.Ready) "${pick.selected + 1} / ${pick.rows}" else "")
        when {
            s is PhotoPick.Loading -> message("Looking for photos…")
            s is PhotoPick.Saving -> message("Saving…")
            s is PhotoPick.Failed -> message(s.message)
            s is PhotoPick.Ready && s.photos.isEmpty() ->
                message("No photos found\n\nYou can put artist.jpg\nin the artist's folder\non the microSD card")
            s is PhotoPick.Ready && pick.keepSelected -> message("Keep Current\n\nCenter: go back\nwithout changing")
            s is PhotoPick.Ready -> PhotoCandidate(pick.artist, s.photos[pick.selected])
        }
    }
}

@Composable
private fun PhotoCandidate(artist: String, shown: PhotoPick.Shown) {
    val theme = ThemeStore.current
    val f = shown.found
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(shown.image, null, Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
        // 一覧に出るときの見え方（丸く切る）
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(shown.image, null, Modifier.size(46.dp).clip(CircleShape).background(theme.art), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(14.dp))
            Text(artist, color = theme.ink, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(listOf(f.source.label, f.about).filter(String::isNotEmpty).joinToString(" · "), color = theme.subText,
            fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(listOf(f.image.author, f.image.license).filter(String::isNotEmpty).joinToString(" · ").ifEmpty { f.image.file },
            color = theme.subText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text("Center: use this photo", color = theme.accent, fontSize = 14.sp)
    }
}
