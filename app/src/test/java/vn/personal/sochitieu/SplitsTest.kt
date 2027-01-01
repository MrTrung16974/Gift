package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Categorizer
import vn.personal.sochitieu.domain.Refunds
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.PeriodKind
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.PlanIncome
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.ReportPeriod
import vn.personal.sochitieu.domain.Splits
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

class SplitsTest {
    private val dinner = tx(1, amount = 1_000_000, content = "an toi").copy(people = 4, owed = 750_000)
    private fun paid(id: Long, amount: Long, bank: Bank = Bank.MB, content: String = "tra tien an") =
        tx(id, bank, Direction.IN, amount, time = at("2026-12-23T10:00:00"), content = content)

    @Test fun sharesAreRoundedUpButNeverExceedTheBill() {
        assertEquals(250_000L to 750_000L, Splits.share(1_000_000, 4) to Splits.owed(1_000_000, 4))
        assertEquals("làm tròn lên nghìn", 334_000L to 668_000L, Splits.share(1_000_000, 3) to Splits.owed(1_000_000, 3))
        assertEquals(0L to 0L, Splits.share(1_000_000, 0) to Splits.owed(1_000_000, 0))
        for (amount in listOf(1L, 999L, 50_000L, 1_234_567L)) for (n in 2..12) assertTrue(Splits.owed(amount, n) in 0..amount)
    }

    @Test fun everyoneCanOweADifferentAmount() {
        // 1 triệu, 3 người: hai người kia trả 450 và 200 nghìn, phần mình 350 nghìn.
        val uneven = Splits.withShares(dinner.copy(people = 3, owed = 668_000), listOf(450_000, 200_000))!!
        assertEquals(listOf(3L, 650_000L), listOf(uneven.people.toLong(), uneven.owed))
        assertEquals(listOf(450_000L, 200_000L), Splits.sharesOf(uneven))
        assertEquals("chia đều", listOf(250_000L, 250_000L, 250_000L), Splits.sharesOf(dinner))
        assertEquals("chỉ biết tổng", emptyList<Long>(), Splits.sharesOf(dinner.copy(owed = 700_000)))
        for (bad in listOf(emptyList(), listOf(450_000L, 0L), listOf(900_000L, 200_000L))) assertEquals(null, Splits.withShares(dinner, bad))

        // Tiền vào đúng số của một người thì gợi ý khoản này trước, dù có khoản khác mới hơn.
        val taxi = tx(5, amount = 900_000, time = at("2026-12-22T22:00:00")).copy(people = 2, owed = 450_000)
        assertEquals(listOf(1L, 5L), Splits.waitingFor(paid(9, 200_000), listOf(uneven, taxi)).map { it.id })
        assertEquals("số chia đều không còn đúng", listOf(5L, 1L), Splits.waitingFor(paid(9, 334_000), listOf(uneven, taxi)).map { it.id })

        val rows = listOf(uneven, paid(2, 200_000).copy(repaysId = 1))
        val after = Splits.repair(rows).single { it.id == 1L }
        assertEquals(listOf(450_000L, 800_000L), listOf(Splits.remaining(after), BudgetCalculator.spentOf(after)))
        assertEquals(uneven.shares, after.shares)
        assertEquals(listOf(false, true), Splits.paidShares(after, listOf(200_000)))
        assertEquals("trả gộp đủ tổng", listOf(true, true), Splits.paidShares(after.copy(reimbursed = 650_000), listOf(650_000)))
        val same = Splits.withShares(dinner, listOf(300_000, 300_000))!!
        assertEquals("một lần trả chỉ tính cho một người", listOf(true, false), Splits.paidShares(same.copy(reimbursed = 300_000), listOf(300_000)))
        assertEquals("một người chuyển gộp cho hai người", listOf(true, true, false), Splits.paidShares(dinner.copy(reimbursed = 500_000), listOf(500_000)))
        assertEquals("trả thiếu thì chưa tính", listOf(false, false, false), Splits.paidShares(dinner.copy(reimbursed = 200_000), listOf(200_000)))
        assertEquals("chỉ biết tổng", emptyList<Boolean>(), Splits.paidShares(dinner.copy(owed = 700_000, reimbursed = 250_000), listOf(250_000)))

        assertEquals("sửa số tiền: số từng người được giữ", 650_000L, Splits.owedAfter(uneven, 1_200_000))
        assertEquals("chia đều thì tính lại", 900_000L, Splits.owedAfter(dinner, 1_200_000))
        // Tổng trùng với chia đều vẫn là số nhập tay.
        assertEquals(750_000L, Splits.owedAfter(Splits.withShares(dinner, listOf(400_000, 250_000, 100_000))!!, 1_200_000))
        assertEquals("thôi chờ thì bỏ số từng người", "", Splits.repair(listOf(uneven.copy(owed = 0))).single().shares)
        assertEquals("khoản chi nhỏ hơn tổng", "", Splits.repair(listOf(uneven.copy(amount = 500_000))).single().shares)
        assertEquals("đổi loại", "", Splits.repair(listOf(uneven.copy(type = TxType.TRANSFER))).single().shares)
    }

