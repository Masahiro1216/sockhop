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

import androidx.media3.common.Player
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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.plugins.Lrc
import llm.slop.sockhop.ui.TagReader
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState

/**
 * 再生中の画面。スマホの音楽アプリのような形:
 * 背景はジャケットの色、大きなジャケット（一時停止中は少し小さく）、太字の曲名とアーティスト（左寄せ、
 * 長いときは流す）、細い進み具合のバー、いつも出ている音量のバー。
 * 操作はおもにホイール。音量だけは画面のバーでも変えられる（[VolumeRow]）。
 */
@Composable
internal fun NowPlayingScreen(state: PlayerState, audio: AudioManager, volumeShownAt: Long, onHeart: () -> Unit = {},
                              onLyrics: () -> Unit = {}, onVolume: VolumeInput = VolumeInput({}, {}), full: Boolean = false,
                              onSpectrum: () -> Unit = {}) {
    llm.slop.sockhop.ui.db.TagDb.statsRevision // お気に入りが変わったら描き直す
    val fav = state.currentId?.let { Favorites.isFavorite(it) } == true
    val shown = remember(state.currentId, state.title, state.artist, state.album, llm.slop.sockhop.ui.db.TagDb.tracks) {
        Shown.of(state, state.currentId?.let(Catalog::row))
    }
    val theme = ThemeStore.current
    val context = LocalContext.current
    // ジャケットと曲情報は Sockhop の TagReader（Rockbox のタグ読み取り、cover.jpg も探す）で読む
    // 覚えてあれば（同じアルバム・先に読んだ次の曲）、曲が変わったその場で出す
    val known = remember(state.currentId) { state.currentId?.let(ArtStore::cachedFull) }
    var art by remember(state.currentId) { mutableStateOf<ImageBitmap?>(known?.image) }
    var colors by remember(state.currentId) { mutableStateOf(known?.let { it.top to it.bottom }) }
    var format by remember(state.currentId) { mutableStateOf<String?>(null) }
    LaunchedEffect(state.currentId) {
        WheelLyrics.current.value = null
        val item = state.currentItem ?: run { art = null; colors = null; return@LaunchedEffect }
        item.requestMetadata.mediaUri?.let { WheelLyrics.current.value = ArtStore.lyrics(context, it) }
        val f = ArtStore.full(context, item)
        art = f?.image
        colors = f?.let { it.top to it.bottom }
        // この曲の形式（「MP3 · 320 kbps · 44.1 kHz」）。アルバムの中でも曲ごとに違うことがある
        format = item.requestMetadata.mediaUri?.let { u ->
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AudioInfo.read(context, u, u.lastPathSegment?.substringAfterLast('/').orEmpty())
            }
        }?.let(AudioInfo::format)
    }
    // ジャケットがないときは、テーマの選択色を暗くしたもの
    val fallback = darken(theme.accent)
    val top by animateColorAsState(colors?.first ?: fallback, tween(600), label = "top")
    val bottom by animateColorAsState(colors?.second ?: darken(fallback, 0.5f), tween(600), label = "bottom")
    val ink = Color.White
    val sub = Color.White.copy(alpha = 0.65f)
    val track = Color.White.copy(alpha = 0.25f)
    // 全画面のときは、背景（ジャケットの色）は外側の画面全体に塗ってもらう（下の操作の帯まで同じ色にする）
    SideEffect { NowPlayingBackdrop.top.value = top; NowPlayingBackdrop.bottom.value = bottom }
    val bg = if (full) Modifier else Modifier.background(Brush.verticalGradient(listOf(top, bottom)))
    val pads = Pads.of(full)
    val side = pads.side

    BoxWithConstraints(Modifier.fillMaxSize().then(bg)) {
        // ジャケットは、幅いっぱい（左右の余白を除く）と、下の文字の分を残した高さの小さいほう
        val artSize = min(maxWidth - 40.dp, maxHeight - 168.dp).coerceAtLeast(80.dp)
        val lyrics = WheelLyrics.current.value
        val lyricsOn = WheelLyrics.showing.value && lyrics != null
        Column(Modifier.fillMaxSize().then(pads.column)) {
            Box(pads.top) {
                TopRow(state, lyrics != null, lyricsOn, ink, sub, track, onLyrics)
            }
            if (lyricsOn) {
                // 歌詞: 上に小さなジャケットと曲名、その下に歌詞（今の行を白く、曲に合わせて流す）
                Spacer(Modifier.height(8.dp))
                Box(side) { LyricsHeader(shown, art, ink, sub, onLyrics) }
                LyricsView(lyrics!!, state.position, state.duration, ink, sub, side.fillMaxWidth().weight(1f), state::seekTo)
            } else {
                ArtAndTitle(state, shown, art, artSize, fav, ink, sub, track, onHeart, onLyrics, full, onSpectrum)
            }
            Spacer(Modifier.height(14.dp))

            Column(side) {
                Progress(state, ink, sub, track, format)
                Spacer(Modifier.height(10.dp))
                VolumeRow(audio, volumeShownAt, ink, sub, track, onVolume)
            }
        }
    }
}

