package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.OwnAccountEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.Categorizer
import vn.personal.sochitieu.domain.Csv
import vn.personal.sochitieu.domain.Deduplicator
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.SampleMasker
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TransferMatcher.Result
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatDigitsGrouped
import vn.personal.sochitieu.domain.formatVndCompact
import vn.personal.sochitieu.domain.parser.ParsedTransaction
import vn.personal.sochitieu.work.Work
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZonedDateTime

class DomainTest {
    private val t0 = at("2026-12-22T10:00:59")

    // Chống trùng
    private fun parsed(balance: Long? = null, time: Long = t0, fromText: Boolean = false) =
        ParsedTransaction(Direction.OUT, 500_000, balance, time, fromText, "ck", true)

    @Test fun repostAcrossMinuteBoundaryIsDuplicate() =
        assertTrue(Deduplicator.isDuplicate(parsed(time = t0 + 2_000), t0 + 2_000, listOf(tx(1, time = t0))))

    @Test fun differentBalanceIsARealSecondTransaction() =
        assertFalse(Deduplicator.isDuplicate(parsed(balance = 100), t0 + 1_000, listOf(tx(1, time = t0, balance = 600_100))))

    @Test fun withoutBalanceOrTimeTheWindowIsTwoMinutes() {
        assertTrue(Deduplicator.isDuplicate(parsed(), t0 + 120_000, listOf(tx(1, time = t0))))
        assertFalse(Deduplicator.isDuplicate(parsed(), t0 + 120_001, listOf(tx(1, time = t0))))
    }

    @Test fun sameTextTimeIsDuplicateEvenWhenRepostedLater() =
        assertTrue(Deduplicator.isDuplicate(parsed(5, t0, true), t0 + 3_600_000, listOf(tx(1, time = t0, balance = 5, timeFromText = true))))

    // Chuyển khoản nội bộ
    private val out = tx(1, Bank.MB, Direction.OUT, time = t0)
    private fun incoming(id: Long, delta: Long, bank: Bank = Bank.TIMO) = tx(id, bank, Direction.IN, time = t0 + delta)

    @Test fun matchesInBothArrivalOrders() {
        val into = incoming(2, 30_000)
        assertEquals(Result.Match(out), TransferMatcher.match(into, listOf(out), emptySet()))
        assertEquals(Result.Match(into), TransferMatcher.match(out, listOf(into), emptySet()))
    }

    @Test fun windowIsFiveMinutes() {
        assertTrue(TransferMatcher.match(incoming(2, 299_000), listOf(out), emptySet()) is Result.Match)
        assertEquals(Result.None, TransferMatcher.match(incoming(2, 301_000), listOf(out), emptySet()))
    }

    @Test fun severalCandidatesAreNotAutoMatched() =
        assertTrue(TransferMatcher.match(out, listOf(incoming(2, 1_000), incoming(3, 2_000, Bank.TECHCOMBANK)), emptySet()) is Result.Ambiguous)

    @Test fun splitPairSameBankAndLinkedAreNotMatched() {
        val into = incoming(2, 1_000)
        assertEquals(Result.None, TransferMatcher.match(into, listOf(out), setOf(TransferMatcher.pairOf(2, 1))))
        assertEquals(Result.None, TransferMatcher.match(into.copy(bank = Bank.MB), listOf(out), emptySet()))
        assertEquals(Result.None, TransferMatcher.match(into, listOf(out.copy(linkedTransactionId = 9)), emptySet()))
    }

    @Test fun ownAccountMatchesWholeWordsWithoutAccents() {
        val own = listOf(OwnAccountEntity(1, "Nguyễn Văn A"), OwnAccountEntity(2, "0123456789"))
        assertTrue(TransferMatcher.mentionsOwnAccount("NGUYEN VAN A chuyen tien", own))
        assertTrue(TransferMatcher.mentionsOwnAccount("CT den 0123456789 Timo", own))
        assertFalse(TransferMatcher.mentionsOwnAccount("NGUYEN VAN AN chuyen tien", own))
    }

