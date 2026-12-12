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

import android.media.AudioManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.ui.TagReader

/**
 * 再生中の画面。スマホの音楽アプリのような形:
 * 背景はジャケットの色、大きなジャケット（一時停止中は少し小さく）、太字の曲名とアーティスト（左寄せ、
 * 長いときは流す）、細い進み具合のバー、いつも出ている音量のバー。
 * 操作はホイールだけなので、画面にボタンは置かない。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NowPlayingScreen(state: PlayerState, audio: AudioManager, volumeShownAt: Long) {
    val theme = ThemeStore.current
    val context = LocalContext.current
    // ジャケットと曲情報は Sockhop の TagReader（Rockbox のタグ読み取り、cover.jpg も探す）で読む
    var art by remember { mutableStateOf<ImageBitmap?>(null) }
    var colors by remember { mutableStateOf<Pair<Color, Color>?>(null) }
    LaunchedEffect(state.currentId) {
        val item = state.currentItem ?: run { art = null; colors = null; return@LaunchedEffect }
        val a = runCatching { TagReader.read(context, item, withArt = true).art }.getOrNull()
        art = a
        colors = a?.let { withContext(Dispatchers.Default) { backgroundOf(it) } }
    }
    // ジャケットがないときは、テーマの選択色を暗くしたもの
    val fallback = darken(theme.accent)
    val top by animateColorAsState(colors?.first ?: fallback, tween(600), label = "top")
    val bottom by animateColorAsState(colors?.second ?: darken(fallback, 0.5f), tween(600), label = "bottom")
    val ink = Color.White
    val sub = Color.White.copy(alpha = 0.65f)
    val track = Color.White.copy(alpha = 0.25f)

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))) {
        // ジャケットは、幅いっぱい（左右の余白を除く）と、下の文字の分を残した高さの小さいほう
        val artSize = min(maxWidth - 40.dp, maxHeight - 168.dp).coerceAtLeast(80.dp)
        val scale by animateFloatAsState(if (state.isPlaying) 1f else 0.82f,
            spring(dampingRatio = 0.65f, stiffness = 300f), label = "art")
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                if (state.count > 0) Text("${state.index + 1} of ${state.count}", fontSize = 12.sp, color = sub)
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(artSize).scale(scale)
                        .shadow(if (state.isPlaying) 18.dp else 6.dp, RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp)).background(theme.art),
                    contentAlignment = Alignment.Center,
                ) {
                    val a = art
                    if (a != null) Image(a, "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Text("♪", fontSize = 64.sp, color = theme.artNote)
                }
            }
            Text(state.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1,
                modifier = Modifier.fillMaxWidth().basicMarquee(initialDelayMillis = 2000))
            // アーティストとアルバム（タグがなければ行ごと出さない）
            val byline = listOf(state.artist, state.album).filter { it.isNotBlank() }.joinToString(" — ")
            if (byline.isNotEmpty()) Text(byline, fontSize = 15.sp, color = sub, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(14.dp))

            // 進み具合
            val fraction = if (state.duration > 0) state.position.toFloat() / state.duration else 0f
            Bar(fraction, ink, track, 4.dp)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(fmtTime(state.position), fontSize = 11.sp, color = sub)
                Spacer(Modifier.weight(1f))
                Text("-" + fmtTime((state.duration - state.position).coerceAtLeast(0)), fontSize = 11.sp, color = sub)
            }
            Spacer(Modifier.height(10.dp))

            // 音量（ホイールを回しているあいだは太く明るくする）
            val turning = System.currentTimeMillis() - volumeShownAt < 1500
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
            val barHeight by animateFloatAsState(if (turning) 8f else 4f, label = "vol")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("🔈", fontSize = 11.sp, color = sub, modifier = Modifier.width(16.dp))
                Box(Modifier.weight(1f)) { Bar(vol, if (turning) ink else sub, track, barHeight.dp) }
                Text("🔊", fontSize = 11.sp, color = sub, modifier = Modifier.width(16.dp))
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float, fill: Color, rest: Color, h: androidx.compose.ui.unit.Dp) {
    Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(h / 2)).background(rest)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(fill))
    }
}

private fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** ジャケットの上半分と下半分の平均の色を、白い文字が読める暗さにしたもの */
private fun backgroundOf(art: ImageBitmap): Pair<Color, Color> {
    val small = android.graphics.Bitmap.createScaledBitmap(art.asAndroidBitmap(), 1, 2, true)
    val top = Color(small.getPixel(0, 0))
    val bottom = Color(small.getPixel(0, 1))
    return darken(top) to darken(bottom, 0.5f)
}

/** 白い文字が読める暗さまで下げる */
private fun darken(c: Color, amount: Float = 0.3f): Color {
    var x = lerp(c.copy(alpha = 1f), Color.Black, amount)
    while (x.luminance() > 0.18f) x = lerp(x, Color.Black, 0.15f)
    return x
}
