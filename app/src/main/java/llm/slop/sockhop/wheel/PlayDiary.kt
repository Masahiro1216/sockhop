// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import llm.slop.sockhop.PlaylistFiles
import llm.slop.sockhop.ui.MusicTree
import llm.slop.sockhop.ui.db.TagDb
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 日ごとの聴いた回数（Play History のカレンダーに出す）。
 * 1回の数え方は曲ごとの回数（Rockbox の playcount）と同じで、そちらが1つ増えたときに、その日の分も1つ増やす。
 *
 * 年ごとのファイル `plays-2026.csv`（1行に `2026-12-18,12`）にして、消さずに持ち続ける。
 * その日に聴いた曲目は `songs-2026.tsv`（日付・回数・カードの中の場所・曲名・アーティスト）。曲名も残すので、
 * あとで名前を変えた・消した曲も記録には残る（鳴らせないだけ）。
 * 置き場は2つ: 本体の中（`files/plays/`）と、カードの `Music/.wheelplayer/`。
 * アプリを入れ直しても、端末を替えても、カードから戻せる（読むときは2つを合わせ、同じ日は多い方）。
 * `.` で始まるフォルダなので、Folders や曲の読み込みには出ない。
 */
object PlayDiary {
    private const val DIR = "plays"
    const val CARD_DIR = ".wheelplayer"
    private const val HEADER = "date,plays"
    private const val PLAYS = "plays-"
    private const val SONGS = "songs-"
    private const val LEVELS = 4

    private val days = ConcurrentHashMap<LocalDate, Int>()
    /** その日の曲目（カードの中の場所 → 曲と回数）。日ごとに丸ごと差し替える */
    private val songs = ConcurrentHashMap<LocalDate, Map<String, SongPlay>>()
    /** 読み書きは1本の糸で順に（数える・読む・書くが重ならないように） */
    private val io by lazy { Executors.newSingleThreadExecutor() }
    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var loaded = false

    /** 数が変わったら1つ増える（画面の描き直し用） */
    var revision by mutableIntStateOf(0)
        private set

    fun plays(day: LocalDate): Int = days[day] ?: 0
    fun total(year: Int): Int = days.entries.sumOf { if (it.key.year == year) it.value else 0 }
    fun month(year: Int, month: Int): Int = days.entries.sumOf { if (it.key.year == year && it.key.monthValue == month) it.value else 0 }
    /** 記録のある一番古い日（なければ null） */
    fun first(): LocalDate? = days.keys.minOrNull()
    /** その年で一番多い日の回数（色の濃さの目安） */
    fun best(year: Int): Int = days.entries.maxOfOrNull { if (it.key.year == year) it.value else 0 } ?: 0

    /** その日の曲目（多く聴いた順） */
    fun songsOn(day: LocalDate): List<SongPlay> = SongLog.ordered(songs[day].orEmpty())

    /** 1曲聴いた（再生の部品の糸から呼ばれる。ファイルの読み書きは裏で） */
    fun count(ctx: Context, id: String, day: LocalDate = LocalDate.now()) {
        val app = ctx.applicationContext
        val path = PlaylistFiles.pathOf(id)
        val track = TagDb.track(id)
        val title = track?.title?.trim()?.ifEmpty { null } ?: path.substringAfterLast('/').substringBeforeLast('.')
        val artist = track?.artist?.trim().orEmpty()
        io.execute {
            ensureLoaded(app)
            days.merge(day, 1, Int::plus)
            songs[day] = SongLog.add(songs[day].orEmpty(), path, title, artist)
            changed()
            save(app, day.year)
        }
    }

    /** 画面を開いたとき: まだなら本体とカードから読む */
    fun load(ctx: Context) {
        val app = ctx.applicationContext
        io.execute { ensureLoaded(app) }
    }

    private fun changed() = main.post { revision++ }