    @Test fun repaymentsReduceTheExpenseAndAreNotIncome() {
        val rows = listOf(dinner, paid(2, 250_000).copy(repaysId = 1), paid(3, 250_000, Bank.TIMO).copy(repaysId = 1), paid(4, 90_000))
        val fixed = Splits.repair(rows).associateBy { it.id }
        assertEquals(setOf(1L), fixed.keys)
        val expense = fixed.getValue(1)
        assertEquals(listOf(500_000L, 250_000L, 500_000L), listOf(expense.reimbursed, Splits.remaining(expense), BudgetCalculator.spentOf(expense)))
        val all = rows.map { fixed[it.id] ?: it }
        assertEquals(90_000L, all.sumOf(ReportBuilder::incomeOf))
        assertTrue("chạy lại không đổi gì", Splits.repair(all).isEmpty())
        // Biến động từng ngân hàng phải đúng với tiền thật ra vào.
        assertEquals(mapOf(Bank.MB to -660_000L, Bank.TIMO to 250_000L), PeriodReport.bankFlows(all).associate { it.bank to it.net })
    }

    @Test fun repairUndoesBrokenLinks() {
        val back = paid(2, 250_000).copy(repaysId = 1)
        assertEquals("khoản chi bị xóa: lại là thu", null, Splits.repair(listOf(back)).single().repaysId)
        val asTransfer = dinner.copy(type = TxType.TRANSFER, reimbursed = 250_000)
        val fixed = Splits.repair(listOf(asTransfer, back)).associateBy { it.id }
        assertEquals(listOf(0L, 0L, 0L), fixed.getValue(1).let { listOf(it.people.toLong(), it.owed, it.reimbursed) })
        assertEquals(null, fixed.getValue(2).repaysId)
        assertEquals("gỡ tiền trả", 0L, Splits.repair(listOf(dinner.copy(reimbursed = 250_000))).single().reimbursed)
        assertEquals("trả dư không làm chi âm", 0L, BudgetCalculator.spentOf(dinner.copy(reimbursed = 1_200_000)))
    }

    @Test fun suggestsMatchingAmountsFirstAndSkipsSalary() {
        val taxi = tx(5, amount = 200_000, time = at("2026-12-22T22:00:00")).copy(people = 2, owed = 100_000)
        val all = listOf(dinner, taxi, tx(6, amount = 90_000))
        assertEquals(listOf(1L, 5L), Splits.waitingFor(paid(9, 250_000), all).map { it.id })
        assertEquals(listOf(5L, 1L), Splits.waitingFor(paid(9, 100_000), all).map { it.id })
        assertEquals("quá lớn so với khoản taxi", listOf(1L), Splits.worthAsking(paid(9, 500_000), all).map { it.id })
        assertTrue(Splits.worthAsking(paid(9, 250_000, content = "Luong thang 12"), all).isEmpty())
        assertEquals(listOf(8L, 7L), Splits.repaymentsFor(dinner, listOf(paid(7, 100_000), paid(8, 250_000), paid(9, 20_000_000, content = "chi luong T12"))).map { it.id })
        val out = tx(20, Bank.TIMO, amount = 250_000, time = at("2026-12-23T10:00:00"))
        assertTrue(TransferMatcher.isCandidate(out, paid(2, 250_000), emptySet()))
        assertTrue("tiền trả lại không bị ghép nội bộ", !TransferMatcher.isCandidate(out, paid(2, 250_000).copy(repaysId = 1), emptySet()))
    }

