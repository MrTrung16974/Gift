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
    /** Các giao dịch đã gắn là lần đóng cho tháng này. */
    val payments: List<TransactionEntity> = emptyList(),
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
    fun dueDate(bill: MonthlyBillEntity, month: Int, cycle: MonthCycle = MonthCycle()): LocalDate =
        monthOf(month + cycle.dueOffset(bill.dueDay)).let { it.atDay(bill.dueDay.coerceIn(1, it.lengthOfMonth())) }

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
        val paid = txs.any { it.billId == bill.id && isPayment(it) && !it.needsReview && dueOf(bill, it) == due && monthOfTx(it, zone, cycle) <= month }
        return when {
            paid -> 0
            month == due -> bill.expectedAmount - savedBefore(bill, due, month)
            else -> monthlyShare(bill)
        }
    }

    /** Lần đóng này thuộc kỳ nào. */
    fun dueOf(bill: MonthlyBillEntity, tx: TransactionEntity): Int? = tx.billMonth?.let { nextDue(bill, it) ?: it }

    private fun monthOfTx(tx: TransactionEntity, zone: ZoneId, cycle: MonthCycle) = cycle.monthOf(tx.occurredAt.toLocalDate(zone)).toIndex()

    /** Giao dịch có thực sự là một lần đóng: chuyển nội bộ giữ billId nhưng không được tính. */
    fun isPayment(tx: TransactionEntity) = tx.billId != null && tx.direction == Direction.OUT && (tx.type == TxType.EXPENSE || tx.type == TxType.SAVING)

    /**
     * Thời điểm để xếp giao dịch vào kỳ báo cáo, dùng chung cho ngày, tuần, tháng, năm để các số luôn cộng khớp. Khoản định kỳ hàng tháng nằm ở tháng nó đóng cho:
     * trả trễ thì tính vào ngày cuối của tháng đó, trả sớm thì vào ngày đầu. Khoản kỳ dài và mọi giao dịch khác theo ngày thật.
     */
    fun reportedAt(bills: List<MonthlyBillEntity>, zone: ZoneId, cycle: MonthCycle = MonthCycle()): (TransactionEntity) -> Long {
        val monthly = bills.filterNot(::isPeriodic).map { it.id }.toSet()
        val ranges = mutableMapOf<Int, TimeRange>()
        return { tx ->
            if (tx.billMonth == null || tx.billId !in monthly || !isPayment(tx)) tx.occurredAt
            else ranges.getOrPut(tx.billMonth) { cycle.range(monthOf(tx.billMonth), zone) }.let { tx.occurredAt.coerceIn(it.start, it.end - 1) }
        }
    }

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
     * Lần đóng này là cho tháng nào. Tháng tính theo ngày lương thì mỗi tháng đóng một lần: đóng trong tháng nào là của tháng đó,
     * đã đóng rồi mà đóng thêm sát hạn sau thì là của tháng sau. Tháng dương lịch thì lấy tháng chưa đóng có hạn gần nhất, chấp nhận đóng sớm 10 ngày hoặc trễ 20 ngày.
     * Không có tháng nào như vậy (ví dụ đóng làm nhiều lần) thì là tháng của giao dịch.
     * @return null nếu khoản này không còn hoặc chưa được theo dõi ở thời điểm đó.
     */
    fun monthFor(bill: MonthlyBillEntity, paidOn: LocalDate, paidMonths: Set<Int>, cycle: MonthCycle = MonthCycle()): Int? {
        val current = cycle.monthOf(paidOn).toIndex()
        if (isPeriodic(bill)) {
            // Kỳ dài thì đóng sớm hay trễ vài tháng vẫn rõ là kỳ nào: lấy hạn gần nhất.
            val next = current + Math.floorMod((bill.dueMonth ?: bill.startMonth) - current, bill.everyMonths)
            return listOf(next - bill.everyMonths, next).filter { isActive(bill, it) }
                .minByOrNull { abs(ChronoUnit.DAYS.between(dueDate(bill, it, cycle), paidOn)) }
        }
        if (!cycle.isPlain) {
            val next = (current + 1).takeIf {
                current in paidMonths && it !in paidMonths && isActive(bill, it) && ChronoUnit.DAYS.between(paidOn, dueDate(bill, it, cycle)) <= EARLY_DAYS
            }
            return next ?: current.takeIf { isActive(bill, it) }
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
        cycle: MonthCycle = MonthCycle(),
    ): BillStatus {
        val periodic = isPeriodic(bill)
        val setAside = setAside(bill, month, txs, zone, cycle)
        val target = nextDue(bill, month) ?: month
        val saved = if (periodic) savedBefore(bill, target, month) + setAside else 0
        if (target != month) return BillStatus(bill, target, dueDate(bill, target, cycle), BillState.SETTING_ASIDE, 0, setAside, saved)
        val payments = txs.filter { it.billId == bill.id && it.billMonth == month && isPayment(it) }
        val due = dueDate(bill, month, cycle)
        val state = when {
            payments.any { !it.needsReview } -> BillState.PAID
            payments.isNotEmpty() -> BillState.REVIEW
            // Khoản theo kỳ dài không báo đóng muộn.
            due < today -> if (periodic) BillState.UPCOMING else BillState.OVERDUE
            due <= today.plusDays(SOON_DAYS) -> BillState.DUE_SOON
            else -> BillState.UPCOMING
        }
        return BillStatus(
            bill = bill,
            month = month,
            due = due,
            state = state,
            paid = payments.sumOf(BudgetCalculator::spentOf),
            setAside = setAside,
            saved = saved,
            payments = payments.sortedByDescending { it.occurredAt },
        )
    }

    /** Các khoản của một tháng, theo ngày đến hạn; gồm cả khoản theo kỳ dài đang để dành. */
    fun statuses(bills: List<MonthlyBillEntity>, month: Int, txs: List<TransactionEntity>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault(), cycle: MonthCycle = MonthCycle()): List<BillStatus> =
        bills.filter { isActive(it, month) && nextDue(it, month) != null }.map { status(it, month, txs, today, zone, cycle) }.sortedBy { it.due }

    /**
     * Đổi ngày bắt đầu tháng từ [old] sang [new] thì các lần đóng đã ghi phải sang đúng tháng mới.
     * @param txs mọi giao dịch gắn với [bill]. @return khoản đã chỉnh và tháng mới của từng giao dịch cần đổi, theo id.
     */
    fun moveTo(new: MonthCycle, old: MonthCycle, bill: MonthlyBillEntity, txs: List<TransactionEntity>, zone: ZoneId): Pair<MonthlyBillEntity, Map<Long, Int>> {
        val shift = old.dueOffset(bill.dueDay) - new.dueOffset(bill.dueDay)
        if (isPeriodic(bill)) {
            // Kỳ dài giữ nguyên ngày đến hạn thật, chỉ đổi tên tháng.
            if (shift == 0) return bill to emptyMap()
            return bill.copy(dueMonth = (bill.dueMonth ?: bill.startMonth) + shift) to txs.mapNotNull { tx -> tx.billMonth?.let { tx.id to it + shift } }.toMap()
        }
        fun moves(tx: TransactionEntity) = tx.occurredAt.toLocalDate(zone).let { old.startDay != new.startDay || old.monthOf(it) != new.monthOf(it) }
        // Giao dịch không đổi tháng thì giữ tháng đang ghi, có thể do người dùng tự chọn.
        val (moving, staying) = txs.filter { it.billMonth != null }.sortedBy { it.occurredAt }.partition(::moves)
        val paid = staying.filter(::isPayment).mapNotNull { it.billMonth }.toMutableSet()
        val anyMonth = bill.copy(startMonth = 0, endMonth = null)
        val months = moving.associate { tx ->
            val month = monthFor(anyMonth, tx.occurredAt.toLocalDate(zone), paid, new)!!
            if (isPayment(tx)) paid += month
            tx.id to month
        }
        val firstBefore = txs.filter(::isPayment).mapNotNull { it.billMonth }.minOrNull() ?: return bill to months
        // Lần đóng đầu tiên dời đi thì tháng bắt đầu theo dõi dời theo, nếu không tháng cũ thành quá hạn.
        val start = if (firstBefore == bill.startMonth) paid.min() else minOf(bill.startMonth, paid.min())
        return bill.copy(startMonth = start, endMonth = bill.endMonth?.let { maxOf(it, paid.max()) }) to months.filter { (id, month) -> txs.first { it.id == id }.billMonth != month }
    }

    /** Khoản quá hạn hoặc sắp đến hạn quanh hôm nay, kể cả hạn vắt qua đầu hay cuối tháng. */
    fun needingAttention(bills: List<MonthlyBillEntity>, txs: List<TransactionEntity>, today: LocalDate, cycle: MonthCycle = MonthCycle()): List<BillStatus> {
        val current = cycle.monthOf(today).toIndex()
        return (current - 1..current + 1).flatMap { statuses(bills, it, txs, today, cycle = cycle) }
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
