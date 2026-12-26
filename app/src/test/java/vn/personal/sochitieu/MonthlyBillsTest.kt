package vn.personal.sochitieu

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BackupData
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.BillState
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.SpendingSplit
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.monthOf
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

class MonthlyBillsTest {
    private val dec = YearMonth.of(2026, 12).toIndex()
    private val rent = MonthlyBillEntity(1, "Tiền nhà", 5_000_000, 5, "tiền nhà, thue phong", startMonth = dec - 6)
    private fun day(s: String) = LocalDate.parse(s)
    private fun pay(id: Long, month: Int, amount: Long = 5_000_000, type: TxType = TxType.EXPENSE, review: Boolean = false) =
        tx(id, amount = amount, type = type, review = review).copy(billId = 1, billMonth = month)

    @Test fun monthIndexRoundTrips() =
        listOf(YearMonth.of(2026, 1), YearMonth.of(2026, 12)).forEach { assertEquals(it, monthOf(it.toIndex())) }

    @Test fun dueDayIsClampedToShortMonths() =
        assertEquals(day("2027-02-28"), MonthlyBills.dueDate(rent.copy(dueDay = 31), dec + 2))

    @Test fun matchesWholeKeywordsLongestFirst() {
        val power = MonthlyBillEntity(2, "Điện", 1, 1, "tien nha dien", startMonth = 0)
        assertEquals(1L, MonthlyBills.match("NGUYEN A ck TIEN NHA T12", listOf(rent, power))?.id)
        assertEquals(2L, MonthlyBills.match("tien nha dien", listOf(rent, power))?.id)
        assertNull(MonthlyBills.match("tien nhanh", listOf(rent)))
        assertNull(MonthlyBills.match("bat ky", listOf(rent.copy(keywords = " , "))))
    }

    @Test fun assignsThePaymentToTheRightMonth() {
        val before = setOf(dec - 1)
        assertEquals(dec, MonthlyBills.monthFor(rent, day("2026-12-05"), before))
        assertEquals("trễ 17 ngày", dec, MonthlyBills.monthFor(rent, day("2026-12-22"), before))
        assertEquals("đóng sớm cho tháng sau", dec + 1, MonthlyBills.monthFor(rent, day("2026-12-28"), before + dec))
        assertEquals("đóng làm hai lần", dec, MonthlyBills.monthFor(rent, day("2026-12-07"), before + dec))
        assertEquals("trễ sang tháng sau", dec, MonthlyBills.monthFor(rent.copy(dueDay = 28), day("2027-01-02"), before))
    }

    @Test fun inactiveMonthsAreNotAssigned() {
        assertNull(MonthlyBills.monthFor(rent.copy(endMonth = dec - 2), day("2026-12-05"), emptySet()))
        assertNull(MonthlyBills.monthFor(rent.copy(startMonth = dec + 2), day("2026-12-05"), emptySet()))
        assertTrue(MonthlyBills.statuses(listOf(rent.copy(endMonth = dec - 1)), dec, emptyList(), day("2026-12-05")).isEmpty())
    }

    @Test fun states() {
        fun state(today: String, vararg t: vn.personal.sochitieu.data.TransactionEntity) = MonthlyBills.status(rent, dec, t.toList(), day(today)).state
        assertEquals(BillState.UPCOMING, state("2026-12-01"))
        assertEquals(BillState.DUE_SOON, state("2026-12-02"))
        assertEquals(BillState.DUE_SOON, state("2026-12-05"))
        assertEquals(BillState.OVERDUE, state("2026-12-06"))
        assertEquals(BillState.PAID, state("2026-12-06", pay(1, dec)))
        assertEquals(BillState.REVIEW, state("2026-12-06", pay(1, dec, review = true)))
        assertEquals("trả cho tháng khác", BillState.OVERDUE, state("2026-12-06", pay(1, dec - 1)))
        assertEquals("chuyển nội bộ không phải lần đóng", BillState.OVERDUE, state("2026-12-06", pay(1, dec, type = TxType.TRANSFER)))
    }

    @Test fun attentionLooksAcrossTheMonthBoundary() {
        val paid = listOf(pay(1, dec))
        val due = MonthlyBills.needingAttention(listOf(rent.copy(dueDay = 1)), paid, day("2026-12-30"))
        assertEquals(listOf(dec - 1, dec + 1), due.map { it.month }) // Tháng 11 chưa đóng, tháng 1 sắp đến hạn.
    }