    // Hạn mức
    @Test fun onlyExpensesAndFeesCount() {
        val b = BudgetEntity(1, BudgetPeriod.DAY, null, 1_000_000)
        val txs = listOf(
            tx(1, amount = 300_000), tx(2, amount = 500_000, type = TxType.TRANSFER, fee = 3_300),
            tx(3, direction = Direction.IN, amount = 900_000), tx(4, amount = 70_000, review = true),
        )
        assertEquals(303_300L, BudgetCalculator.spent(b, txs, BudgetCalculator.range(BudgetPeriod.DAY, t0, ZONE), FixedCosts(emptyList(), emptyList(), emptyList())))
    }

    @Test fun categoryBudgetIgnoresOtherCategories() {
        val b = BudgetEntity(1, BudgetPeriod.DAY, 7, 1_000_000)
        val txs = listOf(tx(1, amount = 10, categoryId = 7), tx(2, amount = 20, categoryId = 8), tx(3, amount = 40))
        assertEquals(10L, BudgetCalculator.spent(b, txs, BudgetCalculator.range(BudgetPeriod.DAY, t0, ZONE), FixedCosts(emptyList(), emptyList(), emptyList())))
    }

    @Test fun fixedCostsAreNotSpendingAgainstALimit() {
        val groups = listOf(PlanGroupEntity(1, "Nhà", fixedAmount = 10_000_000), PlanGroupEntity(2, "Thực phẩm", percent = 9))
        val categories = listOf(
            CategoryEntity(1, "Tiền nhà", planGroupId = 1), CategoryEntity(2, "Ăn uống", planGroupId = 2), CategoryEntity(3, "Hóa đơn", isBill = true),
        )
        val fixed = FixedCosts(groups, categories, listOf(MonthlyBillEntity(1, "Suất ăn", 200_000, 5, categoryId = 2, startMonth = 0)))
        val txs = listOf(
            tx(1, amount = 9_000_000, categoryId = 1), tx(2, amount = 50_000, categoryId = 2), tx(3, amount = 800_000, categoryId = 3),
            tx(4, amount = 200_000, categoryId = 2).copy(billId = 1, billMonth = 24323), tx(5, amount = 30_000),
            tx(6, amount = 500_000, type = TxType.TRANSFER, fee = 3_300),
        )
        val day = BudgetCalculator.range(BudgetPeriod.DAY, t0, ZONE)
        fun check(category: Long?) = BudgetEntity(1, BudgetPeriod.DAY, category, 1_000_000).let {
            BudgetCalculator.spent(it, txs, day, fixed) to BudgetCalculator.leftOut(it, txs, day, fixed)
        }
        assertEquals("tổng chi", 83_300L to 10_000_000L, check(null))
        assertEquals("khoản định kỳ trong danh mục chi tiêu", 50_000L to 200_000L, check(2))
        assertEquals("hạn mức riêng cho hóa đơn", 800_000L to 0L, check(3))
    }

    @Test fun periodBoundaries() {
        val day = BudgetCalculator.range(BudgetPeriod.DAY, t0, ZONE)
        assertTrue(at("2026-12-22T00:00:00") in day)
        assertFalse(at("2026-12-23T00:00:00") in day)
        val week = BudgetCalculator.range(BudgetPeriod.WEEK, at("2026-12-27T23:59:59"), ZONE) // Chủ nhật
        assertEquals(at("2026-12-21T00:00:00") to at("2026-12-28T00:00:00"), week.start to week.end)
        val month = BudgetCalculator.range(BudgetPeriod.MONTH, t0, ZONE)
        assertEquals(at("2026-12-01T00:00:00") to at("2027-01-01T00:00:00"), month.start to month.end)
    }