/** 上の行: 歌詞がある曲の印（真ん中かタップで歌詞を出せる）、ランダム・繰り返しの印、何曲目か */
@Composable
private fun TopRow(state: PlayerState, hasLyrics: Boolean, lyricsOn: Boolean, ink: Color, sub: Color, track: Color,
                   onLyrics: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        // 歌詞がある曲の印（真ん中で歌詞を出せる）
        if (hasLyrics) Text(if (lyricsOn) "LYRICS ✓" else "LYRICS", fontSize = 11.sp, fontWeight = FontWeight.Bold,
            color = if (lyricsOn) ink else sub,
            modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(track).clickable(onClick = onLyrics)
                .padding(horizontal = 6.dp, vertical = 1.dp))
        Spacer(Modifier.weight(1f))
        // ランダム・繰り返しの印
        val modes = listOfNotNull(if (state.shuffle) "⇄" else null,
            when (state.repeat) { Player.REPEAT_MODE_ALL -> "↻"; Player.REPEAT_MODE_ONE -> "↻1"; else -> null })
        if (modes.isNotEmpty()) Text(modes.joinToString(" ") + "   ", fontSize = 12.sp, color = ink, fontWeight = FontWeight.Bold)
        if (state.count > 0) Text("${state.index + 1} of ${state.count}", fontSize = 12.sp, color = sub)
    }
}

