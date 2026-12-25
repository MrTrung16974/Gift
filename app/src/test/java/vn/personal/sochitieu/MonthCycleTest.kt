package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.BillState
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.PeriodKind
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.ReportPeriod
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

class MonthCycleTest {
    private val dec = YearMonth.of(2026, 12)
    private val jan = YearMonth.of(2027, 1)
    private val payday = MonthCycle(26)
    /** Lương tháng 1 về sớm một ngày. */
    private val early = payday.withStart(jan, LocalDate.of(2026, 12, 25))
    private fun MonthCycle.span(m: YearMonth) = "${start(m)}..${end(m)}"

    @Test fun defaultIsTheCalendarMonth() {
        assertEquals("2028-02-01..2028-02-29", MonthCycle().span(YearMonth.of(2028, 2)))
        assertNull(MonthCycle().daysText(dec))
        assertEquals(dec, MonthCycle().monthOf(LocalDate.of(2026, 12, 31)))
    }

    @Test fun oneMonthCanStartEarlyAndThePreviousOneEndsEarly() {
        assertEquals("2026-12-26..2027-01-25", payday.span(jan))
        assertEquals("2026-12-25..2027-01-25", early.span(jan))
        assertEquals("2026-11-26..2026-12-24", early.span(dec))
        assertEquals("2027-01-26..2027-02-25", early.span(jan.plusMonths(1)))
        assertEquals(dec to jan, payday.monthOf(LocalDate.of(2026, 12, 25)) to early.monthOf(LocalDate.of(2026, 12, 25)))
        assertEquals("lương về sớm thì chỉnh tháng sắp tới", jan to dec, payday.nearestStart(LocalDate.of(2026, 12, 25)) to payday.nearestStart(LocalDate.of(2026, 12, 5)))
        assertEquals("trở về thường lệ thì bỏ ngoại lệ", payday, early.withStart(jan, LocalDate.of(2026, 12, 26)))
    }

    @Test fun everyDayBelongsToExactlyOneMonth() {
        for (day in 1..31) {
            var cycle = MonthCycle(day)
            (0L..12L).forEach { i -> dec.plusMonths(i).let { cycle = cycle.withStart(it, cycle.usualStart(it).plusDays(if (i % 2 == 0L) 10 else -10)) } }
            generateSequence(LocalDate.of(2026, 11, 1)) { it.plusDays(1) }.take(500).forEach { date ->
                val month = cycle.monthOf(date)
                assert(date in cycle.start(month)..cycle.end(month)) { "$day $date $month" }
            }
        }
    }

    @Test fun reportsPlanAndYearChartUseTheSameDays() {
        val today = LocalDate.of(2026, 12, 25)
        val food = CategoryEntity(1, "Ăn uống", planGroupId = 2)
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val txs = listOf(
            tx(1, direction = Direction.IN, amount = 30_000_000, time = at("2026-12-25T09:00:00"), content = "Luong thang 12"),
            tx(2, amount = 100_000, time = at("2026-12-24T23:00:00"), categoryId = 1),
            tx(3, amount = 200_000, time = at("2026-12-25T12:00:00"), categoryId = 1),
        )
        val period = ReportPeriod.of(PeriodKind.MONTH, today, early)
        assertEquals("Tháng 1/2027 (25/12 – 25/1)", period.label)
        assertEquals("bao-cao-thang-2027-01", period.fileName)
        assertEquals("2026-11-26..2026-11-26", period.previous(today).let { "${it.from}..${it.to}" })
        val plan = MonthPlan.build(jan, txs, groups, listOf(food), emptyList(), today, ZONE, early)
        assertEquals(30_000_000L to 200_000L, plan.income to plan.flexibleUsed)
        assertEquals(32L, plan.daysLeft(today))
        assertEquals(200_000L, PeriodReport.build(period, txs, listOf(food), emptyList(), today, ZONE).expense)
        val year = PeriodReport.build(ReportPeriod.of(PeriodKind.YEAR, today, early), txs, listOf(food), emptyList(), today, ZONE)
        assertEquals(12, year.buckets.size)
        assertEquals("T1" to 200_000L, year.buckets.first().let { it.label to it.expense })
    }

