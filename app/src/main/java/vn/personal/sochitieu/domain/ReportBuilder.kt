package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class TransferPair(val out: TransactionEntity?, val into: TransactionEntity?) {
    val amount get() = into?.amount ?: out?.amount ?: 0
    val fee get() = out?.feeAmount ?: 0
}

data class DailyReport(
    val date: LocalDate,
    val income: Long,
    val expense: Long,
    val bills: List<TransactionEntity>,
    val transfers: List<TransferPair>,
    val needsReview: Int,
)

data class DayTotal(val date: LocalDate, val income: Long, val expense: Long)

/** Tổng quan thu chi của một tháng và so sánh với tháng liền trước. */
data class MonthlyOverview(
    val month: YearMonth,
    val income: Long,
    val expense: Long,
    val prevExpense: Long,
    val txCount: Int,
    val reviewCount: Int,
) {
    val net: Long get() = income - expense

    /** Tỷ lệ tiết kiệm (% của thu), null nếu chưa có thu nhập trong tháng. */
    val savingsRate: Int? get() = if (income > 0) ((income - expense) * 100 / income).toInt() else null

    /** Biến động chi tiêu so với tháng trước (%), null nếu tháng trước chưa có chi. */
    val expenseDeltaPercent: Int? get() = if (prevExpense > 0) ((expense - prevExpense) * 100 / prevExpense).toInt() else null
}

object ReportBuilder {
    fun incomeOf(tx: TransactionEntity) = if (tx.type == TxType.INCOME && !tx.needsReview) tx.amount else 0

    fun daily(date: LocalDate, all: List<TransactionEntity>, categories: List<CategoryEntity>, zone: ZoneId): DailyReport {
        val range = dayRange(date, zone)
        val txs = all.filter { it.occurredAt in range }
        val billIds = categories.filter { it.isBill }.map { it.id }.toSet()
        val byId = all.associateBy { it.id }
        // Một cặp có thể vắt qua nửa đêm, nên tìm vế còn lại trong toàn bộ danh sách.
        val transfers = txs.filter { it.type == TxType.TRANSFER }
            .distinctBy { TransferMatcher.pairOf(it.id, it.linkedTransactionId ?: it.id) }
            .map { tx ->
                val legs = listOfNotNull(tx, tx.linkedTransactionId?.let(byId::get))
                TransferPair(legs.find { it.direction == Direction.OUT }, legs.find { it.direction == Direction.IN })
            }
        return DailyReport(
            date = date,
            income = txs.sumOf(::incomeOf),
            expense = txs.sumOf(BudgetCalculator::spentOf),
            bills = txs.filter { it.type == TxType.EXPENSE && !it.needsReview && (it.categoryId in billIds || it.billId != null) },
            transfers = transfers,
            needsReview = txs.count { it.needsReview },
        )
    }

    fun dayTotals(from: LocalDate, days: Int, all: List<TransactionEntity>, zone: ZoneId): List<DayTotal> {
        val byDate = all.groupBy { it.occurredAt.toLocalDate(zone) }
        return (0 until days).map { i ->
            val d = from.plusDays(i.toLong())
            val txs = byDate[d].orEmpty()
            DayTotal(d, txs.sumOf(::incomeOf), txs.sumOf(BudgetCalculator::spentOf))
        }
    }

    /** Chi theo danh mục, lớn nhất trước. Khóa null = chưa phân loại. */
    fun byCategory(txs: List<TransactionEntity>): List<Pair<Long?, Long>> =
        txs.groupBy { it.categoryId }
            .map { (id, list) -> id to list.sumOf(BudgetCalculator::spentOf) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }

    fun monthlyOverview(month: YearMonth, all: List<TransactionEntity>, zone: ZoneId): MonthlyOverview {
        val currentRange = BudgetCalculator.range(BudgetPeriod.MONTH, month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), zone)
        val prevMonth = month.minusMonths(1)
        val prevRange = BudgetCalculator.range(BudgetPeriod.MONTH, prevMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), zone)
        val currentTxs = all.filter { it.occurredAt in currentRange }
        val prevExpense = all.filter { it.occurredAt in prevRange }.sumOf(BudgetCalculator::spentOf)
        val visibleCount = currentTxs.count { it.type != TxType.TRANSFER || it.direction == Direction.OUT }
        return MonthlyOverview(
            month = month,
            income = currentTxs.sumOf(::incomeOf),
            expense = currentTxs.sumOf(BudgetCalculator::spentOf),
            prevExpense = prevExpense,
            txCount = visibleCount,
            reviewCount = currentTxs.count { it.needsReview },
        )
    }
}