    private fun ensureLoaded(ctx: Context) {
        if (loaded) return
        val all = texts(ctx, PLAYS).map(::parse).fold(emptyMap<LocalDate, Int>(), ::merge)
        val titles = texts(ctx, SONGS).map(SongLog::parse).fold(emptyMap<LocalDate, Map<String, SongPlay>>(), SongLog::merge)
        days.putAll(all)
        songs.putAll(titles)
        loaded = true
        // カードにしかなかった年（入れ直したあと）は本体にも書く。本体にしかなかった年はカードにも
        (all.keys + titles.keys).map { it.year }.toSet().forEach { save(ctx, it) }
        changed()
    }

    /** 本体の中とカードの、[prefix] で始まる年ごとのファイルの中身 */
    private fun texts(ctx: Context, prefix: String): List<String> {
        val mine = File(ctx.filesDir, DIR).listFiles { f -> isYearFile(f.name, prefix) }
            ?.mapNotNull { runCatching { it.readText() }.getOrNull() } ?: emptyList()
        return mine + runCatching { readCard(ctx, prefix) }.getOrDefault(emptyList())
    }

    private fun save(ctx: Context, year: Int) {
        write(ctx, fileName(year), format(days, year), "text/csv")
        write(ctx, SongLog.fileName(year), SongLog.format(songs, year), "text/tab-separated-values")
    }

    private fun write(ctx: Context, name: String, text: String, mime: String) {
        runCatching {
            val dir = File(ctx.filesDir, DIR).apply { mkdirs() }
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(text)
            tmp.renameTo(File(dir, name))
        }.onFailure { android.util.Log.w("PlayDiary", "save $name failed", it) }
        runCatching { writeCard(ctx, name, text, mime) }.onFailure { android.util.Log.w("PlayDiary", "card $name failed", it) }
    }

    // ---- カード（SAF） ----

    private fun cardDir(ctx: Context, tree: Uri, create: Boolean): String? {
        val id = MusicTree.rootId(tree).trimEnd('/') + "/" + CARD_DIR
        if (exists(ctx, tree, id)) return id
        if (!create) return null
        return DocumentsContract.createDocument(ctx.contentResolver, MusicTree.docUri(tree, MusicTree.rootId(tree)),
            DocumentsContract.Document.MIME_TYPE_DIR, CARD_DIR)?.let { DocumentsContract.getDocumentId(it) }
    }

    private fun exists(ctx: Context, tree: Uri, id: String) = runCatching {
        ctx.contentResolver.query(MusicTree.docUri(tree, id), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null, null, null)?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    private fun readCard(ctx: Context, prefix: String): List<String> {
        val tree = WheelLibrary.tree(ctx) ?: return emptyList()
        val dir = cardDir(ctx, tree, create = false) ?: return emptyList()
        val files = mutableListOf<String>()
        ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null)?.use { c ->
            while (c.moveToNext()) if (isYearFile(c.getString(1).orEmpty(), prefix)) files += c.getString(0)
        }
        return files.mapNotNull { id ->
            ctx.contentResolver.openInputStream(MusicTree.docUri(tree, id))?.use { it.readBytes().toString(Charsets.UTF_8) }
        }
    }

    private fun isYearFile(name: String, prefix: String) = name.startsWith(prefix) && (name.endsWith(".csv") || name.endsWith(".tsv"))

