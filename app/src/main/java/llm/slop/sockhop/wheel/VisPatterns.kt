// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * ビジュアライザーの模様の1つ。音の様子（[SceneState]）を見て描く。
 * 動きのための自分の値を持ってよい（出している間だけ生きる。切り替えると作り直す）
 */
internal interface VisPattern {
    /** 1フレーム進める（[dt] ミリ秒） */
    fun step(st: SceneState, dt: Long) = Unit

    fun DrawScope.draw(st: SceneState)
}

/** 選べる模様。並びは切り替える順。[label] は切り替えたときに少しだけ出す名前 */
internal enum class VisKind(val label: String, val make: () -> VisPattern) {
    RIBBONS("Ribbons", ::Ribbons),
    WAVES("Waves", ::Waves),
    STARS("Stars", ::Stars),
    RIPPLES("Ripples", ::Ripples),
    BARS("Bars", ::Bars),
    LINE("Line", ::Line),
}

private const val SHEETS = 2
private const val THREADS = 24
private const val STEPS = 64

/** 光の布: 細い線を束ねた帯が、ねじれながら流れる（最初からあった模様） */
private class Ribbons : VisPattern {
    private val sheets = Array(SHEETS) { Sheet() }

    override fun DrawScope.draw(st: SceneState) {
        drawBackground(st)
        drawMotes(st, far = true)
        for (i in SHEETS - 1 downTo 0) drawSheet(st, i, sheets[i])
        drawMotes(st, far = false)
    }
}

/** 布の帯の、横の位置ごとの真ん中の高さと幅（毎フレーム使い回す） */
private class Sheet {
    val mid = FloatArray(STEPS + 1)
    val half = FloatArray(STEPS + 1)
}

/**
 * 光の布: 細い線をたくさん並べた、ねじれながら流れる薄い帯。
 * 帯の幅は横に進むと符号が変わり、そこでくるっと裏返る。中音で大きく波打ち、低音で太る。太鼓の一打で明るくなる。
 */
