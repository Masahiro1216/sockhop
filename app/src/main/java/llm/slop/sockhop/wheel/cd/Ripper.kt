// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.tag.LyricsFetch
import llm.slop.sockhop.wheel.tag.Retag
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.coroutineContext

/**
 * CD の曲を順に取り込む（XLD・EAC のような確かめ方で）:
 * 1. ドライブの読み取り位置のずれ（オフセット）を AccurateRip で見つけ、直して読む（ドライブごとに覚える）
 * 2. 1回読んで、AccurateRip に同じ値があれば正しい（Accurate）
 * 3. なければもう一度読んで比べる（Test & Copy）。違えば3回目を読み、セクターごとに多数決（あやしいところは数える）
 * 4. FLAC にして読み戻し、音が1バイトも違わないか確かめ、タグとジャケットを書いてカードに置く
 * 5. 取り込みの記録（ログ）をアルバムのフォルダに置く
 */
class Ripper(private val ctx: Context, private val drive: Mmc) {
    private val work = File(ctx.cacheDir, "cd").apply { mkdirs() }
    private var album: CdAlbum? = null
    private var doneSectors = 0L
    private var totalSectors = 1L
    /** カードに置き終わった曲の数 */
    private var saved = 0

    suspend fun run(album: CdAlbum) {
        this.album = album
        val files = try { CdFiles(ctx) } catch (e: IOException) { Cd.state = CdState.Failed(e.message ?: "No music folder"); return }
        totalSectors = album.toc.audioTracks.sumOf { album.toc.sectors(it).toLong() }.coerceAtLeast(1)
        var dir: String? = null
        EventLog.log("cd", "import ${album.release.artist} / ${album.release.title}: ${album.tracks.size} songs")
        try {
            show(0, 0, "Checking AccurateRip…")
            val (ids, ar) = CdLookup(ctx).accurateRip(album.toc)
            val (offset, offsetFrom) = offset(album, ar)
            EventLog.log("cd", "accuraterip ${if (ar.any { it.isNotEmpty() }) "found" else "not found"}, offset $offset ($offsetFrom)")
            val reader = TrackReader(drive, album.toc.leadout, offset)
            val d = files.albumDir(album).also { dir = it }
            val results = album.toc.audioTracks.mapIndexed { i, t -> track(album, reader, ar.getOrNull(i).orEmpty(), i, t, files, d) }
            lyrics(album, d)
            val setup = RipLog.Setup("WheelPlayer 3.0.0", LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                album.release.artist, album.release.title, drive.name, offset, offsetFrom, album.discId,
                ids.url.substringAfterLast('/'), ar.any { it.isNotEmpty() })
            val log = File(work, "import.log").apply { writeText(RipLog.text(setup, results)) }
            files.put(d, album.albumFolder + ".log", log)
            log.delete()
            EventLog.log("cd", "imported: " + results.groupingBy { it.verdict }.eachCount())
            Cd.finished(CdState.Done(album, results))
        } catch (e: CancellationException) {
            stopped(files, dir)
            Cd.state = CdState.Ready(album, files.exists(album))
            throw e
        } catch (e: IOException) {
            EventLog.log("cd", "import failed: ${e.message}")
            stopped(files, dir)
            Cd.state = CdState.Failed("Import stopped: ${e.message}")
        } finally {
            work.listFiles()?.forEach { it.delete() }
        }
    }

    /** 途中で止まった: 書きかけを消し、済んだ曲があれば一覧に出す */
    private fun stopped(files: CdFiles, dir: String?) {
        dir?.let { runCatching { files.cleanParts(it) } }
        if (saved > 0) Cd.songsAdded()
    }

    /**
     * 曲を書き終えたら、歌詞を取って横に置く（[LyricsFetch]）。MusicBrainz で分かった CD だけ（曲名がないと探せない）。
     * 取れなくても取り込みは成功のまま（記録に残すだけ）
     */
    private suspend fun lyrics(album: CdAlbum, dir: String) {
        if (!album.known) return
        val last = album.tracks.lastIndex.coerceAtLeast(0)
        show(last, 0, "Getting lyrics…")
        try {
            LyricsFetch(ctx).run(dir, album.release.title, album.tracks.map { LyricsFetch.Song(album.fileName(it), it) }) { k, n ->
                if (k < n) show(last, 0, "Getting lyrics… ${k + 1} of $n")
            }
        } catch (e: IOException) {
            EventLog.log("cd", "lyrics failed: ${e.message}")
        }
    }

    /** オフセット: 覚えていればそれ。なければ AccurateRip に載っている曲を、前後に余分に読んで探す */
    private suspend fun offset(album: CdAlbum, ar: List<List<AccurateRip.Entry>>): Pair<Int, String> {
        DriveOffsets.get(ctx, drive.name)?.let { return it to "remembered for this drive" }
        val audio = album.toc.audioTracks
        // 短い曲で探す（読む量とメモリが少ない）。最初と最後の曲は数えない範囲があるので、ほかにあればそちらを
        val k = audio.indices.filter { ar.getOrNull(it).orEmpty().isNotEmpty() }
            .sortedWith(compareBy({ it == 0 || it == audio.lastIndex }, { album.toc.sectors(audio[it]) })).firstOrNull()
            ?: return 0 to "unknown: this disc isn't in AccurateRip"
        coroutineContext.ensureActive()
        show(0, 0, "Finding the drive's read offset…")
        val t = audio[k]
        val words = TrackReader(drive, album.toc.leadout, 0).words(t.lba, album.toc.end(t), MAX_OFFSET)
        val found = AccurateRip.findOffset(words, MAX_OFFSET, words.size - 2 * MAX_OFFSET, k == 0, k == audio.lastIndex,
            ar[k].map { it.crc }.toSet())
            ?: return 0 to "not found: AccurateRip has no match for this pressing"
        DriveOffsets.put(ctx, drive.name, found)
        return found to "found with AccurateRip"
    }

