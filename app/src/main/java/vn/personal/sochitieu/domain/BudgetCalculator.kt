package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Khoảng thời gian [start, end). */
data class TimeRange(val start: Long, val end: Long) {
    operator fun contains(t: Long) = t in start until end
}

fun dayRange(date: LocalDate, zone: ZoneId): TimeRange = rangeOf(date, date.plusDays(1), zone)

fun rangeOf(from: LocalDate, until: LocalDate, zone: ZoneId) = TimeRange(
    from.atStartOfDay(zone).toInstant().toEpochMilli(),
    until.atStartOfDay(zone).toInstant().toEpochMilli(),
)

fun Long.toLocalDate(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

/** Một giao dịch cùng số tiền thực tính (hoặc bị loại trừ vì cố định) trong kỳ hạn mức. */
data class BudgetEntry(val tx: TransactionEntity, val amount: Long)

/** Toàn bộ số liệu đã tính cho một hạn mức ở kỳ hiện tại. */
data class BudgetSnapshot(
    val budget: BudgetEntity,
    val range: TimeRange,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalDays: Int,
    val elapsedDays: Int,
    val daysLeft: Int,
    val spent: Long,
    val leftOut: Long,
    val previousSpent: Long,
    /** Phần của [previousSpent] tính đến [previousUntil], tức cùng số ngày đã qua như kỳ này, để so sánh cho công bằng. */
    val previousSpentToDate: Long,
    val previousUntil: LocalDate,
    val level: Int,
    val entries: List<BudgetEntry>,
    val excludedEntries: List<BudgetEntry>,
    /** Cách tính ra hạn mức hôm nay khi hạn mức tự chia tiền của tháng; [budget] khi đó đã mang mức vừa tính. */
    val share: DailyShare? = null,
) {
    /** Hạn mức tự chia nhưng chưa có gì để chia. */
    val isWaiting: Boolean get() = budget.autoDaily && share == null

    /** Tháng này không có tiền để chia. */
    val nothingToShare: Boolean get() = share?.amount == 0L
    val remaining: Long get() = budget.limitAmount - spent
    val percent: Int get() = if (budget.limitAmount > 0) (spent * 100 / budget.limitAmount).coerceIn(0L, 9999L).toInt() else if (level == BudgetCalculator.EXCEEDED) 100 else 0
    val spentRatio: Float get() = if (budget.limitAmount > 0) (spent.toFloat() / budget.limitAmount).coerceIn(0f, 1f) else if (level == BudgetCalculator.EXCEEDED) 1f else 0f
    val timeRatio: Float get() = if (totalDays <= 1) 1f else (elapsedDays.toFloat() / totalDays).coerceIn(0f, 1f)
    val dailyAllowance: Long get() = if (remaining > 0) remaining / daysLeft else 0L
    val dailyAverage: Long get() = spent / elapsedDays
    val projectedSpent: Long get() = if (totalDays <= 1) spent else (spent * totalDays) / elapsedDays
    val alertThreshold: Long get() = (budget.limitAmount * 80L) / 100L

    /** Đang chi nhanh hơn nhịp thời gian của kỳ (chỉ báo khi chưa vào vùng đỏ 80% và đã qua ít nhất 2 ngày). */
    val isFastPace: Boolean
        get() = level == BudgetCalculator.NONE &&
            totalDays > 1 &&
            elapsedDays in 2 until totalDays &&
            spent > 0 &&
            budget.limitAmount > 0 &&
            spentRatio > timeRatio + 0.08f &&
            projectedSpent > budget.limitAmount
}

object BudgetCalculator {
    const val NONE = 0
    const val WARNING = 1
    const val EXCEEDED = 2

    fun range(period: BudgetPeriod, now: Long, zone: ZoneId, cycle: MonthCycle = MonthCycle()): TimeRange =
        range(period, now.toLocalDate(zone), zone, cycle)

    fun range(period: BudgetPeriod, today: LocalDate, zone: ZoneId, cycle: MonthCycle = MonthCycle()): TimeRange = when (period) {
        BudgetPeriod.DAY -> dayRange(today, zone)
        BudgetPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .let { rangeOf(it, it.plusWeeks(1), zone) }
        BudgetPeriod.MONTH -> cycle.range(cycle.monthOf(today), zone)
    }

    /** Kỳ liền trước của [period] (hôm qua, tuần trước, tháng lương trước) để đối chiếu và gợi ý hạn mức. */
    fun previousRange(period: BudgetPeriod, today: LocalDate, zone: ZoneId, cycle: MonthCycle = MonthCycle()): TimeRange = when (period) {
        BudgetPeriod.DAY -> dayRange(today.minusDays(1), zone)
        BudgetPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .let { rangeOf(it.minusWeeks(1), it, zone) }
        BudgetPeriod.MONTH -> cycle.range(cycle.monthOf(today).minusMonths(1), zone)
    }

    /** Số tiền được tính là chi của một giao dịch: EXPENSE tính cả, TRANSFER chỉ tính phí. */
    fun spentOf(tx: TransactionEntity): Long = when {
        tx.needsReview -> 0
        tx.type == TxType.EXPENSE -> (tx.amount - tx.reimbursed).coerceAtLeast(0)
        tx.type == TxType.TRANSFER -> tx.feeAmount
        else -> 0
    }

    private fun covered(budget: BudgetEntity, txs: List<TransactionEntity>, range: TimeRange) =
        Parts.expand(txs.filter { it.occurredAt in range }).filter { budget.categoryId == null || it.categoryId == budget.categoryId }

    /** Tiền chi tiêu tính vào hạn mức, không gồm chi phí cố định. */
    fun spent(budget: BudgetEntity, txs: List<TransactionEntity>, range: TimeRange, fixed: FixedCosts): Long =
        covered(budget, txs, range).filterNot { fixed.leavesOut(budget, it) }.sumOf(::spentOf)

    /** Chi phí cố định trong kỳ đã được bỏ ra khỏi [spent]. */
    fun leftOut(budget: BudgetEntity, txs: List<TransactionEntity>, range: TimeRange, fixed: FixedCosts): Long =
        covered(budget, txs, range).filter { fixed.leavesOut(budget, it) }.sumOf(::spentOf)

    fun level(spent: Long, limit: Long): Int = when {
        limit <= 0 -> NONE
        spent >= limit -> EXCEEDED
        spent * 100 >= limit * 80 -> WARNING
        else -> NONE
    }

    /** Hạn mức tự chia có thể bằng 0 khi tháng không có tiền để chia; tiêu thêm lúc đó là vượt. [limit] null là chưa tính được. */
    fun level(budget: BudgetEntity, spent: Long, limit: Long?): Int = when {
        limit == null -> NONE
        budget.autoDaily && limit <= 0 -> if (spent > 0) EXCEEDED else NONE
        else -> level(spent, limit)
    }

    /**
     * Tính nhanh toàn bộ danh sách hạn mức trong một lượt lọc giao dịch cho cả kỳ hiện tại và kỳ trước,
     * tránh quét lại cả sổ lớn cho từng hạn mức.
     */
    fun snapshots(
        budgets: List<BudgetEntity>,
        txs: List<TransactionEntity>,
        today: LocalDate,
        zone: ZoneId,
        cycle: MonthCycle,
        fixed: FixedCosts,
        shares: DailyShares? = null,
    ): List<BudgetSnapshot> {
        if (budgets.isEmpty()) return emptyList()
        val periods = budgets.map { it.period }.toSet()
        val currentRanges = periods.associateWith { range(it, today, zone, cycle) }
        val prevRanges = periods.associateWith { previousRange(it, today, zone, cycle) }
        val minStart = minOf(currentRanges.values.minOf { it.start }, prevRanges.values.minOf { it.start })
        val maxEnd = maxOf(currentRanges.values.maxOf { it.end }, prevRanges.values.maxOf { it.end })
        // Lọc sẵn giao dịch có phát sinh tiền chi trong khoảng thời gian bao trùm.
        val relevant = Parts.expand(txs.filter { it.occurredAt in minStart until maxEnd }).mapNotNull { tx ->
            val amount = spentOf(tx)
            if (amount > 0) BudgetEntry(tx, amount) else null
        }.sortedWith(compareByDescending<BudgetEntry> { it.tx.occurredAt }.thenByDescending { it.tx.id })

        return budgets.map { saved ->
            val share = if (saved.autoDaily) shares?.of(saved, budgets, txs, today) else null
            val b = if (saved.autoDaily) saved.copy(limitAmount = share?.amount ?: 0) else saved
            val current = currentRanges.getValue(b.period)
            val prev = prevRanges.getValue(b.period)
            val startDate = current.start.toLocalDate(zone)
            val endDate = (current.end - 1).toLocalDate(zone)
            val totalDays = (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt().coerceAtLeast(1)
            val elapsedDays = (ChronoUnit.DAYS.between(startDate, today) + 1).toInt().coerceIn(1, totalDays)
            val daysLeft = (ChronoUnit.DAYS.between(today, endDate) + 1).toInt().coerceAtLeast(1)

            val entries = ArrayList<BudgetEntry>()
            val excluded = ArrayList<BudgetEntry>()
            var spent = 0L
            var leftOut = 0L
            var prevSpent = 0L
            var prevToDate = 0L
            val prevEnd = (prev.end - 1).toLocalDate(zone)
            // Kỳ này đã đến ngày cuối thì so với trọn kỳ trước, kể cả khi hai kỳ dài ngắn khác nhau.
            val prevUntil = if (elapsedDays == totalDays) prevEnd
            else minOf(prev.start.toLocalDate(zone).plusDays(elapsedDays - 1L), prevEnd)
            val prevCutoff = dayRange(prevUntil, zone).end

            for (entry in relevant) {
                val tx = entry.tx
                if (b.categoryId != null && tx.categoryId != b.categoryId) continue
                val leavesOut = fixed.leavesOut(b, tx)
                if (tx.occurredAt in current) {
                    if (leavesOut) {
                        excluded.add(entry)
                        leftOut += entry.amount
                    } else {
                        entries.add(entry)
                        spent += entry.amount
                    }
                } else if (tx.occurredAt in prev && !leavesOut) {
                    prevSpent += entry.amount
                    if (tx.occurredAt < prevCutoff) prevToDate += entry.amount
                }
            }

            BudgetSnapshot(
                budget = b,
                range = current,
                startDate = startDate,
                endDate = endDate,
                totalDays = totalDays,
                elapsedDays = elapsedDays,
                daysLeft = daysLeft,
                spent = spent,
                leftOut = leftOut,
                previousSpent = prevSpent,
                previousSpentToDate = prevToDate,
                previousUntil = prevUntil,
                level = level(b, spent, if (b.autoDaily) share?.amount else b.limitAmount),
                entries = entries,
                excludedEntries = excluded,
                share = share,
            )
        }
    }
}