/** 歌詞を出しているときの上: 小さなジャケットと曲名 */
@Composable
private fun LyricsHeader(shown: Shown, art: ImageBitmap?, ink: Color, sub: Color, onLyrics: () -> Unit) {
    val theme = ThemeStore.current
    // タップでジャケットに戻る
    Row(Modifier.clickable(onClick = onLyrics), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(5.dp)).background(theme.art), contentAlignment = Alignment.Center) {
            val a = art
            if (a != null) Image(a, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text("♪", fontSize = 18.sp, color = theme.artNote)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(shown.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (shown.artist.isNotBlank()) Text(shown.artist, fontSize = 13.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 歌詞を出していないとき: 大きなジャケット（止めると少し縮む）、曲名とアーティスト、ハート、音に合わせて動くバー */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColumnScope.ArtAndTitle(state: PlayerState, shown: Shown, art: ImageBitmap?, artSize: Dp, fav: Boolean, ink: Color, sub: Color,
                                    track: Color, onHeart: () -> Unit, onLyrics: () -> Unit, full: Boolean = false,
                                    onSpectrum: () -> Unit = {}) {
    val scale by animateFloatAsState(if (state.isPlaying) 1f else if (full) FULL_PAUSED else PAUSED,
        spring(dampingRatio = 0.65f, stiffness = 300f), label = "art")
    val title = TitleInfo(state, shown, fav, Inks(ink, sub, track), onHeart, onSpectrum)
    if (full) {
        // 全画面: 幅いっぱいの正方形（高さが足りなければ、曲名の分を残した高さの正方形）を上に。
        // 余った高さは、曲名の上と下に半分ずつ（ジャケットと曲名の間だけが大きく空かないように）。
        // 端から端まで出ているときは角を丸めない（止めて縮んだら丸める）
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val size = min(maxWidth, maxHeight - TITLE_ROOM.dp).coerceAtLeast(80.dp)
            val bleed = size >= maxWidth && state.isPlaying
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                ArtBox(art, size, scale, if (bleed) 0.dp else 10.dp, if (bleed) 0.dp else 18.dp, onLyrics)
                Spacer(Modifier.weight(1f))
                TitleRow(title, Modifier.padding(horizontal = 20.dp), full = true)
                Spacer(Modifier.weight(1f))
            }
        }
    } else {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            ArtBox(art, artSize, scale, 10.dp, if (state.isPlaying) 18.dp else 6.dp, onLyrics)
        }
        TitleRow(title, Modifier, full = false)
    }
}

/** 曲名の行に出すもの */
private class TitleInfo(val state: PlayerState, val shown: Shown, val fav: Boolean, val inks: Inks,
                        val onHeart: () -> Unit, val onSpectrum: () -> Unit)

/** 文字・薄い文字・バーの下地の色 */
private class Inks(val ink: Color, val sub: Color, val track: Color)

/** 曲名・アーティスト、音のバー、ハートの行 */
@Composable
private fun TitleRow(t: TitleInfo, modifier: Modifier, full: Boolean) {
    val state = t.state; val shown = t.shown; val ink = t.inks.ink; val sub = t.inks.sub
    // 1行目: 曲名（長ければ流れる）とハート。2行目: アーティスト — アルバム。3行目: 右端に音に合わせて動く細かいバー
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(shown.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1,
                modifier = Modifier.weight(1f).basicMarquee(initialDelayMillis = 2000))
            // お気に入りのハート（タップか、真ん中の長押しで付け外し）
            Heart(t.fav, sub, t.onHeart)
        }
        // アーティストとアルバム（タグがなければ行ごと出さない）
        val byline = listOf(shown.artist, shown.album).filter { it.isNotBlank() }.joinToString(" — ")
        if (byline.isNotEmpty()) Text(byline, fontSize = 15.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth())
        // タップで大きなバーの画面。全画面ではジャケットの色の上なので白（テーマの色だとぶつかることがある）
        LevelBars(state.isPlaying, if (full) ink.copy(alpha = 0.9f) else ThemeStore.current.accent, t.inks.track,
            Modifier.align(Alignment.End).padding(top = 8.dp).size(width = LEVEL_W.dp, height = LEVEL_H.dp)
                .clickable(onClick = t.onSpectrum),
            bands = LEVEL_BANDS)
    }
}

/** 全画面で、ジャケットの下に曲名の行のために残す高さ（dp） */
private const val TITLE_ROOM = 112

/** 3行目の右端の細かいバー: 本数と大きさ（dp） */
private const val LEVEL_BANDS = 48
private const val LEVEL_W = 120
private const val LEVEL_H = 28

/**
 * 再生画面の余白。枠の中: 全体に余白。全画面: ジャケットだけ端から端まで、ほかの行（[side]）は左右に余白
 */
private class Pads(val column: Modifier, val side: Modifier, val top: Modifier) {
    companion object {
        private val FRAME = Pads(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), Modifier, Modifier)
        private val FULL = Modifier.padding(horizontal = 20.dp).let { Pads(Modifier.padding(bottom = 4.dp), it, it.padding(vertical = 6.dp)) }
        fun of(full: Boolean) = if (full) FULL else FRAME
    }
}

/** 止めたときのジャケットの縮み（枠の中・全画面） */
private const val PAUSED = 0.82f
private const val FULL_PAUSED = 0.9f

