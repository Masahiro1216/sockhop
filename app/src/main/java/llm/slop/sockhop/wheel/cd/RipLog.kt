// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

/**
 * 1曲の取り込みの結果。
 * - ACCURATE: AccurateRip に同じ値が載っていた（ビット単位で正しい）
 * - SECURE: 2回（または3回）読んで同じだった
 * - SUSPICIOUS: 読むたびに違うところがあった・読めないところがあった
 */
data class RipResult(
    val number: Int,
    val title: String,
    val file: String,
    val startLba: Int,
    val endLba: Int,
    val crcTest: Long,
    val crcCopy: Long?,
    val arV1: Long,
    val arV2: Long,
    /** AccurateRip で同じだった人数（載っていなければ 0） */
    val arConfidence: Int,
    val suspicious: Int,
    val unreadable: Int,
    val verdict: Verdict,
) {
    enum class Verdict { ACCURATE, SECURE, SUSPICIOUS }

    companion object {
        /**
         * 結果を決める: 読めないところ・読むたびに違うところがあればあやしい。AccurateRip に載っていれば正しい。
         * それ以外は、2回の読みが同じだったか、3回の多数決で全部決まった（確か）
         */
        fun verdict(arConfidence: Int, suspicious: Int, unreadable: Int): Verdict = when {
            unreadable > 0 || suspicious > 0 -> Verdict.SUSPICIOUS
            arConfidence > 0 -> Verdict.ACCURATE
            else -> Verdict.SECURE
        }
    }
}

/** 取り込みの記録（XLD・EAC のログのように）。アルバムのフォルダに「アルバム名.log」で置く */
object RipLog {
    /** ログに書く、取り込みの前提 */
    data class Setup(
        val app: String,
        val date: String,
        val artist: String,
        val album: String,
        val drive: String,
        val offset: Int,
        val offsetFrom: String,
        val discId: String?,
        val arFile: String,
        val arFound: Boolean,
    )

    fun text(s: Setup, results: List<RipResult>): String = buildString {
        line("${s.app} CD import log")
        line("Date: ${s.date}")
        line()
        line("Album: ${s.artist} / ${s.album}")
        line("Drive: ${s.drive.ifEmpty { "(unknown)" }}")
        line("Read offset correction: ${signed(s.offset)} samples (${s.offsetFrom})")
        line("Read mode: Test & Copy (reread when AccurateRip has no match), FLAC verified by decoding")
        line("MusicBrainz disc ID: ${s.discId ?: "(none)"}")
        line("AccurateRip: ${s.arFile} (${if (s.arFound) "in database" else "not in database"})")
        line()
        results.forEach { track(it) }
        line("Summary: ${results.count { it.verdict == RipResult.Verdict.ACCURATE }} accurate, " +
            "${results.count { it.verdict == RipResult.Verdict.SECURE }} secure, " +
            "${results.count { it.verdict == RipResult.Verdict.SUSPICIOUS }} suspicious, of ${results.size} tracks")
    }

    private fun StringBuilder.track(r: RipResult) {
        line("Track %02d  %s".format(r.number, r.file))
        line("  Title: ${r.title}")
        line("  Range: ${time(r.startLba)} - ${time(r.endLba)} (sectors ${r.startLba} - ${r.endLba - 1})")
        line("  CRC32 test: ${hex(r.crcTest)}  copy: ${r.crcCopy?.let(::hex) ?: "(skipped, AccurateRip matched)"}")
        val ar = if (r.arConfidence > 0) "match (confidence ${r.arConfidence})" else "no match"
        line("  AccurateRip v1: ${hex(r.arV1)}  v2: ${hex(r.arV2)}  -> $ar")
        if (r.suspicious > 0) line("  Sectors that differed on every read: ${r.suspicious}")
        if (r.unreadable > 0) line("  Unreadable sectors (filled with silence): ${r.unreadable}")
        line("  Result: ${r.verdict.name.lowercase().replaceFirstChar { it.uppercase() }}")
        line()
    }

    private fun StringBuilder.line(s: String = "") { append(s).append("\r\n") }

    /** セクターの位置を「分:秒.フレーム」に */
    fun time(lba: Int): String {
        val s = lba / Toc.SECTORS_PER_SECOND
        return "%02d:%02d.%02d".format(s / 60, s % 60, lba % Toc.SECTORS_PER_SECOND)
    }
    fun hex(v: Long) = "%08X".format(v)
    private fun signed(v: Int) = if (v > 0) "+$v" else v.toString()
}
