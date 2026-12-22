// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import android.content.Context
import android.util.Log
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.ui.db.Stats
import llm.slop.sockhop.ui.db.TagDb
import java.util.concurrent.Executors

/**
 * 曲ごとの記録（ハート・聴いた回数など）の、カードの控え `Music/.wheelplayer/stats.tsv`。
 *
 * 正は本体（[TagDb]）。カードから取るのは、本体に記録のない曲だけ（入れ直した・初期化したあと）。
 * 外したハートも「0」の記録として本体に残るので、控えから戻ってくることはない。
 * いつも「読む → 本体にない分を戻す → 書く」の順なので、入れ直した直後の空の記録で控えを消すこともない。
 * 読めなかったときは書かない。今カードに見えない曲の控えは残す
 */
object StatsCard {
    private const val FILE = "stats.tsv"
    private const val HEADER = "path\tlength\tplays\trating\tplaytime\tlastplayed"
    private const val FIELDS = 6
    private val io by lazy { Executors.newSingleThreadExecutor() }

    /** カードの中の1曲: [path] は音楽フォルダからの場所 */
    class Song(val id: String, val path: String, val lengthMs: Long)

    /** 控えの1行。長さは、同じ場所に別の曲が入ったときに取り違えないため */
    class Saved(val path: String, val lengthMs: Long, val stats: Stats)

    /** 本体とカードを合わせた結果: 本体に戻す分（曲の id → 記録）と、カードに書く分 */
    class Merged(val toBody: Map<String, Stats>, val toCard: List<Saved>)

    /**
     * 記録を消す（管理役の「Reset Play Data」）: 先にカードの控えを消してから本体を消す（逆だと、控えから戻ってしまう）。
     * 控えの読み書きと同じ糸で、終わるまで待つ
     */
    fun reset(ctx: Context) {
        val app = ctx.applicationContext
        io.submit {
            WheelLibrary.tree(app)?.let { CardFolder(app, it).delete(FILE) }
            TagDb.resetStats(app)
        }.get()
    }

    /** 記録が変わった・曲を読み直した・立ち上がったとき（裏で） */
    fun sync(ctx: Context) {
        val app = ctx.applicationContext
        io.execute { runCatching { run(app) }.onFailure { Log.w("StatsCard", "sync failed", it) } }
    }

    private fun run(ctx: Context) {
        val tree = WheelLibrary.tree(ctx) ?: return
        // カードを差し替えた直後は、データベースにまだ前のカードの曲が入っている。このカードの曲だけを見る
        val root = MusicTree.rootId(tree).let { if (it.endsWith(":")) it else "$it/" }
        val songs = TagDb.tracks.filter { it.id.startsWith(root) }.map { Song(it.id, it.path, it.lengthMs) }
        if (songs.isEmpty()) return
        val folder = CardFolder(ctx, tree)
        val before = folder.read(FILE)
        val merged = merge(songs, TagDb.records(), parse(before.orEmpty()))
        if (merged.toBody.isNotEmpty()) {
            TagDb.adopt(ctx, merged.toBody)
            EventLog.log("stats", "restored ${merged.toBody.size} songs from the card")
        }
        val text = format(merged.toCard)
        if (text != before) folder.write(FILE, text, "text/tab-separated-values")
    }

    // ---- 形（テストできる部分） ----

    fun merge(songs: List<Song>, body: Map<String, Stats>, card: List<Saved>): Merged {
        val byPath = card.associateBy { it.path }
        val toBody = songs.filter { it.id !in body }
            .mapNotNull { s -> byPath[s.path]?.takeIf { it.lengthMs == s.lengthMs }?.let { s.id to it.stats } }.toMap()
        val known = songs.mapNotNull { s -> (body[s.id] ?: toBody[s.id])?.let { Saved(s.path, s.lengthMs, it) } }
        val written = known.mapTo(HashSet()) { it.path }
        return Merged(toBody, (known + card.filter { it.path !in written }).sortedBy { it.path })
    }

    fun format(all: List<Saved>): String = buildString {
        append(HEADER).append('\n')
        all.forEach { s ->
            val st = s.stats
            append(listOf(s.path, s.lengthMs, st.playcount, st.rating, st.playtime, st.lastplayed).joinToString("\t")).append('\n')
        }
    }

    /** 読めない行（見出し・途中で切れた行）は飛ばす */
    fun parse(text: String): List<Saved> = text.lineSequence().mapNotNull { line ->
        val f = line.split('\t')
        val n = f.drop(1).mapNotNull(String::toLongOrNull)
        if (f.size != FIELDS || n.size != FIELDS - 1) null
        else Saved(f[0], n[0], Stats(n[1].toInt(), n[2].toInt(), n[3], n[4]))
    }.toList()
}
