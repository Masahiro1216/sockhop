// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.content.Context

/** ドライブごとの読み取り位置のずれ（一度 AccurateRip で見つけたら覚えておく。機種の名前ごと） */
object DriveOffsets {
    private const val PREFS = "cd_drives"

    fun get(ctx: Context, drive: String): Int? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .takeIf { drive.isNotEmpty() && it.contains(drive) }?.getInt(drive, 0)

    fun put(ctx: Context, drive: String, offset: Int) {
        if (drive.isNotEmpty()) ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(drive, offset).apply()
    }
}