/** ジャケットの絵（なければ ♪）。タップで歌詞 */
@Composable
private fun ArtBox(art: ImageBitmap?, size: Dp, scale: Float, corner: Dp, shadow: Dp, onLyrics: () -> Unit) {
    val theme = ThemeStore.current
    Box(
        Modifier.size(size).scale(scale)
            .shadow(shadow, RoundedCornerShape(corner))
            .clip(RoundedCornerShape(corner)).background(theme.art)
            .clickable(onClick = onLyrics), // タップで歌詞（ないときは「No lyrics」）
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) Image(art, "Album art", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text("♪", fontSize = 64.sp, color = theme.artNote)
    }
}

/** 全画面の再生画面の背景の色（ジャケットから）。外側の画面全体を塗るのに使う */
internal object NowPlayingBackdrop {
    val top = mutableStateOf(Color.Black)
    val bottom = mutableStateOf(Color.Black)
}

/**
 * 出す曲名・アーティスト・アルバム。立ち上げ直したあと、まだ鳴らしていない曲は、再生の並びがファイル名しか
 * 持っていない（「01 Ether」、アーティストなし）。そのときはデータベースのタグで埋める
 */
internal class Shown(val title: String, val artist: String, val album: String) {
    companion object {
        fun of(state: PlayerState, row: Catalog.Row?): Shown {
            val tagged = state.artist.isNotBlank() || state.album.isNotBlank()
            if (row == null || tagged) return Shown(state.title, state.artist, state.album)
            return Shown(row.label, row.byline.takeIf { it != Catalog.UNKNOWN_ARTIST }.orEmpty(), row.album.trim())
        }
    }
}

/**
 * 進み具合のバーと、経った時間・残りの時間。
 * バーは横になぞると動かせる（なぞった分だけ。離したらそこへ移る。なぞっている間は太くして、時間もその位置を出す）
 */
