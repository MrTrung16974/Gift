package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Tháng lưu dạng số liên tục để so sánh và cộng trừ được. */
fun YearMonth.toIndex(): Int = year * 12 + monthValue - 1
fun monthOf(index: Int): YearMonth = YearMonth.of(index / 12, index % 12 + 1)
fun monthText(index: Int): String = monthOf(index).let { "${it.monthValue}/${it.year}" }

enum class BillState { PAID, REVIEW, OVERDUE, DUE_SOON, UPCOMING }

data class BillStatus(
    val bill: MonthlyBillEntity,
    val month: Int,
    val due: LocalDate,
    val state: BillState,
    /** Số đã đóng cho tháng này, chỉ gồm giao dịch đã xác nhận. */
    val paid: Long,
) {
    val isOpen get() = state != BillState.PAID && state != BillState.REVIEW
}

/** Chi trong một khoảng thời gian, tách khoản phải đóng hàng tháng với phần còn lại. */
data class SpendingSplit(val fixed: Long, val other: Long)

object MonthlyBills {
    private const val SOON_DAYS = 3L
    private const val EARLY_DAYS = 10L
    private const val LATE_DAYS = 20L

    /** Ngày 31 ở tháng ngắn hơn thành ngày cuối tháng. */
    fun dueDate(bill: MonthlyBillEntity, month: Int): LocalDate =
        monthOf(month).let { it.atDay(bill.dueDay.coerceIn(1, it.lengthOfMonth())) }

    fun isActive(bill: MonthlyBillEntity, month: Int) = month >= bill.startMonth && (bill.endMonth == null || month <= bill.endMonth)

    /** Giao dịch có thực sự là một lần đóng: chuyển nội bộ giữ billId nhưng không được tính. */
    fun isPayment(tx: TransactionEntity) = tx.billId != null && tx.direction == Direction.OUT && (tx.type == TxType.EXPENSE || tx.type == TxType.SAVING)

    fun keywords(bill: MonthlyBillEntity): List<String> =
        bill.keywords.split(',', '\n').map { it.foldVietnamese() }.filter { it.isNotEmpty() }

    /** Khoản có từ khóa khớp dài nhất, cùng quy tắc với danh mục. */
    fun match(content: String, bills: List<MonthlyBillEntity>): MonthlyBillEntity? {
        val folded = content.foldVietnamese()
        return bills.flatMap { b -> keywords(b).map { b to it } }
            .sortedByDescending { it.second.length }
            .firstOrNull { containsWord(folded, it.second) }?.first
    }

    /**
     * Lần đóng này là cho tháng nào: tháng chưa đóng có hạn gần nhất, chấp nhận đóng sớm 10 ngày hoặc trễ 20 ngày.
     * Không có tháng nào như vậy (ví dụ đóng làm nhiều lần) thì là tháng của giao dịch.
     * @return null nếu khoản này không còn hoặc chưa được theo dõi ở thời điểm đó.
     */
    fun monthFor(bill: MonthlyBillEntity, paidOn: LocalDate, paidMonths: Set<Int>): Int? {
        val current = YearMonth.from(paidOn).toIndex()
        return (current - 1..current + 1)
            .filter { isActive(bill, it) && it !in paidMonths }
            .map { it to ChronoUnit.DAYS.between(dueDate(bill, it), paidOn) }
            .filter { it.second in -EARLY_DAYS..LATE_DAYS }
            .minByOrNull { abs(it.second) }?.first
            ?: current.takeIf { isActive(bill, it) }
    }

    fun status(bill: MonthlyBillEntity, month: Int, txs: List<TransactionEntity>, today: LocalDate): BillStatus {
        val payments = txs.filter { it.billId == bill.id && it.billMonth == month && isPayment(it) }
        val due = dueDate(bill, month)
        val state = when {
            payments.any { !it.needsReview } -> BillState.PAID
            payments.isNotEmpty() -> BillState.REVIEW
            due < today -> BillState.OVERDUE
            due <= today.plusDays(SOON_DAYS) -> BillState.DUE_SOON
            else -> BillState.UPCOMING
        }
        return BillStatus(bill, month, due, state, payments.sumOf(BudgetCalculator::spentOf))
    }

    /** Các khoản của một tháng, theo ngày đến hạn. */
    fun statuses(bills: List<MonthlyBillEntity>, month: Int, txs: List<TransactionEntity>, today: LocalDate): List<BillStatus> =
        bills.filter { isActive(it, month) }.map { status(it, month, txs, today) }.sortedBy { it.due }

    /** Khoản quá hạn hoặc sắp đến hạn quanh hôm nay, kể cả hạn vắt qua đầu hay cuối tháng. */
    fun needingAttention(bills: List<MonthlyBillEntity>, txs: List<TransactionEntity>, today: LocalDate): List<BillStatus> {
        val current = YearMonth.from(today).toIndex()
        return (current - 1..current + 1).flatMap { statuses(bills, it, txs, today) }
            .filter { it.state == BillState.OVERDUE || it.state == BillState.DUE_SOON }
    }

    fun split(txs: List<TransactionEntity>): SpendingSplit {
        val (fixed, other) = txs.partition(::isPayment)
        return SpendingSplit(fixed.sumOf(BudgetCalculator::spentOf), other.sumOf(BudgetCalculator::spentOf))
    }

    fun dueText(due: LocalDate, today: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, due)
        return when {
            days < 0 -> "quá hạn ${-days} ngày"
            days == 0L -> "đến hạn hôm nay"
            days == 1L -> "đến hạn ngày mai"
            else -> "đến hạn ${due.dayOfMonth}/${due.monthValue}"
        }
    }
}
