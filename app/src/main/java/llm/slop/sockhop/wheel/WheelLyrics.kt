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
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.plugins.Lrc
import llm.slop.sockhop.ui.MusicTree
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * 歌詞。読み取りは Sockhop の Lrc（Rockbox の lrcplayer と同じ: .lrc・.lrc8・.snc・.txt と、MP3 の ID3 の SYLT・USLT）。
 * ここでは探す場所を決める: 曲と同じフォルダの、同じ名前の .lrc / .lrc8 / .snc / .txt。なければ MP3 に埋め込まれた歌詞。
 */
object WheelLyrics {
    /** 再生中の画面で歌詞を出しているか（曲が変わっても保つ。歌詞のない曲ではジャケットを出す） */
    val showing = mutableStateOf(false)
    /** 今の曲の歌詞（なければ null）。真ん中を押したときに、切り替えられるかを見る */
    val current = mutableStateOf<Lrc.Lyrics?>(null)

    /** 真ん中・ジャケット・LYRICS を押したときにすること */
    enum class Tap { HIDE, SHOW, NONE }

    /**
     * 押したときにすること。出していれば戻す、歌詞があれば出す、なければ「No lyrics」。
     * 2026-12-18: ジャケットをタップしても何も起きず、歌詞が出ないと思われた（切り替えが真ん中だけだった）
     */
    fun tap(showing: Boolean, hasLyrics: Boolean): Tap = when {
        showing -> Tap.HIDE
        hasLyrics -> Tap.SHOW
        else -> Tap.NONE
    }

    private val TYPES = listOf(Lrc.Type.LRC, Lrc.Type.LRC8, Lrc.Type.SNC, Lrc.Type.TXT)

    suspend fun find(ctx: Context, uri: Uri): Lrc.Lyrics? = withContext(Dispatchers.IO) {
        runCatching { fromFolder(ctx, uri) ?: fromId3(ctx, uri) }.getOrNull()?.let(::trim)?.takeIf { it.lines.isNotEmpty() }
    }

    /** 時刻のない歌詞は、先頭と末尾の空行を落とす（「♪」の行として出てしまうので）。時刻つきの空行は間奏の印なので残す */
    internal fun trim(l: Lrc.Lyrics): Lrc.Lyrics {
        if (l.synced) return l
        val lines = l.lines.dropWhile { it.text.isBlank() }.dropLastWhile { it.text.isBlank() }
        return Lrc.Lyrics(l.type, lines, l.title, l.artist, l.offset)
    }

    private fun fromFolder(ctx: Context, uri: Uri): Lrc.Lyrics? {
        val tree = MusicTree.root(ctx) ?: return null
        val docId = DocumentsContract.getDocumentId(uri)
        // 兄弟のファイルは、メモリに持っている曲目から探す（隠しファイル以外は全部入っている）
        val siblings = WheelLibrary.index?.dirs?.values?.firstOrNull { list -> list.any { it.id == docId } } ?: return null
        val name = siblings.first { it.id == docId }.name
        val base = name.substringBeforeLast('.')
        for (type in TYPES) {
            val f = siblings.firstOrNull { !it.isDir && it.name.equals(base + type.ext, ignoreCase = true) } ?: continue
            val bytes = ctx.contentResolver.openInputStream(MusicTree.docUri(tree, f.id))?.use { it.readBytes() } ?: continue
            return Lrc.load(bytes, type, charsetOf(bytes))
        }
        return null
    }

    /** MP3 の ID3v2 の歌詞（Sockhop と同じく MP3 だけ） */
    private fun fromId3(ctx: Context, uri: Uri): Lrc.Lyrics? {
        val name = DocumentsContract.getDocumentId(uri).substringAfterLast('/').lowercase()
        if (name.substringAfterLast('.') !in setOf("mp3", "mp2", "mp1", "mpa")) return null
        val head = ctx.contentResolver.openInputStream(uri)?.use { s ->
            val h = ByteArray(10)
            if (s.read(h) < 10 || h[0] != 'I'.code.toByte() || h[1] != 'D'.code.toByte() || h[2] != '3'.code.toByte()) return@use null
            val size = ((h[6].toInt() and 0x7f) shl 21) or ((h[7].toInt() and 0x7f) shl 14) or
                ((h[8].toInt() and 0x7f) shl 7) or (h[9].toInt() and 0x7f)
            val body = ByteArray(size.coerceAtMost(4 shl 20))
            var n = 0
            while (n < body.size) { val r = s.read(body, n, body.size - n); if (r <= 0) break; n += r }
            h + body.copyOf(n)
        } ?: return null
        return Lrc.fromId3(head, charsetOf(head))
    }

    /** UTF-8 として正しく読めれば UTF-8、だめなら Shift_JIS（日本の .lrc に多い）。BOM は Lrc.load が見る */
    internal fun charsetOf(bytes: ByteArray): java.nio.charset.Charset {
        val ok = runCatching {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes))
        }.isSuccess
        return if (ok) Charsets.UTF_8 else charset("Shift_JIS")
    }
}