@Composable
private fun Progress(state: PlayerState, ink: Color, sub: Color, track: Color, format: String?) {
    // なぞっている間の位置（なぞっていないときは null）
    var dragMs by remember { mutableStateOf<Long?>(null) }
    val shownMs = dragMs ?: state.position
    val fraction = if (state.duration > 0) shownMs.toFloat() / state.duration else 0f
    val barHeight by animateFloatAsState(if (dragMs != null) SEEK_ACTIVE else SEEK_IDLE, label = "seek")
    // なぞり始め・離したときに、そのときの曲の状態を使う（曲が変わっても古いのを掴まない）
    val now by rememberUpdatedState(state)
    Box(
        // 横になぞるので、ここで触り始めたら戻らない。細いバーでも指で触れるように、触れる高さは広く取る
        Modifier.fillMaxWidth().height(24.dp).noSwipeBack()
            .pointerInput(Unit) {
                var start = 0L
                var dx = 0f
                detectHorizontalDragGestures(
                    onDragStart = { start = now.position; dx = 0f; if (now.duration > 0) dragMs = start },
                    onDragEnd = { dragMs?.let(now::seekTo); dragMs = null },
                    onDragCancel = { dragMs = null },
                ) { _, d ->
                    dx += d
                    if (now.duration > 0) dragMs = SeekTouch.dragged(start, dx, size.width.toFloat(), now.duration)
                }
            },
        contentAlignment = Alignment.Center,
    ) { Bar(fraction, ink, track, barHeight.dp) }
    Row(Modifier.fillMaxWidth()) {
        Text(fmtTime(shownMs), fontSize = 11.sp, color = sub)
        // 時間の間に、この曲の形式
        Text(format.orEmpty(), fontSize = 11.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        // 長さが分かるまで（立ち上げ直して、まだ鳴らしていない曲）は残りを出さない（「-0:00」にしない）
        if (state.duration > 0) {
            Text("-" + fmtTime((state.duration - shownMs).coerceAtLeast(0)), fontSize = 11.sp, color = sub)
        }
    }
}

/** 曲の位置のバーの太さ（dp）: ふだんと、なぞっている間 */
private const val SEEK_IDLE = 4f
private const val SEEK_ACTIVE = 10f

/** 画面で音量を変えたとき: [step] はホイールの1目盛り分（1 上げる・-1 下げる・0 何もしない）、[set] はその段にする */
internal class VolumeInput(val step: (Int) -> Unit, val set: (Int) -> Unit)

/**
 * 音量（ホイールを回しているあいだは太く明るくする）。
 * 画面でも変えられる: 🔈・🔊 でホイールの1目盛りずつ、バーのタップでその側へ1目盛り、なぞると動かした分だけ
 * （触ったところへ飛ばさない。イヤホンでいきなり大きくならないように）
 */
@Composable
private fun VolumeRow(audio: AudioManager, volumeShownAt: Long, ink: Color, sub: Color, track: Color, onVolume: VolumeInput) {
    val turning = System.currentTimeMillis() - volumeShownAt < 1500
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val level = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    // Apple Music のように: 角の丸い太めのバー。変えている間は太く・白くなり、行が少し横に伸びる
    val barHeight by animateFloatAsState(if (turning) VOL_ACTIVE else VOL_IDLE, label = "vol")
    val stretch by animateFloatAsState(if (turning) 1.03f else 1f, label = "volStretch")
    val icon = if (turning) ink else sub
    Row(Modifier.graphicsLayer { scaleX = stretch }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(32.dp).clickable { onVolume.step(-1) }, contentAlignment = Alignment.Center) {
            Speaker(waves = 0, color = icon)
        }
        Box(
            // 横になぞって音量を変えるので、ここで触り始めたら戻らない
            Modifier.weight(1f).height(32.dp).noSwipeBack()
                .pointerInput(max) {
                    detectTapGestures { o ->
                        val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                        onVolume.step(VolumeTouch.direction(now, o.x, size.width.toFloat(), max))
                    }
                }
                .pointerInput(max) {
                    var start = 0
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { start = audio.getStreamVolume(AudioManager.STREAM_MUSIC); dx = 0f },
                    ) { _, d ->
                        dx += d
                        onVolume.set(VolumeTouch.dragged(start, dx, size.width.toFloat(), max))
                    }
                },
            contentAlignment = Alignment.Center,
        ) { Bar(level.toFloat() / max, if (turning) ink else sub, track, barHeight.dp) }
        Box(Modifier.size(32.dp).clickable { onVolume.step(1) }, contentAlignment = Alignment.Center) {
            Speaker(waves = 3, color = icon)
        }
    }
}

/** 音量のバーの太さ（dp）: ふだんと、変えている間 */
private const val VOL_IDLE = 7f
private const val VOL_ACTIVE = 12f

/** スピーカーの絵（Apple Music の音量の両端のような）。[waves] は右に出す音の弧の数 */
@Composable
private fun Speaker(waves: Int, color: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(width = 20.dp, height = 16.dp)) {
        val h = size.height
        val u = h / 16f
        // 本体: 小さな四角と、右へ広がる台形
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 5.5f * u); lineTo(3.5f * u, 5.5f * u); lineTo(8f * u, 1.5f * u)
            lineTo(8f * u, 14.5f * u); lineTo(3.5f * u, 10.5f * u); lineTo(0f, 10.5f * u); close()
        }
        drawPath(body, color)
        // 音の弧
        for (i in 1..waves) {
            val r = (2.6f + 2.9f * i) * u
            drawArc(color, startAngle = -45f, sweepAngle = 90f, useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(8f * u - r, h / 2 - r),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f * u,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
    }
}

/** 今の行の番号。同期した歌詞は時刻で、同期していない歌詞は曲の長さに均等に割り振る */
internal fun currentLine(l: Lrc.Lyrics, positionMs: Long, durationMs: Long): Int {
    if (l.lines.isEmpty()) return -1
    if (!l.synced) return if (durationMs > 0) ((positionMs * l.lines.size) / durationMs).toInt().coerceIn(0, l.lines.lastIndex) else 0
    var cur = -1
    for (i in l.lines.indices) if (l.timeOf(i, durationMs) <= positionMs) cur = i else break
    return cur
}

