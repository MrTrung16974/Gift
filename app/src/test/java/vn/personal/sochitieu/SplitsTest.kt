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
import vn.personal.sochitieu.domain.SplitMessage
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

    /** Ghi [changes] vào [rows] rồi sửa cho khớp, như Ledger.change. */
    private fun applied(rows: List<TransactionEntity>, changes: List<TransactionEntity> = emptyList()): List<TransactionEntity> {
        fun List<TransactionEntity>.with(new: List<TransactionEntity>) = map { t -> new.find { it.id == t.id } ?: t }
        return rows.with(changes).let { it.with(Splits.repair(it)) }.also { assertTrue("chạy lại không đổi gì", Splits.repair(it).isEmpty()) }
    }

    private val food = tx(1, amount = 600_000, content = "lau", time = at("2026-12-22T19:00:00"))
    private val beer = tx(2, Bank.TIMO, amount = 300_000, content = "bia", time = at("2026-12-22T20:00:00"))
    private val taxi = tx(3, amount = 100_000, content = "taxi", time = at("2026-12-22T22:00:00"))
    private fun List<TransactionEntity>.whole() = Splits.whole(Splits.groupOf(first { it.splitGroup != null }, this))
    private fun List<TransactionEntity>.of(id: Long) = single { it.id == id }
    private fun totals(tx: TransactionEntity) = listOf(tx.amount, tx.owed, tx.reimbursed)

    @Test fun severalExpensesAreAddedUpAndSplitOnce() {
        val rows = listOf(food, beer, taxi, paid(9, 250_000), paid(10, 250_000))
        assertEquals("gần nhất trước", listOf(1L, 3L), Splits.joinable(beer, rows).map { it.id })
        val joined = applied(rows, Splits.together(2, setOf(1, 3), 4, rows))
        assertEquals(listOf(1_000_000L, 750_000L, 0L), totals(joined.whole()))
        assertEquals(listOf(450_000L, 225_000L, 75_000L), (1L..3L).map { joined.of(it).owed })
        assertEquals("gợi ý một lần cho cả nhóm", listOf(1L), Splits.worthAsking(rows[3], joined).map { it.id })
        assertTrue("đang chia chung thì nhóm khác không lấy được", Splits.joinable(tx(7), joined).isEmpty())

        // Gắn vào khoản nào trong nhóm cũng như nhau.
        val back = applied(joined.map { if (it.id == 9L) it.copy(repaysId = 1) else if (it.id == 10L) it.copy(repaysId = 3) else it })
        assertEquals(500_000L, back.sumOf(BudgetCalculator::spentOf))
        assertEquals(listOf(300_000L, 150_000L, 50_000L), (1L..3L).map { back.of(it).reimbursed })
        assertEquals(250_000L, back.sumOf(Splits::remaining))
        assertEquals(listOf(true, true, false), Splits.paidShares(back.whole(), listOf(250_000, 250_000)))
        assertEquals(0L, back.sumOf(ReportBuilder::incomeOf))

        // Bỏ bớt, rồi chỉ còn một khoản.
        val fewer = applied(back, Splits.together(2, setOf(3), 4, back))
        assertEquals(listOf(400_000L, 300_000L, 500_000L), totals(fewer.whole()))
        assertEquals("khoản bị bỏ lại là chi bình thường", listOf(600_000L, 0L, 0L), totals(fewer.of(1)))
        assertEquals("trả dư", 100_000L, Splits.surplus(null, fewer))
        val alone = applied(fewer, Splits.together(2, emptySet(), 2, fewer))
        assertTrue(alone.all { it.splitGroup == null })
        assertEquals(listOf(300_000L, 150_000L, 500_000L), totals(alone.of(2)))
    }

    @Test fun sharedSplitSurvivesEditsAndDeletes() {
        val rows = listOf(food, beer, taxi, paid(9, 250_000).copy(repaysId = 1))
        val joined = applied(rows, Splits.together(1, setOf(2, 3), 4, rows))

        val deleted = applied(joined.filter { it.id != 1L }, Splits.without(1, joined))
        assertEquals("chia đều lại phần còn lại", listOf(400_000L, 300_000L, 250_000L), totals(deleted.whole()))
        assertEquals("tiền trả đi theo nhóm", 2L, deleted.of(9).repaysId)

        val transfer = applied(joined.map { if (it.id == 1L) it.copy(type = TxType.TRANSFER) else it })
        assertEquals(listOf(400_000L, 300_000L, 250_000L), totals(transfer.whole()))
        assertEquals(null, transfer.of(1).splitGroup)

        val undone = applied(joined.filter { it.id != 9L }.map { if (it.splitGroup != null) it.copy(people = 0, owed = 0) else it })
        assertTrue("không chia nữa thì nhóm tan", undone.all { it.splitGroup == null })

        val custom = applied(joined, Splits.spread(Splits.withShares(joined.whole(), listOf(500_000, 200_000))!!, Splits.groupOf(joined.of(1), joined)))
        assertEquals(listOf(500_000L, 200_000L), Splits.sharesOf(custom.whole()))
        val kept = applied(custom, Splits.together(1, setOf(2), 3, custom))
        assertEquals("số nhập tay được giữ", listOf(500_000L, 200_000L), Splits.sharesOf(kept.whole()))
        val small = applied(custom, Splits.together(3, setOf(2), 3, custom))
        assertEquals("không còn đủ thì chia đều", listOf(134_000L, 134_000L), Splits.sharesOf(small.whole()))
    }

    @Test fun pickingExpensesInTheLedger() {
        val other = listOf(tx(5, amount = 50_000), tx(6, amount = 70_000))
        val rows = listOf(food, beer, taxi, paid(9, 250_000)) + other
        assertEquals(setOf(1L, 2L), Splits.select(setOf(1), beer, rows))
        assertEquals(setOf(1L), Splits.select(setOf(1, 2), beer, rows))
        assertEquals("khoản thu", null, Splits.select(setOf(1), rows[3], rows))
        assertEquals("cách quá xa", null, Splits.select(setOf(1), tx(7, time = at("2026-09-01T10:00:00")), rows + tx(7, time = at("2026-09-01T10:00:00"))))

        val joined = applied(rows, Splits.together(1, setOf(2), 4, rows))
        assertEquals("chọn cả nhóm", setOf(1L, 2L, 3L), Splits.select(setOf(3), joined.of(2), joined))
        assertEquals("khoản đã chia chung đại diện", 1L, Splits.opener(setOf(1, 2, 5), joined)?.id)
        val two = applied(joined, Splits.together(5, setOf(6), 2, joined))
        assertEquals("hai nhóm khác nhau", null, Splits.select(setOf(1, 2), two.of(5), two))
    }

    @Test fun sharedSplitNeverLosesADong() {
        val odd = listOf(tx(1, amount = 333_333), tx(2, amount = 77_777), tx(3, amount = 1))
        val joined = applied(odd, Splits.together(1, setOf(2, 3), 3, odd))
        for (sum in listOf(3L, 99_999L, 274_000L, 300_001L, 411_111L, 500_000L)) {
            val all = applied(joined + paid(8, sum / 3).copy(repaysId = 2) + paid(9, sum - sum / 3).copy(repaysId = 1))
            val whole = all.whole()
            assertEquals(sum, whole.reimbursed)
            assertEquals("còn chờ", Splits.remaining(whole), all.sumOf(Splits::remaining))
            assertEquals("chi", BudgetCalculator.spentOf(whole), all.sumOf(BudgetCalculator::spentOf))
            assertEquals("trả dư", (sum - 411_111).coerceAtLeast(0), Splits.surplus(null, all))
        }
    }

    @Test fun sharedSplitAcrossTwoMonthsCountsEachRepaymentOnce() {
        val rows = listOf(
            food.copy(occurredAt = at("2026-12-31T22:00:00")), beer.copy(occurredAt = at("2027-01-01T01:00:00")),
            paid(9, 450_000).copy(occurredAt = at("2027-01-02T10:00:00"), repaysId = 1),
        )
        val all = applied(rows, Splits.together(1, setOf(2), 2, rows))
        fun carried(year: Int, month: Int) = Splits.carried(MonthCycle().range(YearMonth.of(year, month), ZONE), all)
        // 300 nghìn làm giảm chi tháng 12 nhưng nhận ở tháng 1.
        assertEquals(-300_000L to 300_000L, carried(2026, 12) to carried(2027, 1))
    }

    @Test fun namedPeoplePayTheirOwnShare() {
        val named = dinner.copy(names = "Nam;Lan;An")
        fun pay(id: Long, amount: Long, content: String, payer: String = "") = paid(id, amount, content = content).copy(repaysId = 1, payer = payer)
        fun who(vararg incomes: TransactionEntity): List<Boolean> {
            val all = applied(listOf(named) + incomes)
            return Splits.paidBy(all.of(1), all.filter { it.repaysId == 1L })
        }
        assertEquals("theo tên trong nội dung", listOf(false, true, false), who(pay(2, 250_000, "NGUYEN THI LAN chuyen tien")))
        assertEquals("'tien an' không phải bạn An, chưa biết thì không nhận cho ai", listOf(false, false, false), who(pay(2, 250_000, "tra tien an")))
        assertEquals("người dùng chọn", listOf(false, false, true), who(pay(2, 250_000, "tra tien an", "An")))
        assertEquals("chuyển gộp", listOf(true, false, true), who(pay(2, 500_000, "tra tien an", "Nam;An")))
        assertEquals("trả thiếu", listOf(false, false, false), who(pay(2, 100_000, "Nam tra")))
        assertEquals("trả thiếu rồi bù", listOf(true, false, false), who(pay(2, 100_000, "Nam tra"), pay(3, 150_000, "Nam tra not")))
        assertEquals("đủ tổng", listOf(true, true, true), who(pay(2, 750_000, "tra het")))
        val uneven = Splits.withShares(named, listOf(300_000, 200_000, 100_000))!!
        assertEquals("đúng số của một người", listOf(1), Splits.payersOf(pay(2, 200_000, "ck"), uneven))

        assertEquals("bớt người thì bỏ tên cuối", "Nam;Lan", Splits.repair(listOf(named.copy(people = 3, owed = 668_000))).single().names)
        assertEquals("thôi chia", "", Splits.repair(listOf(named.copy(people = 0, owed = 0))).single().names)
        assertEquals("gỡ ra thì bỏ người trả", "", Splits.repair(listOf(pay(2, 1, "x", "Nam"))).single().payer)
        assertEquals(listOf("Lan", "Nam"), Splits.frequentNames(listOf(tx(1).copy(people = 3, names = "Nam;Lan"), tx(2).copy(people = 2, names = "Lan"))))
        val newer = tx(5, amount = 1_000_000, time = at("2026-12-22T22:00:00")).copy(people = 4, owed = 750_000, names = "Hoa;Mai;Tu")
        assertEquals("gợi ý bữa có tên người chuyển", 1L, Splits.waitingFor(paid(9, 250_000, content = "Nam tra"), listOf(named, newer)).first().id)
    }

    @Test fun messageListsExpensesSharesAndAccount() {
        val rows = listOf(food, beer)
        val joined = applied(rows, Splits.together(1, setOf(2), 3, rows)).map { it.copy(names = "Nam;Lan") }
        assertEquals(
            "Chia tiền 22/12 (3 người)\n• lau: 600.000 đ\n• bia: 300.000 đ\nTổng: 900.000 đ · mỗi người 300.000 đ\n\nCần chuyển:\n• Nam: 300.000 đ ✓\n• Lan: 300.000 đ\n\nChuyển khoản: MB 0123",
            SplitMessage.of(joined, listOf(true, false), " MB 0123 ", ZONE),
        )
        assertEquals(
            "Chia tiền 22/12 (3 người) · tổng 900.000 đ\n• Nam: 300.000 đ ✓\n• Lan: 300.000 đ\n\nChuyển khoản: MB 0123",
            SplitMessage.of(joined, listOf(true, false), "MB 0123", ZONE, SplitMessage.Style.SHORT),
        )
        assertEquals(
            "Nhắc chia tiền 22/12:\n• Lan: 300.000 đ\n\nChuyển khoản: MB 0123",
            SplitMessage.of(joined, listOf(true, false), "MB 0123", ZONE, SplitMessage.Style.UNPAID_ONLY),
        )
        val uneven = Splits.withShares(food.copy(people = 3, names = "Nam"), listOf(100_000, 200_000))!!
        assertEquals("Chia tiền 22/12 (3 người)\n• lau: 600.000 đ\n\nPhần của mình: 300.000 đ\nCần chuyển:\n• Nam: 100.000 đ ✓\n• 1 người khác: 200.000 đ", SplitMessage.of(listOf(uneven), listOf(true, false), "", ZONE))
    }

    @Test fun onePaymentSettlesSeveralMeals() {
        val first = tx(1, amount = 300_000, content = "lau", time = at("2026-12-20T19:00:00")).copy(people = 3, owed = 200_000, names = "Nam;Lan")
        val second = tx(2, amount = 400_000, content = "bia", time = at("2026-12-21T19:00:00")).copy(people = 2, owed = 200_000, names = "nam")
        val rows = applied(listOf(first, second, paid(9, 300_000, content = "NGUYEN VAN NAM ck"), paid(10, 300_000, content = "ck"), paid(11, 90_000, content = "Nam ck")))
        assertEquals(listOf("nam" to 300_000L, "Lan" to 100_000L), Splits.debts(rows).map { it.name to it.total })
        val debt = Splits.debts(rows).first()
        assertEquals("nam", Splits.debtFor(rows.of(9), rows)?.name)
        assertEquals("đúng tổng nợ", "nam", Splits.debtFor(rows.of(10), rows)?.name)
        assertEquals("chỉ đủ một bữa", null, Splits.debtFor(rows.of(11), rows))
        assertEquals("Nam ơi, mình gửi lại 2 khoản chia tiền nhé:\n• 20/12 · lau: 100.000 đ\n• 21/12 · bia: 200.000 đ\nTổng: 300.000 đ", SplitMessage.debt(debt, "", ZONE))
        assertEquals("Lan ơi, mình gửi lại khoản chia tiền 20/12 nhé:\n• lau: 100.000 đ\n\nChuyển khoản: MB 1", SplitMessage.debt(Splits.debts(rows).last(), "MB 1", ZONE))

        val done = applied(rows, listOf(Splits.settle(rows.of(9), debt)))
        assertEquals(listOf(100_000L, 200_000L), listOf(done.of(1).reimbursed, done.of(2).reimbursed))
        assertEquals(listOf("Lan" to 100_000L), Splits.debts(done).map { it.name to it.total })
        assertEquals("tiền vào không đổi", 300_000L, Splits.pieces(done.of(9)).sumOf { it.amount })
        assertEquals("không phải thu nhập", 390_000L, done.sumOf(ReportBuilder::incomeOf))
        assertEquals(0L, Splits.surplus(null, done))

        val some = applied(rows, listOf(Splits.settle(rows.of(9).copy(amount = 150_000), debt)))
        assertEquals("trả thiếu: bữa cũ trước", listOf(100_000L, 50_000L), listOf(some.of(1).reimbursed, some.of(2).reimbursed))
        assertEquals(150_000L, Splits.debts(some).first { it.name == "nam" }.total)
        val more = applied(rows, listOf(Splits.settle(rows.of(9).copy(amount = 320_000), debt)))
        assertEquals("trả dư vào bữa cuối", listOf(100_000L, 220_000L), listOf(more.of(1).reimbursed, more.of(2).reimbursed))

        for (gone in listOf(1L, 2L)) {
            val left = applied(done.filter { it.id != gone }, Splits.without(gone, done))
            assertEquals("xóa một bữa: tiền dồn vào bữa còn lại", 300_000L, left.of(3 - gone).reimbursed)
        }
        assertTrue("đổi cả hai: lại là thu", applied(done.map { if (it.id < 3) it.copy(type = TxType.TRANSFER) else it }).of(9).let { it.repaysId == null && it.repayParts == "" && it.payer == "" })
        // Gộp hai bữa sau khi đã trả thì không mất tiền.
        val merged = applied(done, Splits.together(1, setOf(2), 3, done))
        assertEquals(300_000L, merged.whole().reimbursed)
        assertEquals("giảm số tiền nhận", 250_000L, applied(done.map { if (it.id == 9L) it.copy(amount = 250_000) else it }).let { it.of(1).reimbursed + it.of(2).reimbursed })
    }

    @Test fun moneyPaidByOthersIsSplitButNeverCountedAsMine() {
        // Mình trả lẩu 600, Nam trả taxi 200: cả bữa 800, 4 người, mỗi người 200.
        val draft = Splits.addExtra(food.copy(people = 4, names = ";Lan"), "Nam", 200_000, "taxi; về:nhà")
        val rows = applied(listOf(food), Splits.together(1, emptySet(), 4, listOf(food), draft))
        val tx = rows.of(1)
        assertEquals(listOf("Nam", "Lan", ""), Splits.namesOf(tx))
        assertEquals(listOf(Splits.Extra(0, 200_000, "taxi, về:nhà")), Splits.extrasOf(tx))
        assertEquals(800_000L to listOf(200_000L, 200_000L, 200_000L), Splits.totalOf(tx) to Splits.portionsOf(tx))
        assertEquals("Nam trả đủ phần rồi", listOf(0L, 200_000L, 200_000L), Splits.sharesOf(tx))
        assertEquals("chi của mình vẫn là số mình trả", listOf(600_000L, 400_000L), listOf(BudgetCalculator.spentOf(tx), Splits.remaining(tx)))
        assertEquals(listOf(true, false, false), Splits.paidBy(tx, emptyList()))
        assertEquals("Nam không nợ", listOf("Lan" to 200_000L), Splits.debts(rows).map { it.name to it.total })

        val done = applied(rows + paid(9, 400_000).copy(repaysId = 1))
        assertEquals("nhận đủ thì còn đúng phần mình", 200_000L, BudgetCalculator.spentOf(done.of(1)))
        assertEquals("sửa số tiền thì chia lại", listOf(50_000L, 250_000L, 250_000L), Splits.sharesOf(applied(listOf(tx.copy(amount = 800_000))).of(1)))
        assertEquals("thôi chờ", 0L to "", applied(listOf(tx.copy(owed = 0, shares = ""))).of(1).let { it.owed to it.shares })
        assertEquals("không chia", "", Splits.split(tx, 0).extras)
        assertEquals("đổi loại", "", applied(listOf(tx.copy(type = TxType.TRANSFER))).of(1).extras)
    }

    @Test fun whoeverPaidMoreGetsMoneyBack() {
        // Mình 500, Nam 300: mỗi người 200. Mình dư 300, Nam dư 100.
        fun plan(mine: Long, nam: Long) = Splits.planned(Splits.addExtra(food.copy(people = 4, names = "Nam"), "nam", nam, "bia"), mine, 4)
        val both = plan(500_000, 300_000)
        assertEquals(listOf(Splits.Transfer(1, null, 200_000), Splits.Transfer(2, null, 100_000), Splits.Transfer(2, 0, 100_000)), Splits.transfers(both))
        assertEquals(listOf(0L, 200_000L, 100_000L), Splits.sharesOf(both))
        // Mình trả ít hơn phần mình: không ai nợ mình, mình đưa Nam.
        val owing = plan(100_000, 700_000)
        assertEquals(0L to listOf(0L, 0L, 0L), owing.owed to Splits.sharesOf(owing))
        assertEquals(100_000L, Splits.transfers(owing).single { it.from == null }.amount)
        assertTrue("giữ được cách chia dù không chờ ai", Splits.isSettled(applied(listOf(owing.copy(amount = 100_000))).of(1)))
        for (mine in listOf(1L, 99_999L, 333_333L, 1_000_001L)) for (other in listOf(1L, 250_500L, 2_000_000L)) plan(mine, other).let { tx ->
            assertTrue(tx.owed in 0..mine)
            val moved = Splits.transfers(tx)
            fun end(i: Int?) = (if (i == null) mine else if (i == 0) other else 0) + moved.filter { it.from == i }.sumOf { it.amount } - moved.filter { it.to == i }.sumOf { it.amount }
            assertEquals("ai cũng chịu đúng phần mình", Splits.portionsOf(tx), (0..2).map(::end))
            assertEquals(Splits.totalOf(tx), end(null) + Splits.portionsOf(tx).sum())
        }
    }

    @Test fun someoneWhoPaysTwoPeopleStillShowsTheFullShare() {
        // Mình 1 triệu, Nam 400, 6 người: mỗi người 234. Người 6 đưa mình 68, đưa Nam 166.
        val tx = Splits.planned(Splits.addExtra(food.copy(people = 6), "Nam", 400_000, "bia"), 1_000_000, 6)
        assertEquals(listOf(0L, 234_000L, 234_000L, 234_000L, 68_000L), Splits.sharesOf(tx))
        assertEquals("ai cũng trả như nhau", listOf(0L, 234_000L, 234_000L, 234_000L, 234_000L), Splits.givenBy(tx))
        val text = SplitMessage.of(listOf(tx), List(5) { false }, "", ZONE)
        assertTrue(text, text.endsWith("• Nam: không cần chuyển (đã trả hộ 400.000 đ, nhận lại 166.000 đ)\n• 3 người khác: 234.000 đ/người → mình\n• 1 người khác: 234.000 đ (68.000 đ → mình + 166.000 đ → Nam)"))
        assertEquals("chưa đặt tên ai", "Chia tiền 22/12 (4 người)\n• an toi: 1.000.000 đ\n→ Mỗi người: 250.000 đ", SplitMessage.of(listOf(dinner), List(3) { false }, "", ZONE))
    }

    @Test fun peopleAndPortionsFollowWhoPaid() {
        val three = Splits.planned(Splits.addExtra(food.copy(people = 4, names = "Lan;Minh;Nam"), "Nam", 300_000, "bia"), 600_000, 4)
        val fewer = Splits.split(three, 2)
        assertEquals("bớt người thì giữ người đã trả", listOf("Nam") to 0, Splits.namesOf(fewer) to Splits.extrasOf(fewer).single().payer)
        assertEquals(150_000L, fewer.owed)
        assertEquals("người mới, hết chỗ thì thêm người", 5 to "Hà", Splits.addExtra(three, "Hà", 50_000, "xe").let { it.people to Splits.namesOf(it).last() })

        // Phần không đều: Lan 100, Minh 0, Nam 400, mình 400.
        val uneven = Splits.withShares(three, listOf(100_000, 0, 400_000))!!
        assertEquals(listOf(100_000L, 0L, 100_000L), Splits.sharesOf(uneven))
        assertEquals(null, Splits.withShares(three, listOf(900_000, 0, 1)))
        assertEquals("bằng nhau là chia đều", "", Splits.withShares(three, listOf(225_000, 225_000, 225_000))!!.portions)
        val gone = Splits.withShares(Splits.reseated(uneven, listOf(0, 2), listOf("Lan", "Nam")), listOf(100_000, 400_000))!!
        assertEquals(1 to listOf(100_000L, 100_000L), Splits.extrasOf(gone).single().payer to Splits.sharesOf(gone))

        val back = Splits.planned(Splits.removeExtra(gone, 0), 600_000, 3)
        assertEquals("bỏ tiền người khác: phần mỗi người được giữ", listOf(100_000L, 400_000L), Splits.sharesOf(back))
        assertEquals("" to 400_000L, Splits.planned(Splits.removeExtra(Splits.split(three, 3), 0), 600_000, 3).let { it.shares to it.owed })

        // Đã nhập số từng người rồi mới thêm tiền Nam trả.
        val custom = Splits.withShares(food, listOf(100_000, 200_000))!!.copy(names = "Lan;Nam")
        assertEquals(listOf(100_000L, 150_000L), Splits.sharesOf(Splits.planned(Splits.addExtra(custom, "Nam", 50_000, "kem"), 600_000, 3)))
    }

    @Test fun iCanCoverPartOfTheMealMyself() {
        // Lẩu 600, mình chịu riêng 200: còn 400 chia 4, mỗi người 100, phần mình 300.
        val tx = applied(listOf(Splits.planned(Splits.withSolo(food.copy(people = 4, names = "Nam;Lan;Hà"), 200_000), 600_000, 4))).of(1)
        assertEquals(300_000L to listOf(100_000L, 100_000L, 100_000L), tx.owed to Splits.sharesOf(tx))
        assertEquals("sửa số tiền", listOf(150_000L, 150_000L, 150_000L), Splits.sharesOf(applied(listOf(tx.copy(amount = 800_000))).of(1)))
        assertEquals("đổi số người", listOf(200_000L), Splits.sharesOf(Splits.split(tx, 2)))
        assertEquals("chịu hết", 0L, Splits.planned(Splits.withSolo(tx, 900_000), 600_000, 4).owed)
        assertEquals("bỏ phần riêng", listOf(150_000L, 150_000L, 150_000L), Splits.sharesOf(Splits.planned(Splits.withSolo(tx, 0), 600_000, 4)))
        assertEquals(
            "Chia tiền 22/12 (4 người)\n• lau: 600.000 đ\n(Mình chịu riêng 200.000 đ · chia đều 400.000 đ → mỗi người 100.000 đ)\n\nPhần của mình: 300.000 đ\nCần chuyển:\n• Nam: 100.000 đ\n• Lan: 100.000 đ\n• Hà: 100.000 đ",
            SplitMessage.of(listOf(tx), listOf(false, false, false), "", ZONE),
        )
        // Cùng lúc Nam trả 200: cả bữa 800, trừ riêng 200, mỗi người 150.
        val both = Splits.planned(Splits.addExtra(tx, "Nam", 200_000, "xe"), 600_000, 4)
        assertEquals(listOf(150_000L, 150_000L, 150_000L), Splits.portionsOf(both))
        assertEquals("Nam dư 50", listOf(0L, 150_000L, 100_000L), Splits.sharesOf(both))
        assertEquals("bỏ tiền Nam vẫn giữ phần riêng", listOf(100_000L, 100_000L, 100_000L), Splits.sharesOf(Splits.planned(Splits.removeExtra(both, 0), 600_000, 4)))
        val typed = Splits.withShares(tx, listOf(50_000, 60_000, 70_000))!!
        assertEquals("nhập tay thì thôi phần riêng", 0L to listOf(50_000L, 60_000L, 70_000L), typed.solo to Splits.sharesOf(typed))
        assertEquals("nhập đúng số chia đều thì vẫn giữ", 200_000L, Splits.withShares(tx, listOf(100_000, 100_000, 100_000))!!.solo)
    }

    @Test fun groupedExpensesKeepMoneyPaidByOthers() {
        val rows = listOf(food, beer)
        val draft = Splits.addExtra(food.copy(people = 3, names = "Nam;Lan"), "Nam", 300_000, "karaoke")
        val joined = applied(rows, Splits.together(1, setOf(2), 3, rows, draft))
        assertEquals("cả bữa 1,2 triệu, mỗi người 400", listOf(100_000L, 400_000L), Splits.sharesOf(joined.whole()))
        assertEquals(joined.of(1).extras, joined.of(2).extras)
        assertEquals(
            "Chia tiền 22/12 (3 người)\n• lau: 600.000 đ (mình trả)\n• bia: 300.000 đ (mình trả)\n• karaoke: 300.000 đ (Nam trả)\nTổng: 1.200.000 đ · mỗi người 400.000 đ\n\nCần chuyển:\n" +
                "• Nam: 100.000 đ → mình (đã trả hộ 300.000 đ)\n• Lan: 400.000 đ → mình ✓\n\nChuyển khoản: MB 1",
            SplitMessage.of(Splits.groupOf(joined.of(1), joined), listOf(false, true), "MB 1", ZONE),
        )
        val left = applied(joined.filter { it.id != 2L }, Splits.without(2, joined)).of(1)
        assertEquals("xóa một khoản thì chia lại 900", listOf(0L, 300_000L), Splits.sharesOf(left))
        assertEquals("tách ra thì khoản kia sạch", "", applied(joined, Splits.together(1, emptySet(), 3, joined)).of(2).extras)
    }

    @Test fun oneTransferForMealsInTwoMonthsIsCountedOnce() {
        val rows = applied(listOf(
            tx(1, amount = 300_000, time = at("2026-12-20T19:00:00")).copy(people = 2, owed = 150_000, names = "Nam"),
            tx(2, amount = 400_000, time = at("2027-01-02T19:00:00")).copy(people = 2, owed = 200_000, names = "Nam"),
            paid(9, 350_000).copy(occurredAt = at("2027-01-03T10:00:00")),
        ))
        val done = applied(rows, listOf(Splits.settle(rows.of(9), Splits.debts(rows).single())))
        fun carried(year: Int, month: Int) = Splits.carried(MonthCycle().range(YearMonth.of(year, month), ZONE), done)
        assertEquals(-150_000L to 150_000L, carried(2026, 12) to carried(2027, 1))
    }
}
