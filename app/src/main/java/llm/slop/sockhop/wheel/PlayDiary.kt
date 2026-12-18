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
import llm.slop.sockhop.ui.MusicTree
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * 日ごとの聴いた回数（Play History のカレンダーに出す）。
 * 1回の数え方は曲ごとの回数（Rockbox の playcount）と同じで、そちらが1つ増えたときに、その日の分も1つ増やす。
 *
 * 年ごとのファイル `plays-2026.csv`（1行に `2026-12-18,12`）にして、消さずに持ち続ける。
 * 置き場は2つ: 本体の中（`files/plays/`）と、カードの `Music/.wheelplayer/`。
 * アプリを入れ直しても、端末を替えても、カードから戻せる（読むときは2つを合わせ、同じ日は多い方）。
 * `.` で始まるフォルダなので、Folders や曲の読み込みには出ない。
 */
object PlayDiary {
    private const val DIR = "plays"
    const val CARD_DIR = ".wheelplayer"
    private const val HEADER = "date,plays"
    private const val LEVELS = 4

    private val days = ConcurrentHashMap<LocalDate, Int>()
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

    /** 1曲聴いた（再生の部品の糸から呼ばれる。ファイルの読み書きは裏で） */
    fun count(ctx: Context, day: LocalDate = LocalDate.now()) {
        val app = ctx.applicationContext
        io.execute {
            ensureLoaded(app)
            days.merge(day, 1, Int::plus)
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
        val mine = File(ctx.filesDir, DIR).listFiles { f -> isYearFile(f.name) }
            ?.map { runCatching { parse(it.readText()) }.getOrDefault(emptyMap()) } ?: emptyList()
        val card = runCatching { readCard(ctx) }.getOrDefault(emptyList())
        val all = (mine + card).fold(emptyMap<LocalDate, Int>(), ::merge)
        days.putAll(all)
        loaded = true
        // カードにしかなかった年（入れ直したあと）は本体にも書く。本体にしかなかった年はカードにも
        all.keys.map { it.year }.toSet().forEach { save(ctx, it) }
        changed()
    }

    private fun save(ctx: Context, year: Int) {
        val text = format(days, year)
        val name = fileName(year)
        runCatching {
            val dir = File(ctx.filesDir, DIR).apply { mkdirs() }
            val tmp = File(dir, "$name.tmp")
            tmp.writeText(text)
            tmp.renameTo(File(dir, name))
        }.onFailure { android.util.Log.w("PlayDiary", "save $name failed", it) }
        runCatching { writeCard(ctx, name, text) }.onFailure { android.util.Log.w("PlayDiary", "card $name failed", it) }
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

    private fun readCard(ctx: Context): List<Map<LocalDate, Int>> {
        val tree = WheelLibrary.tree(ctx) ?: return emptyList()
        val dir = cardDir(ctx, tree, create = false) ?: return emptyList()
        val files = mutableListOf<String>()
        ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir),
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null)?.use { c ->
            while (c.moveToNext()) if (isYearFile(c.getString(1).orEmpty())) files += c.getString(0)
        }
        return files.mapNotNull { id ->
            ctx.contentResolver.openInputStream(MusicTree.docUri(tree, id))?.use { parse(it.readBytes().toString(Charsets.UTF_8)) }
        }
    }

    private fun isYearFile(name: String) = name.startsWith("plays-") && name.endsWith(".csv")

    private fun writeCard(ctx: Context, name: String, text: String) {
        val tree = WheelLibrary.tree(ctx) ?: return
        val dir = cardDir(ctx, tree, create = true) ?: return
        val id = "$dir/$name"
        val uri = if (exists(ctx, tree, id)) MusicTree.docUri(tree, id)
            else DocumentsContract.createDocument(ctx.contentResolver, MusicTree.docUri(tree, dir), "text/csv", name) ?: return
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    // ---- 形（テストできる部分） ----

    fun fileName(year: Int) = "plays-$year.csv"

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