/**
 * 歌詞。今の行を上から3分の1あたりに置いて、曲に合わせて流す。
 * 指でなぞると前後を見られる（その間は全部の行を明るくする）。最後に触ってから [BROWSE_MS] たつと今の行に戻る。
 * 時刻つきの歌詞は、行をタップするとその時刻へ飛ぶ。ホイールはこれまでどおり音量。
 */
@Composable
private fun LyricsView(l: Lrc.Lyrics, positionMs: Long, durationMs: Long, ink: Color, dim: Color, modifier: Modifier,
                       onSeek: (Long) -> Unit) {
    val cur = currentLine(l, positionMs, durationMs)
    val list = rememberLazyListState()
    // 指で動かしている間と、離してから BROWSE_MS の間は「見ている」。アプリが自分で流すとき（auto）は数えない
    var auto by remember { mutableStateOf(false) }
    var lastTouch by remember { mutableLongStateOf(0L) } // 0 = 見ていない、MAX = 指で動かしている
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !auto) lastTouch = Long.MAX_VALUE
            else if (!scrolling && lastTouch == Long.MAX_VALUE) lastTouch = System.currentTimeMillis()
        }
    }
    LaunchedEffect(lastTouch) {
        if (lastTouch == 0L || lastTouch == Long.MAX_VALUE) return@LaunchedEffect
        kotlinx.coroutines.delay(BROWSE_MS)
        lastTouch = 0L
    }
    val browsing = lastTouch != 0L
    BoxWithConstraints(modifier) {
        val lead = maxHeight / 3 // 今の行を上から3分の1あたりに置く
        LaunchedEffect(l, cur, browsing) {
            if (cur < 0 || browsing) return@LaunchedEffect
            auto = true
            try { list.animateScrollToItem(cur) } finally { auto = false }
        }
        // 上と下の端はふわっと消す（曲名の行に歌詞が重なって見えないように）
        LazyColumn(Modifier.fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black,
                    0.85f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            }, state = list,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = lead, bottom = maxHeight)) {
            itemsIndexed(l.lines) { i, line ->
                val here = i == cur
                val color by animateColorAsState(
                    when { here -> ink; browsing -> ink.copy(alpha = 0.75f); else -> dim.copy(alpha = 0.45f) }, tween(300), label = "line")
                Text(line.text.ifBlank { "♪" }, fontSize = if (here) 21.sp else 19.sp, fontWeight = FontWeight.Bold,
                    color = color, modifier = Modifier.fillMaxWidth()
                        .then(if (l.synced) Modifier.clickable { onSeek(l.timeOf(i, durationMs)); lastTouch = 0L } else Modifier)
                        .padding(vertical = 6.dp))
            }
        }
    }
}

/** 歌詞を指で見ていて、触るのをやめてから今の行に戻るまで */
private const val BROWSE_MS = 4000L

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
internal fun backgroundOf(art: ImageBitmap): Pair<Color, Color> {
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

/**
 * お気に入りのハート（Apple Music のように、曲名の右）。入っていないときは線だけ、入っているとピンクで塗る。
 * 付けたときはぽんと大きくなって戻る。
 */
@Composable
private fun Heart(fav: Boolean, sub: Color, onClick: () -> Unit) {
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    var last by remember { mutableStateOf(fav) }
    LaunchedEffect(fav) {
        if (fav && !last) {
            pop.animateTo(1.35f, tween(110))
            pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 400f))
        }
        last = fav
    }
    val color by animateColorAsState(if (fav) Color(0xFFFF3B5C) else sub, tween(200), label = "heart")
    Box(Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.size(26.dp).scale(pop.value)) {
            val w = size.width; val h = size.height
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.5f, h * 0.92f)
                cubicTo(w * 0.1f, h * 0.62f, -w * 0.02f, h * 0.36f, w * 0.12f, h * 0.17f)
                cubicTo(w * 0.27f, -h * 0.02f, w * 0.46f, h * 0.06f, w * 0.5f, h * 0.24f)
                cubicTo(w * 0.54f, h * 0.06f, w * 0.73f, -h * 0.02f, w * 0.88f, h * 0.17f)
                cubicTo(w * 1.02f, h * 0.36f, w * 0.9f, h * 0.62f, w * 0.5f, h * 0.92f)
                close()
            }
            if (fav) drawPath(path, color)
            else drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2.dp.toPx(),
                join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}


