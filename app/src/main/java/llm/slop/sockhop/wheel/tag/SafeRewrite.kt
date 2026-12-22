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

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.wheel.SongMoves
import llm.slop.sockhop.wheel.tagger.FileNames
import llm.slop.sockhop.wheel.tagger.LyricsFiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * フォルダの中のファイルを、決めた中身と名前に置き換える「操作」。途中で止まっても壊れないように:
 * 1. 手をつける全部のファイル（と cover.jpg）を、アプリの中に退避し、何をするかを記録（journal）に書く
 * 2. 1つずつ置き換え、終わるたびに記録する
 * 3. 全部終わったら記録を消す。途中で止まっていたら（電源断・強制終了）、次の起動で退避から元に戻す
 *
 * 書き込み（取得した曲情報）でも、元に戻す（直前の取得を取り消す）でも、同じこの仕組みを使う。
 * 書き込みが終わったときの退避は、そのまま「元に戻す」の材料として残す（1回分だけ）。
 */
class SafeRewrite(private val ctx: Context, private val tree: Uri) {
    /** 1ファイル分: 今のファイル → [content] の中身にして、名前を [endName] に */
    class Step(val docId: String, val name: String, val endName: String, val content: File)

    /** 新しく作るファイル（歌詞）。元に戻すときは消す */
    class NewFile(val name: String, val content: File)

    private val root = File(ctx.filesDir, "tagger")
    private val opDir = File(root, "op")
    private val undoDir = File(root, "undo")
    private val journal = File(opDir, "journal.json")

    /**
     * [steps] を行う。[cover] が null でなければ、フォルダの cover.jpg をその中身にする（空の配列なら消す）。
     * [keepAsUndo] なら、終わったあと退避を「元に戻す」の材料として残す。[title] は記録に残すアルバム名。
     * [created] は新しく作るファイル（同じ名前のファイルがない前提。途中で止まったら消す）
     */
    suspend fun run(dirId: String, steps: List<Step>, cover: ByteArray?, keepAsUndo: Boolean, title: String,
                    created: List<NewFile> = emptyList(),
                    progress: (Int, Int) -> Unit) = withContext(Dispatchers.IO) {
        recover()
        opDir.deleteRecursively()
        opDir.mkdirs()
        // 1. 退避と記録
        val coverDoc = if (cover != null) findChild(dirId, COVER) else null
        val items = JSONArray()
        steps.forEachIndexed { i, s ->
            copyOut(MusicTree.docUri(tree, s.docId), File(opDir, "b$i"))
            items.put(JSONObject().put("docId", s.docId).put("name", s.name).put("endName", s.endName))
        }
        if (coverDoc != null) copyOut(MusicTree.docUri(tree, coverDoc), File(opDir, COVER_BACKUP))
        val made = JSONArray()
        val j = JSONObject().put("dirId", dirId).put("title", title).put("items", items)
            .put("cover", cover != null).put("coverExisted", coverDoc != null).put("created", made)
        save(j)
        // 2. 1つずつ置き換える
        steps.forEachIndexed { i, s ->
            progress(i, steps.size)
            val uri = MusicTree.docUri(tree, s.docId)
            copyIn(s.content, uri)
            val newId = if (s.endName != s.name) rename(uri, s.endName) else s.docId
            items.getJSONObject(i).put("doneId", newId)
            save(j)
        }
        if (cover != null) writeCover(dirId, coverDoc, cover)
        // 新しいファイル: 作る前に名前を記録する（作ったところで止まっても、名前で探して消せるように）
        created.forEach { f ->
            val entry = JSONObject().put("name", f.name)
            made.put(entry)
            save(j)
            entry.put("id", create(dirId, f))
            save(j)
        }
        progress(steps.size, steps.size)
        // 3. 終わり
        journal.delete()
        // 名前が変わった曲を、場所を覚えているもの（プレイリスト・目覚まし）に知らせる（できなくても書き換え自体は終わっている）
        SongMoves(steps.mapIndexed { i, s -> s.docId to items.getJSONObject(i).getString("doneId") }.filter { it.first != it.second })
            .tell(ctx, tree)
        if (keepAsUndo) {
            undoDir.deleteRecursively()
            j.put("finished", System.currentTimeMillis())
            File(opDir, UNDO).writeText(j.toString())
            if (!opDir.renameTo(undoDir)) throw IOException("can't keep undo")
        } else {
            opDir.deleteRecursively()
        }
    }