    @Test fun levels() =
        assertEquals(listOf(0, 1, 1, 2), listOf(79L, 80L, 99L, 100L).map { BudgetCalculator.level(it, 100) })

    @Test fun budgetSnapshotsSplitIncludedExcludedAndTrackPaceAndPreviousPeriod() {
        val groups = listOf(PlanGroupEntity(1, "Nhà", fixedAmount = 10_000_000), PlanGroupEntity(2, "Ăn uống", percent = 30))
        val categories = listOf(
            CategoryEntity(1, "Tiền nhà", planGroupId = 1),
            CategoryEntity(2, "Ăn uống", planGroupId = 2),
        )
        val fixed = FixedCosts(groups, categories, emptyList())
        assertTrue(fixed.isFixedCategory(1))
        assertFalse(fixed.isFixedCategory(2))

        val budgets = listOf(
            BudgetEntity(1, BudgetPeriod.MONTH, null, 10_000_000),
            BudgetEntity(2, BudgetPeriod.MONTH, 2, 3_000_000),
        )
        val txs = listOf(
            // Kỳ hiện tại (tháng 12/2026): ngày 5/12 là ngày thứ 5 / 31
            tx(1, amount = 5_000_000, categoryId = 1, time = at("2026-12-02T09:00:00")), // cố định, bị bỏ qua
            tx(2, amount = 1_500_000, categoryId = 2, time = at("2026-12-03T12:00:00")),
            tx(3, amount = 2_000_000, categoryId = 2, time = at("2026-12-05T18:00:00")),
            tx(4, amount = 300_000, categoryId = null, time = at("2026-12-04T10:00:00")),
            // Kỳ trước (tháng 11/2026)
            tx(5, amount = 2_500_000, categoryId = 2, time = at("2026-11-15T12:00:00")),
            tx(6, amount = 5_000_000, categoryId = 1, time = at("2026-11-02T09:00:00")), // cố định kỳ trước, bỏ qua
        )
        val today = LocalDate.of(2026, 12, 5)
        val snaps = BudgetCalculator.snapshots(budgets, txs, today, ZONE, MonthCycle(), fixed)

        val total = snaps[0]
        assertEquals(3_800_000L, total.spent)
        assertEquals(5_000_000L, total.leftOut)
        assertEquals(2_500_000L, total.previousSpent)
        assertEquals(listOf(3L, 4L, 2L), total.entries.map { it.tx.id })
        assertEquals(listOf(1L), total.excludedEntries.map { it.tx.id })
        assertEquals(31, total.totalDays)
        assertEquals(5, total.elapsedDays)
        assertEquals(27, total.daysLeft)
        assertEquals(BudgetCalculator.NONE, total.level)
        assertTrue("38% ở ngày 5/31 là chi nhanh hơn lịch", total.isFastPace)
        assertEquals(8_000_000L, total.alertThreshold)

        val food = snaps[1]
        assertEquals(3_500_000L, food.spent)
        assertEquals(-500_000L, food.remaining)
        assertEquals(BudgetCalculator.EXCEEDED, food.level)
        assertFalse("đã vượt mức thì không gắn nhãn nhịp nhanh nữa", food.isFastPace)
        assertEquals(2_500_000L, food.previousSpent)
    }

