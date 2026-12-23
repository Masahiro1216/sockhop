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
import java.io.InputStream

/**
 * 曲の形式（Apple Music のアルバムの画面の「ロスレス」の行のように出す）。
 * 形式・サンプリング周波数・ビットレートは Rockbox のタグ読み取り（RockboxTagFile）から。
 * ビット数は Rockbox が持っていないので、FLAC（STREAMINFO）と WAV（fmt）はファイルの頭を読んで調べる。
 */
object AudioInfo {
    class Info(val codec: String, val hz: Long, val kbps: Int, val bits: Int)

    private val LOSSLESS = setOf("FLAC", "WAV", "WAVE64", "AIFF", "ALAC", "APE", "WV", "WAVPACK", "TTA", "SHN", "DSD")

    fun isLossless(codec: String) = codec.uppercase() in LOSSLESS

    /** 「FLAC · 44.1 kHz / 16-bit」「MP3 · 320 kbps」のような1行 */
    fun format(i: Info): String = format(listOf(i))

    /**
     * アルバムの全曲を1行に。曲ごとに違う値は幅で出す（「MP3 · 192–320 kbps · 44.1 kHz」）。
     * 形式が混ざっていれば形式の名前だけ（「MP3 / AAC」）。分からない値（0）は数えない
     */
    fun format(all: List<Info>): String {
        val codecs = all.map { it.codec.uppercase().ifEmpty { "?" } }.distinct()
        if (codecs.size != 1) return codecs.joinToString(" / ")
        val c = codecs.single()
        val hz = span(all.map { it.hz }, ::khzNumber, " kHz")
        val parts = mutableListOf(c)
        if (isLossless(c)) {
            val bits = span(all.map { it.bits.toLong() }, Long::toString, "-bit")
            if (hz != null) parts += hz + (bits?.let { " / $it" } ?: "")
        } else {
            span(all.map { it.kbps.toLong() }, Long::toString, " kbps")?.let { parts += it }
            hz?.let { parts += it }
        }
        return parts.joinToString(" · ")
    }

    /** 「Hi-Res Lossless」（48 kHz を超えて 24-bit 以上）・「Lossless」・なし */
    fun badge(i: Info): String? = badge(listOf(i))

    /** アルバム: 全曲がロスレスなら「Lossless」、さらに全曲がハイレゾなら「Hi-Res Lossless」 */
    fun badge(all: List<Info>): String? = when {
        all.isEmpty() || !all.all { isLossless(it.codec) } -> null
        all.all { it.hz > HI_RES_HZ && it.bits >= HI_RES_BITS } -> "Hi-Res Lossless"
        else -> "Lossless"
    }

    private const val HI_RES_HZ = 48_000L
    private const val HI_RES_BITS = 24

    /** 値の幅（「192–320 kbps」）。全部同じなら1つ、分からない値だけなら null */
    private fun span(values: List<Long>, show: (Long) -> String, unit: String): String? {
        val known = values.filter { it > 0 }
        val lo = known.minOrNull() ?: return null
        val hi = known.max()
        return (if (lo == hi) show(lo) else show(lo) + "–" + show(hi)) + unit
    }

    internal fun khz(hz: Long): String = khzNumber(hz) + " kHz"

    private fun khzNumber(hz: Long): String {
        val k = hz / 1000.0
        return if (k == Math.floor(k)) k.toLong().toString() else "%.1f".format(java.util.Locale.US, k)
    }

    /** ファイルの頭からビット数（FLAC・WAV のみ。分からなければ 0） */
    fun bitsFromHeader(b: ByteArray): Int {
        fun u(i: Int) = if (i < b.size) b[i].toInt() and 0xff else 0
        fun ascii(at: Int, s: String) = at + s.length <= b.size && s.indices.all { b[at + it].toInt() == s[it].code }
        var p = 0
        // FLAC の前に ID3v2 が付いていることがある
        if (ascii(0, "ID3")) p = 10 + ((u(6) shl 21) or (u(7) shl 14) or (u(8) shl 7) or u(9))
        if (ascii(p, "fLaC")) {
            val s = p + 8 // STREAMINFO の中身（最初のメタデータの区切り4バイトのあと）
            return (((u(s + 12) and 0x01) shl 4) or (u(s + 13) shr 4)) + 1
        }
        if (ascii(0, "RIFF") && ascii(8, "WAVE")) {
            var q = 12
            while (q + 8 <= b.size) {
                val len = u(q + 4) or (u(q + 5) shl 8) or (u(q + 6) shl 16) or (u(q + 7) shl 24)
                if (ascii(q, "fmt ")) return u(q + 8 + 14) or (u(q + 8 + 15) shl 8)
                q += 8 + len + (len and 1)
            }
        }
        return 0
    }

    private val cache = HashMap<String, Info?>()

    /** 1曲の形式を読む（カードを読むので IO の上で呼ぶ）。覚えておく */
    fun read(ctx: Context, uri: Uri, name: String): Info? = synchronized(cache) { cache[uri.toString()] } ?: run {
        val tags = runCatching { llm.slop.sockhop.RockboxTagFile.read(ctx, uri, name)?.tags }.getOrNull() ?: return null
        val codec = tags.codec.ifBlank { name.substringAfterLast('.', "") }
        val bits = if (isLossless(codec)) runCatching { ctx.contentResolver.openInputStream(uri)?.use(::head) }.getOrNull()
            ?.let(::bitsFromHeader) ?: 0 else 0
        Info(codec, tags.frequency, tags.bitrate, bits).also { synchronized(cache) { cache[uri.toString()] = it } }
    }

    /** ファイルの頭（ID3 が大きいときはその先まで、ジャケットの分は読み飛ばさず最大 2 MB） */
    private fun head(s: InputStream): ByteArray {
        val first = s.readNBytesCompat(10)
        if (first.size == 10 && String(first, 0, 3, Charsets.ISO_8859_1) == "ID3") {
            val size = ((first[6].toInt() and 0x7f) shl 21) or ((first[7].toInt() and 0x7f) shl 14) or
                ((first[8].toInt() and 0x7f) shl 7) or (first[9].toInt() and 0x7f)
            return first + s.readNBytesCompat(minOf(size + 64, 2 shl 20))
        }
        return first + s.readNBytesCompat(4096)
    }

    private fun InputStream.readNBytesCompat(n: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var left = n
        while (left > 0) {
            val r = read(buf, 0, minOf(buf.size, left))
            if (r <= 0) break
            out.write(buf, 0, r); left -= r
        }
        return out.toByteArray()
    }
}