    /** 直前の取得のアルバム名（元に戻せるものがなければ null） */
    fun undoTitle(): String? = File(undoDir, UNDO).takeIf { it.exists() }
        ?.let { runCatching { JSONObject(it.readText()).optString("title") }.getOrNull() }

    /** 直前の取得を元に戻す: 取得の前の中身と名前に、同じ「操作」の仕組みで戻し、新しく作った歌詞は消す。戻した曲の数 */
    suspend fun undo(progress: (Int, Int) -> Unit): Int = withContext(Dispatchers.IO) {
        val u = JSONObject(File(undoDir, UNDO).readText())
        val dirId = u.getString("dirId")
        val items = u.getJSONArray("items")
        // 退避は opDir に作り直すので、元に戻す材料は別の場所へ移してから使う
        val material = File(root, "undo-material")
        material.deleteRecursively()
        if (!undoDir.renameTo(material)) throw IOException("can't read undo")
        val steps = (0 until items.length()).map { i ->
            val it = items.getJSONObject(i)
            Step(it.optString("doneId", it.getString("docId")), it.getString("endName"), it.getString("name"), File(material, "b$i"))
        }
        val cover = when {
            !u.optBoolean("cover") -> null
            u.optBoolean("coverExisted") -> File(material, COVER_BACKUP).readBytes()
            else -> ByteArray(0)
        }
        runCatching {
            deleteCreated(dirId, u.optJSONArray("created"))
            run(dirId, steps, cover, keepAsUndo = false, title = u.optString("title"), progress = progress)
        }.onFailure { e ->
            // 元に戻せなかった: 取得したあとの状態に戻し、元に戻す材料も残す（もう一度試せるように）。
            // フォルダがなくなっていると SAF は IOException 以外も投げるので、IOException にそろえる（落ちないように）
            runCatching { recover() }
            material.renameTo(undoDir)
            throw e as? CancellationException ?: e as? IOException ?: IOException("can't undo", e)
        }
        material.deleteRecursively()
        steps.count { !LyricsFiles.isLyrics(it.name) }
    }

    /** 曲やフォルダが動いた: 「元に戻す」の控えの中の場所も書き換える（古い場所を探しに行かないように） */
    fun follow(moves: SongMoves) {
        val f = File(undoDir, UNDO).takeIf { it.exists() } ?: return
        val before = f.readText()
        val after = moved(JSONObject(before), moves).toString()
        if (after == JSONObject(before).toString()) return
        val tmp = File(undoDir, "undo.tmp").apply { writeText(after) }
        if (!tmp.renameTo(f)) throw IOException("can't update undo")
    }

    /** 途中で止まった操作があれば、退避から元に戻す（起動時と、次の操作の前に呼ぶ）。戻したら true */
    suspend fun recover(): Boolean = withContext(Dispatchers.IO) {
        if (!journal.exists()) {
            // 記録がないのに退避だけ残っている（記録を書く前に止まった）: 何も変えていないので片付けるだけ
            if (opDir.exists()) opDir.deleteRecursively()
            return@withContext false
        }
        val j = JSONObject(journal.readText())
        val dirId = j.getString("dirId")
        val items = j.getJSONArray("items")
        for (i in 0 until items.length()) restoreItem(dirId, items.getJSONObject(i), File(opDir, "b$i"))
        if (j.optBoolean("cover")) restoreCover(dirId, j.optBoolean("coverExisted"))
        deleteCreated(dirId, j.optJSONArray("created"))
        opDir.deleteRecursively()
        true
    }

