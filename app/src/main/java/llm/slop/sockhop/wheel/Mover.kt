/*
 * WheelPlayer (Sockhop fork) - https://github.com/Masahiro1216/sockhop
 * Copyright (C) 2026 Masahiro1216
 *
 * SPDX-License-Identifier: GPL-2.0-or-later
 */
package llm.slop.sockhop.wheel

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.MusicTree

/**
 * Folders の長押しの「Move…」: 曲やフォルダを、カードの別のフォルダへ動かす。
 * 少し違う名前で同じアーティスト・アルバムが2つできたとき（「Strokes」と「The Strokes」など）に、片方へまとめるため。
 * - 移す先に同じ名前のフォルダがあれば、中身をそちらへまとめる（大文字小文字は同じとみなす。カードがそうなので）
 * - 移す先に同じ名前のファイルがあれば、そのファイルは動かさずに残す（上書きはしない）
 * - 動かしたあと空になった元のフォルダは消す（音楽フォルダの一番上は消さない）
 * - プレイリストの中の場所とお気に入りのアルバムも、新しい場所に書き換える。
 *   聴いた回数と曲のお気に入りは、データベースを読み直すときに引き継がれる（TagDb の resurrect）
 */
object Mover {
    /** 結果: 動かしたもの（古い id → 新しい id）、同じ名前があって残したファイル、動かせなかったもの */
    class Outcome {
        val moved = mutableListOf<Pair<String, String>>()
        val kept = mutableListOf<String>()
        val failed = mutableListOf<String>()
        val message: String get() = message(moved.size, kept.size, failed.size)
    }

    /**
     * [src] を [toId] の中へ。[merge] なら [src] の中身だけを [toId] へ入れて、空になった [src] を消す
     * （「Strokes」の中身を「The Strokes」へまとめる）
     */
    suspend fun move(ctx: Context, tree: Uri, src: Doc, fromId: String, toId: String, merge: Boolean = false): Outcome =
        withContext(Dispatchers.IO) {
        val out = Outcome()
        if (merge) {
            if (!canMerge(src, toId)) return@withContext out
            children(ctx, tree, src.id).forEach { place(ctx, tree, it, src.id, toId, out) }
            removeIfEmpty(ctx, tree, src.id)
        } else {
            if (!canMove(src, fromId, toId)) return@withContext out
            place(ctx, tree, src, fromId, toId, out)
        }
        if (out.moved.isNotEmpty()) removeIfEmpty(ctx, tree, fromId)
        val paths = out.moved.map { (a, b) -> PlaylistFilesPath.of(a) to PlaylistFilesPath.of(b) }
        runCatching { Playlists.followMoves(ctx, tree, paths) }
        FavoriteAlbums.relocate(ctx, out.moved)
        EventLog.log("move", "${src.name}: ${out.moved.size} moved, ${out.kept.size} kept, ${out.failed.size} failed")
        out
    }

    private fun place(ctx: Context, tree: Uri, src: Doc, fromId: String, toId: String, out: Outcome) {
        val same = children(ctx, tree, toId).firstOrNull { it.name.equals(src.name, ignoreCase = true) }
        when {
            same == null -> {
                val uri = runCatching {
                    DocumentsContract.moveDocument(ctx.contentResolver, MusicTree.docUri(tree, src.id),
                        MusicTree.docUri(tree, fromId), MusicTree.docUri(tree, toId))
                }.getOrNull()
                if (uri == null) out.failed += src.name else out.moved += src.id to DocumentsContract.getDocumentId(uri)
            }
            src.isDir && same.isDir -> {
                children(ctx, tree, src.id).forEach { place(ctx, tree, it, src.id, same.id, out) }
                removeIfEmpty(ctx, tree, src.id)
            }
            else -> out.kept += src.name
        }
    }

    /** 中身（隠しファイルも） */
    private fun children(ctx: Context, tree: Uri, dirId: String): List<Doc> {
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE)
        val out = mutableListOf<Doc>()
        runCatching {
            ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId), cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    out += Doc(c.getString(0), name, c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
                }
            }
        }
        return out
    }

    private fun removeIfEmpty(ctx: Context, tree: Uri, dirId: String) {
        if (dirId == MusicTree.rootId(tree) || children(ctx, tree, dirId).isNotEmpty()) return
        runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, MusicTree.docUri(tree, dirId)) }
    }

    /** 新しいフォルダを作る。できなければ null */
    suspend fun mkdir(ctx: Context, tree: Uri, parentId: String, name: String): Doc? = withContext(Dispatchers.IO) {
        val clean = FileNameSafe.of(name) ?: return@withContext null
        children(ctx, tree, parentId).firstOrNull { it.isDir && it.name.equals(clean, ignoreCase = true) }?.let { return@withContext it }
        runCatching {
            DocumentsContract.createDocument(ctx.contentResolver, MusicTree.docUri(tree, parentId),
                DocumentsContract.Document.MIME_TYPE_DIR, clean)
        }.getOrNull()?.let { Doc(DocumentsContract.getDocumentId(it), clean, isDir = true) }
    }

    // ---------- 端末なしで試せる部分 ----------

    /** 動かせるか: 同じ場所へは動かさない。フォルダを自分の中へは動かさない */
    internal fun canMove(src: Doc, fromId: String, toId: String): Boolean =
        fromId != toId && src.id != toId && !(src.isDir && inside(toId, src.id))

    /** 中身をまとめられるか: フォルダで、まとめる先が自分でも自分の中でもない */
    internal fun canMerge(src: Doc, toId: String): Boolean = src.isDir && src.id != toId && !inside(toId, src.id)

    /** [id] が [dirId] の中か（id はカードの中の場所。「4A21-0000:Music/a/b」） */
    internal fun inside(id: String, dirId: String): Boolean = id.startsWith(dirId.trimEnd('/') + "/")

    /** 場所を、動かした分だけ書き換える（[pairs] は 古い → 新しい。フォルダならその中も） */
    internal fun relocate(path: String, pairs: List<Pair<String, String>>): String {
        for ((a, b) in pairs) {
            if (path == a) return b
            if (path.startsWith("$a/")) return b + path.substring(a.length)
        }
        return path
    }

    internal fun message(moved: Int, kept: Int, failed: Int): String = when {
        moved == 0 && kept == 0 && failed == 0 -> "Nothing to move"
        failed > 0 -> "Couldn't move ${plural(failed, "item")}"
        kept > 0 -> "Moved. Left ${plural(kept, "file")} where ${if (kept == 1) "it was" else "they were"}:\nthe same name is already there"
        else -> "Moved"
    }

    private fun plural(n: Int, word: String) = "$n $word" + if (n == 1) "" else "s"
}

/** プレイリストに書く場所（「/Music/…」） */
internal object PlaylistFilesPath {
    fun of(id: String) = llm.slop.sockhop.PlaylistFiles.pathOf(id)
}

/** フォルダ名に使えない文字を除く（カードは FAT なので）。空になれば null */
internal object FileNameSafe {
    private val bad = Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]")
    fun of(name: String): String? = name.replace(bad, "").trim().trimEnd('.').takeIf { it.isNotEmpty() && it != "." && it != ".." }
}

