/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel.tag

import llm.slop.sockhop.wheel.SongMoves
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** 曲情報を取ったあとで Move… しても、Undo Last Change が新しい場所を見る */
class UndoFollowsMovesTest {
    private val old = "4A21-0000:Music/Strokes/Album"
    private fun undo() = JSONObject().put("dirId", old)
        .put("items", JSONArray().put(JSONObject().put("docId", "$old/1.flac").put("doneId", "$old/01 A.flac"))
            .put(JSONObject().put("docId", "$old/2.flac")))
        .put("created", JSONArray().put(JSONObject().put("name", "01 A.lrc").put("id", "$old/01 A.lrc")))

    private fun check(u: JSONObject, new: String) {
        assertEquals(new, u.getString("dirId"))
        assertEquals("$new/01 A.flac", u.getJSONArray("items").getJSONObject(0).getString("doneId"))
        assertEquals("$new/2.flac", u.getJSONArray("items").getJSONObject(1).getString("docId"))
        assertEquals("$new/01 A.lrc", u.getJSONArray("created").getJSONObject(0).getString("id"))
    }

    @Test fun movedFolder() {
        val new = "4A21-0000:Music/The Strokes/Album"
        check(SafeRewrite.moved(undo(), SongMoves(listOf(old to new))), new)
        check(SafeRewrite.moved(undo(), SongMoves(listOf("4A21-0000:Music/Strokes" to "4A21-0000:Music/The Strokes"))), new)
    }

    // 「Merge Contents Here」: フォルダは動かず、中の曲が1つずつ動く
    @Test fun mergedContents() {
        val new = "4A21-0000:Music/Other"
        val moves = listOf("01 A.flac", "2.flac", "01 A.lrc").map { "$old/$it" to "$new/$it" }
        check(SafeRewrite.moved(undo(), SongMoves(moves)), new)
    }

    @Test fun otherMovesChangeNothing() {
        check(SafeRewrite.moved(undo(), SongMoves(listOf("4A21-0000:Music/Strokes/Album 2" to "4A21-0000:Music/x"))), old)
    }
}