/**
 * 音に合わせて動くバー（デッキのスペクトラム表示）。いまスピーカーから出ている音を [Spectrum] で16本に分けて、
 * 毎フレーム描く。上がるときはすぐ、下がるときはゆっくり。止めると0まで下がって止まる。
 */
@Composable
internal fun LevelBars(playing: Boolean, color: Color, base: Color, modifier: Modifier, bands: Int = 16) {
    val spectrum = remember(bands) { Spectrum(bands) }
    val buf = remember { ShortArray(Spectrum.N) }
    val levels = remember(bands) { androidx.compose.runtime.mutableStateListOf<Float>().apply { repeat(spectrum.bands) { add(0f) } } }
    LaunchedEffect(playing, spectrum) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameMillis { now ->
                val dt = if (last == 0L) 16L else now - last
                last = now
                val target = if (playing) spectrum.levels(buf, llm.slop.sockhop.Engine.visSnapshot(buf)) else FloatArray(spectrum.bands)
                for (i in 0 until spectrum.bands) levels[i] = Spectrum.fall(levels[i], target[i], dt)
            }
            if (!playing && levels.all { it == 0f }) break
        }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val n = levels.size
        // 本数が多いときは隙間を細くする
        val gap = (if (n > 24) 1.dp else 3.dp).toPx()
        val w = (size.width - gap * (n - 1)) / n
        val r = androidx.compose.ui.geometry.CornerRadius(w / 4, w / 4)
        for (i in 0 until n) {
            val h = maxOf(2.dp.toPx(), levels[i] * size.height)
            val x = i * (w + gap)
            drawRoundRect(base, androidx.compose.ui.geometry.Offset(x, size.height - 2.dp.toPx()),
                androidx.compose.ui.geometry.Size(w, 2.dp.toPx()), r)
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(x, size.height - h), androidx.compose.ui.geometry.Size(w, h), r)
        }
    }
}

/**
 * 一覧で今の曲の左に出す小さなバー（Apple Music の再生中の印のように）。4本で、鳴っている音に合わせて動く。
 * 止まっているときは低いまま止める（今の曲だとは分かるように）。
 */
@Composable
internal fun PlayingBars(playing: Boolean, color: Color, modifier: Modifier) {
    val spectrum = remember { Spectrum(PLAYING_BARS) }
    val buf = remember { ShortArray(Spectrum.N) }
    val levels = remember { androidx.compose.runtime.mutableStateListOf<Float>().apply { repeat(PLAYING_BARS) { add(0f) } } }
    LaunchedEffect(playing) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameMillis { now ->
                val dt = if (last == 0L) 16L else now - last
                last = now
                val target = if (playing) spectrum.levels(buf, llm.slop.sockhop.Engine.visSnapshot(buf)) else FloatArray(PLAYING_BARS)
                for (i in 0 until PLAYING_BARS) levels[i] = Spectrum.fall(levels[i], target[i], dt)
            }
            if (!playing && levels.all { it == 0f }) break
        }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val gap = 2.dp.toPx()
        val w = (size.width - gap * (PLAYING_BARS - 1)) / PLAYING_BARS
        for (i in 0 until PLAYING_BARS) {
            val h = playingBarHeight(levels[i]) * size.height
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(i * (w + gap), (size.height - h) / 2),
                androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2, w / 2))
        }
    }
}

private const val PLAYING_BARS = 4

/** バーの高さ（0〜1）。いちばん低くても点に見えるくらいは残す。音の小さいところは目立たせるため少し持ち上げる */
internal fun playingBarHeight(level: Float): Float = (0.22f + 0.78f * ((level - 0.3f) / 0.7f).coerceIn(0f, 1f))