    @Test fun heldThenRefundedMoneyIsNeitherIncomeNorSpending() {
        val hold = tx(1, amount = 80_000, time = at("2026-12-24T17:54:00"), review = true, content = "MOMO-PAYMENT-0900000000-OQPM298093eE-163693298093")
        val other = tx(2, amount = 80_000, time = at("2026-12-24T17:56:00"), content = "ca phe")
        val back = tx(3, direction = Direction.IN, amount = 80_000, time = at("2026-12-24T17:58:00"), content = "Hoan tien OQRF015888op OQPM298093eE FT26358602095000 REFUND 20261224")
        val all = listOf(hold, other, back)
        assertEquals("theo mã, không phải khoản gần nhất", 1L, Refunds.match(back, all)?.id)
        val linked = listOf(hold.copy(needsReview = false), back.copy(repaysId = 1))
        val done = linked.map { t -> Splits.repair(linked).find { it.id == t.id } ?: t }
        assertEquals(0L to 0L, done.sumOf(ReportBuilder::incomeOf) to done.sumOf(BudgetCalculator::spentOf))
        assertEquals("tiền trong tài khoản không đổi", 0L, PeriodReport.bankFlows(done).single().net)

        val grab = back.copy(content = "GRAB hoan tien chuyen xe")
        assertEquals("không có mã: đúng số tiền", 2L, Refunds.match(grab, all)?.id)
        assertEquals("khác số tiền thì để người dùng chọn", null, Refunds.match(grab.copy(amount = 15_000), all))
        assertEquals("trừ 100, hoàn lại 15 cùng mã", 1L, Refunds.match(back.copy(amount = 15_000), all)?.id)
        assertEquals("chưa tìm được khoản gốc vẫn không phải thu", 0L, ReportBuilder.incomeOf(grab))
        assertEquals("người dùng nói là thu nhập", 80_000L, ReportBuilder.incomeOf(grab.copy(inPlan = false)))
        assertEquals(null, Refunds.match(back.copy(inPlan = false), all))
        assertEquals("bạn trả tiền ăn cũng ghi hoàn tiền", null, Refunds.match(paid(9, 250_000, content = "hoan tien an toi"), listOf(dinner, tx(4, amount = 250_000))))
        assertTrue(listOf("Hoan thue thu nhap ca nhan", "Luong thang 12", "tra tien an").none(Refunds::isRefund))
        assertTrue(!TransferMatcher.isCandidate(tx(8, Bank.TIMO, amount = 80_000, time = back.occurredAt), back, emptySet()))
    }

    @Test fun cardPaymentOnTheInternetIsNotAnInternetBill() {
        val rules = listOf(CategoryRuleEntity(1, "INTERNET", 4))
        assertEquals(null, Categorizer.categorize("GD THE TREN INTERNET SO THE 970407...3497 TAI MOMO", rules))
        assertEquals(4L, Categorizer.categorize("Thanh toan cuoc internet T12", rules))
    }

    @Test fun recognisesSalaryButNotBonusesOrNames() {
        val salary = listOf("Luong thang 12", "Mcredit chi luong T12.2026", "TT LUONG KY 1", "Công ty trả lương", "LUONG 12/2026", "SALARY DEC", "Thanh toan luong thuong ky", "Mcredit chi tra thu nhap T12.2026", "CTY ABC thu nhap thang 12")
        val not = listOf(
            "Thuong Tet 2026", "Luong thuong quy 4", "Luong thang 13", "Mcredit chi dai ngo du lich", "LUONG VAN AN chuyen tien",
            "NGUYEN THI LUONG chuyen tien", "chuyen Luong Thi Hoa", "tra tien an", "hoan tien", "", "Hoan thue thu nhap ca nhan 2026", "Hoan thue thu nhap 2026", "Chi tra thu nhap thang 13",
        )
        assertEquals(emptyList<String>(), salary.filterNot(PlanIncome::isSalary))
        assertEquals(emptyList<String>(), not.filter(PlanIncome::isSalary))
    }

