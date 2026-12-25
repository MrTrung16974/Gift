package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.DailyShare
import vn.personal.sochitieu.domain.DailyShares
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthCycle
import java.time.LocalDate

class DailySharesTest {
    private val today = LocalDate.of(2026, 12, 22) // Còn 10 ngày, kể cả hôm nay.
    private val groups = listOf(
        PlanGroupEntity(1, "Nhà", fixedAmount = 10_000_000), PlanGroupEntity(2, "Tiêu dùng", percent = 50), PlanGroupEntity(3, "Tiết kiệm", percent = 50, isSavings = true),
    )
    private val categories = listOf(CategoryEntity(1, "Tiền nhà", planGroupId = 1), CategoryEntity(2, "Ăn uống", planGroupId = 2), CategoryEntity(3, "Đầu tư", planGroupId = 3))
    private val shares = DailyShares(groups, categories, emptyList(), ZONE, MonthCycle())
    private val daily = BudgetEntity(1, BudgetPeriod.DAY, null, 0, autoDaily = true)
    private val salary = tx(100, direction = Direction.IN, amount = 20_000_000, time = at("2026-12-01T08:00:00"), content = "Luong thang 12")
    private val before = tx(1, amount = 1_000_000, categoryId = 2, time = at("2026-12-10T08:00:00"))
    private fun spentToday(id: Long, amount: Long, category: Long? = 2) = tx(id, amount = amount, categoryId = category)

    @Test fun sharesWhatThePlanLeavesAfterSavingsAndDoesNotShrinkDuringTheDay() {
        // 20 triệu − nhà 10 triệu − để dành 5 triệu − đã tiêu 1 triệu = 4 triệu.
        val expected = DailyShare(400_000, 4_000_000, 10, fromPlan = true)
        assertEquals(expected, shares.of(daily, listOf(daily), listOf(salary, before), today))
        assertEquals("tiêu hôm nay", expected, shares.of(daily, listOf(daily), listOf(salary, before, spentToday(2, 300_000), spentToday(3, 90_000, null)), today))
        assertEquals("trả tiền nhà hôm nay", expected, shares.of(daily, listOf(daily), listOf(salary, before, spentToday(4, 10_000_000, 1)), today))
        assertEquals(
            "hôm sau", DailyShare(411_000, 3_700_000, 9, fromPlan = true),
            shares.of(daily, listOf(daily), listOf(salary, before, spentToday(2, 300_000)), today.plusDays(1)),
        )
        assertNull("chưa có lương", shares.of(daily, listOf(daily), listOf(before), today))
    }

    @Test fun categorySharesItsMonthlyLimitButTotalAlwaysSharesThePlan() {
        val food = daily.copy(id = 2, categoryId = 2)
        val monthly = BudgetEntity(3, BudgetPeriod.MONTH, 2, 3_000_000)
        val txs = listOf(before, spentToday(2, 300_000))
        assertNull("mục chưa có hạn mức tháng", shares.of(food, listOf(food), txs, today))
        assertEquals(DailyShare(200_000, 2_000_000, 10, fromPlan = false), shares.of(food, listOf(food, monthly), txs, today))
        val total = monthly.copy(id = 4, categoryId = null, limitAmount = 6_000_000)
        assertEquals(DailyShare(400_000, 4_000_000, 10, fromPlan = true), shares.of(daily, listOf(daily, total), txs + salary, today))
        assertEquals("số tiền cố định giữ nguyên", 250_000L, shares.limitOf(food.copy(autoDaily = false, limitAmount = 250_000), listOf(monthly), txs, today))
    }

