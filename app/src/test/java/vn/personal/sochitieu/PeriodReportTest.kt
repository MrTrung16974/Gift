package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.PeriodKind
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.ReportPeriod
import vn.personal.sochitieu.domain.ReportWorkbook
import vn.personal.sochitieu.domain.Savings
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.Xlsx
import vn.personal.sochitieu.domain.toIndex
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

class PeriodReportTest {
    private val today = LocalDate.of(2026, 12, 23)
    private fun period(kind: PeriodKind, date: LocalDate = today) = ReportPeriod.of(kind, date)
    private fun ReportPeriod.span() = "$from..$to"

    @Test fun periodsCoverWholeWeekMonthAndYear() {
        assertEquals("2026-12-23..2026-12-23", period(PeriodKind.DAY).span())
        assertEquals("tuần bắt đầu thứ Hai", "2026-12-21..2026-12-27", period(PeriodKind.WEEK).span())
        assertEquals("tuần vắt qua năm", "2026-12-28..2027-01-03", period(PeriodKind.WEEK, LocalDate.of(2027, 1, 1)).span())
        assertEquals("2028-02-01..2028-02-29", period(PeriodKind.MONTH, LocalDate.of(2028, 2, 10)).span())
        assertEquals("2026-01-01..2026-12-31", period(PeriodKind.YEAR).span())
    }

