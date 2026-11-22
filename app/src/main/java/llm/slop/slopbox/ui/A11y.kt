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

    val play get() = cat.str("LANG_PLAY")
    val pause get() = cat.str("LANG_PAUSE")
    val stop get() = cat.str("LANG_STOP_PLAYBACK")
    val prevTrack get() = cat.str("LANG_PREVTRACK")
    val nextTrack get() = cat.str("LANG_NEXTTRACK")
    val shuffle get() = cat.str("LANG_SHUFFLE")
    val repeat get() = cat.str("LANG_REPEAT")
    val on get() = cat.str("LANG_ON")
    val off get() = cat.str("LANG_OFF")
    val playlist get() = cat.str("LANG_PLAYLIST")
    val files get() = cat.str("LANG_DIR_BROWSER")
    val shortcuts get() = cat.str("LANG_SHORTCUTS")
    val remaining get() = cat.str("LANG_REMAINING")

    /** Repeat's current value as the setting names it (Off, All, One, Shuffle, A-B). */
    fun repeatMode(v: Int) = cat.byCfg["repeat"]?.label(v)?.trim() ?: v.toString()

    // SlopBox's own words (no Rockbox string, or not in the catalog).
    val volume get() = cat.lang["LANG_VOLUME"] ?: "Volume"
    val quickScreen get() = "Quick Screen"
    val progress get() = "Position"
    val setA get() = "Set A"
    val setB get() = "Set B"
    val clearAB get() = "Clear A-B"
    val quit get() = cat.str("LANG_MENU_QUIT")
    val decrease get() = "Decrease"
    val increase get() = "Increase"
    val bigDecrease get() = "Big step down"
    val bigIncrease get() = "Big step up"
    val colourNames get() = listOf("Red", "Green", "Blue")
    val changeMode get() = "Change mode"
    val reset get() = "Reset"
    val menu get() = "Menu"
    val previousOrRestart get() = "Previous track or restart"
    val scrollBack get() = "Scroll back"
    val scrollAhead get() = "Scroll ahead"
    val volumeUp get() = "Volume up"
    val volumeDown get() = "Volume down"
    val hoursOrMinutes get() = "Switch hours and minutes"
    val setAlarm get() = "Set alarm"
    fun of(a: String, b: String) = "$a of $b"
    fun stars(n: Int) = if (n == 1) "1 star" else "$n stars"

    /** A setting SlopBox shows but doesn't act on yet (a dimmed line). */
    val notUsed get() = "not used yet"

    // Rockbox's Say File Type words. They are <voice> strings in english.lang
    // (VOICE_DIR, VOICE_EXT_MPA), which the catalog doesn't carry yet.
    val typeFolder get() = "folder"
    val typeAudio get() = "audio"
    val typePlaylist get() = "playlist"

    companion object {
        fun get(ctx: android.content.Context) = Say(SettingsStore.get(ctx).catalog)
    }
}

@Composable
fun rememberSay(): Say {
    val ctx = LocalContext.current
    return remember { Say.get(ctx) }
}
