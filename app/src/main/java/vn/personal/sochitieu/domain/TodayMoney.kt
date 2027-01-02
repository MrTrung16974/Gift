package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.ZoneId

/**
 * Số hiện trên ô ngoài màn hình chính.
 * @param limit mức của hôm nay; null khi chưa có gì để tính (chưa đặt hạn mức ngày, chưa có lương).
 * @param monthLeft cùng số "Còn được tiêu trong tháng" ở Sổ chi; null khi chưa có kế hoạch hoặc lương.
 */
data class TodayMoney(val spent: Long, val limit: Long?, val monthLeft: Long?) {
    val left get() = limit?.minus(spent)

    companion object {
        private const val ROUND = 1_000L

        /** Có hạn mức tổng chi theo ngày thì theo hạn mức đó; không thì chia đều phần còn lại của kế hoạch tháng. */
        fun of(
            txs: List<TransactionEntity>, budgets: List<BudgetEntity>, groups: List<PlanGroupEntity>,
            categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, today: LocalDate, zone: ZoneId, cycle: MonthCycle,
        ): TodayMoney {
            val day = dayRange(today, zone)
            val plan = if (groups.isEmpty()) null
            else MonthPlan.build(cycle.monthOf(today), txs, groups, categories, bills, today, zone, cycle).takeIf { it.income > 0 }
            val budget = budgets.find { it.period == BudgetPeriod.DAY && it.categoryId == null }
            val spending = BudgetCalculator.spent(
                budget ?: BudgetEntity(period = BudgetPeriod.DAY, limitAmount = 0), txs, day, FixedCosts(groups, categories, bills),
            )
            val limit = budget?.let { DailyShares(groups, categories, bills, zone, cycle).limitOf(it, budgets, txs, today) }
                // Cộng lại tiền đã tiêu hôm nay để mức của hôm nay đứng yên trong ngày, không tụt theo từng khoản.
                ?: plan?.let { (it.left - it.toSave + spending).coerceAtLeast(0) / it.daysLeft(today) / ROUND * ROUND }
            return if (limit == null) TodayMoney(txs.filter { it.occurredAt in day }.sumOf(BudgetCalculator::spentOf), null, plan?.left)
            else TodayMoney(spending, limit, plan?.left)
        }
    }
}
