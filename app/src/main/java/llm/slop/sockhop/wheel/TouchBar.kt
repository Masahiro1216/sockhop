// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * ホイールを隠したとき（Settings → Click Wheel が Off）の、ホイールの代わり。
 * 行の選択・決定・テーマ・歌詞・音量は画面のタップでできるので、ここはホイールでしかできなかったものだけ:
 * MENU（1つ上に戻る。5秒押し続けると管理役）、前の曲、次の曲。再生・一時停止は下の帯のボタン。
 */
@Composable
fun TouchBar(onMenu: () -> Unit, onMenuHold: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier,
             play: PlayKey? = null, onSeekHold: (dir: Int, heldMs: Long) -> Unit = { _, _ -> }) {
    Row(modifier.fillMaxWidth().height(BAR_HEIGHT.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val glass = play != null
        BarKey("‹  MENU", Modifier.weight(1.4f), onMenu, onMenuHold, glass)
        // ◀◀・▶▶ は長押しで巻き戻し・早送り（ホイールと同じ。離すまで）
        BarKey("◀◀", Modifier.weight(1f), onPrev, glass = glass, seek = { ms -> onSeekHold(-1, ms) })
        if (play != null) BarKey(if (play.playing) "❚❚" else "▶", Modifier.weight(1f), play.onTap, glass = true)
        BarKey("▶▶", Modifier.weight(1f), onNext, glass = glass, seek = { ms -> onSeekHold(1, ms) })
    }
}

/**
 * 全画面の再生画面の帯に足す、再生・一時停止のボタン（下の再生中の帯を出さないので）。
 * これを渡すと、帯はジャケットの色の上に乗る透けた見た目になる
 */
class PlayKey(val playing: Boolean, val onTap: () -> Unit)

/**
 * 帯のボタン。[onHold] があれば、[MENU_HOLD_MS] 押し続けたらそれ（離しても [onTap] はしない）。
 * [seek] があれば、[SEEK_HOLD_MS] 押し続けたら離すまで [SEEK_REPEAT_MS] ごとにそれ（押してからの時間を渡す）
 */
@Composable
private fun BarKey(label: String, modifier: Modifier, onTap: () -> Unit, onHold: (() -> Unit)? = null, glass: Boolean = false,
                   seek: ((Long) -> Unit)? = null) {
    val theme = ThemeStore.current
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val seekNow by rememberUpdatedState(seek)
    Box(
        modifier.fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(if (glass) GLASS else theme.wheel)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    // 長押しがあれば、5秒押し続けたら長押し、その前に離したらタップ。
                    // 指がずれて取り消されたら何もしない
                    val h = hold
                    val sk = seekNow
                    if (sk != null) {
                        holdToSeek(sk, onTap = tap)
                        return@detectTapGestures
                    }
                    val released = if (h == null) tryAwaitRelease() else withTimeoutOrNull(MENU_HOLD_MS) { tryAwaitRelease() }
                    when (released) {
                        null -> h?.invoke()
                        true -> tap()
                        false -> {}
                    }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (glass) Color.White else theme.wheelLabel, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp))
    }
}

/** 押してすぐ離したらタップ。[SEEK_HOLD_MS] 押し続けたら、離すまで繰り返し [seek] */
private suspend fun androidx.compose.foundation.gestures.PressGestureScope.holdToSeek(seek: (Long) -> Unit, onTap: () -> Unit) {
    when (withTimeoutOrNull(SEEK_HOLD_MS) { tryAwaitRelease() }) {
        true -> onTap()
        false -> {}
        null -> {
            val start = System.currentTimeMillis()
            kotlinx.coroutines.coroutineScope {
                val job = launch {
                    while (true) {
                        seek(System.currentTimeMillis() - start)
                        kotlinx.coroutines.delay(SEEK_REPEAT_MS)
                    }
                }
                tryAwaitRelease()
                job.cancel()
            }
        }
    }
}

private const val BAR_HEIGHT = 58
/** 透けたボタンの色（ジャケットの色の上） */
private val GLASS = Color.White.copy(alpha = 0.16f)

/**
 * 右へなぞったら、1つ上に戻る（iPhone の戻るのように）。右へ十分に動き、横の動きが縦より大きいときだけ
 * （一覧を縦になぞるのと区別する）。横になぞる部品がある画面（再生中の音量のバー・名前の入力）では、
 * 左端で触り始めたときだけ（[anywhere] が false）。
 */
