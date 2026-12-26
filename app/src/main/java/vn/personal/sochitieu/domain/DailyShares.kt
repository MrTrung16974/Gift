package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Hạn mức mỗi ngày = [pot] (tiền được chia cho cả tháng) chia đều cho [days] ngày của tháng. */
data class DailyShare(
    val amount: Long,
    val pot: Long,
    val days: Int,
    /** true: tổng chi, lấy từ phần chi tiêu của Chia lương; false: một danh mục, lấy từ hạn mức tháng của danh mục đó. */
    val fromPlan: Boolean,
)

/**
 * Hạn mức ngày tự chia từ số tiền được chia cho cả tháng ([BudgetEntity.autoDaily]), không phải từ số còn lại:
 * tiêu nhiều hay ít thì mức của các ngày vẫn như nhau.
 */
class DailyShares(
    private val groups: List<PlanGroupEntity>,
    private val categories: List<CategoryEntity>,
    private val bills: List<MonthlyBillEntity>,
    private val zone: ZoneId,
    private val cycle: MonthCycle,
) {
    /** null khi chưa có gì để chia: tổng chi thì tháng này chưa có lương, danh mục thì chưa có hạn mức tháng. */
    fun of(budget: BudgetEntity, budgets: List<BudgetEntity>, txs: List<TransactionEntity>, today: LocalDate): DailyShare? {
        val month = cycle.monthOf(today)
        val range = cycle.range(month, zone)
        val days = (ChronoUnit.DAYS.between(range.start.toLocalDate(zone), (range.end - 1).toLocalDate(zone)) + 1).toInt().coerceAtLeast(1)
        val given = if (budget.categoryId == null) forSpending(txs, today) ?: return null
        else budgets.firstOrNull { it.period == BudgetPeriod.MONTH && it.categoryId == budget.categoryId && it.id != budget.id }?.limitAmount ?: return null
        val pot = given.coerceAtLeast(0)
        return DailyShare(pot / days / ROUND * ROUND, pot, days, fromPlan = budget.categoryId == null)
    }

    /** Mức áp dụng của một hạn mức; null khi chưa tính được. */
    fun limitOf(budget: BudgetEntity, budgets: List<BudgetEntity>, txs: List<TransactionEntity>, today: LocalDate): Long? =
        if (budget.autoDaily) of(budget, budgets, txs, today)?.amount else budget.limitAmount

    /**
     * Phần lương được chia cho các khoản chi tiêu, không gồm khoản cố định, để dành, nợ. Khoản định kỳ không tính vào hạn mức
     * nên cũng được trừ ra, dù đã đóng hay chưa; nằm trong nhóm để dành, nợ thì chỉ trừ phần vượt số được chia của nhóm đó.
     */
    private fun forSpending(txs: List<TransactionEntity>, today: LocalDate): Long? {
        if (groups.isEmpty()) return null
        val end = dayRange(today, zone).end
        val plan = MonthPlan.build(cycle.monthOf(today), txs.filter { it.occurredAt < end }, groups, categories, bills, today, zone, cycle)
        if (plan.income <= 0) return null
        return plan.lines.filterNot { it.isFixed }.sumOf {
            if (it.buildsUp || it.group.isDebt) -(it.regular - it.planned).coerceAtLeast(0) else it.planned - it.regular
        }
    }

    private companion object { const val ROUND = 1_000L }
}
