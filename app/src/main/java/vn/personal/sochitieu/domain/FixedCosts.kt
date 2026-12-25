package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity

/**
 * Chi phí cố định, không tính vào hạn mức chi tiêu: khoản định kỳ, danh mục hóa đơn,
 * và mọi khoản thuộc nhóm có số tiền cố định của Chia lương (Nhà…). Hạn mức tổng chi còn bỏ cả đầu tư, tiết kiệm, quỹ, cho nợ, trả nợ.
 */
class FixedCosts(groups: List<PlanGroupEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>) {
    private val placement = PlanPlacement(groups, categories, bills)
    private val fixedGroups = groups.filter { it.fixedAmount != null }.map { it.id }.toSet()
    private val notSpendingGroups = groups.filter { it.buildsUp || it.isDebt }.map { it.id }.toSet()
    private val notSpendingCategories = categories.filter { it.planGroupId in notSpendingGroups || isDebtName(it.name) }.map { it.id }.toSet()
    private val fixedCategories = categories.filter { it.isBill || it.planGroupId in fixedGroups }.map { it.id }.toSet()

    fun isFixedCategory(categoryId: Long?) = categoryId != null && categoryId in fixedCategories

    /** Danh mục đầu tư, tiết kiệm, quỹ, cho nợ, trả nợ: không phải tiền tiêu hàng tháng. */
    fun isNotSpending(categoryId: Long?) = categoryId != null && categoryId in notSpendingCategories

    fun isFixed(tx: TransactionEntity) = tx.type == TxType.EXPENSE &&
        (placement.billOf(tx) != null || tx.categoryId in fixedCategories)

    /** Tách chi phí cố định với phần còn lại; tổng hai phần bằng tổng chi. */
    fun split(txs: List<TransactionEntity>): SpendingSplit {
        val (fixed, other) = Parts.expand(txs).partition(::isFixed)
        return SpendingSplit(fixed.sumOf(BudgetCalculator::spentOf), other.sumOf(BudgetCalculator::spentOf))
    }

    /** Đặt hạn mức riêng cho chính danh mục cố định (Hóa đơn…), để dành hay nợ thì vẫn tính đủ, nếu không hạn mức đó luôn bằng 0. */
    fun leavesOut(budget: BudgetEntity, tx: TransactionEntity) = (budget.categoryId !in fixedCategories && isFixed(tx)) ||
        (budget.categoryId == null && tx.type == TxType.EXPENSE && isNotSpending(tx.categoryId))
}
