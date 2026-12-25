package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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

object BudgetCalculator {
    const val NONE = 0
    const val WARNING = 1
    const val EXCEEDED = 2

    fun range(period: BudgetPeriod, now: Long, zone: ZoneId, cycle: MonthCycle = MonthCycle()): TimeRange {
        val today = now.toLocalDate(zone)
        return when (period) {
            BudgetPeriod.DAY -> dayRange(today, zone)
            BudgetPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .let { rangeOf(it, it.plusWeeks(1), zone) }
            BudgetPeriod.MONTH -> cycle.range(cycle.monthOf(today), zone)
        }
    }

    /** Số tiền được tính là chi của một giao dịch: EXPENSE tính cả, TRANSFER chỉ tính phí. */
    fun spentOf(tx: TransactionEntity): Long = when {
        tx.needsReview -> 0
        tx.type == TxType.EXPENSE -> (tx.amount - tx.reimbursed).coerceAtLeast(0)
        tx.type == TxType.TRANSFER -> tx.feeAmount
        else -> 0
    }

    private fun covered(budget: BudgetEntity, txs: List<TransactionEntity>, range: TimeRange) =
        txs.filter { it.occurredAt in range && (budget.categoryId == null || it.categoryId == budget.categoryId) }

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
}
