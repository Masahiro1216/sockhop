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
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * 出来事の記録（時刻つき、1行1件）。直すところを後から追えるように、ずっと残す。
 * - 書くのは専用のスレッド1本で、ファイルの末尾に足すだけ（画面や音を止めない）
 * - ファイルは [MAX_BYTES] を超えたら1世代だけ取っておいて新しくする（合わせて最大およそ 2×[MAX_BYTES]）
 * - 1行は「2026-12-13 09:41:02.123 タグ 中身」。時刻は端末の時刻（タイムゾーンは start の行に書く）
 * 管理役が [after] で前回の続きを取り出して、更新の Worker に送る。
 */
object EventLog {
    const val MAX_BYTES = 512 * 1024
    private const val STAMP = "yyyy-MM-dd HH:mm:ss.SSS"
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "event-log").apply { isDaemon = true } }
    @Volatile private var dir: File? = null

    private fun stamp(t: Long = System.currentTimeMillis()) = SimpleDateFormat(STAMP, Locale.US).format(Date(t))

    /** アプリの始めに1回。落ちたときの記録も仕掛ける */
    fun init(c: Context, start: String) {
        if (dir != null) return
        dir = File(c.filesDir, "logs").apply { mkdirs() }
        val tz = java.util.TimeZone.getDefault()
        log("start", "$start tz=${tz.id}")
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // 落ちる直前なので、ここだけは待って書く
            runCatching { write(line("crash", "${t.name}: " + e.stackTraceToString().lines().take(12).joinToString(" | "))) }
            prev?.uncaughtException(t, e)
        }
    }

    fun log(tag: String, msg: String) {
        if (dir == null) return
        val l = line(tag, msg)
        exec.execute { runCatching { write(l) } }
    }

    internal fun line(tag: String, msg: String, t: Long = System.currentTimeMillis()) =
        stamp(t) + " " + tag + " " + msg.replace('\n', ' ').take(500) + "\n"

    private fun current() = File(dir, "events.log")
    private fun old() = File(dir, "events.1.log")

    @Synchronized private fun write(l: String) {
        val f = current()
        if (f.length() + l.length > MAX_BYTES) { old().delete(); f.renameTo(old()) }
        f.appendText(l)
    }

    /** [cursor]（前回送った最後の行の時刻）より後の行。多すぎるときは新しい方から [maxBytes] まで */
    fun since(cursor: String?, maxBytes: Int = 256 * 1024): String {
        val d = dir ?: return ""
        val text = listOf(File(d, "events.1.log"), File(d, "events.log")).filter { it.isFile }.joinToString("") { it.readText() }
        return after(text, cursor, maxBytes)
    }

    /** 行のうち、時刻が [cursor] より後のもの（時刻の文字列はそのまま並べ替えられる形） */
    internal fun after(text: String, cursor: String?, maxBytes: Int): String {
        val lines = text.lines().filter { it.length > STAMP.length && (cursor == null || it.substring(0, STAMP.length) > cursor) }
        val out = StringBuilder()
        for (l in lines.asReversed()) {
            if (out.length + l.length + 1 > maxBytes) break
            out.insert(0, l + "\n")
        }
        return out.toString()
    }

    /** 記録の最後の行の時刻（次の cursor） */
    fun lastStamp(text: String): String? = text.lines().lastOrNull { it.length > STAMP.length }?.substring(0, STAMP.length)
}

/**
 * 再生の出来事を記録する（曲が変わった・鳴った・止まった・エラー）。再生の本体（SlopPlayer）に聞き手として付けるので、
 * 画面が消えていても記録される。本体は変えない
 */
object PlayerLog : androidx.media3.common.Player.Listener {
    private var attached: androidx.media3.common.Player? = null
    private var player: androidx.media3.common.Player? = null

    /** 本体に付ける（同じ本体には1回だけ）。メインスレッドで呼ぶ */
    fun attach(p: androidx.media3.common.Player?) {
        if (p == null || p === attached) return
        attached?.removeListener(this)
        attached = p; player = p
        p.addListener(this)
    }

    private fun now(): String {
        val p = player ?: return ""
        val item = p.currentMediaItem ?: return "(nothing)"
        val name = item.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() } ?: item.mediaId.substringAfterLast('/')
        return "\"$name\" ${p.currentMediaItemIndex + 1}/${p.mediaItemCount} at ${fmt(p.currentPosition)}"
    }

    private fun fmt(ms: Long) = if (ms < 0) "?" else "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
        val why = when (reason) {
            androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_AUTO -> "next (auto)"
            androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_SEEK -> "skip"
            androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT -> "repeat"
            else -> "new queue"
        }
        EventLog.log("track", "$why ${now()}")
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = EventLog.log(if (isPlaying) "play" else "pause", now())

    override fun onPlayerError(error: androidx.media3.common.PlaybackException) =
        EventLog.log("error", "${error.errorCodeName}: ${error.message} ${now()}")
}
