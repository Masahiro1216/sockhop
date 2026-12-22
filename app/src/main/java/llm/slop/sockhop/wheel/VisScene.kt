// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/*
 * ビジュアライザーの、どの模様にも共通のもの: 音の様子（[SceneState]）、色、背景、光の玉。
 */

internal const val MOTES = 28
internal const val WAVE_POINTS = 256

internal fun hsv(h: Float, s: Float, v: Float, a: Float = 1f) =
    Color.hsv(((h % 360f) + 360f) % 360f, s, v, a.coerceIn(0f, 1f))

/** 鳴っている音（[pcm] の頭から）を、[out] の点数に間引いて -1〜1 にする。足りなければ 0 */
internal fun waveOf(pcm: ShortArray, count: Int, out: FloatArray) {
    if (count < out.size) { out.fill(0f); return }
    val step = count / out.size
    for (i in out.indices) out[i] = pcm[i * step] / 32768f
}

/** ぼやけた光の玉（高い音で少し増え、ゆっくり漂って消える） */
internal class Mote(val x: Float, var y: Float, val r: Float, val vy: Float, var life: Float)

/** 1フレームごとに書き換える音の様子 */
internal class SceneState {
    var t = 0f
    /** 波が流れる量。音が大きいほど少し早く進む */
    var flow = 0f
    var bass = 0f
    var mid = 0f
    var high = 0f
    var slowBass = 0f
    var kick = 0f
    var hue = 215f
    val levels = FloatArray(16)
    /** いま鳴っている音の波形（-1〜1、[WAVE_POINTS] 点。止まっていれば 0） */
    val wave = FloatArray(WAVE_POINTS)
    val motes = ArrayList<Mote>()
    val rnd = java.util.Random()

    fun step(dt: Long, target: FloatArray) {
        val sec = dt / 1000f
        t += sec
        for (i in levels.indices) levels[i] = Spectrum.fall(levels[i], target[i], dt)
        val e = Visualizer.energies(levels)
        bass = Visualizer.follow(bass, e[0], dt, 90f)
        mid = Visualizer.follow(mid, e[1], dt, 220f)
        high = Visualizer.follow(high, e[2], dt, 120f)
        slowBass = Visualizer.follow(slowBass, e[0], dt, 900f)
        kick = maxOf(Visualizer.kick(e[0], slowBass), kick - dt / 500f)
        flow += sec * (0.45f + 0.9f * mid + 0.4f * bass)
        // 色はとてもゆっくり変わる（数分で一回り）
        hue = (hue + sec * 1.5f) % 360f
        motes.forEach { it.y -= it.vy * sec; it.life -= sec / 9f }
        motes.removeAll { it.life <= 0f || it.y < -0.1f }
        val born = (0.8f + 2.5f * high * high) * sec
        if (motes.size < MOTES && rnd.nextFloat() < born) {
            motes.add(Mote(rnd.nextFloat(), 0.2f + rnd.nextFloat() * 0.8f, 0.015f + rnd.nextFloat() * 0.045f,
                0.004f + rnd.nextFloat() * 0.012f, 1f))
        }
    }
}

/** 背景: 上と下は暗く、真ん中の少し下が明るい。斜めに淡い光が差す */
internal fun DrawScope.drawBackground(st: SceneState) {
    drawRect(Brush.verticalGradient(
        0f to hsv(st.hue + 8f, 0.70f, 0.08f),
        0.55f to hsv(st.hue, 0.62f, 0.30f + 0.05f * st.bass),
        1f to hsv(st.hue - 10f, 0.75f, 0.10f),
    ))
    val sheen = Color.White.copy(alpha = 0.035f + 0.05f * st.bass + 0.05f * st.kick)
    drawRect(Brush.linearGradient(listOf(Color.Transparent, sheen, Color.Transparent),
        Offset(0f, size.height * 0.15f), Offset(size.width, size.height * 0.85f)), blendMode = BlendMode.Plus)
}

/** ぼやけた光の玉。奥の玉は小さく暗く、手前の玉は大きく淡い */
internal fun DrawScope.drawMotes(st: SceneState, far: Boolean) {
    for ((n, m) in st.motes.withIndex()) {
        if ((n % 2 == 0) != far) continue
        val fade = (m.life * 4f).coerceAtMost(1f) * ((1f - m.life) * 6f).coerceAtMost(1f)
        val r = size.minDimension * m.r * (if (far) 0.6f else 1.4f)
        val c = Offset(m.x * size.width, m.y * size.height)
        val a = fade * (if (far) 0.30f else 0.14f) * (0.7f + 0.6f * st.high)
        drawCircle(Brush.radialGradient(listOf(hsv(st.hue + 25f, 0.25f, 1f, a), Color.Transparent), c, r), r, c,
            blendMode = BlendMode.Plus)
    }
}