    /** 1曲 */
    private suspend fun track(album: CdAlbum, reader: TrackReader, entries: List<AccurateRip.Entry>, i: Int, t: TocTrack,
                              files: CdFiles, dir: String): RipResult {
        val end = album.toc.end(t)
        val audio = album.toc.audioTracks
        val crc = AccurateRip.Crc((end - t.lba).toLong() * TrackReader.SPS, i == 0, i == audio.lastIndex)
        val reads = reads(reader, t, end, i, crc, entries)
        coroutineContext.ensureActive()
        // 読んでいる間に入れ替えられていたら、この曲は置かない
        if (!album.toc.isStillIn(drive::toc)) throw IOException(TrackReader.DISC_GONE)
        show(i, 0, "Saving…")
        val out = File(work, "track.flac")
        encode(reads.chosen, out)
        val name = album.fileName(album.tracks[i])
        Retag.stamp(out, album.release, album.tracks[i], album.cover)
        files.put(dir, name, out)
        saved++
        out.delete()
        doneSectors += end - t.lba
        return RipResult(t.number, album.tracks[i].title, name, t.lba, end, reads.test, reads.copy, crc.v1, crc.v2, reads.confidence,
            reads.suspicious, reads.unreadable, RipResult.verdict(reads.confidence, reads.suspicious, reads.unreadable))
    }

    private class Reads(val chosen: File, val test: Long, val copy: Long?, val confidence: Int, val suspicious: Int, val unreadable: Int)

    /** 読む: 1回目で AccurateRip に合えば終わり。合わなければ2回目、違えば3回目と多数決 */
    private suspend fun reads(reader: TrackReader, t: TocTrack, end: Int, i: Int, crc: AccurateRip.Crc, entries: List<AccurateRip.Entry>): Reads {
        val p1 = File(work, "read1.pcm")
        val first = pass(reader, t, end, i, p1, "Reading…", crc::update)
        val confidence = maxOf(AccurateRip.confidence(entries, crc.v1), AccurateRip.confidence(entries, crc.v2))
        if (confidence > 0) return Reads(p1, first.crc32, null, confidence, 0, first.unreadable)
        val p2 = File(work, "read2.pcm")
        val second = pass(reader, t, end, i, p2, "Checking (second read)…")
        if (second.crc32 == first.crc32) return Reads(p1, first.crc32, second.crc32, 0, 0, maxOf(first.unreadable, second.unreadable))
        val p3 = File(work, "read3.pcm")
        val third = pass(reader, t, end, i, p3, "Rereading (third read)…")
        val merged = File(work, "merged.pcm")
        val suspicious = TrackReader.majority(p1, p2, p3, merged)
        EventLog.log("cd", "track ${t.number}: reads differed, $suspicious sectors differed every time")
        return Reads(merged, first.crc32, second.crc32, 0, suspicious, maxOf(first.unreadable, second.unreadable, third.unreadable))
    }

    private suspend fun pass(reader: TrackReader, t: TocTrack, end: Int, i: Int, out: File, phase: String,
                             listen: (ByteArray) -> Unit = {}): TrackReader.Pass {
        coroutineContext.ensureActive()
        flushCache(t)
        show(i, 0, phase)
        val job = coroutineContext
        return reader.pass(t.lba, end, out, listen) { read ->
            job.ensureActive() // 「Stop Importing」ですぐ止まるように
            if (read % PROGRESS_EVERY == 0) show(i, read.toLong(), phase)
        }
    }

    /** ドライブの読み置き（キャッシュ）を追い出す: 離れたところを少し読む（2回目が1回目の残りを返さないように） */
    private fun flushCache(t: TocTrack) {
        val toc = album?.toc ?: return
        val far = if (t.lba > toc.leadout / 2) 0 else toc.leadout - FLUSH_SECTORS
        runCatching { drive.read(far.coerceAtLeast(0), FLUSH_SECTORS) }
    }

    /** CD の音のファイルを FLAC にし、読み戻して元と同じか確かめる */
    private fun encode(pcm: File, out: File) {
        val md5 = MessageDigest.getInstance("MD5")
        val enc = FlacEncoder(out, pcm.length() / FlacEncoder.BYTES_PER_FRAME)
        var ok = false
        try {
            pcm.inputStream().buffered().use { input ->
                val buf = ByteArray(BUFFER)
                var n = input.read(buf)
                while (n > 0) {
                    md5.update(buf, 0, n)
                    enc.write(buf, n)
                    n = input.read(buf)
                }
            }
            enc.finish()
            ok = true
        } finally {
            if (!ok) enc.abort()
        }
        val back = FlacCheck.decode(out) ?: throw IOException("can't read back ${out.name}")
        if (!back.first.contentEquals(md5.digest()) || back.second != pcm.length()) throw IOException("FLAC doesn't match what was read")
    }

    private fun show(i: Int, read: Long, phase: String) {
        val a = album ?: return
        Cd.state = CdState.Importing(a, i, ((doneSectors + read).toFloat() / totalSectors).coerceIn(0f, 1f), phase)
    }

    companion object {
        /** オフセットを探す幅（サンプル。ほとんどのドライブは ±1500 に収まる） */
        private const val MAX_OFFSET = 2940
        private const val FLUSH_SECTORS = 64
        private const val PROGRESS_EVERY = 260
        private const val BUFFER = 64 * 1024
    }
}
