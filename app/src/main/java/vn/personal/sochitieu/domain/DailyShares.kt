package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Hạn mức hôm nay = [pot] (tiền còn lại lúc đầu ngày) chia đều cho [days] ngày đến hết tháng, kể cả hôm nay. */
data class DailyShare(
    val amount: Long,
    val pot: Long,
    val days: Int,
    /** true: tổng chi, lấy từ "Còn được tiêu" của kế hoạch tháng; false: một danh mục, lấy từ hạn mức tháng của danh mục đó. */
    val fromPlan: Boolean,
)

/**
 * Hạn mức ngày tự chia tiền còn lại ([BudgetEntity.autoDaily]). Tính theo số dư đầu ngày, nên tiêu trong ngày không làm mức hôm nay
 * co lại; tiêu ít hoặc nhiều hơn thì mức của những ngày sau tự tăng hoặc giảm.
 */
class DailyShares(
    private val groups: List<PlanGroupEntity>,
    private val categories: List<CategoryEntity>,
    private val bills: List<MonthlyBillEntity>,
    private val zone: ZoneId,
    private val cycle: MonthCycle,
) {
    private val fixed = FixedCosts(groups, categories, bills)

    /** null khi chưa có gì để chia: tổng chi thì tháng này chưa có lương, danh mục thì chưa có hạn mức tháng. */
    fun of(budget: BudgetEntity, budgets: List<BudgetEntity>, txs: List<TransactionEntity>, today: LocalDate): DailyShare? {
        val month = cycle.range(cycle.monthOf(today), zone)
        val day = dayRange(today, zone)
        val days = (ChronoUnit.DAYS.between(today, (month.end - 1).toLocalDate(zone)) + 1).toInt().coerceAtLeast(1)
        val left = if (budget.categoryId == null) planLeft(budget, txs, today, day) ?: return null
        else {
            val monthly = budgets.firstOrNull { it.period == BudgetPeriod.MONTH && it.categoryId == budget.categoryId && it.id != budget.id } ?: return null
            monthly.limitAmount - BudgetCalculator.spent(monthly, txs, TimeRange(month.start, day.start), fixed)
        }
        val pot = left.coerceAtLeast(0)
        return DailyShare(pot / days / ROUND * ROUND, pot, days, fromPlan = budget.categoryId == null)
    }

    /** Mức áp dụng của một hạn mức; null khi chưa tính được. */
    fun limitOf(budget: BudgetEntity, budgets: List<BudgetEntity>, txs: List<TransactionEntity>, today: LocalDate): Long? =
        if (budget.autoDaily) of(budget, budgets, txs, today)?.amount else budget.limitAmount

    /** Tiền còn được tiêu, đã trừ phần để dành, như thể hôm nay chưa tiêu gì. Tiền để dành, cho nợ, trả nợ hôm nay vẫn tính là đã chuyển đi. */
    private fun planLeft(budget: BudgetEntity, txs: List<TransactionEntity>, today: LocalDate, day: TimeRange): Long? {
        if (groups.isEmpty()) return null
        val before = txs.filter { it.occurredAt < day.end }.map { tx ->
            // Giữ lại phần đã được trả để tiền trả lại không bị coi là tiền dư.
            if (tx.occurredAt in day && BudgetCalculator.spentOf(tx) > 0 && Parts.expand(listOf(tx)).any { !fixed.leavesOut(budget, it) })
                tx.copy(amount = tx.reimbursed, feeAmount = 0, parts = "")
            else tx
        }
        val plan = MonthPlan.build(cycle.monthOf(today), before, groups, categories, bills, today, zone, cycle)
        val forDebt = plan.lines.filter { it.group.isDebt && !it.isFixed && !it.buildsUp }.sumOf { it.remaining.coerceAtLeast(0) }
        return if (plan.income > 0) plan.left - plan.toSave - forDebt else null
    }

    private companion object { const val ROUND = 1_000L }
}