    /**
     * 1ファイルを退避の中身と元の名前に戻す。名前を変えたあとなら新しい id、変える前なら元の id、
     * どちらもなければ名前で探す（付け替えの途中の名前でも）
     */
    private fun restoreItem(dirId: String, it: JSONObject, backup: File) {
        if (!backup.exists()) return
        val id = listOf(it.optString("doneId"), it.getString("docId")).firstOrNull { id -> id.isNotEmpty() && exists(id) }
            ?: listOf(it.getString("endName"), it.getString("name")).flatMap { n -> listOf(n, FileNames.renaming(n)) }
                .firstNotNullOfOrNull { n -> findChild(dirId, n) } ?: return
        val uri = MusicTree.docUri(tree, id)
        copyIn(backup, uri)
        if (displayName(uri) != it.getString("name")) rename(uri, it.getString("name"))
    }

    /** 新しく作ったファイルを消す（id がなければ名前で探す。もうなければ何もしない） */
    private fun deleteCreated(dirId: String, made: JSONArray?) {
        if (made == null) return
        for (i in 0 until made.length()) {
            val f = made.getJSONObject(i)
            val id = f.optString("id").takeIf { it.isNotEmpty() && exists(it) } ?: findChild(dirId, f.getString("name")) ?: continue
            DocumentsContract.deleteDocument(ctx.contentResolver, MusicTree.docUri(tree, id))
        }
    }

    /**
     * ファイルを作って中身を入れる。返すのは id。.lrc などを text/plain で作ると .txt が足されることがあるので、
     * .txt 以外は種類を決めずに作り、名前が違ったら付け直す
     */
    private fun create(dirId: String, f: NewFile): String {
        val mime = if (f.name.endsWith(".txt", ignoreCase = true)) "text/plain" else "application/octet-stream"
        var uri = DocumentsContract.createDocument(ctx.contentResolver, MusicTree.docUri(tree, dirId), mime, f.name)
            ?: throw IOException("can't create ${f.name}")
        if (displayName(uri) != f.name) uri = MusicTree.docUri(tree, rename(uri, f.name))
        copyIn(f.content, uri)
        return DocumentsContract.getDocumentId(uri)
    }

    private fun restoreCover(dirId: String, existed: Boolean) {
        val now = findChild(dirId, COVER)
        val b = File(opDir, COVER_BACKUP)
        when {
            existed && b.exists() -> writeCover(dirId, now, b.readBytes())
            !existed && now != null -> DocumentsContract.deleteDocument(ctx.contentResolver, MusicTree.docUri(tree, now))
        }
    }

    // ---------- SAF ----------

    private fun save(j: JSONObject) {
        val tmp = File(opDir, "journal.tmp")
        FileOutputStream(tmp).use { it.write(j.toString().toByteArray()); it.fd.sync() }
        if (!tmp.renameTo(journal)) throw IOException("can't write journal")
    }

    private fun copyOut(uri: Uri, to: File) {
        val input = ctx.contentResolver.openInputStream(uri) ?: throw IOException("can't read $uri")
        input.use { i -> FileOutputStream(to).use { o -> i.copyTo(o); o.fd.sync() } }
    }

    /** [from] の中身でファイルを置き換え、大きさが合うか確かめる */
    private fun copyIn(from: File, uri: Uri) {
        val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("can't write $uri")
        out.use { o -> from.inputStream().use { it.copyTo(o) }; o.flush() }
        val size = ctx.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1
        if (size != from.length()) throw IOException("size differs after writing $uri: $size != ${from.length()}")
    }

