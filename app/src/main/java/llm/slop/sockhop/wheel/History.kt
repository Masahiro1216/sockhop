// SPDX-License-Identifier: GPL-2.0-or-later
package llm.slop.sockhop.wheel

import androidx.compose.ui.graphics.Color
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Play History のカレンダーの並べ方（画面の文字は英語） */
object History {
    const val DAYS = 7L
    const val MAX_STEP = 7
    const val LABEL_DP = 44
    /** 週は日曜に始まり土曜で終わる（日本のカレンダーと同じ） */
    val WEEKDAYS = listOf("S", "M", "T", "W", "T", "F", "S")
    private val DAY = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
    private val SHORT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    private val ALPHAS = floatArrayOf(0.3f, 0.55f, 0.8f, 1f)
    private const val EMPTY_ALPHA = 0.14f

    /** カレンダーの始まり: 記録のある一番古い年（なければ今年）の1月1日 */
    fun start(first: LocalDate? = PlayDiary.first(), today: LocalDate = LocalDate.now()): LocalDate =
        LocalDate.of(minOf(first?.year ?: today.year, today.year), 1, 1)

    /** [d] の週の始まり（日曜） */
    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))

    /** [firstWeek] の週を0として、[d] が何週目か */
    fun weekIndex(firstWeek: LocalDate, d: LocalDate): Int = ChronoUnit.WEEKS.between(firstWeek, weekStart(d)).toInt()

    /** 回して動く: [start] から [today] の間で */
    fun step(from: LocalDate, days: Int, start: LocalDate, today: LocalDate): LocalDate {
        val to = from.plusDays(days.toLong())
        return when {
            to.isBefore(start) -> start
            to.isAfter(today) -> today
            else -> to
        }
    }

    /** 週の左の見出し: その週に1日があれば月の名前（1月は年） */
    fun weekLabel(weekStart: LocalDate): String {
        val first = (0L until DAYS).map { weekStart.plusDays(it) }.firstOrNull { it.dayOfMonth == 1 } ?: return ""
        return if (first.monthValue == 1) first.year.toString() else first.month.getDisplayName(TextStyle.SHORT, Locale.US)
    }

    fun dayLabel(d: LocalDate): String = DAY.format(d)
    /** その日の曲目の題 */
    fun shortDay(d: LocalDate): String = SHORT.format(d)

    /** その日の曲目の、1曲の回数 */
    fun timesShort(n: Int) = if (n == 1) "1 time" else "$n times"
    fun monthLabel(d: LocalDate): String = d.month.getDisplayName(TextStyle.SHORT, Locale.US)

    fun playsLabel(n: Int) = when (n) {
        0 -> "No plays"
        1 -> "1 play"
        else -> "%,d plays".format(Locale.US, n)
    }

    /** 濃さ 0〜4 の色: 0 は薄い灰色、1〜4 はテーマの色を濃く */
    fun color(level: Int, accent: Color, empty: Color): Color =
        if (level <= 0) empty.copy(alpha = EMPTY_ALPHA) else accent.copy(alpha = ALPHAS[(level - 1).coerceIn(0, ALPHAS.size - 1)])
}