    @Test fun previousPeriodIsComparedOverTheSameNumberOfDays() {
        val txs = listOf(
            tx(1, amount = 2_000_000, time = at("2026-12-03T09:00:00")),
            tx(2, amount = 1_000_000, time = at("2026-11-05T23:59:00")), tx(3, amount = 5_000_000, time = at("2026-11-06T00:00:00")),
        )
        fun on(day: LocalDate, rows: List<vn.personal.sochitieu.data.TransactionEntity> = txs) = BudgetCalculator.snapshots(
            listOf(BudgetEntity(1, BudgetPeriod.MONTH, null, 10_000_000)), rows, day, ZONE, MonthCycle(), FixedCosts(emptyList(), emptyList(), emptyList()),
        ).single().let { Triple(it.previousSpentToDate, it.previousUntil, it.previousSpent) }
        assertEquals(Triple(1_000_000L, LocalDate.of(2026, 11, 5), 6_000_000L), on(LocalDate.of(2026, 12, 5)))
        assertEquals("tháng trước ngắn hơn", LocalDate.of(2026, 11, 30), on(LocalDate.of(2026, 12, 31)).second)
        val lastOfJanuary = listOf(tx(4, amount = 700_000, time = at("2027-01-31T10:00:00")))
        assertEquals("hết tháng 2 thì so trọn tháng 1", Triple(700_000L, LocalDate.of(2027, 1, 31), 700_000L), on(LocalDate.of(2027, 2, 28), lastOfJanuary))
    }

    @Test fun previousRangeFollowsCustomMonthCycle() {
        val cycle = MonthCycle(startDay = 26) // Tháng 1 = 26/12 – 25/1; Tháng 12 = 26/11 – 25/12
        val today = LocalDate.of(2026, 12, 28) // thuộc Tháng 1/2027
        val current = BudgetCalculator.range(BudgetPeriod.MONTH, today, ZONE, cycle)
        val prev = BudgetCalculator.previousRange(BudgetPeriod.MONTH, today, ZONE, cycle)
        assertEquals(at("2026-12-26T00:00:00") to at("2027-01-26T00:00:00"), current.start to current.end)
        assertEquals(at("2026-11-26T00:00:00") to at("2026-12-26T00:00:00"), prev.start to prev.end)
    }

    // Gắn nhãn
    @Test fun longerKeywordWinsAndPartialWordsDoNotMatch() {
        val rules = listOf(CategoryRuleEntity(1, "GRAB", 1), CategoryRuleEntity(2, "GRABFOOD", 2), CategoryRuleEntity(3, "BE", 3))
        assertEquals(2L, Categorizer.categorize("thanh toan GrabFood", rules))
        assertEquals(1L, Categorizer.categorize("grab*A-123", rules))
        assertNull(Categorizer.categorize("BEN THANH", rules))
    }

    // Báo cáo
    @Test fun dailyReportSeparatesTransfers() {
        val txs = listOf(
            tx(1, amount = 503_300, type = TxType.TRANSFER, fee = 3_300, linked = 2),
            tx(2, Bank.TIMO, Direction.IN, type = TxType.TRANSFER, linked = 1),
            tx(3, amount = 200_000, categoryId = 4), tx(4, direction = Direction.IN, amount = 1_000_000),
        )
        val r = ReportBuilder.daily(LocalDate.of(2026, 12, 22), txs, listOf(CategoryEntity(4, "Hóa đơn", true)), ZONE)
        assertEquals(1_000_000L to 203_300L, r.income to r.expense)
        assertEquals(listOf(3L), r.bills.map { it.id })
        assertEquals(500_000L to 3_300L, r.transfers.single().amount to r.transfers.single().fee)
    }

    @Test fun nextReportRun() {
        val nine = LocalTime.of(21, 0)
        fun next(s: String) = Work.nextRun(ZonedDateTime.of(java.time.LocalDateTime.parse(s), ZONE), nine).toLocalDateTime().toString()
        assertEquals("2026-12-22T21:00", next("2026-12-22T20:59:59"))
        assertEquals("2026-12-23T21:00", next("2026-12-22T21:00:00"))
    }

    @Test fun morningReportCoversThePreviousDay() {
        val run = java.time.LocalDate.of(2027, 1, 1)
        assertEquals("2026-12-31", Work.reportDate(run, 9).toString())
        assertEquals("2027-01-01", Work.reportDate(run, 12).toString())
        assertEquals("2027-01-01", Work.reportDate(run, 21).toString())
    }

