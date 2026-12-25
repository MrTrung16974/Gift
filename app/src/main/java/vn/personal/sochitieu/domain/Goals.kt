package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.GoalEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class GoalProgress(
    val goal: GoalEntity,
    val saved: Long,
    /** Số tiền mỗi tháng dùng để dự kiến; 0 nếu chưa biết. */
    val pace: Long,
    /** [pace] lấy từ các tháng đã qua, không phải từ kế hoạch. */
    val paceIsActual: Boolean,
    /** Tháng dự kiến đủ; null nếu đã đủ, chưa biết hoặc quá xa. */
    val finish: YearMonth?,
) {
    val left get() = (goal.target - saved).coerceAtLeast(0)
    val isDone get() = left == 0L
    val fraction get() = if (goal.target > 0) (saved.toDouble() / goal.target).coerceIn(0.0, 1.0).toFloat() else 0f
}

/** Mục tiêu tích lũy: số đã có lúc chốt, cộng tiền vào các khoản của kế hoạch được nối với nó. */
class Goals(
    private val txs: List<TransactionEntity>, private val groups: List<PlanGroupEntity>,
    private val categories: List<CategoryEntity>, private val bills: List<MonthlyBillEntity>, private val zone: ZoneId,
    private val cycle: MonthCycle = MonthCycle(),
) {
    private val groupOfCategory = categories.associate { it.id to it.planGroupId }
    private val billById = bills.associateBy { it.id }
    private val placement = PlanPlacement(groups, categories, bills)

    private class Flow(val groupId: Long, val at: Long, val amount: Long)

    private val flows = Parts.expand(txs.filterNot { it.needsReview }).mapNotNull { tx ->
        val bill = if (MonthlyBills.isPayment(tx)) billById[tx.billId] else null
        val group = bill?.let { it.planGroupId ?: groupOfCategory[it.categoryId] } ?: when (tx.type) {
            TxType.SAVING -> placement.savingGroupOf(tx)
            TxType.EXPENSE -> groupOfCategory[tx.categoryId]
            else -> null
        } ?: return@mapNotNull null
        // Rút tiết kiệm thì mục tiêu giảm theo.
        Flow(group, tx.occurredAt, if (tx.type == TxType.SAVING && tx.direction == Direction.IN) -tx.amount else tx.amount - tx.reimbursed)
    }

    private fun linked(goal: GoalEntity) = groups.filter { it.goalId == goal.id }.map { it.id }.toSet()

    fun saved(goal: GoalEntity): Long {
        val ids = linked(goal)
        return (goal.saved + flows.filter { it.groupId in ids && it.at > goal.since }.sumOf { it.amount }).coerceAtLeast(0)
    }

    fun progress(goal: GoalEntity, today: LocalDate): GoalProgress {
        val ids = linked(goal)
        val saved = saved(goal)
        val month = cycle.monthOf(today)
        fun flowsIn(m: YearMonth): List<Long> {
            val range = cycle.range(m, zone)
            return flows.filter { it.groupId in ids && it.at in range }.map { it.amount }
        }
        // Tháng đầu dùng app thường chỉ có vài ngày số liệu nên không lấy làm mức trung bình.
        val first = txs.minOfOrNull { it.occurredAt }?.let { cycle.monthOf(it.toLocalDate(zone)) }
        val past = (1L..3L).map(month::minusMonths).filter { first != null && it > first }
        val actual = if (past.isEmpty()) 0 else past.sumOf { flowsIn(it).sum() } / past.size
        val pace = if (actual > 0) actual else listOf(month, month.minusMonths(1)).firstNotNullOfOrNull { m ->
            MonthPlan.build(m, txs, groups, categories, bills, today, zone, cycle).lines.filter { it.group.id in ids }.sumOf { it.planned }.takeIf { it > 0 }
        } ?: 0
        val left = goal.target - saved
        val finish = if (left <= 0 || pace <= 0) null else {
            // Chỉ tính tiền gửi: đã rút ra trong tháng không có nghĩa là sẽ gửi bù.
            val thisMonth = (pace - flowsIn(month).filter { it > 0 }.sum()).coerceAtLeast(0)
            val more = (left - thisMonth).coerceAtLeast(0)
            val months = more / pace + if (more % pace > 0) 1 else 0
            if (months > MAX_MONTHS) null else month.plusMonths(months)
        }
        return GoalProgress(goal, saved, pace, actual > 0, finish)
    }

    private companion object { const val MAX_MONTHS = 600L }
}
