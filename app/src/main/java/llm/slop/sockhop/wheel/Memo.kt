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

/**
 * 探した結果を覚える（「なかった」も覚える）。古いものから [max] 個まで。
 * 覚えた結果は、曲目の指紋（[WheelLibrary.Index.signature]）と組にする。指紋が変わったら（曲情報を書き換えて
 * 歌詞のファイルが増えた・カードを差し替えたなど）全部忘れる。前は「歌詞なし」を覚えたままで、Get Song Info で
 * 歌詞を入れても、その前に鳴らした曲では出なかった（2026-12-17）
 */
internal class Memo<V>(private val max: Int) {
    class Hit<V>(val value: V)

    private var stamp: String? = null
    private val map = object : LinkedHashMap<String, Hit<V>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Hit<V>>?) = size > max
    }

    /** 覚えた結果。指紋 [now] が前と違えば、まず全部忘れる。覚えていなければ null */
    @Synchronized fun get(key: String, now: String?): Hit<V>? {
        if (now != stamp) { map.clear(); stamp = now }
        return map[key]
    }

    /** 指紋 [at] のときに探した結果を覚える。探している間に指紋が変わっていたら、古い結果なので覚えない */
    @Synchronized fun put(key: String, at: String?, value: V) {
        if (at == stamp) map[key] = Hit(value)
    }
}
