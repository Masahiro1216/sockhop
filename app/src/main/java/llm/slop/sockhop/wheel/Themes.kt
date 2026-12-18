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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color

/** 見た目のテーマ。本体色・画面・選択色・ホイールをまとめて切り替える。 */
data class Theme(
    val name: String,
    val body: Color,        // 本体
    val bezel: Color,       // 画面のふち
    val screen: Color,      // 画面の地
    val ink: Color,         // 文字
    val subText: Color,     // 補助の文字
    val titleBar: Color,    // 画面上部の帯
    val divider: Color,     // 行の区切り・バーの地
    val accent: Color,      // 選択行・進捗
    val onAccent: Color,    // 選択行の文字
    val wheel: Color,       // ホイール
    val wheelLabel: Color,  // ホイールの文字
    val center: Color,      // 真ん中のボタン
    val centerBorder: Color,
    val art: Color,         // ジャケットがないときの地
    val artNote: Color,
)

val Themes = listOf(
    Theme("Classic",
        body = Color(0xFFE6E6E2), bezel = Color(0xFF1E1E1E), screen = Color.White,
        ink = Color(0xFF111111), subText = Color(0xFF6B6B66), titleBar = Color(0xFFF3F3F1),
        divider = Color(0xFFE2E2DE), accent = Color(0xFF2E6BD9), onAccent = Color.White,
        wheel = Color.White, wheelLabel = Color(0xFF5F5F5B), center = Color(0xFFEDEDEA),
        centerBorder = Color(0xFFD5D5D0), art = Color(0xFFDCDCD7), artNote = Color(0xFF9A9A94)),
    Theme("Black & Red",
        body = Color(0xFF1C1C1E), bezel = Color(0xFF000000), screen = Color.White,
        ink = Color(0xFF111111), subText = Color(0xFF6B6B66), titleBar = Color(0xFFF3F3F1),
        divider = Color(0xFFE2E2DE), accent = Color(0xFFD7263D), onAccent = Color.White,
        wheel = Color(0xFF2C2C2E), wheelLabel = Color(0xFFBDBDBD), center = Color(0xFF1C1C1E),
        centerBorder = Color(0xFF3A3A3C), art = Color(0xFFE5E5E5), artNote = Color(0xFF9A9A94)),
    Theme("Retro LCD",
        body = Color(0xFFD9D9D4), bezel = Color(0xFF2B2B2B), screen = Color(0xFFC5D1A4),
        ink = Color(0xFF26301A), subText = Color(0xFF4E5A3A), titleBar = Color(0xFFB7C394),
        divider = Color(0xFFAFBB8C), accent = Color(0xFF26301A), onAccent = Color(0xFFC5D1A4),
        wheel = Color(0xFFF4F4F0), wheelLabel = Color(0xFF6A6A64), center = Color(0xFFE2E2DC),
        centerBorder = Color(0xFFC9C9C2), art = Color(0xFFB7C394), artNote = Color(0xFF4E5A3A)),
    Theme("Navy & Orange",
        body = Color(0xFF1F3A5F), bezel = Color(0xFF0E1A2B), screen = Color.White,
        ink = Color(0xFF111111), subText = Color(0xFF5E6B7A), titleBar = Color(0xFFEEF2F7),
        divider = Color(0xFFDDE3EA), accent = Color(0xFFF08A24), onAccent = Color.White,
        wheel = Color(0xFFF2F2F2), wheelLabel = Color(0xFF1F3A5F), center = Color(0xFFDDE3EA),
        centerBorder = Color(0xFFC3CCD6), art = Color(0xFFDDE3EA), artNote = Color(0xFF8A97A6)),
    Theme("Mint",
        body = Color(0xFFBFE3D0), bezel = Color(0xFF1E3B30), screen = Color.White,
        ink = Color(0xFF111111), subText = Color(0xFF5B6E66), titleBar = Color(0xFFF0F7F3),
        divider = Color(0xFFDCEDE4), accent = Color(0xFF1F7A5A), onAccent = Color.White,
        wheel = Color.White, wheelLabel = Color(0xFF3E5A4E), center = Color(0xFFE3F1EA),
        centerBorder = Color(0xFFC7E0D3), art = Color(0xFFDCEDE4), artNote = Color(0xFF7FA595)),
    Theme("Night",
        body = Color(0xFF2B2D42), bezel = Color(0xFF111111), screen = Color(0xFF16161D),
        ink = Color(0xFFEDEDF2), subText = Color(0xFF9A9AB0), titleBar = Color(0xFF23232E),
        divider = Color(0xFF2E2E3A), accent = Color(0xFF7B61FF), onAccent = Color.White,
        wheel = Color(0xFF3A3D57), wheelLabel = Color(0xFFCFCFE0), center = Color(0xFF2B2D42),
        centerBorder = Color(0xFF4A4D6A), art = Color(0xFF23232E), artNote = Color(0xFF6E6E88)),
)

internal const val PREFS = "wheel"

/** 今のテーマ。Compose から読むと、変わったときに画面が描き直される。 */
object ThemeStore {
    val index = mutableIntStateOf(0)
    val current: Theme get() = Themes[index.intValue]

    fun load(c: Context) {
        index.intValue = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt("theme", 0).coerceIn(0, Themes.size - 1)
    }

    fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("theme", index.intValue).apply()
    }
}

/** クリック音と振動のオン・オフ */
object FeedbackSettings {
    val sound = mutableStateOf(true)
    val vibration = mutableStateOf(true)
    /** 画面の下にホイールを出すか。Off ならタップと下の帯（[TouchBar]）で操作する */
    val wheel = mutableStateOf(true)

    fun load(c: Context) {
        val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sound.value = p.getBoolean("sound", true)
        vibration.value = p.getBoolean("vibration", true)
        wheel.value = p.getBoolean("wheel", true)
    }

    fun save(c: Context) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("sound", sound.value)
            .putBoolean("vibration", vibration.value)
            .putBoolean("wheel", wheel.value)
            .apply()
    }
}
