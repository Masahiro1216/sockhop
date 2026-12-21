// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Handler
import android.os.Looper
import android.view.OrientationEventListener

/**
 * 画面の向きを本体の傾きで決める（Settings → Landscape が Off でないとき）。
 * Android に任せると傾けたとたんに回って忙しいので、同じ向きに [SETTLE_MS] 落ち着いてから回す（iPhone くらい）。
 * 向きの間（斜め）では今の向きのまま。寝かせている（傾きが分からない）ときも回さない
 */
object Tilt {
    /** 同じ向きにこれだけ続いたら回す（ミリ秒） */
    const val SETTLE_MS = 700L

    private const val PORTRAIT_MAX = 35
    private const val PORTRAIT_MIN = 325
    private val RIGHT = 55..125 // 上が右に来た
    private val LEFT = 235..305 // 上が左に来た

    /** 傾き（度。[OrientationEventListener] の値）から、向けたい向き。決めないなら null */
    fun target(deg: Int): Int? = when {
        deg < 0 -> null
        deg <= PORTRAIT_MAX || deg >= PORTRAIT_MIN -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        deg in RIGHT -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
        deg in LEFT -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        else -> null
    }
}

/** 傾きを見て、落ち着いたら [activity] の向きを変える。[stop] で止める */
class TiltWatcher(private val activity: Activity) : OrientationEventListener(activity) {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Int? = null
    private val turn = Runnable {
        pending?.let { if (activity.requestedOrientation != it) activity.requestedOrientation = it }
    }

    override fun onOrientationChanged(deg: Int) {
        val t = Tilt.target(deg) ?: return
        if (t == pending) return
        pending = t
        handler.removeCallbacks(turn)
        if (t != activity.requestedOrientation) handler.postDelayed(turn, Tilt.SETTLE_MS)
    }

    fun stop() {
        disable()
        handler.removeCallbacks(turn)
    }
}