    private val insurance = MonthlyBillEntity(1, "Bảo hiểm", 12_000_000, 10, startMonth = dec - 8, everyMonths = 12, dueMonth = dec + 3)

    @Test fun yearlyBillIsSetAsideEveryMonthAndNeverOverdue() {
        fun status(month: Int, today: String, vararg t: vn.personal.sochitieu.data.TransactionEntity) =
            MonthlyBills.statuses(listOf(insurance), month, t.toList(), day(today), ZONE).single()
        val now = status(dec, "2026-12-24")
        assertEquals(listOf(BillState.SETTING_ASIDE, 1_000_000L, 9_000_000L, dec + 3), listOf(now.state, now.setAside, now.saved, now.month))
        assertTrue(!now.isOpen)
        assertEquals(12_000_000L, status(dec + 3, "2027-03-01").saved)
        assertEquals(BillState.DUE_SOON, status(dec + 3, "2027-03-08").state)
        assertEquals("quá ngày vẫn không báo muộn", BillState.UPCOMING, status(dec + 3, "2027-03-25").state)
        listOf("2026-12-24", "2027-03-25", "2027-04-05").forEach {
            assertTrue(it, MonthlyBills.needingAttention(listOf(insurance), emptyList(), day(it)).isEmpty())
        }
        val early = tx(1, amount = 12_000_000, time = at("2026-12-20T10:00:00")).copy(billId = 1, billMonth = dec + 3)
        assertEquals("đóng sớm thì thôi để dành", listOf(1_000_000L, 0L, 0L, 1_000_000L), listOf(dec - 1, dec, dec + 1, dec + 4).map { status(it, "2026-12-24", early).setAside })
        assertTrue("ngừng trước kỳ tới", MonthlyBills.statuses(listOf(insurance.copy(endMonth = dec + 1)), dec, emptyList(), day("2026-12-24"), ZONE).isEmpty())
    }

    @Test fun periodicPaymentGoesToTheNearestDueMonth() {
        val half = insurance.copy(everyMonths = 6)
        assertEquals(dec + 3, MonthlyBills.monthFor(half, day("2027-02-01"), emptySet()))
        assertEquals("trễ hai tháng", dec + 3, MonthlyBills.monthFor(half, day("2027-05-05"), emptySet()))
        assertEquals("đóng làm hai lần", dec + 3, MonthlyBills.monthFor(half, day("2027-03-12"), setOf(dec + 3)))
        assertEquals(listOf(dec + 3, dec + 3, dec + 9), listOf(dec, dec + 3, dec + 4).map { MonthlyBills.nextDue(half, it) })
    }

    @Test fun splitSeparatesBillsFromOtherSpending() = assertEquals(
        SpendingSplit(5_000_000, 73_300),
        MonthlyBills.split(listOf(pay(1, dec), pay(2, dec, review = true), tx(3, amount = 70_000), pay(4, dec, type = TxType.TRANSFER).copy(feeAmount = 3_300))),
    )

    @Test fun statusExposesMatchedPaymentsNewestFirst() {
        val first = pay(1, dec).copy(occurredAt = at("2026-12-03T09:00:00"))
        val second = pay(2, dec).copy(occurredAt = at("2026-12-05T14:00:00"))
        val status = MonthlyBills.status(rent, dec, listOf(first, second), day("2026-12-10"), ZONE)
        assertEquals(BillState.PAID, status.state)
        assertEquals(listOf(2L, 1L), status.payments.map { it.id })
    }

    @Test fun backupFromVersionOneStillReads() {
        val old = """{"version":1,"transactions":[{"id":1,"bank":"MB","direction":"OUT","type":"EXPENSE","amount":5,"occurredAt":1,"postedAt":1,"content":"x"}],
            "rejectedPairs":[],"ownAccounts":[],"categories":[],"rules":[],"budgets":[],"receipts":[],"sources":[]}"""
        val data = Json.decodeFromString(BackupData.serializer(), old)
        assertTrue(data.bills.isEmpty() && data.transactions.single().billId == null)
    }
}
