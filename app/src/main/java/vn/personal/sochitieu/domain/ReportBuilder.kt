package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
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

/** Tổng quan thu chi của một tháng và so sánh với tháng liền trước. */
data class MonthlyOverview(
    val month: YearMonth,
    val income: Long,
    val expense: Long,
    val prevExpense: Long,
    val txCount: Int,
    val reviewCount: Int,
    /** Tiền đã gửi tiết kiệm trừ tiền đã rút, không âm. */
    val setAside: Long,
    /** Tiền trả dư hoặc hoàn tiền chưa gắn: không phải thu nhập nhưng vẫn là tiền vào. */
    val surplus: Long = 0,
    /** Sổ đã có dữ liệu từ đầu tháng trước, nên so sánh được. */
    val comparable: Boolean = true,
) {
    val net: Long get() = income - expense - setAside + surplus

    /** Tỷ lệ tiết kiệm (% của thu), null nếu chưa có thu nhập trong tháng. */
    val savingsRate: Int? get() = if (income > 0) ((income - expense) * 100 / income).toInt() else null

    /** Biến động chi tiêu so với tháng trước (%), null nếu tháng trước chưa có chi hoặc thiếu dữ liệu. */
    val expenseDeltaPercent: Int? get() = if (comparable && prevExpense > 0) ((expense - prevExpense) * 100 / prevExpense).toInt() else null
}

object ReportBuilder {
    fun incomeOf(tx: TransactionEntity) = if (tx.type == TxType.INCOME && !tx.needsReview && !Splits.isRepayment(tx)) tx.amount else 0

    /** @param at xem [MonthlyBills.reportedAt]; truyền vào để khớp với trang Báo cáo theo ngày. */
    fun daily(
        date: LocalDate, all: List<TransactionEntity>, categories: List<CategoryEntity>, zone: ZoneId, at: (TransactionEntity) -> Long = { it.occurredAt },
    ): DailyReport {
        val range = dayRange(date, zone)
        val txs = all.filter { at(it) in range }
        val billIds = categories.filter { it.isBill }.map { it.id }.toSet()
        val transfers = transfersIn(txs, all)
        return DailyReport(
            date = date,
            income = txs.sumOf(::incomeOf),
            expense = txs.sumOf(BudgetCalculator::spentOf),
            bills = txs.filter { it.type == TxType.EXPENSE && !it.needsReview && (it.categoryId in billIds || it.billId != null) },
            transfers = transfers,
            needsReview = txs.count { it.needsReview },
        )
    }

    /** Các lần chuyển nội bộ có ít nhất một vế trong [txs]. */
    fun transfersIn(txs: List<TransactionEntity>, all: List<TransactionEntity>): List<TransferPair> {
        val byId = all.associateBy { it.id }
        // Một cặp có thể vắt qua nửa đêm, nên tìm vế còn lại trong toàn bộ danh sách.
        return txs.filter { it.type == TxType.TRANSFER }
            .distinctBy { TransferMatcher.pairOf(it.id, it.linkedTransactionId ?: it.id) }
            .map { tx ->
                val legs = listOfNotNull(tx, tx.linkedTransactionId?.let(byId::get))
                TransferPair(legs.find { it.direction == Direction.OUT }, legs.find { it.direction == Direction.IN })
            }
    }

    /** Tháng chưa hết vào [today] thì chỉ so với cùng số ngày của tháng trước, giống trang Báo cáo. */
    fun monthlyOverview(
        month: YearMonth, all: List<TransactionEntity>, zone: ZoneId, cycle: MonthCycle = MonthCycle(), bills: List<MonthlyBillEntity> = emptyList(),
        today: LocalDate = cycle.end(month),
    ): MonthlyOverview {
        val at = MonthlyBills.reportedAt(bills, zone, cycle)
        val currentRange = cycle.range(month, zone)
        val previous = ReportPeriod.of(PeriodKind.MONTH, cycle.start(month), cycle).previous(today)
        val prevRange = previous.range(zone)
        val currentTxs = all.filter { at(it) in currentRange }
        val prevExpense = all.filter { at(it) in prevRange }.sumOf(BudgetCalculator::spentOf)
        val visibleCount = currentTxs.count { it.type != TxType.TRANSFER || it.direction == Direction.OUT }
        return MonthlyOverview(
            month = month,
            income = currentTxs.sumOf(::incomeOf),
            expense = currentTxs.sumOf(BudgetCalculator::spentOf),
            prevExpense = prevExpense,
            txCount = visibleCount,
            reviewCount = currentTxs.count { it.needsReview },
            setAside = Savings.setAside(currentTxs),
            surplus = Splits.surplus(currentRange, all),
            comparable = PeriodReport.hasDataFrom(previous, all, zone),
        )
    }
}
