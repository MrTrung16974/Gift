package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.DailyShare
import vn.personal.sochitieu.domain.DailyShares
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

class DailySharesTest {
    private val today = LocalDate.of(2026, 12, 22) // Tháng có 31 ngày.
    private val groups = listOf(
        PlanGroupEntity(1, "Nhà", fixedAmount = 10_000_000), PlanGroupEntity(2, "Tiêu dùng", percent = 50), PlanGroupEntity(3, "Tiết kiệm", percent = 50, isSavings = true),
    )
    private val categories = listOf(CategoryEntity(1, "Tiền nhà", planGroupId = 1), CategoryEntity(2, "Ăn uống", planGroupId = 2), CategoryEntity(3, "Đầu tư", planGroupId = 3))
    private val shares = DailyShares(groups, categories, emptyList(), ZONE, MonthCycle())
    private val daily = BudgetEntity(1, BudgetPeriod.DAY, null, 0, autoDaily = true)
    private val salary = tx(100, direction = Direction.IN, amount = 20_000_000, time = at("2026-12-01T08:00:00"), content = "Luong thang 12")
    private val before = tx(1, amount = 1_000_000, categoryId = 2, time = at("2026-12-10T08:00:00"))
    private fun spentToday(id: Long, amount: Long, category: Long? = 2) = tx(id, amount = amount, categoryId = category)

    @Test fun sharesWhatTheSalaryPlanGivesToSpendingWhateverIsSpent() {
        // 20 triệu − nhà 10 triệu − để dành 5 triệu = 5 triệu cho cả tháng.
        val expected = DailyShare(161_000, 5_000_000, 31, fromPlan = true)
        assertEquals(expected, shares.of(daily, listOf(daily), listOf(salary, before), today))
        assertEquals("tiêu hôm nay", expected, shares.of(daily, listOf(daily), listOf(salary, before, spentToday(2, 300_000), spentToday(3, 90_000, null)), today))
        assertEquals("trả tiền nhà hôm nay", expected, shares.of(daily, listOf(daily), listOf(salary, before, spentToday(4, 10_000_000, 1)), today))
        assertEquals(
            "hôm sau", expected,
            shares.of(daily, listOf(daily), listOf(salary, before, spentToday(2, 300_000)), today.plusDays(1)),
        )
        assertEquals("tiêu vượt phần được chia", expected, shares.of(daily, listOf(daily), listOf(salary, before.copy(amount = 6_000_000)), today))
        assertNull("chưa có lương", shares.of(daily, listOf(daily), listOf(before), today))
    }

    @Test fun categorySharesItsMonthlyLimitButTotalAlwaysSharesThePlan() {
        val food = daily.copy(id = 2, categoryId = 2)
        val monthly = BudgetEntity(3, BudgetPeriod.MONTH, 2, 3_000_000)
        val txs = listOf(before, spentToday(2, 300_000))
        assertNull("mục chưa có hạn mức tháng", shares.of(food, listOf(food), txs, today))
        assertEquals(DailyShare(96_000, 3_000_000, 31, fromPlan = false), shares.of(food, listOf(food, monthly), txs, today))
        val total = monthly.copy(id = 4, categoryId = null, limitAmount = 6_000_000)
        assertEquals(DailyShare(161_000, 5_000_000, 31, fromPlan = true), shares.of(daily, listOf(daily, total), txs + salary, today))
        assertEquals("số tiền cố định giữ nguyên", 250_000L, shares.limitOf(food.copy(autoDaily = false, limitAmount = 250_000), listOf(monthly), txs, today))
    }

    @Test fun totalLeavesOutMoneyPutAwayButItsOwnLimitCountsIt() {
        val fixed = FixedCosts(groups, categories, emptyList())
        val txs = listOf(salary, before, spentToday(2, 300_000), spentToday(5, 2_000_000, 3))
        val day = BudgetCalculator.range(BudgetPeriod.DAY, today, ZONE)
        assertEquals(300_000L to 2_000_000L, BudgetCalculator.spent(daily, txs, day, fixed) to BudgetCalculator.leftOut(daily, txs, day, fixed))
        assertEquals("hạn mức riêng cho đầu tư", 2_000_000L, BudgetCalculator.spent(daily.copy(categoryId = 3), txs, day, fixed))
        assertEquals("đầu tư đúng kế hoạch không làm đổi mức hôm nay", DailyShare(161_000, 5_000_000, 31, fromPlan = true), shares.of(daily, listOf(daily), txs, today))
    }