object EdgeSwipe {
    /** 指を離したとき、画面の幅のどれだけ動かしていたら戻るか */
    const val COMMIT_FRACTION = 0.33f

    /** これより速く右へはらったら（dp/秒）、短くても戻る */
    const val FLING_DP_PER_S = 800f

    /** 離したときに戻るか（動かした量 [offset] と、指の横の速さ [velocity]。どちらも px） */
    fun commits(offset: Float, width: Float, velocity: Float, density: Float): Boolean =
        offset > 0f && (offset >= width * COMMIT_FRACTION || velocity >= FLING_DP_PER_S * density)

    /**
     * 指がここまで動いたとき、戻るなぞりか。true: 右へ動き出した。false: 縦・左へ動き出した
     * （一覧のスクロールなど、下の画面に任せる）。null: まだ決めない（[slop] 以内）
     */
    fun starts(dx: Float, dy: Float, slop: Float): Boolean? = when {
        abs(dy) > slop && abs(dy) >= abs(dx) -> false
        dx < -slop -> false
        dx > slop && dx > abs(dy) -> true
        else -> null
    }

    /**
     * 横になぞって使う部品の場所（画面全体の座標）。ここで触り始めたら戻らない（音量のバー・名前の入力）。
     * [noSwipeBack] が入れて、画面から消えたら外す
     */
    val zones = mutableStateMapOf<Any, Rect>()
}

/** この部品の上で触り始めた横のなぞりは、戻るにしない（[EdgeSwipe.zones]） */
@Composable
fun Modifier.noSwipeBack(): Modifier {
    val key = remember { Any() }
    DisposableEffect(key) { onDispose { EdgeSwipe.zones.remove(key) } }
    return onGloballyPositioned { EdgeSwipe.zones[key] = it.boundsInRoot() }
}

/**
 * 右へのなぞりを見張って、指について画面を動かす（[onDrag] に動いた分の px、[onEnd] に離したときの横の速さ px/秒）。
 * 下の画面より先に見て（Initial）、右へ動き出したと決めてからだけ指の動きを横取りする
 * （横取りすると、なぞった行のタップや一覧のスクロールにならない）。縦に動き出したら一覧のスクロールに任せる。
 * [enabled] が false（ロック中・一番上）なら見ない。[EdgeSwipe.zones] で触り始めたときも見ない
 */
@Composable
fun Modifier.swipeBack(enabled: () -> Boolean, onDrag: (Float) -> Unit, onEnd: (Float) -> Unit): Modifier {
    // この見張りの左上（画面全体の座標）。[EdgeSwipe.zones] と比べるため。描き直しても同じ入れ物を使う
    val origin = remember { arrayOf(Offset.Zero) }
    return onGloballyPositioned { origin[0] = it.positionInRoot() }
        .pointerInput(Unit) { watchSwipe(enabled, onDrag, onEnd) { origin[0] } }
}

private suspend fun PointerInputScope.watchSwipe(
    enabled: () -> Boolean, onDrag: (Float) -> Unit, onEnd: (Float) -> Unit, origin: () -> Offset,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!enabled() || EdgeSwipe.zones.values.any { it.contains(down.position + origin()) }) return@awaitEachGesture
        val slop = viewConfiguration.touchSlop
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var dragging = false
        var lastX = down.position.x
        var open = true
        while (open) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            if (c == null || !c.pressed) {
                if (dragging) {
                    c?.let { tracker.addPosition(it.uptimeMillis, it.position); it.consume() }
                    onEnd(if (c == null) 0f else tracker.calculateVelocity().x)
                }
                open = false
            } else {
                tracker.addPosition(c.uptimeMillis, c.position)
                val d = c.position - down.position
                if (!dragging) {
                    when (EdgeSwipe.starts(d.x, d.y, slop)) {
                        false -> return@awaitEachGesture
                        true -> { dragging = true; lastX = down.position.x + slop }
                        null -> Unit
                    }
                }
                if (dragging) {
                    onDrag(c.position.x - lastX)
                    lastX = c.position.x
                    c.consume()
                }
            }
        }
    }
}