private fun DrawScope.drawSheet(st: SceneState, i: Int, sh: Sheet) {
    val w = size.width
    val h = size.height
    val far = i * 0.45f
    val base = h * (0.56f - 0.07f * i)
    val amp = h * (0.06f + 0.10f * st.mid + 0.03f * st.bass) * (1f - far * 0.4f)
    val width = h * (0.05f + 0.05f * st.bass + 0.03f * st.kick) * (1f - far * 0.3f)
    val f = st.flow * (1f - far * 0.3f) + i * 2.1f
    for (k in 0..STEPS) {
        val u = k.toFloat() / STEPS * 2f * PI.toFloat()
        sh.mid[k] = base + amp * (0.7f * sin(u * 0.9f + f) + 0.3f * sin(u * 1.9f - f * 0.7f + 1.3f))
        sh.half[k] = width * sin(u * 0.75f - f * 0.55f + i * 1.1f) + width * 0.15f
    }
    val glow = (0.55f + 0.35f * st.mid + 0.45f * st.kick) * (1f - far * 0.55f)
    // 帯の芯の淡いにじみ
    val core = Path()
    for (k in 0..STEPS) {
        val x = w * k / STEPS
        if (k == 0) core.moveTo(x, sh.mid[k]) else core.lineTo(x, sh.mid[k])
    }
    // 太さを変えて重ねると、縁がくっきりせずにぼやける
    for (layer in 1..4) {
        drawPath(core, hsv(st.hue + 20f, 0.35f, 1f, 0.018f * glow), style = Stroke(width = width * 0.5f * layer),
            blendMode = BlendMode.Plus)
    }
    val line = Stroke(width = 1.dp.toPx())
    for (n in 0 until THREADS) {
        val s = n.toFloat() / (THREADS - 1) * 2f - 1f
        val p = Path()
        for (k in 0..STEPS) {
            val x = w * k / STEPS
            val y = sh.mid[k] + s * sh.half[k]
            if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        // 縁の線は明るく、内側は淡く（布の端が光って見える）
        val edge = s * s
        val a = (0.05f + 0.20f * edge) * glow
        drawPath(p, hsv(st.hue + 30f * s, 0.18f, 1f, a), style = line, blendMode = BlendMode.Plus)
    }
}

/** 波の線の本数と、1本の点の数 */
private const val SWELL_LINES = 22
private const val SWELL_STEPS = 48

/**
 * 手前に向かってくる波: 遠くの水平線から、光の線が波打ちながら手前へ寄ってくる。
 * 奥は細く暗く、手前ほど太く大きく揺れる。低音で大きくうねり、太鼓の一打で明るくなる
 */
private class Waves : VisPattern {
    private val path = Path()

    override fun DrawScope.draw(st: SceneState) {
        drawBackground(st)
        val horizon = size.height * 0.36f
        drawCircle(Brush.radialGradient(listOf(hsv(st.hue + 20f, 0.3f, 1f, 0.10f + 0.08f * st.bass), Color.Transparent),
            Offset(size.width / 2, horizon), size.width * 0.7f), size.width * 0.7f, Offset(size.width / 2, horizon),
            blendMode = BlendMode.Plus)
        val phase = st.flow * 0.35f
        for (k in 0 until SWELL_LINES) {
            val d = ((k + phase) % SWELL_LINES) / SWELL_LINES
            if (d > 0.02f) drawSwellLine(st, d, horizon)
        }
    }

    /** 奥行き [d]（0 = 水平線、1 = 手前）の1本 */
    private fun DrawScope.drawSwellLine(st: SceneState, d: Float, horizon: Float) {
        val w = size.width
        val y0 = horizon + (size.height * 1.05f - horizon) * d * d
        val amp = size.height * (0.004f + 0.05f * d) * (0.5f + 1.2f * st.bass + 0.6f * st.kick)
        path.reset()
        for (k in 0..SWELL_STEPS) {
            val u = k.toFloat() / SWELL_STEPS
            val y = y0 + amp * (0.7f * sin(u * 2f * PI.toFloat() * 1.3f + st.t * 0.8f + d * 6f) +
                0.3f * sin(u * 2f * PI.toFloat() * 3.1f - st.t * 0.5f))
            if (k == 0) path.moveTo(0f, y) else path.lineTo(w * u, y)
        }
        val fade = (d * 3f).coerceAtMost(1f) * ((1f - d) * 4f).coerceAtMost(1f)
        val a = fade * (0.25f + 0.45f * st.mid + 0.3f * st.kick)
        drawPath(path, hsv(st.hue + 25f * d, 0.3f, 1f, a), style = Stroke(width = 1.dp.toPx() + 2.5.dp.toPx() * d),
            blendMode = BlendMode.Plus)
    }
}

private const val STAR_COUNT = 140

/** 星空: 星が奥から手前へ流れてくる。低音で少し速くなり、高い音で明るくなる */
private class Stars : VisPattern {
    private class Point(var x: Float, var y: Float, var z: Float)
    private val rnd = java.util.Random()
    private val points = Array(STAR_COUNT) { Point(0f, 0f, 0f).also { s -> reset(s); s.z = 0.05f + rnd.nextFloat() * 0.95f } }

    private fun reset(s: Point) {
        s.x = rnd.nextFloat() * 2f - 1f
        s.y = rnd.nextFloat() * 2f - 1f
        s.z = 1f
    }

    override fun step(st: SceneState, dt: Long) {
        val move = (0.06f + 0.30f * st.bass + 0.15f * st.kick) * dt / 1000f
        points.forEach { s ->
            s.z -= move
            if (s.z <= 0.03f) reset(s)
        }
    }

    private fun DrawScope.onScreen(p: Offset) = p.x in 0f..size.width && p.y in 0f..size.height

    override fun DrawScope.draw(st: SceneState) {
        drawRect(Brush.verticalGradient(listOf(hsv(st.hue, 0.6f, 0.04f), hsv(st.hue + 15f, 0.55f, 0.12f))))
        val cx = size.width / 2
        val cy = size.height / 2
        for (s in points) {
            val p = Offset(cx + s.x / s.z * cx, cy + s.y / s.z * cx)
            if (!onScreen(p)) continue
            val near = 1f - s.z
            val r = 0.6.dp.toPx() + 2.4.dp.toPx() * near * near
            drawCircle(hsv(st.hue + 30f, 0.15f, 1f, near * (0.5f + 0.5f * st.high)), r, p, blendMode = BlendMode.Plus)
        }
    }
}

/** 波紋の広がる秒数 */
private const val RING_LIFE = 4f

/** 水面の波紋: 太鼓の一打で、水面に輪が広がって消える */
private class Ripples : VisPattern {
    private class Ring(val x: Float, val y: Float, val power: Float, var age: Float = 0f)
    private val rings = ArrayList<Ring>()
    private val rnd = java.util.Random()
    private var wait = 0f

    override fun step(st: SceneState, dt: Long) {
        val sec = dt / 1000f
        rings.forEach { it.age += sec }
        rings.removeAll { it.age > RING_LIFE }
        wait -= sec
        // 一打ごとに1つ。静かな曲でもときどき1つ
        val quiet = rnd.nextFloat() < sec * (0.15f + 0.4f * st.mid)
        if (wait <= 0f && (st.kick > 0.35f || quiet)) {
            rings.add(Ring(0.15f + rnd.nextFloat() * 0.7f, 0.2f + rnd.nextFloat() * 0.6f, maxOf(st.kick, 0.3f)))
            wait = 0.35f
        }
    }

    override fun DrawScope.draw(st: SceneState) {
        drawBackground(st)
        for (ring in rings) {
            val k = ring.age / RING_LIFE
            val c = Offset(ring.x * size.width, ring.y * size.height)
            val r = size.minDimension * (0.04f + 0.5f * k)
            val a = (1f - k) * (1f - k) * (0.2f + 0.5f * ring.power)
            for (n in 0..2) {
                drawCircle(hsv(st.hue + 20f, 0.25f, 1f, a * (1f - n * 0.3f)), r * (1f - n * 0.18f), c,
                    style = Stroke(width = (2.5f - n * 0.6f).dp.toPx()), blendMode = BlendMode.Plus)
            }
        }
    }
}

/** ゆっくりのバー: 柔らかい光のバーが、ゆっくり上がり下がりする（下に淡い映り込み） */
private class Bars : VisPattern {
    private val slow = FloatArray(16)

    override fun step(st: SceneState, dt: Long) {
        for (i in slow.indices) slow[i] = Visualizer.follow(slow[i], st.levels.getOrElse(i) { 0f }, dt, 220f)
    }

    override fun DrawScope.draw(st: SceneState) {
        drawBackground(st)
        val n = slow.size
        val cell = size.width * 0.9f / n
        val left = size.width * 0.05f
        val base = size.height * 0.72f
        val bw = cell * 0.62f
        for (i in 0 until n) {
            val v = ((slow[i] - 0.3f) / 0.7f).coerceIn(0f, 1f)
            val bh = size.height * (0.01f + 0.45f * v)
            val x = left + i * cell + (cell - bw) / 2
            val c = hsv(st.hue + i * 5f, 0.4f, 1f, 0.75f)
            drawRoundRect(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.15f)), base - bh, base),
                Offset(x, base - bh), Size(bw, bh), CornerRadius(bw / 2), blendMode = BlendMode.Plus)
            drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = 0.12f), Color.Transparent), base, base + bh * 0.5f),
                Offset(x, base + 4.dp.toPx()), Size(bw, bh * 0.5f), CornerRadius(bw / 2), blendMode = BlendMode.Plus)
        }
    }
}

