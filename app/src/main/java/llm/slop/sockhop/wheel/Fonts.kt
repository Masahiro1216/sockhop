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

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import llm.slop.sockhop.R

/**
 * 画面の文字は Noto Sans JP（SIL OFL 1.1、res/font/noto_sans_jp.ttf、ライセンスは assets/licenses/）。
 * 端末の標準フォントに左右されず、どの端末でも同じ見た目にする。太さを変えられる1つのファイルから3つの太さを作る。
 */
@OptIn(ExperimentalTextApi::class)
private fun weight(w: Int) = Font(
    R.font.noto_sans_jp,
    weight = FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val NotoSansJp = FontFamily(weight(400), weight(500), weight(700))

/** この中の Text はすべて Noto Sans JP になる */
@Composable
fun WithAppFont(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontFamily = NotoSansJp), content = content)
}
