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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * ホイールを隠したとき（Settings → Click Wheel が Off）の、ホイールの代わり。
 * 行の選択・決定・テーマ・歌詞・音量は画面のタップでできるので、ここはホイールでしかできなかったものだけ:
 * MENU（1つ上に戻る。5秒押し続けると管理役）、前の曲、次の曲。再生・一時停止は下の帯のボタン。
 */
@Composable
fun TouchBar(onMenu: () -> Unit, onMenuHold: () -> Unit, onPrev: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(BAR_HEIGHT.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BarKey("‹  MENU", Modifier.weight(1.4f), onMenu, onMenuHold)
        BarKey("◀◀", Modifier.weight(1f), onPrev)
        BarKey("▶▶", Modifier.weight(1f), onNext)
    }
}

/** 帯のボタン。[onHold] があれば、[MENU_HOLD_MS] 押し続けたらそれ（離しても [onTap] はしない） */
@Composable
private fun BarKey(label: String, modifier: Modifier, onTap: () -> Unit, onHold: (() -> Unit)? = null) {
    val theme = ThemeStore.current
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    Box(
        modifier.fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(theme.wheel)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    // 長押しがあれば、5秒押し続けたら長押し、その前に離したらタップ。
                    // 指がずれて取り消されたら何もしない
                    val h = hold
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
        Text(label, color = theme.wheelLabel, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 6.dp))
    }
}

private const val BAR_HEIGHT = 58

/**
 * 右へなぞったら、1つ上に戻る（iPhone の戻るのように）。右へ十分に動き、横の動きが縦より大きいときだけ
 * （一覧を縦になぞるのと区別する）。横になぞる部品がある画面（再生中の音量のバー・名前の入力）では、
 * 左端で触り始めたときだけ（[anywhere] が false）。
 */
object EdgeSwipe {
    /** 端から何 dp までで触り始めたら数えるか */
    const val EDGE_DP = 32f

    /** 何 dp 右へ動いたら戻るか */
    const val DISTANCE_DP = 64f

    fun isBack(startX: Float, dx: Float, dy: Float, density: Float, anywhere: Boolean = false): Boolean =
        (anywhere || startX <= EDGE_DP * density) && dx >= DISTANCE_DP * density && abs(dy) < dx
}

/**
 * [EdgeSwipe] を見張る。下の画面より先に見て（Initial）、戻ると決めたときだけ指の動きを横取りする
 * （横取りすると、なぞった行のタップにもならない）。それまでは何も取らないので、タップはそのまま届く。
 * [enabled] が false（ロック中・一番上）なら見ない。
 */
fun Modifier.edgeSwipeBack(enabled: () -> Boolean, anywhere: () -> Boolean, onBack: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val any = anywhere()
        if (!enabled() || (!any && down.position.x > EdgeSwipe.EDGE_DP * density)) return@awaitEachGesture
        var fired = false
        var pressed = true
        while (pressed) {
            val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            pressed = c != null && c.pressed
            if (c != null && pressed) {
                val d = c.position - down.position
                if (!fired && EdgeSwipe.isBack(down.position.x, d.x, d.y, density, any)) { fired = true; onBack() }
                if (fired) c.consume()
            }
        }
    }
}

