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

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin

/** トップのメニューの行のアイコン（Apple Music のライブラリのように、行の左に線の絵）。24 の方眼で描く */
enum class MenuIcon { NowPlaying, Playlists, Artists, Albums, Songs, Genres, Folders, History, Cd, Visualizer, Settings }

@Composable
fun MenuIconView(icon: MenuIcon, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 24f
        val st = Stroke(width = 1.9f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, p(x1, y1), p(x2, y2), st.width, StrokeCap.Round)
        fun note(x: Float, y: Float, top: Float) { // 音符: 玉と棒と旗
            drawOval(color, p(x - 3.2f, y - 2.2f), Size(5.2f * u, 4.2f * u))
            line(x + 1.6f, y, x + 1.6f, top)
            line(x + 1.6f, top, x + 5f, top + 1.6f)
        }
        when (icon) {
            MenuIcon.NowPlaying -> { line(6f, 9f, 6f, 15f); line(10f, 5f, 10f, 19f); line(14f, 8f, 14f, 16f); line(18f, 11f, 18f, 13f) }
            MenuIcon.Playlists -> { line(2f, 6f, 12f, 6f); line(2f, 11f, 12f, 11f); line(2f, 16f, 9f, 16f); note(16f, 18f, 4f) }
            MenuIcon.Artists -> { // マイク
                drawCircle(color, 4.2f * u, p(16f, 8f), style = st)
                line(13f, 11f, 4f, 20f); line(8f, 16f, 6f, 14f)
            }
            MenuIcon.Albums -> { // 重なったケース
                drawRoundRect(color, p(4f, 8f), Size(16f * u, 13f * u), CornerRadius(2.5f * u), style = st)
                line(6f, 5f, 18f, 5f); line(8f, 2.5f, 16f, 2.5f)
            }
            MenuIcon.Songs -> note(9f, 18f, 3f)
            MenuIcon.Genres -> { // ギター
                drawCircle(color, 4.5f * u, p(8f, 16f), style = st)
                drawCircle(color, 1.2f * u, p(8f, 16f))
                line(11f, 13f, 20f, 4f); line(18f, 3f, 21f, 6f)
            }
            MenuIcon.Folders -> {
                val path = Path().apply {
                    moveTo(3f * u, 7f * u); lineTo(3f * u, 19f * u); lineTo(21f * u, 19f * u); lineTo(21f * u, 8.5f * u)
                    lineTo(12f * u, 8.5f * u); lineTo(10f * u, 5.5f * u); lineTo(3f * u, 5.5f * u); close()
                }
                drawPath(path, color, style = st)
            }
            // 線と形だけの印は、下の関数で
            MenuIcon.History, MenuIcon.Cd, MenuIcon.Visualizer, MenuIcon.Settings -> shapeIcon(icon, color, u, st)
        }
    }
}

private fun DrawScope.shapeIcon(icon: MenuIcon, color: Color, u: Float, st: Stroke) = when (icon) {
    MenuIcon.Visualizer -> visualizerIcon(color, u, st)
    MenuIcon.Settings -> gearIcon(color, u, st)
    // CD: 円盤と真ん中の穴
    MenuIcon.Cd -> {
        drawCircle(color, 9.5f * u, Offset(12f * u, 12f * u), style = st)
        drawCircle(color, 2.5f * u, Offset(12f * u, 12f * u), style = st)
    }
    else -> historyIcon(color, u)
}

/** カレンダーのマス（濃いマスと薄いマス。Play History） */
private fun DrawScope.historyIcon(color: Color, u: Float) {
    for (r in 0 until 3) for (c in 0 until 3) {
        val tl = Offset((3.5f + c * 6f) * u, (3.5f + r * 6f) * u)
        val sz = Size(5f * u, 5f * u)
        if ((r + c * 2) % 3 == 0) drawRoundRect(color, tl, sz, CornerRadius(1.2f * u))
        else drawRoundRect(color, tl, sz, CornerRadius(1.2f * u), style = Stroke(1.3f * u))
    }
}

/** 波と光（ビジュアライザー） */
private fun DrawScope.visualizerIcon(color: Color, u: Float, st: Stroke) {
    val path = Path().apply {
        moveTo(2f * u, 12f * u)
        cubicTo(6f * u, 3f * u, 9f * u, 3f * u, 12f * u, 12f * u)
        cubicTo(15f * u, 21f * u, 18f * u, 21f * u, 22f * u, 12f * u)
    }
    drawPath(path, color, style = st)
    drawCircle(color, 1.3f * u, Offset(19f * u, 5f * u))
    drawCircle(color, 0.9f * u, Offset(5f * u, 19f * u))
}

/** 歯車（設定） */
private fun DrawScope.gearIcon(color: Color, u: Float, st: Stroke) {
    val c = Offset(12f * u, 12f * u)
    drawCircle(color, 3f * u, c, style = st)
    drawCircle(color, 6.5f * u, c, style = st)
    for (i in 0 until 8) {
        val a = Math.PI * i / 4
        val dx = cos(a).toFloat()
        val dy = sin(a).toFloat()
        drawLine(color, Offset((12f + 6.5f * dx) * u, (12f + 6.5f * dy) * u), Offset((12f + 9f * dx) * u, (12f + 9f * dy) * u),
            st.width, StrokeCap.Round)
    }
}
