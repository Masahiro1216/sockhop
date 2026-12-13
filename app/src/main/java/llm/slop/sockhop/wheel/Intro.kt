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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import llm.slop.sockhop.R

/**
 * プレーヤーが立ち上がるときのロゴ（電源を入れたあとや、落ちて立ち直ったとき）。
 * クリックホイールの絵、「WheelPlayer」、小さく「powered by Rockbox」。
 * 曲目の準備ができて（[ready]）、かつ少なくとも [MIN_MS] 見せたら、ふわっと消える。
 * 画面を回したり点け直したりしたときは出さない（作り直しのときだけ）。
 * 電源を入れてから1回だけ（更新で入れ替わったり落ちて立ち直ったりして、また立ち上がったときは出さない）。
 * 12月と1月は、雪を降らせ、ホイールにサンタの帽子をかぶせる（少し長めに見せる）。
 */
object Intro {
    /** 曲目の準備ができた（WheelApp が loaded にしたとき） */
    val ready = mutableStateOf(false)
    const val BACKGROUND = 0xFF101214
    private const val MIN_MS = 1400L
    /** 消え始めるまで。消えるのに 0.45 秒かかるので、全部で約2秒 */
    private const val WINTER_MIN_MS = 1600L

    /** 出すか: 前に出したときと、電源を入れた回数（端末が数えている）が違うときだけ */
    fun shouldShow(bootCount: Int?, shownAtBoot: Int?): Boolean = bootCount == null || bootCount != shownAtBoot

    /** この起動で出すか決めて、出すなら覚える */
    fun firstThisBoot(c: android.content.Context): Boolean {
        val boot = runCatching {
            android.provider.Settings.Global.getInt(c.contentResolver, android.provider.Settings.Global.BOOT_COUNT)
        }.getOrNull()
        val p = c.getSharedPreferences("intro", android.content.Context.MODE_PRIVATE)
        val shown = if (p.contains("boot")) p.getInt("boot", 0) else null
        val show = shouldShow(boot, shown)
        if (show && boot != null) p.edit().putInt("boot", boot).apply()
        return show
    }

    /** 雪とサンタの帽子を出す月（12月と1月） */
    fun isWinter(month: Int) = month == 12 || month == 1

    @Composable
    fun Overlay(firstStart: Boolean) {
        var visible by remember { mutableStateOf(firstStart) }
        val winter = remember { isWinter(java.time.LocalDate.now().monthValue) }
        val logo = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            if (!visible) return@LaunchedEffect
            logo.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            delay((if (winter) WINTER_MIN_MS else MIN_MS) - 700)
            while (!ready.value) delay(50)
            visible = false
        }
        AnimatedVisibility(visible, exit = fadeOut(tween(450))) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF1B1F24), Color(BACKGROUND)))),
                contentAlignment = Alignment.Center,
            ) {
                if (winter) Snow(Modifier.fillMaxSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha(logo.value).scale(0.92f + 0.08f * logo.value)) {
                    Box(Modifier.size(180.dp)) {
                        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
                        if (winter) SantaHat(Modifier.fillMaxSize())
                    }
                    Text("WheelPlayer", color = Color(0xFFF4F5F7), fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp)
                    Text("With love", color = Color(0xFFB8BEC7), fontSize = 14.sp,
                        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, modifier = Modifier.padding(top = 10.dp))
                }
                Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).alpha(logo.value),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("powered by", color = Color(0xFF8A9099), fontSize = 12.sp, letterSpacing = 2.sp)
                    Text("Rockbox", color = Color(0xFFF2B233), fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
        }
    }
}

/** 降る雪。決まった並び（毎回同じ乱数の種）で、ゆっくり落ちながら左右にゆれる */
@Composable
private fun Snow(modifier: Modifier) {
    val flakes = remember {
        val r = java.util.Random(7)
        List(70) { floatArrayOf(r.nextFloat(), r.nextFloat(), 0.06f + 0.12f * r.nextFloat(), 1.5f + 2.5f * r.nextFloat(), r.nextFloat() * 6.28f) }
    }
    var t by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { t = (it - start) / 1e9f }
    }
    androidx.compose.foundation.Canvas(modifier) {
        for (f in flakes) {
            val y = ((f[1] + f[2] * t) % 1f) * size.height
            val x = (f[0] * size.width + kotlin.math.sin(t * 1.3f + f[4]) * 14.dp.toPx()) % size.width
            drawCircle(Color.White.copy(alpha = 0.35f + 0.15f * f[3] / 4f), f[3].dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
        }
    }
}

/**
 * ホイールの絵にかぶせるサンタの帽子。座標はアイコンと同じ 108 の方眼（ホイールは中心 54,54・半径 33）。
 * 左上に少し傾けて、ホイールの上の縁に乗せる。
 */
@Composable
private fun SantaHat(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val u = size.width / 108f
        rotate(-14f, androidx.compose.ui.geometry.Offset(52 * u, 22 * u)) {
            val cone = androidx.compose.ui.graphics.Path().apply {
                moveTo(34 * u, 20 * u)
                cubicTo(38 * u, 4 * u, 58 * u, -2 * u, 76 * u, 6 * u)   // 上の縁、右へ垂れる
                cubicTo(80 * u, 8 * u, 82 * u, 12 * u, 81 * u, 16 * u)  // 先っぽ
                lineTo(73 * u, 20 * u) // 先っぽから、つばの右端へまっすぐ戻る（隙間を作らない）
                close()
            }
            drawPath(cone, Color(0xFFD62B2B))
            drawRoundRect(Color(0xFFF7F7F7), androidx.compose.ui.geometry.Offset(31 * u, 17 * u),
                androidx.compose.ui.geometry.Size(42 * u, 9 * u), androidx.compose.ui.geometry.CornerRadius(4.5f * u))
            drawCircle(Color(0xFFF7F7F7), 5 * u, androidx.compose.ui.geometry.Offset(81 * u, 17 * u))
        }
    }
}