    private fun writeCard(ctx: Context, name: String, text: String, mime: String) {
        val tree = WheelLibrary.tree(ctx) ?: return
        val dir = cardDir(ctx, tree, create = true) ?: return
        val id = "$dir/$name"
        val uri = if (exists(ctx, tree, id)) MusicTree.docUri(tree, id)
            else DocumentsContract.createDocument(ctx.contentResolver, MusicTree.docUri(tree, dir), mime, name) ?: return
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    // ---- 形（テストできる部分） ----

    fun fileName(year: Int) = "$PLAYS$year.csv"

    /** `2026-12-18,12` の行を読む。読めない行は飛ばす */
    fun parse(text: String): Map<LocalDate, Int> = text.lineSequence().mapNotNull { line ->
        val parts = line.trim().split(',')
        val day = parts.getOrNull(0)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val n = parts.getOrNull(1)?.trim()?.toIntOrNull()
        if (day != null && n != null && n > 0) day to n else null
    }.toMap()

    /** その年の分を、日付の順に */
    fun format(days: Map<LocalDate, Int>, year: Int): String = buildString {
        append(HEADER).append('\n')
        days.entries.filter { it.key.year == year && it.value > 0 }.sortedBy { it.key }
            .forEach { append(it.key).append(',').append(it.value).append('\n') }
    }

    /** 本体とカードを合わせる。同じ日は多い方（同じ記録が2か所にあるので、足すと倍になる） */
    fun merge(a: Map<LocalDate, Int>, b: Map<LocalDate, Int>): Map<LocalDate, Int> =
        (a.keys + b.keys).associateWith { maxOf(a[it] ?: 0, b[it] ?: 0) }

    /** 色の濃さ 0（聴いていない）〜 4（その年で一番多い日の近く） */
    fun level(n: Int, best: Int): Int = when {
        n <= 0 -> 0
        best <= 0 -> 1
        else -> ((n * LEVELS + best - 1) / best).coerceIn(1, LEVELS)
    }

    /** 曲の長押しメニューに出す回数 */
    fun timesLabel(n: Int) = when (n) {
        0 -> "Not played yet"
        1 -> "Played once"
        else -> "Played $n times"
    }
}

/** その日に聴いた1曲: カードの中の場所（`/Music/…`）、聴いたときの曲名とアーティスト、その日の回数 */
data class SongPlay(val path: String, val title: String, val artist: String, val count: Int)

/** その日の曲目のファイル（`songs-2026.tsv`）の形 */
object SongLog {
    private const val HEADER = "date\tplays\tpath\ttitle\tartist"
    private const val FIELDS = 5

    fun fileName(year: Int) = "songs-$year.tsv"

    /** 1曲足す。曲名とアーティストは新しい方にする */
    fun add(day: Map<String, SongPlay>, path: String, title: String, artist: String): Map<String, SongPlay> =
        day + (path to SongPlay(path, title, artist, (day[path]?.count ?: 0) + 1))

    /** 多く聴いた順、同じなら曲名の順 */
    fun ordered(day: Map<String, SongPlay>): List<SongPlay> =
        day.values.sortedWith(compareByDescending<SongPlay> { it.count }.thenBy(NaturalOrder) { it.title })

    fun format(days: Map<LocalDate, Map<String, SongPlay>>, year: Int): String = buildString {
        append(HEADER).append('\n')
        days.entries.filter { it.key.year == year }.sortedBy { it.key }.forEach { (day, list) ->
            list.values.filter { it.count > 0 }.sortedBy { it.path }.forEach {
                append(day).append('\t').append(it.count).append('\t').append(clean(it.path)).append('\t')
                    .append(clean(it.title)).append('\t').append(clean(it.artist)).append('\n')
            }
        }
    }

    /** 読めない行は飛ばす */
    fun parse(text: String): Map<LocalDate, Map<String, SongPlay>> {
        val out = mutableMapOf<LocalDate, MutableMap<String, SongPlay>>()
        text.lineSequence().map { it.trimEnd('\r').split('\t') }.filter { it.size >= FIELDS }.forEach { f ->
            val day = runCatching { LocalDate.parse(f[0]) }.getOrNull()
            val n = f[1].toIntOrNull()?.takeIf { it > 0 && f[2].isNotEmpty() }
            if (day != null && n != null) out.getOrPut(day) { mutableMapOf() }[f[2]] = SongPlay(f[2], f[3], f[4], n)
        }
        return out
    }

    /** 本体とカードを合わせる。同じ日の同じ曲は多い方 */
    fun merge(a: Map<LocalDate, Map<String, SongPlay>>, b: Map<LocalDate, Map<String, SongPlay>>): Map<LocalDate, Map<String, SongPlay>> =
        (a.keys + b.keys).associateWith { day ->
            val x = a[day].orEmpty()
            val y = b[day].orEmpty()
            (x.keys + y.keys).associateWith { p -> listOfNotNull(x[p], y[p]).maxBy { it.count } }
        }

    private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')
}