    @Test fun comparesOngoingPeriodWithTheSameNumberOfDays() {
        assertEquals("2026-11-01..2026-11-23", period(PeriodKind.MONTH).previous(today).span())
        assertEquals("2026-12-14..2026-12-16", period(PeriodKind.WEEK).previous(today).span())
        assertEquals("kỳ đã hết thì lấy trọn", "2026-10-01..2026-10-31", period(PeriodKind.MONTH, LocalDate.of(2026, 11, 5)).previous(today).span())
        val march30 = LocalDate.of(2027, 3, 30)
        assertEquals("tháng trước ngắn hơn", "2027-02-01..2027-02-28", period(PeriodKind.MONTH, march30).previous(march30).span())
        assertEquals("2026-11-21..2026-11-30", ReportPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)).previous(today).span())
    }

    @Test fun customWholeMonthsMatchTheMonthReport() {
        val nov = YearMonth.of(2026, 11)
        val bills = listOf(MonthlyBillEntity(1, "Tiền điện", 1_000_000, 28, startMonth = nov.toIndex()))
        val rows = listOf(
            tx(1, amount = 800_000, time = at("2026-12-03T10:00:00")).copy(billId = 1, billMonth = nov.toIndex()),
            tx(2, amount = 50_000, time = at("2026-11-10T10:00:00")),
        )
        fun build(p: ReportPeriod) = PeriodReport.build(p, rows, emptyList(), bills, today, ZONE)
        fun custom(from: String, to: String, cycle: MonthCycle = MonthCycle()) = ReportPeriod(PeriodKind.CUSTOM, LocalDate.parse(from), LocalDate.parse(to), cycle)
        val whole = custom("2026-11-01", "2026-11-30")
        assertEquals(850_000L, build(whole).expense)
        assertEquals(build(period(PeriodKind.MONTH, nov.atDay(5))).expense, build(whole).expense)
        val part = build(custom("2026-12-01", "2026-12-10"))
        assertEquals("không trọn tháng vẫn tính ở tháng đóng cho, có ghi chú", 0L to 800_000L, part.expense to part.billsCountedElsewhere)
        assertEquals("2026-10-01..2026-10-31", whole.previous(today).span())
        assertEquals("2026-12-01..2026-12-31", whole.shifted(1).span())
        assertEquals("2026-07-01..2026-08-31", custom("2026-09-01", "2026-10-31").shifted(-1).span())
        assertEquals("theo tháng lương", "2026-09-26..2026-10-25", custom("2026-10-26", "2026-11-25", MonthCycle(26)).shifted(-1).span())
        val long = PeriodReport.buckets(custom("2026-10-20", "2026-12-10"), rows, ZONE)
        assertEquals(listOf("20/10 – 31/10/2026", "Tháng 11/2026", "1/12 – 10/12/2026"), long.map { it.title })
        assertEquals(listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN"), PeriodReport.buckets(period(PeriodKind.WEEK), rows, ZONE).map { it.label })
        assertEquals("Thứ Tư, 23/12", PeriodReport.buckets(period(PeriodKind.DAY), rows, ZONE).last().title)
    }

    @Test fun noComparisonWhenTheBookStartedHalfway() {
        val year = ReportPeriod.of(PeriodKind.YEAR, LocalDate.of(2027, 6, 1))
        val june = LocalDate.of(2027, 6, 30)
        fun delta(first: String) = PeriodReport.build(
            year, listOf(tx(1, amount = 100, time = at(first)), tx(2, amount = 900, time = at("2027-03-01T10:00:00"))), emptyList(), emptyList(), june, ZONE,
        ).expenseDeltaPercent
        assertNull(delta("2026-06-01T10:00:00"))
        assertEquals(800, delta("2026-01-05T10:00:00"))
    }

    @Test fun fixedShareIncludesRentAndBillsWithoutASchedule() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val rent = CategoryEntity(1, "Tiền nhà", planGroupId = groups.first { it.fixedAmount != null }.id)
        val rows = listOf(tx(1, amount = 700, categoryId = 1), tx(2, amount = 200, categoryId = 2), tx(3, amount = 100))
        val split = FixedCosts(groups, listOf(rent, CategoryEntity(2, "Hóa đơn", isBill = true)), emptyList()).split(rows)
        assertEquals(900L to 100L, split.fixed to split.other)
    }

    private val food = CategoryEntity(1, "Ăn uống")
    private val txs = listOf(
        tx(1, amount = 100_000, time = at("2026-12-01T00:00:00"), categoryId = 1),
        tx(2, amount = 50_000, time = at("2026-12-23T23:59:59"), categoryId = 1),
        tx(3, amount = 400_000, time = at("2026-12-10T10:00:00")).copy(content = "=1+1 <a&b>"),
        tx(4, amount = 75_000, time = at("2026-11-05T10:00:00"), categoryId = 1),
        tx(5, amount = 999_000, time = at("2026-11-30T23:59:59"), categoryId = 1),
        tx(6, amount = 2_000_000, time = at("2026-12-11T10:00:00")).copy(type = TxType.TRANSFER, feeAmount = 3_300),
        tx(7, amount = 9_000_000, time = at("2026-12-12T10:00:00"), review = true),
        tx(8, direction = Direction.IN, amount = 5_000_000, time = at("2026-12-05T09:00:00")),
    )
    private fun report(kind: PeriodKind) = PeriodReport.build(period(kind), txs, listOf(food), emptyList(), today, ZONE)

    @Test fun itemsNameWhereTheMoneyWentAndAddUpToTheTotal() {
        val r = report(PeriodKind.MONTH)
        assertEquals(listOf("Chưa phân loại" to 400_000L, "Ăn uống" to 150_000L, "Phí chuyển khoản" to 3_300L), r.items.map { it.name to it.amount })
        assertEquals(r.expense, r.items.sumOf { it.amount })
        assertEquals("chỉ so với 1–23/11", 75_000L, r.items[1].previous)
        assertEquals(listOf(2L, 1L), r.items[1].txs.map { it.id })
        assertEquals(5_000_000L to 1, r.income to r.needsReview)
        assertNull(PeriodReport.percentChange(10, 0))
    }

    @Test fun planItemsUseTheSameGroupsAsTheMonthPlan() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val categories = listOf(CategoryEntity(1, "Ăn uống", planGroupId = 2), CategoryEntity(2, "Hóa đơn", isBill = true))
        fun bill(id: Long, name: String, group: Long?) = MonthlyBillEntity(id, name, 1, 5, categoryId = 2, startMonth = 0, planGroupId = group)
        val bills = listOf(bill(1, "Tiền nhà", 1), bill(2, "Tiền điện", null), bill(3, "YouTube", 4))
        fun paid(id: Long, amount: Long, billId: Long?) = tx(id, amount = amount, categoryId = 2).copy(billId = billId, billMonth = 24323)
        val rows = listOf(
            paid(11, 10_000_000, 1), paid(12, 800_000, 2), paid(13, 80_000, 3), paid(14, 10_000, null),
            tx(15, amount = 1_448_000, categoryId = 1).copy(reimbursed = 905_000), tx(16, amount = 9_000_000, type = TxType.SAVING),
            tx(17, amount = 500_000, type = TxType.TRANSFER, fee = 3_300),
        )
        val r = PeriodReport.build(period(PeriodKind.MONTH), rows, categories, bills, today, ZONE, groups = groups)
        assertEquals(
            listOf("Nhà" to 10_000_000L, "Khoản định kỳ khác" to 800_000L, "Thực phẩm" to 543_000L, "Giải trí cố định" to 80_000L, "Khác" to 3_300L, "Chưa xếp vào khoản nào" to 10_000L),
            r.planItems.map { it.name to it.amount },
        )
        assertEquals(listOf("Tiền nhà", "Tiền điện", "Ăn uống", "YouTube", "Phí chuyển khoản", "Hóa đơn"), r.planItems.flatMap { it.parts }.map { it.name })
        assertEquals(r.expense, r.planItems.sumOf { it.amount })
        val plan = MonthPlan.build(YearMonth.of(2026, 12), rows, groups, categories, bills, today, ZONE)
        val used = plan.lines.filter { !it.group.isSavings && it.used > 0 }.associate { it.group.name to it.used } +
            mapOf("Khoản định kỳ khác" to plan.otherBillsPaid, "Chưa xếp vào khoản nào" to plan.unassigned)
        assertEquals("từng dòng bằng Chia lương", used, r.planItems.associate { it.name to it.amount })
        assertTrue(PeriodReport.build(period(PeriodKind.MONTH), rows, categories, bills, today, ZONE).planItems.isEmpty())
    }

    @Test fun aBillBelongsToTheMonthItIsForNotTheDayItWasPaid() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val nov = YearMonth.of(2026, 11); val dec = YearMonth.of(2026, 12); val jan = YearMonth.of(2027, 1)
        val bills = listOf(MonthlyBillEntity(1, "Tiền điện", 1_000_000, 28, startMonth = nov.toIndex()))
        fun paid(id: Long, amount: Long, day: String, month: YearMonth) = tx(id, amount = amount, time = at("${day}T10:00:00")).copy(billId = 1, billMonth = month.toIndex())
        val rows = listOf(paid(1, 813_832, "2026-12-03", nov), paid(2, 900_000, "2026-12-20", dec), paid(3, 700_000, "2026-12-22", jan))
        fun report(kind: PeriodKind, day: LocalDate) = PeriodReport.build(ReportPeriod.of(kind, day), rows, emptyList(), bills, today, ZONE, groups = groups)
        for ((month, id, amount) in listOf(Triple(nov, 1L, 813_832L), Triple(dec, 2L, 900_000L), Triple(jan, 3L, 700_000L))) {
            val r = report(PeriodKind.MONTH, month.atDay(1))
            assertEquals("$month", listOf(id) to amount, r.txs.map { it.id } to r.expense)
            assertEquals(listOf("Khoản định kỳ khác" to amount), r.planItems.map { it.name to it.amount })
            assertEquals("biểu đồ cộng đúng tổng", amount, r.buckets.sumOf { it.expense })
            val plan = MonthPlan.build(month, rows, groups, emptyList(), bills, today, ZONE)
            assertEquals("Chia lương", amount to 0L, plan.otherBillsPaid to plan.otherBillsDue)
            assertEquals("Sổ chi", amount, ReportBuilder.monthlyOverview(month, rows, ZONE, bills = bills).expense)
        }
        assertEquals("tháng này vẫn phải giữ tiền", 0L to 1_000_000L, MonthPlan.build(dec, rows.take(1), groups, emptyList(), bills, today, ZONE).let { it.otherBillsPaid to it.otherBillsDue })
        val year = report(PeriodKind.YEAR, today)
        assertEquals("cột của năm bằng báo cáo tháng", listOf(813_832L, 900_000L), year.buckets.takeLast(2).map { it.expense })
        assertEquals(year.expense, year.buckets.sumOf { it.expense })
        val paidDay = report(PeriodKind.DAY, LocalDate.of(2026, 12, 3))
        assertEquals("ngày trả chỉ ghi chú", 0L to 813_832L, paidDay.expense to paidDay.billsCountedElsewhere)
        val lastDay = report(PeriodKind.DAY, LocalDate.of(2026, 11, 30))
        assertEquals("tính vào ngày cuối tháng 11", 813_832L to 813_832L, lastDay.expense to lastDay.billsPaidElsewhere)
    }

    @Test fun daysWeeksMonthsAndYearsAddUp() {
        val dec = YearMonth.of(2026, 12)
        val bills = listOf(MonthlyBillEntity(1, "Tiền điện", 1_000_000, 28, startMonth = 0), MonthlyBillEntity(2, "Bảo hiểm", 6_000_000, 5, startMonth = 0, everyMonths = 6, dueMonth = dec.toIndex()))
        val start = LocalDate.of(2025, 11, 1)
        // Mỗi ngày một khoản chi, một khoản thu; cứ 9 ngày một lần đóng cho tháng trước, tháng này hoặc tháng sau.
        val rows = (0L..460L).flatMap { i ->
            val day = start.plusDays(i)
            val time = at("${day}T23:30:00")
            listOfNotNull(
                tx(i * 3 + 1, amount = 1_000 + i, time = time),
                tx(i * 3 + 2, direction = Direction.IN, amount = 2_000 + i, time = time),
                if (i % 9 == 0L) tx(i * 3 + 3, amount = 100_000 + i, time = time).copy(billId = 1 + i % 2, billMonth = YearMonth.from(day).toIndex() + (i / 9 % 3).toInt() - 1) else null,
            )
        }
        val cycles = listOf(MonthCycle(), MonthCycle(5), MonthCycle(26), MonthCycle(26).withStart(dec, LocalDate.of(2026, 11, 24)))
        for (cycle in cycles) {
            fun totals(p: ReportPeriod) = PeriodReport.build(p, rows, emptyList(), bills, today, ZONE).let {
                assertEquals("${p.label}: biểu đồ", if (p.kind == PeriodKind.DAY) it.expense else it.buckets.sumOf { b -> b.expense }, it.expense)
                it.income to it.expense
            }
            fun sum(list: List<Pair<Long, Long>>) = list.sumOf { it.first } to list.sumOf { it.second }
            fun days(from: LocalDate, to: LocalDate) = generateSequence(from) { d -> d.plusDays(1).takeIf { it <= to } }.map { totals(ReportPeriod.of(PeriodKind.DAY, it, cycle)) }.toList()
            val year = ReportPeriod.of(PeriodKind.YEAR, cycle.start(YearMonth.of(2026, 1)), cycle)
            val months = (1..12).map { ReportPeriod.of(PeriodKind.MONTH, cycle.start(YearMonth.of(2026, it)), cycle) }
            assertEquals("$cycle: 12 tháng bằng năm", totals(year), sum(months.map(::totals)))
            months.forEach { assertEquals("$cycle: các ngày bằng ${it.label}", totals(it), sum(days(it.from, it.to))) }
            var week = ReportPeriod.of(PeriodKind.WEEK, year.from, cycle)
            while (week.from <= year.to) {
                assertEquals("$cycle: 7 ngày bằng ${week.label}", totals(week), sum(days(week.from, week.to)))
                week = week.shifted(1)
            }
        }
    }

    @Test fun repaymentOfALateBillIsCountedOnce() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val nov = YearMonth.of(2026, 11); val dec = YearMonth.of(2026, 12)
        val bills = listOf(MonthlyBillEntity(1, "Tiền điện", 1_000_000, 28, startMonth = nov.toIndex(), endMonth = nov.toIndex()))
        val bill = tx(1, amount = 800_000, time = at("2026-12-03T10:00:00")).copy(billId = 1, billMonth = nov.toIndex(), owed = 300_000, reimbursed = 300_000)
        val back = tx(2, direction = Direction.IN, amount = 300_000, time = at("2026-12-04T10:00:00")).copy(repaysId = 1)
        fun left(month: YearMonth, vararg t: TransactionEntity) = MonthPlan.build(month, t.toList(), groups, emptyList(), bills, today, ZONE).left
        val left = listOf(nov, dec).map { left(it, bill, back) - left(it, bill.copy(id = 9, amount = 0, owed = 0, reimbursed = 0)) }
        assertEquals(listOf(-800_000L, 300_000L), left)
    }

    @Test fun depositsCanGoToTheShortTermFund() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val categories = listOf(CategoryEntity(1, "Ăn uống", planGroupId = 2), CategoryEntity(2, "Quỹ ngắn hạn", planGroupId = 6))
        val big = tx(1, amount = 6_547_739, type = TxType.SAVING)
        val small = tx(2, amount = 3_164_688, type = TxType.SAVING)
        fun check(vararg rows: TransactionEntity): Map<String, Long> {
            val plan = MonthPlan.build(YearMonth.of(2026, 12), rows.toList(), groups, categories, emptyList(), today, ZONE)
            val r = PeriodReport.build(period(PeriodKind.MONTH), rows.toList(), categories, emptyList(), today, ZONE, groups = groups)
            val used = plan.lines.filter { it.used > 0 }.associate { it.group.name to it.used }
            assertEquals("hai danh sách khớp nhau", used, r.savingItems.toMap())
            assertEquals("không phải chi", 0L, r.expense)
            return used
        }
        assertEquals(mapOf("Tiết kiệm" to 9_712_427L), check(big, small))
        val toFund = small.copy(categoryId = 2, categorySource = CategorySource.MANUAL)
        assertEquals(mapOf("Tiết kiệm" to 6_547_739L, "Quỹ ngắn hạn" to 3_164_688L), check(big, toFund))
        assertEquals("rút từ quỹ", mapOf("Quỹ ngắn hạn" to 2_164_688L), check(toFund, toFund.copy(id = 3, direction = Direction.IN, amount = 1_000_000)))
        assertEquals("từ khóa tự gắn thì không theo", mapOf("Tiết kiệm" to 3_164_688L), check(small.copy(categoryId = 2, categorySource = CategorySource.KEYWORD)))
        assertEquals("nhóm chi thì không theo", mapOf("Tiết kiệm" to 3_164_688L), check(small.copy(categoryId = 1, categorySource = CategorySource.MANUAL)))
    }

    @Test fun bucketsMatchTheTotals() {
        assertEquals(31, report(PeriodKind.MONTH).buckets.size)
        assertEquals(report(PeriodKind.MONTH).expense, report(PeriodKind.MONTH).buckets.sumOf { it.expense })
        val year = report(PeriodKind.YEAR)
        assertEquals(12, year.buckets.size)
        assertEquals(year.expense, year.buckets.sumOf { it.expense })
        assertEquals(7, report(PeriodKind.DAY).buckets.size)
        val custom = ReportPeriod(PeriodKind.CUSTOM, LocalDate.of(2026, 11, 20), LocalDate.of(2027, 1, 5))
        assertEquals("tháng bị cắt ở hai đầu", listOf(999_000L, 553_300L, 0L), PeriodReport.buckets(custom, txs, ZONE).map { it.expense })
    }

    @Test fun savingsAreNeitherIncomeNorSpending() {
        val rows = listOf(
            tx(1, amount = 3_000_000, type = TxType.SAVING), tx(2, direction = Direction.IN, amount = 1_000_000, type = TxType.SAVING), tx(3, amount = 20_000),
        )
        val r = PeriodReport.build(period(PeriodKind.MONTH), rows, emptyList(), emptyList(), today, ZONE)
        assertEquals(listOf(0L, 20_000L, 3_000_000L, 1_000_000L), listOf(r.income, r.expense, r.savingsIn, r.savingsOut))
    }

    @Test fun moneySetAsideIsNotLeftOver() {
        val income = tx(1, direction = Direction.IN, amount = 10_000_000)
        val deposit = tx(2, amount = 10_000_000, type = TxType.SAVING)
        fun withdraw(amount: Long) = tx(3, direction = Direction.IN, amount = amount, type = TxType.SAVING)
        fun nets(vararg rows: TransactionEntity) = listOf(
            PeriodReport.build(period(PeriodKind.MONTH), rows.toList(), emptyList(), emptyList(), today, ZONE).net,
            ReportBuilder.monthlyOverview(YearMonth.of(2026, 12), rows.toList(), ZONE).net,
        )
        assertEquals("gửi hết tiền thu", listOf(0L, 0L), nets(income, deposit))
        assertEquals("rút lại một phần", listOf(4_000_000L, 4_000_000L), nets(income, deposit, withdraw(4_000_000)))
        assertEquals("gửi rồi rút hết", listOf(0L, 0L), nets(deposit, withdraw(10_000_000)))
        assertEquals("rút sổ cũ không phải thu", listOf(0L, 0L), nets(withdraw(3_000_000)))
    }

    @Test fun recognisesSavingsFromTheContent() {
        fun type(d: Direction, s: String) = Savings.typeOf(d, s)
        listOf("Gửi tiết kiệm online", "gui tich kiem thang 12", "MO SO TIET KIEM", "Tiền gửi có kỳ hạn 6 tháng").forEach { assertEquals(it, TxType.SAVING, type(Direction.OUT, it)) }
        listOf("Tat toan so tiet kiem", "Tra goc va lai tiet kiem", "rut tiet kiem").forEach { assertEquals(it, TxType.SAVING, type(Direction.IN, it)) }
        assertEquals("lãi là thu nhập", TxType.INCOME, type(Direction.IN, "Tra lai tiet kiem thang 12"))
        assertEquals(TxType.EXPENSE, type(Direction.OUT, "Tat toan khoan vay"))
        assertEquals(TxType.EXPENSE, type(Direction.OUT, "tien gui xe"))
    }

    @Test fun savingsMoneyComingBackIsNeverIncome() {
        fun type(s: String) = Savings.typeOf(Direction.IN, s)
        val saving = listOf(
            "Tiet kiem online, lai suat 5.2%", "Mo so tiet kiem tra lai cuoi ky", "Chuyển lại tiền tiết kiệm", "Chuyen lai tien tiet kiem",
            "Rut tien gui AZ-123456789", "Tra goc tien gui 123456789", "Tat toan TK 123456789", "Tat toan tai khoan tich luy",
        )
        assertEquals("vẫn bị ghi là thu", emptyList<String>(), saving.filter { type(it) != TxType.SAVING })
        val income = listOf(
            "Tra lai tiet kiem, lai suat 5.2%", "Lai tien gui thang 12", "Trả lãi tiền gửi số 123", "Tat toan khoan vay", "Tat toan TK vay 123",
            "Tien gui xe thang 12", "Luong thang 12",
        )
        assertEquals("thu thật bị bỏ sót", emptyList<String>(), income.filter { type(it) != TxType.INCOME })
    }

    @Test fun mbReportsBothSidesOfADeposit() {
        val real = listOf("Mo tien gui so cuoi ky: AZ-123456789 cua Nguyen Van A", "Mo tien gui so: AZ-123456789 cua Nguyen Van A", "Mo tien gui so tich luy 123456789 cua Nguyen Van A")
        real.forEach {
            assertEquals(it, TxType.SAVING, Savings.typeOf(Direction.OUT, it))
            assertTrue(it, Savings.isSavingsAccountSide(Direction.IN, it))
            assertTrue(it, !Savings.isSavingsAccountSide(Direction.OUT, it))
        }
        assertTrue(Savings.isSavingsAccountSide(Direction.OUT, "Tat toan tien gui so 123456789"))
        assertTrue(Savings.isSavingsAccountSide(Direction.IN, "NOP THEM VAO TIEN GUI SO TICH LUY AC-123 CUA A"))
        assertTrue(!Savings.isSavingsAccountSide(Direction.OUT, "NOP THEM VAO TIEN GUI SO TICH LUY AC-123 CUA A"))
        assertTrue(!Savings.isSavingsAccountSide(Direction.IN, "Tat toan tien gui so 123456789"))
        assertTrue("trả lãi không phải mở sổ", !Savings.isSavingsAccountSide(Direction.IN, "Tra lai tien gui so 123456789"))
        assertEquals(TxType.INCOME, Savings.typeOf(Direction.IN, "Tra lai tien gui so 123456789"))
        assertTrue(!Savings.isSavingsAccountSide(Direction.IN, "Mcredit chi dai ngo du lich"))
    }

    @Test fun workbookIsWritten() {
        val file = File("build/test-output/bao-cao.xlsx").apply { parentFile!!.mkdirs() }
        file.outputStream().use { Xlsx.write(it, ReportWorkbook.sheets(report(PeriodKind.MONTH), ZONE)) }
        assertTrue(file.length() > 1000)
        assertEquals("a&amp;&lt;b&gt; ", Xlsx.escape("a&<b>\u0001"))
    }
}
