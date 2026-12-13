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
 * 出来事の記録（時刻つき、1行1件）。直すところを後から追えるように、本体にずっと残す。
 * - 書くのは専用のスレッド1本で、ファイルの末尾に足すだけ（画面や音を止めない）
 * - ファイルは [SEGMENT_BYTES] ずつに分ける（名前は最初の行の時刻）。合計が [TOTAL_BYTES] を超えたら古い方から消す。
 *   本体の空きが [MIN_FREE_BYTES] を切ったら書かない
 * - 1行は「2026-12-13 09:41:02.123 タグ 中身」。時刻は端末の時刻（タイムゾーンは start の行に書く）
 * 管理役が [since] で前回の続きを古い方から少しずつ取り出して、更新の Worker に送る。
 */
object EventLog {
    const val SEGMENT_BYTES = 1024L * 1024
    const val TOTAL_BYTES = 1024L * 1024 * 1024
    const val MIN_FREE_BYTES = 2L * 1024 * 1024 * 1024
    private const val STAMP = "yyyy-MM-dd HH:mm:ss.SSS"
    private const val PREFIX = "events-"
    private val exec = Executors.newSingleThreadExecutor { r -> Thread(r, "event-log").apply { isDaemon = true } }
    @Volatile private var dir: File? = null
    internal var segmentBytes = SEGMENT_BYTES
    internal var totalBytes = TOTAL_BYTES
    internal var minFreeBytes = MIN_FREE_BYTES
    private var current: File? = null
    private var total = -1L

    private fun stamp(t: Long = System.currentTimeMillis()) = SimpleDateFormat(STAMP, Locale.US).format(Date(t))

    /** アプリの始めに1回。落ちたときの記録も仕掛ける */
    fun init(c: Context, start: String) {
        if (dir != null) return
        dir = File(c.filesDir, "logs").apply {
            mkdirs()
            // v60 の形（events.log / events.1.log）は、一番古い分として名前だけ変えて残す
            listOf("events.1.log" to "events-0000-a.log", "events.log" to "events-0000-b.log").forEach { (o, n) ->
                File(this, o).takeIf { it.isFile }?.renameTo(File(this, n))
            }
        }
        log("start", "$start tz=${java.util.TimeZone.getDefault().id}")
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
        android.util.Log.i("WheelEvent", l.substring(STAMP.length + 1).trimEnd()) // adb の logcat でも追えるように
        exec.execute { runCatching { write(l) } }
    }

    internal fun line(tag: String, msg: String, t: Long = System.currentTimeMillis()) =
        stamp(t) + " " + tag + " " + msg.replace('\n', ' ').take(500) + "\n"

    private fun segments(d: File): List<File> =
        d.listFiles { f -> f.isFile && f.name.startsWith(PREFIX) }?.sortedBy { it.name }.orEmpty()

    /** テスト用: Context なしで置き場を決めて、すぐ書く */
    internal fun useDirForTest(d: File) { dir = d; current = null; total = -1 }
    internal fun writeNow(l: String) = write(l)

    @Synchronized private fun write(l: String) {
        val d = dir ?: return
        if (d.usableSpace < minFreeBytes) return
        val segs by lazy { segments(d) }
        if (total < 0) total = segs.sumOf { it.length() }
        var f = current ?: segs.lastOrNull()
        if (f == null || f.length() + l.length > segmentBytes) {
            f = File(d, PREFIX + l.substring(0, STAMP.length).replace(' ', '_').replace(':', '-') + ".log")
            prune(d, segmentBytes) // 新しいファイルが一杯になっても合計を超えないように
        }
        current = f
        f.appendText(l)
        total += l.toByteArray().size
    }

    private fun prune(d: File, adding: Long) {
        val segs = segments(d).toMutableList()
        while (segs.size > 1 && total + adding > totalBytes) {
            val old = segs.removeAt(0)
            total -= old.length()
            old.delete()
        }
    }

    /** [cursor]（前回送った最後の行の時刻）より後の行を、古い方から [maxBytes] まで。ファイルを丸ごと全部は読まない */
    fun since(cursor: String?, maxBytes: Int = 128 * 1024): String {
        val d = dir ?: return ""
        val segs = segments(d)
        // cursor より後の行がありうるのは、次のファイルの始まりが cursor より後のファイルから
        val from = if (cursor == null) 0 else segs.indexOfLast { it.name.removePrefix(PREFIX) <= fileStamp(cursor) }.coerceAtLeast(0)
        val out = StringBuilder()
        for (f in segs.drop(from)) {
            val part = after(f.readText(), cursor, maxBytes - out.length)
            out.append(part)
            if (out.length >= maxBytes - 600) break
        }
        return out.toString()
    }

    private fun fileStamp(s: String) = s.replace(' ', '_').replace(':', '-')

    /**
     * 行のうち、時刻が [cursor] より後のものを古い方から [maxBytes] まで（時刻の文字列はそのまま並べ替えられる形）。
     * 途中で切るときは、最後の行と同じ時刻の行を次に回す（次は「その時刻より後」から取るので、取りこぼさないように）
     */
    internal fun after(text: String, cursor: String?, maxBytes: Int): String {
        val lines = text.lines().filter { it.length > STAMP.length && (cursor == null || it.substring(0, STAMP.length) > cursor) }
        val out = ArrayList<String>()
        var size = 0
        var next: String? = null // 入らなかった最初の行
        for (l in lines) {
            if (size + l.length + 1 > maxBytes) { next = l; break }
            out += l; size += l.length + 1
        }
        if (next != null) {
            val t = next.substring(0, STAMP.length)
            val kept = out.dropLastWhile { it.startsWith(t) }
            if (kept.isNotEmpty()) return kept.joinToString("") { it + "\n" }
        }
        return out.joinToString("") { it + "\n" }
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
            else -> "changed" // 再生の本体は、曲が終わって次へ進んだときもこれで知らせてくる
        }
        EventLog.log("track", "$why ${now()}")
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = EventLog.log(if (isPlaying) "play" else "pause", now())

    override fun onPlayerError(error: androidx.media3.common.PlaybackException) =
        EventLog.log("error", "${error.errorCodeName}: ${error.message} ${now()}")
}