    @Test fun totalLeavesOutDebt() {
        val withDebt = groups + PlanGroupEntity(4, "Trả nợ")
        val cats = categories + CategoryEntity(4, "Trả góp", planGroupId = 4) + CategoryEntity(5, "Cho nợ")
        val fixed = FixedCosts(withDebt, cats, emptyList())
        val txs = listOf(salary, before, spentToday(2, 300_000), spentToday(5, 700_000, 4), spentToday(6, 300_000, 5))
        val day = BudgetCalculator.range(BudgetPeriod.DAY, today, ZONE)
        assertEquals(300_000L to 1_000_000L, BudgetCalculator.spent(daily, txs, day, fixed) to BudgetCalculator.leftOut(daily, txs, day, fixed))
        assertEquals("hạn mức riêng", 700_000L, BudgetCalculator.spent(daily.copy(categoryId = 4), txs, day, fixed))
        // Trả nợ, cho nợ không làm đổi phần đã chia cho chi tiêu.
        assertEquals(DailyShare(161_000, 5_000_000, 31, fromPlan = true), DailyShares(withDebt, cats, emptyList(), ZONE, MonthCycle()).of(daily, listOf(daily), txs, today))
        // Có chia phần cho nợ thì phần đó không nằm trong tiền chi tiêu: 10 triệu − 40% để dành − 20% nợ.
        val planned = listOf(groups[0], groups[1].copy(percent = 40), groups[2].copy(percent = 40), PlanGroupEntity(4, "Trả nợ", percent = 20))
        val reserved = DailyShares(planned, cats, emptyList(), ZONE, MonthCycle())
        val expected = DailyShare(129_000, 4_000_000, 31, fromPlan = true)
        assertEquals(expected, reserved.of(daily, listOf(daily), listOf(salary, before), today))
        assertEquals(expected, reserved.of(daily, listOf(daily), listOf(salary, before, spentToday(5, 700_000, 4)), today))
    }

    @Test fun snapshotsUseTheSharedAmount() {
        val food = daily.copy(categoryId = 2)
        val monthly = BudgetEntity(3, BudgetPeriod.MONTH, 2, 6_000_000)
        fun snap(limit: Long, vararg txs: TransactionEntity) = BudgetCalculator.snapshots(
            listOf(food, monthly.copy(limitAmount = limit)), txs.toList(), today, ZONE, MonthCycle(), FixedCosts(groups, categories, emptyList()), shares,
        ).first()
        val ok = snap(15_500_000, before, spentToday(2, 450_000))
        assertEquals(Triple(500_000L, 50_000L, BudgetCalculator.WARNING), Triple(ok.budget.limitAmount, ok.remaining, ok.level))
        val empty = snap(20_000, before)
        assertTrue(empty.nothingToShare)
        assertEquals(BudgetCalculator.NONE, empty.level)
        val over = snap(20_000, before, spentToday(2, 50_000))
        assertEquals(BudgetCalculator.EXCEEDED to 100, over.level to over.percent)
        val waiting = BudgetCalculator.snapshots(listOf(daily), listOf(before, spentToday(2, 50_000)), today, ZONE, MonthCycle(), FixedCosts(groups, categories, emptyList()), shares).single()
        assertTrue(waiting.isWaiting)
        assertEquals(BudgetCalculator.NONE, waiting.level)
    }

