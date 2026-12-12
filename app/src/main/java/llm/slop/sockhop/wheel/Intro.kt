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
 */
object Intro {
    /** 曲目の準備ができた（WheelApp が loaded にしたとき） */
    val ready = mutableStateOf(false)
    const val BACKGROUND = 0xFF101214
    private const val MIN_MS = 1400L

    @Composable
    fun Overlay(firstStart: Boolean) {
        var visible by remember { mutableStateOf(firstStart) }
        val logo = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            if (!visible) return@LaunchedEffect
            logo.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            delay(MIN_MS - 700)
            while (!ready.value) delay(50)
            visible = false
        }
        AnimatedVisibility(visible, exit = fadeOut(tween(450))) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF1B1F24), Color(BACKGROUND)))),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.alpha(logo.value).scale(0.92f + 0.08f * logo.value)) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(180.dp))
                    Text("WheelPlayer", color = Color(0xFFF4F5F7), fontSize = 34.sp, fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp)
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
