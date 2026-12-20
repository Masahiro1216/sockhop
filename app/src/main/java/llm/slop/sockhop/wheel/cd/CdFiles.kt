// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.wheel.WheelLibrary
import java.io.File
import java.io.IOException

/**
 * 取り込んだ曲をカードの Music/アーティスト/アルバム/ に置く（SAF）。
 * 書きかけは「.」で始まる名前（一覧に出ない）で書き、書き終わってから本当の名前にする。
 * 同じ名前の曲があれば置き換える（同じ CD をもう一度取り込んでも、曲が2つにならない）
 */
class CdFiles(private val ctx: Context) {
    private val tree: Uri = WheelLibrary.tree(ctx) ?: throw IOException("no music folder")
    private val resolver = ctx.contentResolver

    /** もうカードにあるか（アルバムのフォルダに、全部の曲の名前がある） */
    fun exists(album: CdAlbum): Boolean = runCatching {
        val artist = child(MusicTree.rootId(tree), album.artistFolder) ?: return false
        val dir = child(artist, album.albumFolder) ?: return false
        val names = children(dir).keys.map { it.lowercase() }.toSet()
        album.tracks.all { album.fileName(it).lowercase() in names }
    }.getOrDefault(false)

    /** アルバムのフォルダ（なければ作る）。分からなかった CD は、日付の名前がぶつかったら「 (2)」… */
    fun albumDir(album: CdAlbum): String {
        val artist = child(MusicTree.rootId(tree), album.artistFolder) ?: mkdir(MusicTree.rootId(tree), album.artistFolder)
        if (album.known) return child(artist, album.albumFolder) ?: mkdir(artist, album.albumFolder)
        val name = llm.slop.sockhop.wheel.tagger.FileNames.unique(album.albumFolder, children(artist).keys)
        return mkdir(artist, name)
    }

    /** [from] をフォルダ [dir] に [name] で置く */
    fun put(dir: String, name: String, from: File) {
        val part = writePart(dir, name, from)
        try {
            children(dir).entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.let {
                DocumentsContract.deleteDocument(resolver, MusicTree.docUri(tree, it.value))
            }
            val got = DocumentsContract.renameDocument(resolver, part, name)?.let(::displayName)
            if (got != name) throw IOException("renamed to $got, not $name")
        } catch (e: IOException) {
            runCatching { DocumentsContract.deleteDocument(resolver, part) }
            throw e
        }
    }

    /** フォルダ [dir] の中の名前 */
    fun names(dir: String): Set<String> = children(dir).keys

    /** 書きかけの名前（「.」で始まる）で書く */
    private fun writePart(dir: String, name: String, from: File): Uri {
        val part = DocumentsContract.createDocument(resolver, MusicTree.docUri(tree, dir), "application/octet-stream", ".$name.part")
            ?: throw IOException("can't create $name")
        val wrote = runCatching { resolver.openOutputStream(part, "w")?.use { out -> from.inputStream().use { it.copyTo(out) } } }.getOrNull()
        if (wrote == null) {
            runCatching { DocumentsContract.deleteDocument(resolver, part) }
            throw IOException("can't write $name")
        }
        return part
    }

    /** 書きかけ（「.」で始まり「.part」で終わる）を消す（取り込みをやめたとき・止まったとき） */
    fun cleanParts(dir: String) {
        children(dir).filter { it.key.startsWith(".") && it.key.endsWith(".part") }.values.forEach {
            runCatching { DocumentsContract.deleteDocument(resolver, MusicTree.docUri(tree, it)) }
        }
    }

    private fun mkdir(parent: String, name: String): String =
        DocumentsContract.createDocument(resolver, MusicTree.docUri(tree, parent), DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?.let { DocumentsContract.getDocumentId(it) } ?: throw IOException("can't make folder $name")

    private fun child(parent: String, name: String): String? = children(parent).entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    /** 名前 → id */
    private fun children(dir: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) out[c.getString(1) ?: continue] = c.getString(0)
        }
        return out
    }

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
}