    /** Số thật: lương 31,6 triệu, thưởng tháng 13 vào tối 25/12 rồi chuyển đi 23 triệu (nhà 7, tiết kiệm 15, đầu tư 1). */
    @Test fun spendingABonusLeavesTheSalaryPlanAlone() {
        val payday = MonthCycle(26, mapOf(YearMonth.of(2027, 1).toIndex() to LocalDate.of(2026, 12, 24)))
        val january = YearMonth.of(2027, 1)
        val on = LocalDate.of(2026, 12, 26)
        val plan = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        fun id(name: String) = plan.single { it.name == name }.id
        val cats = listOf("Thực phẩm", "Đi lại", "Tiêu dùng", "Quỹ ngắn hạn", "Đầu tư").mapIndexed { i, n -> CategoryEntity(i + 1L, n, planGroupId = id(n)) }
        fun bill(id: Long, amount: Long, group: Long?) = MonthlyBillEntity(id, "b$id", amount, dueDay = 1, startMonth = january.toIndex(), planGroupId = group)
        val bills = listOf(bill(1, 10_000_000, id("Nhà")), bill(2, 1_277_700, null), bill(3, 130_000, id("Giải trí cố định")))
        var next = 1L
        fun out(amount: Long, category: Long?, type: TxType = TxType.EXPENSE, time: String = "2026-12-24T20:00:00") = tx(next++, amount = amount, categoryId = category, type = type, time = at(time))
        fun rent(amount: Long, time: String) = out(amount, null, time = time).copy(billId = 1, billMonth = january.toIndex())
        val salaryOnly = listOf(
            tx(next++, direction = Direction.IN, amount = 31_646_880, time = at("2026-12-24T09:00:00"), content = "Luong thang 12"),
            rent(10_000_000, "2026-12-24T20:27:00"), out(1_323_000, 1), out(43_000, 2), out(510_000, 3),
            out(3_164_688, 4, TxType.SAVING).copy(categorySource = CategorySource.MANUAL), out(3_383_051, 5), out(6_547_739, null, TxType.SAVING),
        )
        val night = "2026-12-25T21:53:00"
        val bonus = tx(next++, direction = Direction.IN, amount = 23_776_718, time = at(night), content = "MC chi thuong thang 13")
        val fromBonus = listOf(rent(7_000_000, night), out(15_000_000, null, TxType.SAVING, night), out(1_000_000, 5, time = night))
        fun month(txs: List<TransactionEntity>) = MonthPlan.build(january, txs, plan, cats, bills, on, ZONE, payday)
        fun today(txs: List<TransactionEntity>) = DailyShares(plan, cats, bills, ZONE, payday).of(daily, listOf(daily), txs, on)!!

        val all = month(salaryOnly + bonus + fromBonus)
        assertEquals("lương trừ nhà 10 triệu và định kỳ khác", 20_369_180L, all.pool)
        assertEquals("phần đem chia không đổi khi có thưởng", month(salaryOnly).lines.map { it.planned }, all.lines.map { it.planned })
        // Bốn khoản chi tiêu được chia 7.207.180 đ, đã tiêu 1.876.000 đ, giữ 130.000 đ.
        assertEquals(5_201_180L, all.left)
        // Tháng lương 24/12 – 25/1 có 33 ngày; khoản định kỳ 130.000 đ không nằm trong hạn mức.
        val expected = DailyShare(214_000, 7_077_180, 33, fromPlan = true)
        assertEquals(expected, today(salaryOnly + bonus + fromBonus))
        assertEquals("chưa tiêu gì", expected, today(salaryOnly.take(1)))
        assertEquals("đã đóng khoản định kỳ", expected, today(salaryOnly + out(130_000, null).copy(billId = 3, billMonth = january.toIndex())))
        assertEquals("nhà, rồi tiết kiệm, quỹ, đầu tư vượt phần được chia", 7_000_000L to 15_933_478L, all.fixedFromExtra to all.fromExtra)
        assertEquals(all.left, all.income - all.fixedFromSalary - (all.flexibleUsed - all.fromExtra) - all.flexibleDue)

        // Không có thưởng thì chuyển thêm vẫn phải trừ vào lương.
        assertEquals(all.left - 7_000_000 - 15_933_478, month(salaryOnly + fromBonus).left)
    }

    @Test fun aBonusDoesNotPayForRegularBillsOrEverydaySpending() {
        val debt = PlanGroupEntity(4, "Trả nợ")
        val withDebt = groups + debt
        val cats = categories + CategoryEntity(4, "Trả nợ", planGroupId = 4)
        val m = YearMonth.of(2026, 12)
        fun bill(id: Long, amount: Long, group: Long) = MonthlyBillEntity(id, "b$id", amount, dueDay = 25, startMonth = m.toIndex(), planGroupId = group)
        // Nhà cố định 10 triệu nhưng tiền nhà và điện hàng tháng đã là 11 triệu; trả góp 2 triệu mỗi tháng.
        val bills = listOf(bill(1, 10_000_000, 1), bill(2, 1_000_000, 1), bill(3, 2_000_000, 4))
        val bonus = tx(50, direction = Direction.IN, amount = 8_000_000, content = "Thuong quy 4")
        fun left(vararg txs: TransactionEntity) = MonthPlan.build(m, listOf(salary) + txs, withDebt, cats, bills, today, ZONE).left
        fun paid(id: Long, amount: Long) = tx(id + 60, amount = amount).copy(billId = id, billMonth = m.toIndex())
        val before = left()
        assertEquals("chỉ nhận thưởng", before, left(bonus))
        assertEquals("đóng khoản hàng tháng", before, left(bonus, paid(1, 10_000_000), paid(2, 1_000_000), paid(3, 2_000_000)))
        assertEquals("tiêu dùng vượt vẫn trừ vào lương", before - 9_000_000, left(bonus, tx(2, amount = 9_000_000, categoryId = 2)))
        assertEquals("cho vay, trả nợ thêm lấy từ thưởng", before, left(bonus, tx(2, amount = 5_000_000, categoryId = 4)))
        assertEquals("hết thưởng thì phần còn lại trừ vào lương", before - 1_000_000, left(bonus, tx(2, amount = 9_000_000, categoryId = 4)))
        assertEquals("không có thưởng", before - 5_000_000, left(tx(2, amount = 5_000_000, categoryId = 4)))
    }
}