    // CSV và che mẫu
    @Test fun csvEscapesFormulasAndQuotes() {
        assertEquals("'=SUM(A1)", Csv.cell("=SUM(A1)"))
        assertEquals("\"a,\"\"b\"\"\"", Csv.cell("a,\"b\""))
        assertTrue(Csv.export(listOf(tx(1)), emptyList(), emptyList(), ZONE).startsWith("\uFEFFMã,"))
    }

    @Test fun maskHidesPersonalDataButKeepsShape() {
        val source = "TK 0123456789|GD: -50,000VND 22/12/26 10:00|SD: 1,234,567VND|ND: Trần Văn Bình CT cho NGUYEN VAN C FT26356987654"
        val masked = SampleMasker(listOf("0123456789", "Tran Van Binh")).mask(source)
        listOf("0123456789", "50,000", "1,234,567", "Trần Văn Bình", "NGUYEN VAN C", "26356987654").forEach { assertFalse(it, it in masked) }
        assertTrue("22/12/26 10:00" in masked)
        assertTrue(Regex("""GD: -\d\d,\d{3}VND""").containsMatchIn(masked))
    }

    @Test fun formattingAndPrivacyMasking() {
        assertEquals("1.500.000", formatDigitsGrouped("1500000"))
        assertEquals("500", formatDigitsGrouped("500"))
        assertEquals("1,5 tr", formatVndCompact(1_500_000))
        assertEquals("2 tr", formatVndCompact(2_000_000))
        assertEquals("250k", formatVndCompact(250_000))
        assertEquals("làm tròn, không cắt bớt", listOf("2,8 tỷ", "1 tỷ", "1 tr", "10 tr"), listOf(2_787_870_000L, 999_960_000L, 999_600L, 9_960_000L).map(::formatVndCompact))
        assertEquals("500 đ", formatVndCompact(500))
        assertEquals("•••••• đ", displayVnd(500_000, hidden = true, signedPrefix = "-"))
        assertEquals("-500.000 đ", displayVnd(500_000, hidden = false, signedPrefix = "-"))
    }

    @Test fun monthlyOverviewComputesNetSavingsAndDelta() {
        val txs = listOf(
            tx(1, direction = Direction.IN, amount = 10_000_000, time = at("2026-12-05T09:00:00")),
            tx(2, amount = 4_000_000, time = at("2026-12-10T12:00:00")),
            tx(3, amount = 5_000_000, time = at("2026-11-02T12:00:00")),
            tx(4, amount = 100_000, time = at("2026-12-12T12:00:00"), review = true),
        )
        val m = ReportBuilder.monthlyOverview(YearMonth.of(2026, 12), txs, ZONE)
        assertEquals(10_000_000L, m.income)
        assertEquals(4_000_000L, m.expense)
        assertEquals(6_000_000L, m.net)
        assertEquals(60, m.savingsRate)
        assertEquals(-20, m.expenseDeltaPercent)
        assertEquals(3, m.txCount)
        assertEquals(1, m.reviewCount)
    }

    @Test fun monthlyDeltaComparesTheSameDaysAndNeedsLastMonthsData() {
        val txs = listOf(
            tx(1, amount = 1_000_000, time = at("2026-11-01T12:00:00")), tx(2, amount = 9_000_000, time = at("2026-11-20T12:00:00")),
            tx(3, amount = 2_000_000, time = at("2026-12-02T12:00:00")),
        )
        fun delta(rows: List<vn.personal.sochitieu.data.TransactionEntity>, today: String) =
            ReportBuilder.monthlyOverview(YearMonth.of(2026, 12), rows, ZONE, today = LocalDate.parse(today)).expenseDeltaPercent
        assertEquals("mới ngày 3 thì so với 1 – 3/11", 100, delta(txs, "2026-12-03"))
        assertEquals("hết tháng thì so trọn tháng", -80, delta(txs, "2026-12-31"))
        assertEquals("sổ mới có từ 20/11", null, delta(txs.drop(1), "2026-12-31"))
    }
}
