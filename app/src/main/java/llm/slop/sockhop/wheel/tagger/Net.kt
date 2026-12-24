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
package llm.slop.sockhop.wheel.tagger

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest

/**
 * 曲情報の取得で使う通信の全部（ここ以外からは外に出ない）。
 * - 相手は許可リストのホストだけ（Cover Art Archive の絵は archive.org へ転送されるので、それも許す）
 * - 相手ごとに [Pacer] で間隔を守る。混んでいる（429・5xx）・つながらない・時間切れのときは、
 *   間隔を倍々に広げながら（指数バックオフ）[RETRIES] 回まで試す
 * - 答えは URL ごとにキャッシュする（MusicBrainz・Cover Art Archive の URL は MBID を含むので、同じアルバムは2回聞かない）
 */
class Net(
    private val userAgent: String,
    private val cacheDir: File?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
    private val fetch: (String, String) -> Response = ::httpGet,
) {
    class Response(val code: Int, val body: ByteArray, val contentType: String?)
    class Failed(message: String, val code: Int = 0) : IOException(message) {
        /** 相手に届かない・混んだまま（続けて聞いても、また待たされるだけ） */
        val outage: Boolean get() = code == 0 || code in RETRY_CODES
    }

    private val pacers = mapOf(
        ACOUSTID to Pacer(334, clock = clock),
        MUSICBRAINZ to Pacer(1000, clock = clock),
        COVERART to Pacer(250, clock = clock),
        Lrclib.HOST to Pacer(250, clock = clock),
        ACCURATERIP to Pacer(500, clock = clock),
    ) + (listOf(WikiPhotos.WIKIDATA, WikiPhotos.JA_WIKI, WikiPhotos.EN_WIKI, WikiPhotos.COMMONS) + WikiPhotos.IMAGE_HOSTS)
        .associateWith { Pacer(WIKI_GAP_MS, clock = clock) }

    /** GET。2xx の本文を返す。404 は null（「ない」という答え）。それ以外の失敗は [Failed] */
    suspend fun get(url: String, cache: Boolean = true): ByteArray? {
        val pacer = pacerFor(url)
        val file = if (cache) cacheDir?.let { File(it, key(url)) } else null
        file?.takeIf { it.exists() }?.let { f -> return f.readBytes().takeIf { it.isNotEmpty() } }
        var lost: IOException? = null
        repeat(RETRIES) {
            sleep(pacer.reserve())
            val got = runCatching { withContext(Dispatchers.IO) { fetch(url, userAgent) } }
            val e = got.exceptionOrNull()
            if (e is IOException && e !is Failed) {
                lost = e // つながらない・時間切れ: 間を空けてもう一度
                pacer.backoff()
                return@repeat
            }
            val r = got.getOrThrow() // 許さない転送・取り消しなどはそのまま
            when (r.code) {
                in 200..299 -> {
                    pacer.ok()
                    file?.let { save(it, r.body) }
                    return r.body
                }
                404 -> {
                    pacer.ok()
                    file?.let { save(it, ByteArray(0)) } // 「ない」も覚える
                    return null
                }
                in RETRY_CODES -> { lost = null; pacer.backoff() }
                else -> throw Failed("HTTP ${r.code}", r.code)
            }
        }
        throw lost?.let { Failed("network: $it") } ?: Failed("busy", 503)
    }

    private fun pacerFor(url: String): Pacer {
        val host = URI(url).host.orEmpty()
        return pacers[host] ?: throw Failed("host not allowed: $host")
    }

    private fun save(f: File, b: ByteArray) {
        f.parentFile?.mkdirs()
        val tmp = File(f.path + ".tmp")
        tmp.writeBytes(b)
        tmp.renameTo(f)
    }

    companion object {
        const val ACOUSTID = "api.acoustid.org"
        const val MUSICBRAINZ = "musicbrainz.org"
        const val COVERART = "coverartarchive.org"
        /** CD の取り込みの確かめ（AccurateRip） */
        const val ACCURATERIP = "www.accuraterip.com"
        /** 試す回数。MusicBrainz なら待ちは 2・4・8・16・32 秒と倍々に延び、全部で 1 分ほどであきらめる */
        const val RETRIES = 6
        /** 混んでいるという答え。間を空ければ通る */
        private val RETRY_CODES = setOf(429, 500, 502, 503, 504)
        /** Wikimedia（アーティストの写真の候補）に聞く間隔 */
        private const val WIKI_GAP_MS = 200L
        private const val TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 5

        internal fun key(url: String) =
            MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }

        /** 転送先として許すホスト（Cover Art Archive の絵の置き場、Wikimedia の画像の置き場） */
        internal fun redirectAllowed(host: String) =
            host == COVERART || host == "archive.org" || host.endsWith(".archive.org") || host in WikiPhotos.IMAGE_HOSTS

        /** 転送先（https で、許したホストだけ） */
        internal fun redirectTarget(from: String, location: String?): String {
            val loc = URI(from).resolve(location ?: throw Failed("redirect without Location"))
            if (loc.scheme != "https" || !redirectAllowed(loc.host.orEmpty())) throw Failed("redirect not allowed: ${loc.host}")
            return loc.toString()
        }

        /** 実際の通信。転送は自分でたどり、許可したホストにだけ行く */
        fun httpGet(url: String, userAgent: String): Response {
            var u = url
            repeat(MAX_REDIRECTS) {
                val c = URI(u).toURL().openConnection() as HttpURLConnection
                try {
                    c.instanceFollowRedirects = false
                    c.connectTimeout = TIMEOUT_MS
                    c.readTimeout = TIMEOUT_MS
                    c.setRequestProperty("User-Agent", userAgent)
                    c.setRequestProperty("Accept", "application/json, image/*, application/octet-stream")
                    val code = c.responseCode
                    if (code in 300..399) {
                        u = redirectTarget(u, c.getHeaderField("Location"))
                        return@repeat
                    }
                    val stream = if (code in 200..299) c.inputStream else c.errorStream
                    val body = stream?.use { it.readBytes() } ?: ByteArray(0)
                    return Response(code, body, c.contentType)
                } finally {
                    c.disconnect()
                }
            }
            throw Failed("too many redirects")
        }
    }
}
