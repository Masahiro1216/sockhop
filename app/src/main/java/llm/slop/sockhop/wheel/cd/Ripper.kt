// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import llm.slop.sockhop.wheel.EventLog
import llm.slop.sockhop.wheel.tag.Retag
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * CD の曲を順に取り込む: 読む（読めなければ読み直す）→ FLAC にする → 読み戻して元と同じか確かめる →
 * タグとジャケットを書く（[Retag.stamp]）→ カードに置く
 */
class Ripper(private val ctx: Context, private val drive: Mmc) {
    private val work = File(ctx.cacheDir, "cd").apply { mkdirs() }
    private var errors = 0

    suspend fun run(album: CdAlbum) {
        val files = try { CdFiles(ctx) } catch (e: IOException) { Cd.state = CdState.Failed(e.message ?: "No music folder"); return }
        val total = album.toc.audioTracks.sumOf { album.toc.sectors(it).toLong() }.coerceAtLeast(1)
        var doneSectors = 0L
        var dir: String? = null
        EventLog.log("cd", "import ${album.release.artist} / ${album.release.title}: ${album.tracks.size} songs")
        try {
            dir = files.albumDir(album)
            album.toc.audioTracks.forEachIndexed { i, t ->
                val out = File(work, "track.flac")
                rip(album.toc, t, out) { sectors ->
                    Cd.state = CdState.Importing(album, i, ((doneSectors + sectors).toFloat() / total).coerceIn(0f, 1f))
                }
                doneSectors += album.toc.sectors(t)
                Retag.stamp(out, album.release, album.tracks[i], album.cover)
                files.put(dir, album.fileName(album.tracks[i]), out)
                out.delete()
            }
            EventLog.log("cd", "imported ${album.tracks.size} songs, $errors unreadable sectors")
            Cd.finished(CdState.Done(album, album.tracks.size, errors))
        } catch (e: CancellationException) {
            dir?.let { runCatching { files.cleanParts(it) } }
            Cd.state = CdState.Ready(album, files.exists(album))
            throw e
        } catch (e: IOException) {
            EventLog.log("cd", "import failed: ${e.message}")
            dir?.let { runCatching { files.cleanParts(it) } }
            Cd.state = CdState.Failed("Import stopped: ${e.message}")
        }
    }

    /** 1曲を読んで FLAC にし、元と同じか確かめる */
    private suspend fun rip(toc: Toc, t: TocTrack, out: File, progress: (Long) -> Unit) {
        val end = toc.end(t)
        val sectors = end - t.lba
        val enc = FlacEncoder(out, sectors.toLong() * Toc.SECTOR_BYTES / FlacEncoder.BYTES_PER_FRAME)
        val md5 = MessageDigest.getInstance("MD5")
        var ok = false
        try {
            var lba = t.lba
            while (lba < end) {
                coroutineContext.ensureActive()
                val n = minOf(READ_SECTORS, end - lba)
                val pcm = read(lba, n)
                md5.update(pcm)
                enc.write(pcm)
                lba += n
                progress((lba - t.lba).toLong())
            }
            enc.finish()
            ok = true
        } finally {
            if (!ok) enc.abort()
        }
        val back = FlacCheck.decode(out) ?: throw IOException("can't read back track ${t.number}")
        if (!back.first.contentEquals(md5.digest()) || back.second != sectors.toLong() * Toc.SECTOR_BYTES) {
            throw IOException("track ${t.number} doesn't match the CD")
        }
    }

    /** [n] セクターを読む。失敗したら読み直し、それでもだめなら1セクターずつ。読めないセクターは無音にして数える */
    private fun read(lba: Int, n: Int): ByteArray {
        repeat(RETRIES) { runCatching { return drive.readCd(lba, n) } }
        val out = ByteArray(n * Toc.SECTOR_BYTES)
        for (k in 0 until n) {
            val one = readOne(lba + k)
            if (one == null) errors++ else one.copyInto(out, k * Toc.SECTOR_BYTES)
        }
        if (errors > 0) EventLog.log("cd", "unreadable sectors so far: $errors (at $lba)")
        return out
    }

    private fun readOne(lba: Int): ByteArray? {
        repeat(RETRIES) { runCatching { return drive.readCd(lba, 1) } }
        return null
    }

    companion object {
        /** 1回に読むセクター数（約 0.35 秒分） */
        private const val READ_SECTORS = 26
        private const val RETRIES = 3
    }
}
