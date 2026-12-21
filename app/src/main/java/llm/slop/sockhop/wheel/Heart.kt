// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import android.content.Context
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.ui.db.TagDb

/**
 * 曲ごとのハートの記録。お気に入りの記録はこれだけで、付け外しはすべてここを通る。
 */
interface SongHearts {
    fun isOn(id: String): Boolean

    /** ハートを付けられる曲か（データベースに入っている曲だけ） */
    fun knows(id: String): Boolean

    /** [ids] の曲をまとめて付ける・外す */
    fun set(ids: List<String>, on: Boolean)
}

/** 本物の記録: Sockhop のデータベース（Rockbox の rating。付けると [LOVED]、外すと 0） */
class TagDbHearts(private val ctx: Context) : SongHearts {
    override fun isOn(id: String) = Favorites.isFavorite(id)
    override fun knows(id: String) = TagDb.contains(id)
    override fun set(ids: List<String>, on: Boolean) = TagDb.setRatings(ctx, ids, if (on) LOVED else 0)

    companion object {
        const val LOVED = 10
    }
}

/**
 * ハートを付けられるもの。記録があるのは曲だけで、アルバムのハートは中の曲から決まる:
 * 中の曲が全部 ♥ ならアルバムも ♥。アルバムを付け外しすると、中の曲がまとめて変わる。
 * どこから付け外ししても同じ曲の記録が変わるので、曲とアルバムで食い違わない。
 */
sealed class Heart(val id: String, songIds: List<String>, private val store: SongHearts) {
    /** 中の曲（ハートを付けられるものだけ） */
    private val songs = songIds.filter(store::knows)

    /** ♥ か。付けられる曲がなければ ♡ */
    val isOn: Boolean get() = songs.isNotEmpty() && songs.all(store::isOn)

    /** 付け外しする。付けたら true、外したら false、付けられる曲がなければ null */
    fun toggle(): Boolean? {
        if (songs.isEmpty()) return null
        val on = !isOn
        store.set(songs, on)
        return on
    }

    class Song(id: String, store: SongHearts) : Heart(id, listOf(id), store)

    /** タグのアルバム（Albums の行） */
    class Album(id: String, songIds: List<String>, store: SongHearts) : Heart(id, songIds, store)
}

/**
 * 曲の一覧（今のカードの曲）から、行のハートを作る。アルバムの中の曲は、作るときに一度だけまとめる。
 * ハートが付くのは曲とアルバムだけ（フォルダ・アーティストなどには付けない）。
 */
class HeartBook(rows: List<Catalog.Row>, private val store: SongHearts) {
    private val albums: Map<String, List<String>> = rows.groupBy(Catalog::albumIdOf) { it.id }

    fun of(doc: Doc): Heart? = when {
        !doc.isDir -> Heart.Song(doc.id, store)
        doc.id.startsWith(Catalog.ALBUM) -> Heart.Album(doc.id, albums[doc.id].orEmpty(), store)
        else -> null
    }

    /** ♥ のアルバム（[docs] の並びのまま） */
    fun lovedAlbums(docs: List<Doc>): List<Doc> = docs.filter { of(it)?.isOn == true }

    /** ♥ のアルバムに入っている曲 */
    fun songsInLovedAlbums(): Set<String> =
        albums.filter { (id, songs) -> Heart.Album(id, songs, store).isOn }.values.flatten().toSet()
}