    @Test fun totalLeavesOutMoneyPutAwayButItsOwnLimitCountsIt() {
        val fixed = FixedCosts(groups, categories, emptyList())
        val txs = listOf(salary, before, spentToday(2, 300_000), spentToday(5, 2_000_000, 3))
        val day = BudgetCalculator.range(BudgetPeriod.DAY, today, ZONE)
        assertEquals(300_000L to 2_000_000L, BudgetCalculator.spent(daily, txs, day, fixed) to BudgetCalculator.leftOut(daily, txs, day, fixed))
        assertEquals("hạn mức riêng cho đầu tư", 2_000_000L, BudgetCalculator.spent(daily.copy(categoryId = 3), txs, day, fixed))
        assertEquals("đầu tư đúng kế hoạch không làm đổi mức hôm nay", DailyShare(400_000, 4_000_000, 10, fromPlan = true), shares.of(daily, listOf(daily), txs, today))
    }

    @Test fun totalLeavesOutDebt() {
        val withDebt = groups + PlanGroupEntity(4, "Trả nợ")
        val cats = categories + CategoryEntity(4, "Trả góp", planGroupId = 4) + CategoryEntity(5, "Cho nợ")
        val fixed = FixedCosts(withDebt, cats, emptyList())
        val txs = listOf(salary, before, spentToday(2, 300_000), spentToday(5, 700_000, 4), spentToday(6, 300_000, 5))
        val day = BudgetCalculator.range(BudgetPeriod.DAY, today, ZONE)
        assertEquals(300_000L to 1_000_000L, BudgetCalculator.spent(daily, txs, day, fixed) to BudgetCalculator.leftOut(daily, txs, day, fixed))
        assertEquals("hạn mức riêng", 700_000L, BudgetCalculator.spent(daily.copy(categoryId = 4), txs, day, fixed))
        // Tiền nợ đã ra thật nên số khả dụng giảm từ 4 triệu còn 3 triệu.
        assertEquals(DailyShare(300_000, 3_000_000, 10, fromPlan = true), DailyShares(withDebt, cats, emptyList(), ZONE, MonthCycle()).of(daily, listOf(daily), txs, today))
        // Có chia phần cho nợ thì phần đó được giữ riêng, trả trong kế hoạch không làm đổi mức: 10 triệu − 40% để dành − 20% nợ − 1 triệu.
        val planned = listOf(groups[0], groups[1].copy(percent = 40), groups[2].copy(percent = 40), PlanGroupEntity(4, "Trả nợ", percent = 20))
        val reserved = DailyShares(planned, cats, emptyList(), ZONE, MonthCycle())
        val expected = DailyShare(300_000, 3_000_000, 10, fromPlan = true)
        assertEquals(expected, reserved.of(daily, listOf(daily), listOf(salary, before), today))
        assertEquals(expected, reserved.of(daily, listOf(daily), listOf(salary, before, spentToday(5, 700_000, 4)), today))
    }

    @Test fun snapshotsUseTheSharedAmount() {
        val food = daily.copy(categoryId = 2)
        val monthly = BudgetEntity(3, BudgetPeriod.MONTH, 2, 6_000_000)
        fun snap(limit: Long, vararg txs: TransactionEntity) = BudgetCalculator.snapshots(
            listOf(food, monthly.copy(limitAmount = limit)), txs.toList(), today, ZONE, MonthCycle(), FixedCosts(groups, categories, emptyList()), shares,
        ).first()
        val ok = snap(6_000_000, before, spentToday(2, 450_000))
        assertEquals(Triple(500_000L, 50_000L, BudgetCalculator.WARNING), Triple(ok.budget.limitAmount, ok.remaining, ok.level))
        val empty = snap(1_000_000, before)
        assertTrue(empty.nothingToShare)
        assertEquals(BudgetCalculator.NONE, empty.level)
        val over = snap(1_000_000, before, spentToday(2, 50_000))
        assertEquals(BudgetCalculator.EXCEEDED to 100, over.level to over.percent)
        val waiting = BudgetCalculator.snapshots(listOf(daily), listOf(before, spentToday(2, 50_000)), today, ZONE, MonthCycle(), FixedCosts(groups, categories, emptyList()), shares).single()
        assertTrue(waiting.isWaiting)
        assertEquals(BudgetCalculator.NONE, waiting.level)
    }
}
