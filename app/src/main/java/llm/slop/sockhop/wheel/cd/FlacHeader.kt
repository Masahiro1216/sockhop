// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel.cd

/**
 * FLAC ファイルの頭（「fLaC」と STREAMINFO）。Android の FLAC 書き出し部品（MediaCodec）は、
 * 最初に頭を出すが、曲の長さ（サンプル数）と MD5 は書き終わるまで分からないので 0 のまま。
 * CD は目次で長さが先に分かり、MD5 は読んだ音から自分で出せるので、ここで書き入れる
 * （長さが 0 だと、プレーヤーが曲の長さを出せず、早送りもしにくい）
 */
object FlacHeader {
    const val STREAMINFO_BYTES = 34
    /** 「fLaC」＋ブロックの頭（4）＋STREAMINFO */
    const val FILE_HEADER_BYTES = 4 + 4 + STREAMINFO_BYTES
    private val MAGIC = byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte())
    private const val LAST_BLOCK = 0x80
    private const val DEFAULT_BLOCK = 4608

    /** 書き出し部品が出した頭（「fLaC」から、または STREAMINFO だけ）から STREAMINFO を取り出す。なければ null */
    fun streamInfoOf(csd: ByteArray?): ByteArray? = when {
        csd == null -> null
        csd.size >= FILE_HEADER_BYTES && csd.copyOfRange(0, 4).contentEquals(MAGIC) -> csd.copyOfRange(8, FILE_HEADER_BYTES)
        csd.size == STREAMINFO_BYTES -> csd.copyOf()
        else -> null
    }

    /** 頭が取れなかったときの STREAMINFO（ブロックの大きさは書き出し部品の決まった値） */
    fun defaultStreamInfo(rate: Int, channels: Int, bits: Int): ByteArray = ByteArray(STREAMINFO_BYTES).also {
        put16(it, 0, DEFAULT_BLOCK)
        put16(it, 2, DEFAULT_BLOCK)
        it[10] = (rate shr 12).toByte()
        it[11] = (rate shr 4).toByte()
        it[12] = ((rate and 0xF) shl 4 or ((channels - 1) shl 1) or ((bits - 1) shr 4)).toByte()
        it[13] = (((bits - 1) and 0xF) shl 4).toByte()
    }

    /** STREAMINFO に、サンプル数（1チャンネル分の数）と MD5 を書き入れる */
    fun patch(info: ByteArray, totalSamples: Long, md5: ByteArray): ByteArray = info.copyOf().also {
        it[13] = ((it[13].toInt() and 0xF0) or ((totalSamples shr 32).toInt() and 0x0F)).toByte()
        it[14] = (totalSamples shr 24).toByte()
        it[15] = (totalSamples shr 16).toByte()
        it[16] = (totalSamples shr 8).toByte()
        it[17] = totalSamples.toByte()
        md5.copyInto(it, 18, 0, 16)
    }

    /** ファイルの頭: 「fLaC」と、最後のブロックとしての STREAMINFO（タグとジャケットはあとで TagLib が足す） */
    fun fileHeader(info: ByteArray): ByteArray =
        MAGIC + byteArrayOf(LAST_BLOCK.toByte(), 0, 0, STREAMINFO_BYTES.toByte()) + info

    fun totalSamples(info: ByteArray): Long =
        ((info[13].toLong() and 0x0F) shl 32) or ((info[14].toLong() and 0xFF) shl 24) or ((info[15].toLong() and 0xFF) shl 16) or
            ((info[16].toLong() and 0xFF) shl 8) or (info[17].toLong() and 0xFF)

    fun sampleRate(info: ByteArray): Int =
        ((info[10].toInt() and 0xFF) shl 12) or ((info[11].toInt() and 0xFF) shl 4) or ((info[12].toInt() and 0xF0) shr 4)

    private fun put16(b: ByteArray, at: Int, v: Int) { b[at] = (v shr 8).toByte(); b[at + 1] = v.toByte() }
}
