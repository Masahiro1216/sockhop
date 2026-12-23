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
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import llm.slop.sockhop.BuildConfig
import llm.slop.sockhop.ui.Doc
import llm.slop.sockhop.wheel.Catalog
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.WheelLibrary
import llm.slop.sockhop.wheel.tagger.AlbumCandidate
import llm.slop.sockhop.wheel.tagger.AlbumMatcher
import llm.slop.sockhop.wheel.tagger.Net
import java.io.IOException

/**
 * Settings → Get Song Info の流れ（ホイールだけで操作する）:
 * フォルダを選ぶ → Wi-Fi の確認 → 調べる（MENU で中止）→ 候補が近ければアルバムを選ぶ
 * → Cover Art Archive にジャケットがなければ Wikipedia の候補から選ぶ → 変更の一覧（行ごとに ON/OFF）
 * → Write Changes → 書く → 結果。Settings → Rename a Song は、フォルダ → 曲 → キーボードで新しい曲名 → 書く。
 * Settings → Undo Last Change は、直前の1回（取得でも名前の変更でも）を、確かめてから元に戻す。
 * 画面の形（題・行・お知らせ）だけを出し、描くのは WheelActivity
 */
class SongInfoFlow(
    private val ctx: Context,
    private val tree: Uri,
    private val scope: CoroutineScope,
    /** 曲を書き換える前に呼ぶ（そのフォルダ [dirId] の曲を鳴らしていたら止める） */
    private val beforeWrite: (dirId: String) -> Unit,
    /** ファイルを書き換えたら呼ぶ（一覧を読み直す） */
    private val changed: () -> Unit,
    private val begin: Begin = Begin(),
) {
    enum class Mode { GET, RENAME, UNDO }

    /**
     * どこから始めるか。[dir] は長押しのメニューから来たとき、そのフォルダ（アルバム）で始める（MENU で戻ると画面を閉じる）。
     * [song] はその曲の名前の入力で始める（[dir] はその曲のフォルダ）
     */
    class Begin(val mode: Mode = Mode.GET, val dir: Doc? = null, val song: Doc? = null)

    private val mode = begin.mode
    private val dir = begin.dir
    private val song = begin.song

    class Row(val label: String, val trailing: String = "", val sub: String? = null)

    /** ジャケットの候補1つ（説明と、画面に出す絵） */
    class Cover(val found: Lookup.CoverFound, val image: ImageBitmap)

    private sealed interface Step
    private class Folders(val dirs: List<Pair<Doc, String>>) : Step
    private class Busy(val text: String) : Step
    private class Choose(val dir: Doc, val scan: Lookup.Scan) : Step
    private class PickCover(val dir: Doc, val plan: Lookup.Plan, val covers: List<Cover>) : Step
    private class Changes(val dir: Doc, val plan: Lookup.Plan, val on: BooleanArray) : Step
    private class Message(val text: String, val title: String = "Get Song Info") : Step
    private class ConfirmUndo(val album: String) : Step
    private class Songs(val dir: Doc, val songs: List<Pair<Lookup.Song, String>>) : Step
    private class Edit(val dir: Doc, val song: Lookup.Song, val current: String) : Step

    private val renaming = mode == Mode.RENAME
    private val name = if (renaming) RENAME else GET
    private var step: Step by mutableStateOf(
        when {
            mode == Mode.UNDO -> undoStart()
            dir != null -> Busy("")
            else -> Folders(folders())
        }
    )
    private var progress by mutableStateOf("")
    var selected by mutableIntStateOf(0)
        private set
    private var job: Job? = null

    val title: String get() = when (val s = step) {
        is Folders -> "Choose an Album Folder"
        is Busy -> name
        is Choose -> "Which Album?"
        is PickCover -> s.plan.release.title
        is Changes -> s.plan.release.title
        is Message -> s.title
        is ConfirmUndo -> UNDO
        is Songs -> s.dir.name
        is Edit -> "New Name"
    }

    /** 名前を入力する画面なら、入力欄に最初に入れておく今の曲名。ほかの画面では null */
    val editing: String? get() = (step as? Edit)?.current

    /** ジャケットを選ぶ画面なら、その候補（[selected] が候補の数なら「付けない」）。ほかの画面では null */
    val covers: List<Cover>? get() = (step as? PickCover)?.covers

    /** 行のない画面では、真ん中に出す文 */
    val message: String? get() = when (val s = step) {
        is Busy -> s.text + (if (progress.isNotEmpty()) "\n\n$progress" else "") +
            (if (canRunInBackground) "\n\nMENU: do other things\n(it keeps going)\nCenter: stop" else "")
        is Message -> s.text
        else -> null
    }

    val rows: List<Row> get() = when (val s = step) {
        is Folders -> s.dirs.map { (d, path) -> Row(d.name, "›", path) }
        is Choose -> s.scan.candidates.map { c ->
            Row(c.title, "${c.trackCount} songs", listOfNotNull(c.year?.toString(), c.country, "${c.matchedFiles} matched").joinToString(" · "))
        }
        is PickCover -> s.covers.map { Row(it.found.about) } + Row("No Cover")
        is Changes -> listOf(Row("Write Changes", "${s.on.count { it }} songs")) + s.plan.proposals.mapIndexed { i, p ->
            val t = p.track
            val new = if (t == null) "not found" else "%02d %s".format(t.number, t.title)
            val marks = (if (s.plan.cover != null && s.on[i]) "  ▣" else "") + (if (s.plan.lyrics[i] != null && s.on[i]) "  ♪" else "")
            Row(s.plan.songs[i].doc.name, if (s.on[i]) "✓" else "–", "→ $new$marks")
        }
        is ConfirmUndo -> listOf(Row("Undo", "", s.album), Row("Cancel"))
        is Songs -> s.songs.map { (song, title) -> Row(title, "›", song.doc.name) }
        else -> emptyList()
    }

    /**
     * 調べている途中（書いている途中ではない）。MENU で画面を離れても、裏で続けられる（音楽を選んだり、ほかの画面を
     * 見たりしながら待てる）。続きは下の帯から開く
     */
    val canRunInBackground: Boolean get() = mode == Mode.GET && step is Busy && !writing && job?.isActive == true

    /** 裏で続けているときに、下の帯に出す一行 */
    val status: String get() = when (val s = step) {
        is Busy -> "${s.text} $progress".trim()
        is Message -> "Song info finished · tap to see"
        else -> "Song info is ready · tap to see"
    }

    /** 画面の行をタップした: その行を選ぶ（続けて select を呼ぶ） */
    fun tap(i: Int) { if (i in rows.indices) selected = i }

    fun scroll(dir: Int): Boolean {
        val n = rows.size
        if (n == 0) return false
        val next = (selected + dir).coerceIn(0, n - 1)
        if (next == selected) return false
        selected = next
        return true
    }

    fun select() {
        when (val s = step) {
            is Folders -> s.dirs.getOrNull(selected)?.let { start(it.first) }
            is Choose -> s.scan.candidates.getOrNull(selected)?.let { makePlan(s.dir, s.scan, it) }
            is PickCover -> useCover(s)
            is Changes -> writeOrToggle(s)
            is ConfirmUndo -> if (selected == 0) undo(s.album) else done = true
            is Songs -> s.songs.getOrNull(selected)?.let { (song, title) -> go(Edit(s.dir, song, title)) }
            is Busy -> if (canRunInBackground) stop()
            else -> Unit
        }
    }

    /** 選んだジャケットを付けて（「No Cover」なら付けずに）、変更の一覧へ */
    private fun useCover(s: PickCover) {
        val cover = s.covers.getOrNull(selected)
        showChanges(s.dir, if (cover == null) s.plan else s.plan.withCover(cover.found.jpeg))
    }

    private fun writeOrToggle(s: Changes) = if (selected == 0) write(s) else toggle(s, selected - 1)

    /** 調べるのをやめる（真ん中）。長押しのメニューから来たときは画面を閉じる */
    private fun stop() {
        job?.cancel()
        EventLog.log("songinfo", "stopped")
        if (dir != null) done = true else go(Folders(folders()))
    }

    /** 名前の入力を終えた。[text] が null（やめた）・空・今と同じなら、曲の一覧へ戻る */
    fun submit(text: String?) {
        val s = step as? Edit ?: return
        val title = text?.trim().orEmpty()
        if (title.isEmpty() || title == s.current) { back(s.dir); return }
        beforeWrite(s.dir.id)
        writing = true
        go(Busy("Renaming…"))
        job = scope.launch {
            failSafe {
                val r = Rename(ctx, tree).apply(s.dir.id, s.song, title)
                EventLog.log("songinfo", "renamed ${s.song.doc.name} -> ${r.fileName}")
                changed()
                go(Message("Renamed to\n$title", "Done"))
            }
            writing = false
        }
    }

    /** 変更の一覧で、1曲の ON/OFF を切り替える（見つからなかった曲は ON にできない） */
    private fun toggle(s: Changes, i: Int) {
        if (s.plan.proposals.getOrNull(i)?.track == null) return
        s.on[i] = !s.on[i]
        step = Changes(s.dir, s.plan, s.on)
    }

    /** MENU。調べている途中なら止めて1つ前へ。false なら画面を閉じる */
    fun menu(): Boolean {
        if (job?.isActive == true && step is Busy && !writing) {
            job?.cancel()
            go(Folders(folders()))
            return true
        }
        if (writing) return true // 書いている途中は閉じない（終わるまで待つ）
        // メニューから来たときは、選ぶ画面に戻らずに閉じる
        if (dir != null) return when (val s = step) {
            is Edit -> if (song == null) { openSongs(s.dir); true } else false
            else -> false
        }
        return when (val s = step) {
            is Choose, is PickCover, is Changes, is Songs -> { go(Folders(folders())); true }
            is Edit -> { openSongs(s.dir); true }
            else -> false
        }
    }

    /** これが true になったら、画面を閉じてよい */
    var done by mutableStateOf(false)
        private set
    private var writing = false

    private fun go(s: Step) { step = s; selected = 0; progress = "" }

    /** 曲が直接入っているフォルダ（アルバム）の一覧。下に「どこにあるか」を出す */
    private fun folders(): List<Pair<Doc, String>> {
        val idx = WheelLibrary.index ?: return emptyList()
        val rootId = llm.slop.sockhop.ui.MusicTree.rootId(tree)
        val names = HashMap<String, Doc>()
        idx.dirs.values.flatten().filter { it.isDir }.forEach { names[it.id] = it }
        return idx.dirs.filter { (_, children) -> children.any { it.isTrack } }.mapNotNull { (id, _) ->
            val doc = names[id] ?: return@mapNotNull null
            val parent = id.substringBeforeLast('/', "").takeIf { it.length > rootId.length }?.substringAfterLast('/').orEmpty()
            doc to parent
        }.sortedWith(compareBy({ it.second.lowercase() }, { it.first.name.lowercase() }))
    }

    private fun online(): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun start(dir: Doc) {
        if (renaming) { openSongs(dir); return }
        when {
            BuildConfig.ACOUSTID_KEY.isEmpty() -> { go(Message("This player was built without\nthe AcoustID key.\n\nAsk a parent.")); return }
            !online() -> { go(Message("Connect to the home Wi-Fi first,\nthen try again.")); return }
        }
        EventLog.log("songinfo", "scan ${dir.name}")
        go(Busy("Listening to the songs…"))
        job = scope.launch {
            failSafe {
                val lookup = Lookup(ctx, tree)
                val songs = lookup.songs(dir)
                val scan = lookup.scan(songs) { d, n -> progress = "$d / $n songs" }
                EventLog.log("songinfo", "scan ${dir.name}: ${songs.size} songs, ${scan.unreadable} unreadable, ${scan.candidates.size} albums")
                when {
                    scan.candidates.isEmpty() -> go(Message("Couldn't find this album.\n\nThe songs may be too rare,\nor the files can't be read."))
                    AlbumMatcher.needsChoice(scan.candidates) -> go(Choose(dir, scan))
                    else -> makePlan(dir, scan, scan.candidates.first())
                }
            }
        }
    }

    /** 名前の入力をやめた: 曲の一覧へ。曲のメニューから来たときは画面を閉じる */
    private fun back(d: Doc) { if (song != null) done = true else openSongs(d) }

    /** 名前を変える曲を選ぶ一覧。曲名はライブラリのもの（タグがなければファイル名） */
    private fun openSongs(dir: Doc) {
        job = scope.launch {
            failSafe {
                val titles = Catalog.rows(null).associateBy({ it.id }, { it.label })
                val songs = Lookup(ctx, tree).songs(dir).map { it to (titles[it.doc.id] ?: it.doc.name.substringBeforeLast('.')) }
                go(Songs(dir, songs))
            }
        }
    }

    private fun makePlan(dir: Doc, scan: Lookup.Scan, album: AlbumCandidate) {
        go(Busy("Getting the album…"))
        job = scope.launch {
            failSafe {
                val names = SafeRewrite(ctx, tree).names(dir.id)
                val plan = Lookup(ctx, tree).plan(scan, album, names) { d, n ->
                    if (step is Busy) step = Busy("Getting the lyrics…")
                    progress = "$d / $n songs"
                }
                if (plan == null) { go(Message("Couldn't get this album.\nTry again later.")); return@failSafe }
                EventLog.log("songinfo", "plan ${plan.release.title} (${plan.release.id}) cover=${plan.cover != null}" +
                    " lyrics=${plan.lyrics.count { it != null }}")
                val covers = if (plan.cover == null) findCovers(plan) else emptyList()
                if (covers.isEmpty()) showChanges(dir, plan) else go(PickCover(dir, plan, covers))
            }
        }
    }

    private fun showChanges(dir: Doc, plan: Lookup.Plan) =
        go(Changes(dir, plan, BooleanArray(plan.proposals.size) { plan.proposals[it].enabled }))

    /** ジャケットの候補。取れなくても曲名などは書けるように、失敗は「候補なし」にする（止める合図だけは通す） */
    private suspend fun findCovers(plan: Lookup.Plan): List<Cover> {
        go(Busy("Looking for a cover…"))
        return runCatching {
            val found = Lookup(ctx, tree).covers(plan.release)
            withContext(Dispatchers.Default) {
                found.mapNotNull { f -> BitmapFactory.decodeByteArray(f.jpeg, 0, f.jpeg.size)?.let { Cover(f, it.asImageBitmap()) } }
            }
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            EventLog.log("songinfo", "cover: ${e.message}")
            emptyList()
        }.also { EventLog.log("songinfo", "cover: ${it.size} candidates") }
    }

    private fun write(s: Changes) {
        val on = s.on.indices.filter { s.on[it] }.toSet()
        if (on.isEmpty()) return
        beforeWrite(s.dir.id)
        writing = true
        go(Busy("Writing…"))
        job = scope.launch {
            failSafe {
                val r = Retag(ctx, tree).write(s.dir.id, s.plan, on) { d, n -> progress = "$d / $n" }
                EventLog.log("songinfo", "wrote ${r.written}, skipped ${r.skipped}, lyrics ${r.lyrics} (${s.plan.release.title})")
                changed()
                go(Message("Updated ${r.written} ${songs(r.written)}." +
                    (if (r.lyrics > 0) "\nAdded lyrics for ${r.lyrics}." else "") +
                    (if (r.skipped > 0) "\n${r.skipped} left as they were." else ""), "Done"))
            }
            writing = false
        }
    }

    private fun undoStart(): Step =
        SafeRewrite(ctx, tree).undoTitle()?.let { ConfirmUndo(it) } ?: Message("Nothing to undo.", UNDO)

    private fun undo(album: String) {
        beforeWrite("")
        writing = true
        go(Busy("Undoing…"))
        job = scope.launch {
            failSafe {
                val n = SafeRewrite(ctx, tree).undo { d, t -> progress = "$d / $t" }
                EventLog.log("songinfo", "undo $album: $n files")
                changed()
                go(Message("Put back $n ${songs(n)}.", "Done"))
            }
            writing = false
        }
    }

    private suspend fun failSafe(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Net.Failed) {
            EventLog.log("songinfo", "network: ${e.message}")
            go(Message(title = name, text =
                if (e.code == 503) "The music database is busy.\nTry again later."
                else "Couldn't reach the music database.\nCheck the Wi-Fi and try again."
            ))
        } catch (e: IOException) {
            EventLog.log("songinfo", "failed: $e")
            // 書き込みの途中なら、退避から元に戻す
            runCatching { SafeRewrite(ctx, tree).recover() }
            go(Message("Something went wrong.\nNothing was changed.", name))
        }
    }

    private fun songs(n: Int) = if (n == 1) "song" else "songs"

    init {
        val d = dir
        if (mode != Mode.UNDO && d != null) {
            val s = song
            when {
                renaming && s != null -> {
                    val title = Catalog.rows(null).firstOrNull { it.id == s.id }?.label ?: s.name.substringBeforeLast('.')
                    go(Edit(d, Lookup.Song(s, llm.slop.sockhop.ui.MusicTree.docUri(tree, s.id)), title))
                }
                else -> start(d)
            }
        }
    }

    companion object {
        const val GET = "Get Song Info"
        const val RENAME = "Rename a Song"
        const val UNDO = "Undo Last Change"
    }
}