/** 波形の線: 鳴っている音の波形を、1本の光の線で（なめらかにならして） */
private class Line : VisPattern {
    private val smooth = FloatArray(WAVE_POINTS)
    private val path = Path()

    override fun step(st: SceneState, dt: Long) {
        for (i in smooth.indices) smooth[i] = Visualizer.follow(smooth[i], st.wave[i], dt, 70f)
    }

    override fun DrawScope.draw(st: SceneState) {
        drawBackground(st)
        path.reset()
        val mid = size.height * 0.5f
        for (i in smooth.indices) {
            val x = size.width * i / (smooth.size - 1)
            val y = mid + smooth[i] * size.height * 0.35f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val c = hsv(st.hue + 20f, 0.3f, 1f)
        drawPath(path, c.copy(alpha = 0.05f), style = Stroke(width = 12.dp.toPx()), blendMode = BlendMode.Plus)
        drawPath(path, c.copy(alpha = 0.12f), style = Stroke(width = 5.dp.toPx()), blendMode = BlendMode.Plus)
        drawPath(path, c.copy(alpha = 0.85f), style = Stroke(width = 1.5.dp.toPx()), blendMode = BlendMode.Plus)
    }
}

/** 新しい模様が、古い模様の上に溶けるように出てくる長さ */
private const val FADE_MS = 3_000f

/**
 * 模様の切り替え: 替えるとすぐには消さず、新しい模様を古い模様の上に [FADE_MS] かけて重ねていく。
 * 重ねている間は、どちらの模様も動かし続ける
 */
internal class PatternMixer(kind: VisKind) {
    var kind: VisKind = kind
        private set
    var current: VisPattern = kind.make()
        private set
    /** 消えていく古い模様（重ねていないときは null） */
    var previous: VisPattern? = null
        private set
    /** 新しい模様の濃さ（0〜1）。始まりと終わりはゆっくり */
    val mix: Float get() = progress * progress * (3f - 2f * progress)
    private var progress = 1f

    fun show(next: VisKind) {
        if (next == kind) return
        previous = current
        kind = next
        current = next.make()
        progress = 0f
    }

    fun step(st: SceneState, dt: Long) {
        previous?.step(st, dt)
        current.step(st, dt)
        if (previous != null) {
            progress = (progress + dt / FADE_MS).coerceAtMost(1f)
            if (progress >= 1f) previous = null
        }
    }
}

/** 鳴っている間、この長さごとに次の模様へ進む */
internal const val AUTO_TURN_MS = 60_000L

/** 鳴っている時間を数えて、[periodMs] ごとに「次へ」と言う。止まっている間は数えない。手で替えたら [reset] */
internal class AutoTurn(private val periodMs: Long = AUTO_TURN_MS) {
    private var played = 0L

    /** 次へ進むときだけ true */
    fun tick(dt: Long, playing: Boolean): Boolean {
        if (!playing) return false
        played += dt
        if (played < periodMs) return false
        played = 0L
        return true
    }

    fun reset() { played = 0L }
}
