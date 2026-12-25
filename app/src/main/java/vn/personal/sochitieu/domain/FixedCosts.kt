package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity

/**
 * Chi phí cố định, không tính vào hạn mức chi tiêu: khoản định kỳ, danh mục hóa đơn,
 * và mọi khoản thuộc nhóm có số tiền cố định của Chia lương (Nhà…).
 */
class FixedCosts(groups: List<PlanGroupEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>) {
    private val placement = PlanPlacement(groups, categories, bills)
    private val fixedGroups = groups.filter { it.fixedAmount != null }.map { it.id }.toSet()
    private val fixedCategories = categories.filter { it.isBill || it.planGroupId in fixedGroups }.map { it.id }.toSet()

    fun isFixedCategory(categoryId: Long?) = categoryId != null && categoryId in fixedCategories

    fun isFixed(tx: TransactionEntity) = tx.type == TxType.EXPENSE &&
        (placement.billOf(tx) != null || tx.categoryId in fixedCategories)

    /** Đặt hạn mức riêng cho chính danh mục cố định (Hóa đơn…) thì vẫn tính đủ, nếu không hạn mức đó luôn bằng 0. */
    fun leavesOut(budget: BudgetEntity, tx: TransactionEntity) = budget.categoryId !in fixedCategories && isFixed(tx)
}
