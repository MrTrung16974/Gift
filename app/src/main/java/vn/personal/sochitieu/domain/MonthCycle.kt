package vn.personal.sochitieu.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Một "tháng" chạy từ ngày nào đến ngày nào, để tháng khớp với ngày nhận lương.
 * Bắt đầu sau ngày 15 thì tháng mang tên tháng sau: 26/12 – 25/1 là tháng 1, vì phần lớn số ngày nằm ở đó.
 */
data class MonthCycle(
    /** Ngày bắt đầu thường lệ, 1 đến 31; tháng ngắn hơn thì lấy ngày cuối tháng. */
    val startDay: Int = 1,
    /** Tháng có ngày bắt đầu khác thường lệ, theo YearMonth.toIndex(). */
    val exceptions: Map<Int, LocalDate> = emptyMap(),
) {
    private val startsInPreviousMonth get() = startDay > 15

    fun usualStart(month: YearMonth): LocalDate =
        (if (startsInPreviousMonth) month.minusMonths(1) else month).let { it.atDay(startDay.coerceIn(1, it.lengthOfMonth())) }

    fun start(month: YearMonth): LocalDate {
        val usual = usualStart(month)
        // Lệch quá xa thì bỏ qua, nếu không hai tháng có thể chồng lên nhau.
        return exceptions[month.toIndex()]?.takeIf { abs(ChronoUnit.DAYS.between(usual, it)) <= MAX_SHIFT } ?: usual
    }

    fun end(month: YearMonth): LocalDate = start(month.plusMonths(1)).minusDays(1)

    fun range(month: YearMonth, zone: ZoneId): TimeRange = rangeOf(start(month), start(month.plusMonths(1)), zone)

    fun monthOf(date: LocalDate): YearMonth {
        val calendar = YearMonth.from(date)
        return (2L downTo -1L).map(calendar::plusMonths).first { start(it) <= date }
    }

    /** Tháng có ngày bắt đầu thường lệ gần [date] nhất, kể cả tháng sắp tới: lương về sớm là lúc cần chỉnh tháng đó. */
    fun nearestStart(date: LocalDate): YearMonth =
        (-1L..2L).map(YearMonth.from(date)::plusMonths).minBy { abs(ChronoUnit.DAYS.between(usualStart(it), date)) }

    /** Mọi tháng đều là tháng dương lịch. */
    val isPlain get() = startDay == 1 && exceptions.isEmpty()

    fun isCalendar(month: YearMonth) = start(month) == month.atDay(1) && end(month) == month.atEndOfMonth()

    /** "26/12 – 25/1"; null khi trùng tháng dương lịch. */
    fun daysText(month: YearMonth): String? = if (isCalendar(month)) null else "${dayMonth(start(month))} – ${dayMonth(end(month))}"

    /** Ngày [dueDay] của tháng [month] nằm ở tháng dương lịch nào, tính lệch so với [month]: 28 của tháng 1 (26/12 – 25/1) là 28/12, tức −1. */
    fun dueOffset(dueDay: Int): Int = when {
        startsInPreviousMonth -> if (dueDay >= startDay) -1 else 0
        else -> if (dueDay.coerceAtLeast(1) >= startDay) 0 else 1
    }

    /** Dời ngày bắt đầu của riêng [month]; trùng ngày thường lệ thì bỏ ngoại lệ. */
    fun withStart(month: YearMonth, date: LocalDate) =
        copy(exceptions = if (date == usualStart(month)) exceptions - month.toIndex() else exceptions + (month.toIndex() to date))

    companion object {
        const val MAX_SHIFT = 10L
        fun dayMonth(d: LocalDate) = "${d.dayOfMonth}/${d.monthValue}"
    }
}
