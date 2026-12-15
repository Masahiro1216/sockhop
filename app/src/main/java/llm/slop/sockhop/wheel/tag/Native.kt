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
package llm.slop.sockhop.wheel.tag

/** libwheeltag.so: Chromaprint（音の指紋）と TagLib（タグの読み書き）。文字は UTF-8 の ByteArray でやりとりする */
object Native {
    init { System.loadLibrary("wheeltag") }

    @JvmStatic external fun version(): String

    /** 指紋を作り始める。0 なら失敗 */
    @JvmStatic external fun fpStart(rate: Int, channels: Int): Long
    /** 16 bit の PCM（チャンネルは交互）を [n] 個渡す */
    @JvmStatic external fun fpFeed(handle: Long, pcm: ShortArray, n: Int): Boolean
    /** 終えて片付ける。AcoustID に送る形の指紋（失敗なら null） */
    @JvmStatic external fun fpFinish(handle: Long): String?

    /** タグを [キー, 値, キー, 値, ...]（UTF-8）で。開けなければ null */
    @JvmStatic external fun readTags(path: String): Array<ByteArray>?
    @JvmStatic external fun readPicture(path: String): ByteArray?
    /** タグを [kv] だけにする（ほかのキーは消す）。[setPicture] なら絵も [picture] だけにする（null なら絵を消す） */
    @JvmStatic external fun writeTags(path: String, kv: Array<ByteArray>, setPicture: Boolean, picture: ByteArray?, mime: String?): Boolean

    /** タグ（キー → 値のリスト）。キーは TagLib の名前（TITLE, ARTIST, ALBUM, TRACKNUMBER, DATE ...） */
    fun tags(path: String): Map<String, List<String>>? = readTags(path)?.let { a ->
        val m = LinkedHashMap<String, MutableList<String>>()
        for (i in 0 until a.size / 2) m.getOrPut(String(a[2 * i], Charsets.UTF_8)) { mutableListOf() } += String(a[2 * i + 1], Charsets.UTF_8)
        m
    }

    fun write(path: String, tags: Map<String, List<String>>, picture: Picture?): Boolean {
        val kv = tags.flatMap { (k, vs) -> vs.flatMap { listOf(k.toByteArray(), it.toByteArray()) } }.toTypedArray()
        return writeTags(path, kv, picture != null, picture?.bytes, picture?.mime)
    }

    /** 書く絵。[bytes] が null なら「絵を消す」 */
    class Picture(val bytes: ByteArray?, val mime: String = "image/jpeg")
}