    @Test fun onlySalaryIsPlannedAndChoicesAreRemembered() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        fun income(id: Long, amount: Long, content: String, time: String = "2026-12-05T09:00:00") = tx(id, direction = Direction.IN, amount = amount, content = content, time = at(time))
        fun plan(vararg t: vn.personal.sochitieu.data.TransactionEntity) =
            MonthPlan.build(YearMonth.of(2026, 12), t.toList(), groups, emptyList(), emptyList(), LocalDate.of(2026, 12, 24), ZONE).let { it.income to it.otherIncome }
        val salary = income(1, 30_000_000, "Luong thang 12")
        val bonus = income(2, 8_000_000, "Thuong quy 4")
        assertEquals(30_000_000L to 8_000_000L, plan(salary, bonus))
        assertEquals("bật tay", 38_000_000L to 0L, plan(salary, bonus.copy(inPlan = true)))
        val before = income(3, 30_000_000, "CTY ABC dot 11", "2026-11-05T09:00:00")
        assertEquals(0L to 31_000_000L, plan(before, income(4, 31_000_000, "CTY ABC dot 12")))
        assertEquals("nhớ từ tháng trước", 31_000_000L to 0L, plan(before.copy(inPlan = true), income(4, 31_000_000, "CTY ABC dot 12")))
        assertEquals("tháng 13 không theo lương tháng 12", 30_000_000L to 30_000_000L, plan(salary.copy(inPlan = true), income(5, 30_000_000, "Luong thang 13")))
        fun left(vararg t: vn.personal.sochitieu.data.TransactionEntity) =
            MonthPlan.build(YearMonth.of(2026, 12), t.toList(), groups, emptyList(), emptyList(), LocalDate.of(2026, 12, 24), ZONE).let { it.fromExtra to it.left }
        // Lương 30, nhà 10: còn 20, tiết kiệm 21/65 = 6,461.
        fun deposit(amount: Long) = tx(7, amount = amount, type = TxType.SAVING)
        assertEquals("trong kế hoạch: trừ vào lương", 0L to 14_000_000L, left(salary, bonus, deposit(6_000_000)))
        assertEquals("phần vượt lấy từ thưởng", 5_539_000L to 13_539_000L, left(salary, bonus, deposit(12_000_000)))
        assertEquals("vượt quá cả thưởng", 8_000_000L to 8_000_000L, left(salary, bonus, deposit(20_000_000)))
        assertEquals("không có thưởng", 0L to 8_000_000L, left(salary, deposit(12_000_000)))
        assertEquals("tiền trả lại không phải thu", 30_000_000L to 0L, plan(salary, income(6, 250_000, "tra tien").copy(repaysId = 9)))
    }

    @Test fun everyRepaymentIsSpendableExactlyOnce() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val today = LocalDate.of(2026, 12, 25)
        // Tháng 1 bắt đầu 25/12, bữa ăn 24/12 còn thuộc tháng 12.
        val payday = MonthCycle(26, mapOf(YearMonth.of(2027, 1).toIndex() to today))
        val meal = dinner.copy(occurredAt = at("2026-12-24T19:00:00"))
        fun back(id: Long, amount: Long, day: String, content: String = "tra tien an", to: Long? = 1) =
            tx(id, direction = Direction.IN, amount = amount, time = at("${day}T20:00:00"), content = content).copy(repaysId = to)
        /** Tiền còn được tiêu tăng thêm ở tháng 12 và tháng 1 nhờ [returns]. */
        fun gain(cycle: MonthCycle, vararg returns: TransactionEntity): Pair<Long, Long> {
            fun lefts(rows: List<TransactionEntity>): List<Long> {
                val fixed = Splits.repair(rows).associateBy { it.id }
                val all = rows.map { fixed[it.id] ?: it }
                return listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1)).map { MonthPlan.build(it, all, groups, emptyList(), emptyList(), today, ZONE, cycle).left }
            }
            val (before, after) = lefts(listOf(meal)) to lefts(listOf(meal) + returns)
            return after[0] - before[0] to after[1] - before[1]
        }
        assertEquals("cùng tháng", 250_000L to 0L, gain(MonthCycle(), back(2, 250_000, "2026-12-25")))
        assertEquals("nhận ở tháng lương mới", 0L to 250_000L, gain(payday, back(2, 250_000, "2026-12-25")))
        assertEquals("mỗi tháng một phần", 250_000L to 250_000L, gain(payday, back(2, 250_000, "2026-12-24"), back(3, 250_000, "2026-12-25")))
        assertEquals("trả dư", 1_200_000L to 0L, gain(MonthCycle(), back(2, 1_200_000, "2026-12-25")))
        assertEquals("trả dư, khác tháng", 900_000L to 300_000L, gain(payday, back(2, 900_000, "2026-12-24"), back(3, 300_000, "2026-12-25")))
        assertEquals("hoàn tiền chưa gắn", 0L to 80_000L, gain(payday, back(2, 80_000, "2026-12-25", "hoan tien", null)))
    }

    @Test fun surplusCountsInTheNetAndUnsplitExpensesCanBePicked() {
        val rows = listOf(dinner, paid(2, 1_200_000).copy(repaysId = 1), paid(3, 80_000, Bank.TIMO, "hoan tien"))
        val all = rows.map { t -> Splits.repair(rows).find { it.id == t.id } ?: t }
        val december = YearMonth.of(2026, 12)
        assertEquals("tiền thật tăng 200 nghìn và 80 nghìn", 280_000L, ReportBuilder.monthlyOverview(december, all, ZONE).net)
        fun net(bank: Bank?) = PeriodReport.build(ReportPeriod.of(PeriodKind.MONTH, LocalDate.of(2026, 12, 1)), all, emptyList(), emptyList(), LocalDate.of(2026, 12, 25), ZONE, bank).net
        assertEquals(listOf(280_000L, 200_000L, 80_000L), listOf(net(null), net(Bank.MB), net(Bank.TIMO)))
        val lunch = tx(5, amount = 300_000, content = "an trua")
        assertEquals("chưa chia trước vẫn chọn được", listOf(5L), Splits.recentExpenses(paid(9, 100_000), listOf(lunch, lunch.copy(id = 6, reimbursed = 300_000))).map { it.id })
    }
}
