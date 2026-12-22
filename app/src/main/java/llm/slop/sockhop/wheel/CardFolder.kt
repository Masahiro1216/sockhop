// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import llm.slop.sockhop.ui.MusicTree
import java.io.IOException

/**
 * カードの `Music/.wheelplayer/`: 本体の記録の控えを置くフォルダ（[PlayDiary]・[StatsCard]）。
 * `.` で始まるので、Folders や曲の読み込みには出ない。
 * 「ない」と「読めない」を分ける: ないときは空か null、読めないときは IOException など
 */
class CardFolder(ctx: Context, private val tree: Uri) {
    private val resolver = ctx.contentResolver

    /** 中のファイルの名前（フォルダがなければ空） */
    fun names(): Set<String> = files().keys

    /** [name] の中身。なければ null */
    fun read(name: String): String? {
        val id = files()[name] ?: return null
        val input = resolver.openInputStream(MusicTree.docUri(tree, id)) ?: throw IOException("can't read $name")
        return input.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    /** [name] を書く（あれば上書き。フォルダもなければ作る） */
    fun write(name: String, text: String, mime: String) {
        val dir = dir() ?: create(MusicTree.rootId(tree), Document.MIME_TYPE_DIR, DIR)
        val id = children(dir)[name] ?: create(dir, mime, name)
        val out = resolver.openOutputStream(MusicTree.docUri(tree, id), "wt") ?: throw IOException("can't write $name")
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    /** [name] を消す（なければ何もしない） */
    fun delete(name: String) {
        val id = files()[name] ?: return
        if (!DocumentsContract.deleteDocument(resolver, MusicTree.docUri(tree, id))) throw IOException("can't delete $name")
    }

    private fun dir(): String? = children(MusicTree.rootId(tree))[DIR]

    private fun files(): Map<String, String> = dir()?.let(::children).orEmpty()

    private fun create(parent: String, mime: String, name: String): String =
        DocumentsContract.createDocument(resolver, MusicTree.docUri(tree, parent), mime, name)
            ?.let(DocumentsContract::getDocumentId) ?: throw IOException("can't create $name")

    /** 名前 → id */
    private fun children(dir: String): Map<String, String> {
        val c = resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir),
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME), null, null, null) ?: throw IOException("can't list $dir")
        return c.use { buildMap { while (it.moveToNext()) put(it.getString(1) ?: continue, it.getString(0)) } }
    }

    private companion object {
        const val DIR = ".wheelplayer"
    }
}