    /** 名前を [name] にする（大文字小文字だけの違いは、途中の名前を経由して）。付いた名前が違えば失敗にする。返すのは新しい id */
    private fun rename(uri: Uri, name: String): String {
        var u = uri
        for (step in FileNames.renameSteps(displayName(uri).orEmpty(), name))
            u = DocumentsContract.renameDocument(ctx.contentResolver, u, step) ?: throw IOException("can't rename to $step")
        val got = displayName(u)
        if (got != name) throw IOException("renamed to $got instead of $name")
        return DocumentsContract.getDocumentId(u)
    }

    private fun writeCover(dirId: String, existing: String?, bytes: ByteArray) {
        if (bytes.isEmpty()) {
            existing?.let { DocumentsContract.deleteDocument(ctx.contentResolver, MusicTree.docUri(tree, it)) }
            return
        }
        val uri = existing?.let { MusicTree.docUri(tree, it) }
            ?: DocumentsContract.createDocument(ctx.contentResolver, MusicTree.docUri(tree, dirId), "image/jpeg", COVER)
            ?: throw IOException("can't create $COVER")
        val tmp = File(opDir, "cover.new").apply { writeBytes(bytes) }
        copyIn(tmp, uri)
        tmp.delete()
    }

    private fun exists(id: String) = runCatching { displayName(MusicTree.docUri(tree, id)) != null }.getOrDefault(false)

    private fun displayName(uri: Uri): String? =
        ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }

    private fun findChild(dirId: String, name: String): String? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        return ctx.contentResolver.query(children, cols, null, null, null)?.use { c ->
            var found: String? = null
            while (found == null && c.moveToNext()) if (c.getString(1).equals(name, ignoreCase = true)) found = c.getString(0)
            found
        }
    }

    /**
     * 曲の名前が [old] から [new] に変わるとき、横にある歌詞のファイルも同じ名前にする手順（中身は今のまま。
     * 写しを [work] に作る）。新しい名前がもう使われていたら、その歌詞はそのまま。[taken] は使っている名前（書き換える）
     */
    fun lyricsSteps(work: File, children: Map<String, String>, taken: MutableSet<String>, old: String, new: String): List<Step> {
        if (old == new) return emptyList()
        return LyricsFiles.of(old, children.keys).mapNotNull { l ->
            val to = LyricsFiles.renamed(l, new)
            if (to in taken && !to.equals(l, ignoreCase = true)) return@mapNotNull null
            val id = children.getValue(l)
            val copy = File(work, "lyrics-${taken.size}-${l.hashCode()}")
            copyOut(MusicTree.docUri(tree, id), copy)
            taken -= l
            taken += to
            Step(id, l, to, copy)
        }
    }

    /** フォルダの中の名前と id */
    fun children(dirId: String): Map<String, String> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        return ctx.contentResolver.query(children, cols, null, null, null)
            ?.use { c -> buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) } }.orEmpty()
    }

    /** フォルダの中の名前（ぶつからない名前を決めるため） */
    fun names(dirId: String): Set<String> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId)
        return ctx.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }.orEmpty()
    }

    companion object {
        const val COVER = "cover.jpg"
        private const val COVER_BACKUP = "cover"
        private const val UNDO = "undo.json"

        /**
         * 控え [u] の中の場所を、動いた先に書き換えたもの。曲がそろって同じフォルダにあれば、そこをアルバムのフォルダとする
         * （「Merge Contents Here」では、フォルダではなく中の曲が動く）
         */
        internal fun moved(u: JSONObject, moves: SongMoves): JSONObject {
            fun each(key: String): List<JSONObject> = u.optJSONArray(key)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
            val items = each("items")
            for (o in items + each("created")) for (k in listOf("docId", "doneId", "id")) {
                if (o.has(k)) o.put(k, moves.now(o.getString(k)))
            }
            val dirs = items.map { it.optString("doneId", it.getString("docId")).substringBeforeLast('/') }.distinct()
            return u.put("dirId", dirs.singleOrNull() ?: moves.now(u.getString("dirId")))
        }
    }
}