    @Test fun eachBillIsHeldOnceInTheMonthItsDueDateFallsIn() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val bills = listOf(28, 5).mapIndexed { i, day -> MonthlyBillEntity(i + 1L, "b$day", 100_000, dueDay = day, startMonth = dec.toIndex() - 5) }
        fun due(vararg paid: Int) = MonthPlan.build(
            jan, paid.map { tx(it.toLong(), amount = 100_000, time = at("2026-12-28T10:00:00")).copy(billId = 1, billMonth = it) },
            groups, emptyList(), bills, LocalDate.of(2026, 12, 28), ZONE, payday,
        )
        assertEquals(200_000L, due().otherBillsDue)
        assertEquals("hạn 28/12 đã đóng, còn hạn 5/1", 100_000L to 100_000L, due(jan.toIndex()).let { it.otherBillsPaid to it.otherBillsDue })
    }

    /** 26 nhận lương: tiền đóng từ hôm đó là của tháng 1, ở mọi nơi trong app. */
    @Test fun changingTheStartDayMovesPaymentsIntoTheNewMonth() {
        val cycle = payday.withStart(jan, LocalDate.of(2026, 12, 24))
        val d = dec.toIndex(); val j = jan.toIndex()
        fun paid(id: Long, day: String, month: Int) = tx(id, amount = 100_000, time = at("${day}T10:00:00")).copy(billId = 1, billMonth = month)
        fun move(bill: MonthlyBillEntity, vararg t: vn.personal.sochitieu.data.TransactionEntity, to: MonthCycle = cycle, from: MonthCycle = MonthCycle()) =
            MonthlyBills.moveTo(to, from, bill, t.toList(), ZONE)
        fun status(bill: MonthlyBillEntity, month: Int, t: vn.personal.sochitieu.data.TransactionEntity, today: String) =
            MonthlyBills.statuses(listOf(bill), month, listOf(t), LocalDate.parse(today), ZONE, cycle).singleOrNull()?.state

        for (dueDay in listOf(5, 20, 25, 28)) {
            val bill = MonthlyBillEntity(1, "điện", 1_000_000, dueDay = dueDay, startMonth = d)
            val payment = paid(1, "2026-12-24", d)
            val (moved, months) = move(bill, payment)
            assertEquals("hạn $dueDay", mapOf(1L to j) to j, months to moved.startMonth)
            val after = payment.copy(billMonth = j)
            assertEquals(listOf(null, BillState.PAID, BillState.UPCOMING), listOf(d, j, j + 1).map { status(moved, it, after, "2026-12-25") })
            assertTrue("không nhắc lại trong tháng 1", MonthlyBills.needingAttention(listOf(moved), listOf(after), LocalDate.of(2027, 1, 15), cycle).isEmpty())
            val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
            val plan = MonthPlan.build(jan, listOf(after), groups, emptyList(), listOf(moved), LocalDate.of(2026, 12, 25), ZONE, cycle)
            assertEquals(100_000L to 0L, plan.otherBillsPaid to plan.otherBillsDue)
            assertEquals("đổi về ngày 1 thì trở lại như cũ", mapOf(1L to d) to d, move(moved, after, to = MonthCycle(), from = cycle).let { (b, m) -> m to b.startMonth })
        }

        val youtube = MonthlyBillEntity(1, "youtube", 80_000, dueDay = 1, startMonth = d)
        assertEquals("đóng trước ngày lương vẫn là tháng 12", youtube to emptyMap<Long, Int>(), move(youtube, paid(1, "2026-12-20", d)))
        val vps = youtube.copy(everyMonths = 12, dueMonth = d)
        assertEquals("kỳ dài giữ ngày đến hạn", vps to emptyMap<Long, Int>(), move(vps, paid(1, "2026-12-24", d)))
        val late = vps.copy(dueDay = 28)
        assertEquals(LocalDate.of(2026, 12, 28), MonthlyBills.dueDate(move(late).first, move(late).first.dueMonth!!, cycle))
        // Chỉnh riêng một tháng không đụng tới tháng người dùng đã tự chọn ở chỗ khác.
        assertEquals(emptyMap<Long, Int>(), move(youtube, paid(1, "2026-12-10", d - 1), from = payday).second)
    }

    @Test fun secondPaymentInAMonthIsForTheNextOneOnlyNearItsDueDate() {
        val power = MonthlyBillEntity(1, "điện", 1_000_000, dueDay = 28, startMonth = dec.toIndex())
        val j = jan.toIndex()
        assertEquals(j, MonthlyBills.monthFor(power, LocalDate.of(2026, 12, 27), emptySet(), payday))
        assertEquals("đóng làm hai lần", j, MonthlyBills.monthFor(power, LocalDate.of(2026, 12, 30), setOf(j), payday))
        assertEquals("lương về sớm, đóng luôn tháng 2", j + 1, MonthlyBills.monthFor(power, LocalDate.of(2027, 1, 25), setOf(j), payday))
    }

    @Test fun planReconcilesWithSpendingByCategory() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val m = dec.toIndex()
        val rent = MonthlyBillEntity(1, "nhà", 5_000_000, dueDay = 5, startMonth = m, planGroupId = 1)
        val yearly = MonthlyBillEntity(2, "bảo hiểm", 12_000_000, dueDay = 20, startMonth = m - 11, everyMonths = 12, dueMonth = m)
        val txs = listOf(
            tx(1, amount = 5_000_000).copy(billId = 1, billMonth = m), tx(2, amount = 12_000_000).copy(billId = 2, billMonth = m),
            tx(3, amount = 300_000, categoryId = 1), tx(4, amount = 4_000_000, type = TxType.SAVING), tx(5, amount = 9_000, type = TxType.TRANSFER, fee = 3_000),
        )
        val p = MonthPlan.build(dec, txs, groups, listOf(CategoryEntity(1, "Ăn uống", planGroupId = 2)), listOf(rent, yearly), LocalDate.of(2026, 12, 23), ZONE)
        assertEquals(11_000_000L, p.paidFromBefore)
        assertEquals("phần lệch đúng bằng tiền để dành", 4_000_000L, p.savedPart(txs.sumOf(BudgetCalculator::spentOf)))
    }
}
