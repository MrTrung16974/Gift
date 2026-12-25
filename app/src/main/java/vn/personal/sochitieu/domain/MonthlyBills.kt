package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Tháng lưu dạng số liên tục để so sánh và cộng trừ được. */
fun YearMonth.toIndex(): Int = year * 12 + monthValue - 1
fun monthOf(index: Int): YearMonth = YearMonth.of(index / 12, index % 12 + 1)
fun monthText(index: Int): String = monthOf(index).let { "${it.monthValue}/${it.year}" }

/** SETTING_ASIDE: khoản đóng theo 6 tháng hoặc năm, tháng này chưa phải đóng mà chỉ để ra một phần. */
enum class BillState { PAID, REVIEW, OVERDUE, DUE_SOON, UPCOMING, SETTING_ASIDE }

data class BillStatus(
    val bill: MonthlyBillEntity,
    /** Tháng phải đóng; với khoản đang để dành thì là kỳ sắp tới, không phải tháng đang xem. */
    val month: Int,
    val due: LocalDate,
    val state: BillState,
    /** Số đã đóng cho tháng này, chỉ gồm giao dịch đã xác nhận. */
    val paid: Long,
    /** Khoản đóng theo kỳ dài: phần cần để ra trong tháng đang xem, 0 nếu kỳ này đã đóng. */
    val setAside: Long = 0,
    /** Tổng đã để ra cho kỳ này, tính đến hết tháng đang xem. */
    val saved: Long = 0,
) {
    val isOpen get() = state != BillState.PAID && state != BillState.REVIEW && state != BillState.SETTING_ASIDE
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

    fun isPeriodic(bill: MonthlyBillEntity) = bill.everyMonths > 1

    /** Tháng phải đóng đầu tiên kể từ [month]; null nếu khoản này ngừng trước đó. */
    fun nextDue(bill: MonthlyBillEntity, month: Int): Int? {
        val due = if (isPeriodic(bill)) month + Math.floorMod((bill.dueMonth ?: bill.startMonth) - month, bill.everyMonths) else month
        return due.takeIf { bill.endMonth == null || it <= bill.endMonth }
    }

    fun monthlyShare(bill: MonthlyBillEntity): Long = bill.expectedAmount / bill.everyMonths.coerceAtLeast(1)

    /** Tổng đã để ra trước tháng [month] cho kỳ đóng vào tháng [due]. Qua tháng đóng thì coi như đã để đủ. */
    fun savedBefore(bill: MonthlyBillEntity, due: Int, month: Int): Long {
        if (month > due) return bill.expectedAmount
        val first = maxOf(bill.startMonth, due - bill.everyMonths + 1)
        return monthlyShare(bill) * (month - first).coerceAtLeast(0)
    }

    /**
     * Phần cần để ra trong tháng [month] cho khoản đóng theo kỳ dài. Tháng phải đóng lấy hết phần còn thiếu,
     * nên bắt đầu theo dõi giữa kỳ thì tháng đó nặng hơn.
     */
    fun setAside(bill: MonthlyBillEntity, month: Int, txs: List<TransactionEntity>, zone: ZoneId, cycle: MonthCycle = MonthCycle()): Long {
        if (!isPeriodic(bill) || !isActive(bill, month)) return 0
        val due = nextDue(bill, month) ?: return 0
        val paid = txs.any { it.billId == bill.id && isPayment(it) && !it.needsReview && dueOf(bill, it) == due && monthOfTx(bill, it, zone, cycle) <= month }
        return when {
            paid -> 0
            month == due -> bill.expectedAmount - savedBefore(bill, due, month)
            else -> monthlyShare(bill)
        }
    }

    /** Lần đóng này thuộc kỳ nào. */
    fun dueOf(bill: MonthlyBillEntity, tx: TransactionEntity): Int? = tx.billMonth?.let { nextDue(bill, it) ?: it }

    /** Tháng của giao dịch, tính theo lần đến hạn của [bill] nằm trong tháng đó. */
    private fun monthOfTx(bill: MonthlyBillEntity, tx: TransactionEntity, zone: ZoneId, cycle: MonthCycle) =
        cycle.billMonth(bill.dueDay, cycle.monthOf(tx.occurredAt.toLocalDate(zone)))

    /** Giao dịch có thực sự là một lần đóng: chuyển nội bộ giữ billId nhưng không được tính. */
    fun isPayment(tx: TransactionEntity) = tx.billId != null && tx.direction == Direction.OUT && (tx.type == TxType.EXPENSE || tx.type == TxType.SAVING)

    fun keywords(bill: MonthlyBillEntity): List<String> =
        bill.keywords.split(',', '\n').map { it.foldVietnamese() }.filter { it.isNotEmpty() }

    /** Khoản có từ khóa khớp dài nhất, cùng quy tắc với danh mục. */
    fun match(content: String, bills: List<MonthlyBillEntity>): MonthlyBillEntity? {
        val folded = content.foldForKeywords()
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
        if (isPeriodic(bill)) {
            // Kỳ dài thì đóng sớm hay trễ vài tháng vẫn rõ là kỳ nào: lấy hạn gần nhất.
            val next = current + Math.floorMod((bill.dueMonth ?: bill.startMonth) - current, bill.everyMonths)
            return listOf(next - bill.everyMonths, next).filter { isActive(bill, it) }
                .minByOrNull { abs(ChronoUnit.DAYS.between(dueDate(bill, it), paidOn)) }
        }
        return (current - 1..current + 1)
            .filter { isActive(bill, it) && it !in paidMonths }
            .map { it to ChronoUnit.DAYS.between(dueDate(bill, it), paidOn) }
            .filter { it.second in -EARLY_DAYS..LATE_DAYS }
            .minByOrNull { abs(it.second) }?.first
            ?: current.takeIf { isActive(bill, it) }
    }

    fun status(
        bill: MonthlyBillEntity, month: Int, txs: List<TransactionEntity>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault(),
    ): BillStatus {
        val periodic = isPeriodic(bill)
        val setAside = setAside(bill, month, txs, zone)
        val target = nextDue(bill, month) ?: month
        val saved = if (periodic) savedBefore(bill, target, month) + setAside else 0
        if (target != month) return BillStatus(bill, target, dueDate(bill, target), BillState.SETTING_ASIDE, 0, setAside, saved)
        val payments = txs.filter { it.billId == bill.id && it.billMonth == month && isPayment(it) }
        val due = dueDate(bill, month)
        val state = when {
            payments.any { !it.needsReview } -> BillState.PAID
            payments.isNotEmpty() -> BillState.REVIEW
            // Khoản theo kỳ dài không báo đóng muộn.
            due < today -> if (periodic) BillState.UPCOMING else BillState.OVERDUE
            due <= today.plusDays(SOON_DAYS) -> BillState.DUE_SOON
            else -> BillState.UPCOMING
        }
        return BillStatus(bill, month, due, state, payments.sumOf(BudgetCalculator::spentOf), setAside, saved)
    }

    /** Các khoản của một tháng, theo ngày đến hạn; gồm cả khoản theo kỳ dài đang để dành. */
    fun statuses(bills: List<MonthlyBillEntity>, month: Int, txs: List<TransactionEntity>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<BillStatus> =
        bills.filter { isActive(it, month) && nextDue(it, month) != null }.map { status(it, month, txs, today, zone) }.sortedBy { it.due }

    /** Các khoản có hạn rơi vào tháng [month] của [cycle], tức là phải đóng bằng tiền của tháng đó. */
    fun statusesIn(month: YearMonth, cycle: MonthCycle, bills: List<MonthlyBillEntity>, txs: List<TransactionEntity>, today: LocalDate, zone: ZoneId): List<BillStatus> =
        bills.groupBy { cycle.billMonth(it.dueDay, month) }.flatMap { (due, list) -> statuses(list, due, txs, today, zone) }.sortedBy { it.due }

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
