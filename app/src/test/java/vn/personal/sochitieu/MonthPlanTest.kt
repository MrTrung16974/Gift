package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.PeriodKind
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.ReportPeriod
import vn.personal.sochitieu.domain.ReportWorkbook
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

class MonthPlanTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val month = YearMonth.of(2026, 12)
    private val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
    private fun groupId(name: String) = groups.single { it.name == name }.id
    private val food = CategoryEntity(1, "Ăn uống", planGroupId = groupId("Thực phẩm"))
    private val loose = CategoryEntity(2, "Lặt vặt")
    private fun bill(id: Long, amount: Long, group: String?) =
        MonthlyBillEntity(id, "b$id", amount, dueDay = 25, startMonth = month.toIndex(), planGroupId = group?.let(::groupId))
    private fun income(amount: Long, bank: Bank = Bank.MB) = tx(100, bank, Direction.IN, amount, content = "Luong thang 12")
    private fun plan(txs: List<vn.personal.sochitieu.data.TransactionEntity>, bills: List<MonthlyBillEntity> = emptyList(), of: YearMonth = month, on: LocalDate = today) =
        MonthPlan.build(of, txs, groups, listOf(food, loose), bills, on, ZONE)
    private fun MonthPlan.line(name: String) = lines.single { it.group.name == name }

    @Test fun matchesTheUsersTableWhenRentIsAThirdOfIncome() {
        val p = plan(listOf(income(29_400_000)))
        val percents = p.lines.associate { it.group.name to Math.round(p.percentOfIncome(it.planned)!! * 100).toInt() }
        assertEquals(
            mapOf("Nhà" to 34, "Thực phẩm" to 9, "Đi lại" to 1, "Giải trí" to 3, "Tiết kiệm" to 21, "Quỹ ngắn hạn" to 10,
                "Đầu tư" to 11, "Tiêu dùng" to 10, "Khác" to 0, "Cho nợ" to 0, "Trả nợ" to 0),
            percents,
        )
    }

    @Test fun alwaysSplitsExactlyWhatIsLeftAfterFixedCosts() {
        for (income in listOf(10_000_001L, 20_000_000L, 33_333_333L, 87_654_321L)) {
            val p = plan(listOf(income(income)))
            assertEquals(10_000_000L, p.line("Nhà").planned)
            assertEquals(income, p.lines.sumOf { it.planned })
        }
        val short = plan(listOf(income(4_000_000)))
        assertEquals(-6_000_000L to -6_000_000L, short.pool to short.left)
        assertTrue(short.lines.filterNot { it.isFixed }.all { it.planned == 0L })
        assertNull(plan(emptyList()).percentOfIncome(1))
    }

    @Test fun warnsWhenASpendingShareIsNearlyGoneButNotWhenSavingIsDone() {
        val planned = plan(listOf(income(29_400_000))).line("Thực phẩm").planned
        fun level(spent: Long, bills: List<MonthlyBillEntity> = emptyList()) =
            plan(listOf(income(29_400_000), tx(1, amount = spent, categoryId = 1)), bills).line("Thực phẩm").level
        assertEquals(BudgetCalculator.NONE, level(planned * 79 / 100))
        assertEquals(BudgetCalculator.WARNING, level(planned * 81 / 100))
        assertEquals(BudgetCalculator.EXCEEDED, level(planned + 1))
        assertEquals("tiền giữ cho khoản định kỳ cũng tính", BudgetCalculator.WARNING, level(planned * 50 / 100, listOf(bill(1, planned * 35 / 100, "Thực phẩm"))))

        val saved = plan(listOf(income(29_400_000), tx(1, amount = 28_000_000, type = TxType.SAVING), tx(2, amount = 10_000_000).copy(billId = 1, billMonth = month.toIndex())), listOf(bill(1, 10_000_000, "Nhà")))
        assertEquals(BudgetCalculator.NONE, saved.line("Tiết kiệm").level)
        assertEquals(BudgetCalculator.NONE, saved.line("Nhà").level)
        val invest = MonthPlan.build(month, listOf(income(29_400_000), tx(1, amount = 9_000_000, categoryId = 3)), groups, listOf(CategoryEntity(3, "Đầu tư", planGroupId = groupId("Đầu tư"))), emptyList(), today, ZONE)
        assertEquals(BudgetCalculator.NONE, invest.line("Đầu tư").level)
        assertEquals("chưa có lương thì không báo", BudgetCalculator.NONE, plan(listOf(tx(1, amount = 500_000, categoryId = 1))).line("Thực phẩm").level)
    }

    @Test fun leftoverSubtractsFixedBillsSpendingAndSavingsOnce() {
        val rent = bill(1, 9_000_000, "Nhà")
        val gym = bill(2, 500_000, null)
        val netflix = bill(3, 260_000, "Giải trí")
        val txs = listOf(
            income(30_000_000),
            tx(1, amount = 9_000_000, content = "nha").copy(billId = 1, billMonth = month.toIndex()),
            tx(2, amount = 1_000_000, categoryId = 1),
            tx(3, amount = 300_000, categoryId = 2),
            tx(4, amount = 200_000),
            tx(5, amount = 4_000_000, type = TxType.SAVING),
            tx(6, amount = 5_000_000, type = TxType.TRANSFER, fee = 3_000),
            tx(7, amount = 7_000_000, review = true),
        )
        val p = plan(txs, listOf(rent, gym, netflix))
        assertEquals("nhà đóng 9tr vẫn giữ 10tr, cộng khoản định kỳ chưa xếp", 10_500_000L, p.fixedCost)
        assertEquals(9_000_000L, p.fixedPaid)
        assertEquals(1_000_000L, p.line("Thực phẩm").used)
        assertEquals(4_000_000L, p.line("Tiết kiệm").used)
        assertEquals(3_000L, p.line("Khác").used)
        assertEquals(0L to 260_000L, p.line("Giải trí").let { it.used to it.due })
        assertEquals(500_000L, p.unassigned)
        assertEquals(30_000_000L - 10_500_000 - 1_000_000 - 500_000 - 4_000_000 - 3_000 - 260_000, p.left)
    }

    @Test fun dailyAllowanceKeepsPlannedSavingsAside() {
        val before = plan(listOf(income(29_400_000)))
        val builds = listOf("Tiết kiệm", "Quỹ ngắn hạn", "Đầu tư")
        assertEquals(builds.sumOf { before.line(it).planned }, before.toSave)
        // 23/12 đến 31/12 là 9 ngày, tính cả hôm nay.
        assertEquals((before.left - before.toSave) / 9 / 1_000 * 1_000, before.perDay(today))
        assertEquals(before.left - before.toSave, before.perDay(LocalDate.of(2026, 12, 31)))

        val saved = plan(listOf(income(29_400_000), tx(1, amount = before.line("Tiết kiệm").planned, type = TxType.SAVING)))
        assertEquals("để dành đúng kế hoạch không làm giảm tiền tiêu mỗi ngày", before.perDay(today), saved.perDay(today))
        assertEquals(0L, plan(listOf(income(4_000_000))).perDay(today))
    }

    @Test fun everyLineListsExactlyWhatItsNumbersAreMadeOf() {
        val m = month.toIndex()
        val power = bill(1, 900_000, "Nhà")
        val water = bill(2, 177_000, "Nhà")
        val yearly = bill(3, 12_000_000, "Nhà").copy(startMonth = m - 11, everyMonths = 12, dueMonth = m)
        val gym = bill(4, 500_000, null)
        val txs = listOf(
            income(40_000_000),
            tx(1, amount = 922_967).copy(billId = 1, billMonth = m),
            tx(2, amount = 5_000_000).copy(billId = 3, billMonth = m),
            tx(3, amount = 7_000_000, time = at("2026-12-22T11:00:00")).copy(billId = 3, billMonth = m),
            tx(4, amount = 300_000, categoryId = 1), tx(5, amount = 200_000, categoryId = 2),
            tx(6, amount = 5_003_000, type = TxType.TRANSFER, fee = 3_000), tx(7, amount = 4_000_000, type = TxType.SAVING),
            tx(8, direction = Direction.IN, amount = 1_000_000, type = TxType.SAVING), tx(9, amount = 800_000, categoryId = 1, review = true),
        )
        val p = plan(txs, listOf(power, water, yearly, gym))
        p.lines.forEach { line ->
            assertEquals(line.group.name, line.used, line.entries.sumOf { it.amount })
            assertEquals(line.group.name, line.due, line.dues.sumOf { it.amount })
        }
        assertEquals(p.otherBillsPaid to p.otherBillsDue, p.otherEntries.sumOf { it.amount } to p.otherDues.sumOf { it.amount })
        assertEquals(p.unassigned, p.unassignedEntries.sumOf { it.amount })
        // Kỳ năm đã để dành 11 triệu từ trước nên hai lần đóng 12 triệu chỉ tính 1 triệu.
        assertEquals(mapOf(1L to 922_967L, 2L to 0L, 3L to 1_000_000L), p.line("Nhà").entries.associate { it.tx.id to it.amount })
        assertEquals(listOf("b2"), p.line("Nhà").dues.map { it.bill.name })
    }

    @Test fun payingABillMovesItFromDueToUsed() {
        val bills = listOf(bill(1, 500_000, null), bill(2, 11_000_000, "Nhà"))
        val before = plan(listOf(income(30_000_000)), bills)
        assertEquals("tiền nhà cao hơn 10tr thì tính số thật", 11_500_000L, before.fixedCost)
        val paid = listOf(income(30_000_000), tx(1, amount = 500_000).copy(billId = 1, billMonth = month.toIndex()), tx(2, amount = 11_000_000).copy(billId = 2, billMonth = month.toIndex()))
        assertEquals(before.left, plan(paid, bills).left)
        assertEquals("tháng đã qua không giữ chỗ khoản chưa đóng", 10_000_000L, plan(listOf(income(30_000_000)), bills, on = LocalDate.of(2027, 1, 5)).fixedCost)
    }

    @Test fun yearlyBillCostsTheSameEveryMonth() {
        val m = month.toIndex()
        for ((amount, group) in listOf(12_000_000L to null, 10_000_000L to "Giải trí")) {
            val yearly = bill(1, amount, group).copy(startMonth = m - 11, everyMonths = 12, dueMonth = m)
            fun cost(of: YearMonth, vararg t: vn.personal.sochitieu.data.TransactionEntity): Long {
                val rows = t.toList()
                return plan(rows, of = of).left - plan(rows, listOf(yearly), of).left
            }
            fun paid(time: String) = tx(1, amount = amount, time = at(time)).copy(billId = 1, billMonth = m)
            val months = (11 downTo 0).map { month.minusMonths(it.toLong()) }
            assertEquals("chưa đóng", amount, months.sumOf { cost(it) })
            // Bỏ khoản định kỳ thì giao dịch được tính trọn, nên so thẳng số còn lại.
            for (time in listOf("2026-12-20T10:00:00", "2026-10-20T10:00:00", "2027-01-05T10:00:00")) {
                val row = paid(time)
                val left = (months + month.plusMonths(1)).map { MonthPlan.build(it, listOf(row), groups, listOf(food, loose), listOf(yearly), today, ZONE).left }
                val base = -10_000_000L // Tiền nhà cố định.
                val next = amount / 12 // Tháng 1 đã sang kỳ mới.
                assertEquals(time, amount + next, left.sumOf { base - it })
            }
        }
        val yearly = bill(1, 12_000_000, null).copy(startMonth = m - 2, everyMonths = 12, dueMonth = m)
        assertEquals("theo dõi từ giữa kỳ: tháng đóng bù phần thiếu", 10_000_000L, plan(listOf(tx(1, amount = 12_000_000).copy(billId = 1, billMonth = m)), listOf(yearly)).otherBills)
    }

    @Test fun withdrawingOldSavingsIsNotNegativeSpending() {
        val p = plan(listOf(income(20_000_000), tx(1, direction = Direction.IN, amount = 3_000_000, type = TxType.SAVING)))
        assertEquals(0L, p.line("Tiết kiệm").used)
    }

    @Test fun guessesGroupsFromNames() {
        fun guess(name: String) = MonthPlan.guessGroup(name, groups)?.name
        assertEquals("Nhà", guess("Tiền nhà"))
        assertEquals("Nhà", guess("Hóa đơn"))
        assertEquals("Nhà", guess("Tiền điện"))
        assertEquals("Tiêu dùng", guess("Cước điện thoại"))
        assertEquals("Cho nợ", guess("Cho vay bạn"))
        assertEquals("Trả nợ", guess("Trả góp xe"))
        assertEquals("Thực phẩm", guess("Ăn uống"))
        assertEquals("Thực phẩm", guess("Đi chợ, siêu thị"))
        assertEquals("Giải trí", guess("Netflix"))
        assertNull(guess("Học phí"))
    }

    @Test fun reportCanLookAtOneBank() {
        val txs = listOf(
            income(20_000_000), tx(1, amount = 300_000, categoryId = 1), tx(2, Bank.TECHCOMBANK, amount = 700_000),
            tx(3, amount = 5_003_000, type = TxType.TRANSFER, fee = 3_000, linked = 4), tx(4, Bank.TECHCOMBANK, Direction.IN, 5_000_000, type = TxType.TRANSFER, linked = 3),
            tx(5, amount = 2_000_000, type = TxType.SAVING),
        )
        fun report(bank: Bank?) = PeriodReport.build(ReportPeriod.of(PeriodKind.MONTH, today), txs, listOf(food), emptyList(), today, ZONE, bank)
        val all = report(null)
        val mb = report(Bank.MB)
        val tech = report(Bank.TECHCOMBANK)
        assertEquals(all.expense, mb.expense + tech.expense)
        assertEquals(0L to 700_000L, tech.income to tech.expense)
        assertEquals("cặp chuyển nội bộ vẫn đủ hai đầu", Bank.MB to Bank.TECHCOMBANK, tech.transfers.single().let { it.out!!.bank to it.into!!.bank })
        assertEquals(listOf(20_000_000L - 300_000 - 5_003_000 - 2_000_000, 5_000_000L - 700_000), all.banks.map { it.net })
        assertEquals("bao-cao-thang-2026-12-mb", mb.fileName)
        assertEquals(listOf("Kế hoạch tháng", "Chi theo mục", "Theo thời gian", "Theo ngân hàng", "Giao dịch"), ReportWorkbook.sheets(all, ZONE, plan(txs)).map { it.name })
        assertEquals(3, ReportWorkbook.sheets(mb, ZONE).size)
    }
}
