/*
 * SlopBox - https://github.com/greenjon/slopbox
 * Copyright (C) 2026 greenjon and the SlopBox contributors
 *
 * This program is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation; either version 2 of the License, or (at your option)
 * any later version.
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.slopbox.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import llm.slop.slopbox.RbCatalog
import llm.slop.slopbox.SettingsStore

/**
 * Words TalkBack says that aren't drawn on screen: labels for glyph buttons,
 * action names, states. Rockbox's lang strings where it has one; SlopBox's
 * own words are kept here, in one place, for when languages are loaded.
 */
class Say(private val cat: RbCatalog) {
    val back get() = cat.str("LANG_BACK")
    val contextMenu get() = cat.str("LANG_ONPLAY_MENU_TITLE")
    val nowPlaying get() = cat.str("LANG_NOW_PLAYING")
    val remove get() = cat.str("LANG_REMOVE")
    val moveUp get() = cat.str("LANG_MOVE_ITEM_UP")
    val moveDown get() = cat.str("LANG_MOVE_ITEM_DOWN")

    /** A setting SlopBox shows but doesn't act on yet (a dimmed line). */
    val notUsed get() = "not used yet"

    // Rockbox's Say File Type words. They are <voice> strings in english.lang
    // (VOICE_DIR, VOICE_EXT_MPA), which the catalog doesn't carry yet.
    val folder get() = "folder"
    val audio get() = "audio"
    val playlist get() = "playlist"

    companion object {
        fun get(ctx: android.content.Context) = Say(SettingsStore.get(ctx).catalog)
    }
}

@Composable
fun rememberSay(): Say {
    val ctx = LocalContext.current
    return remember { Say.get(ctx) }
}
