package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.foldVietnamese
import vn.personal.sochitieu.domain.toIndex
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/** Các đường tắt cho sổ lớn phải ra đúng kết quả của cách tính đầy đủ. */
class LargeLedgerTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val now = at("2026-12-23T12:00:00")

    @Test fun suggestedPairsMatchTheFullComparison() {
        val r = Random(7)
        val txs = (1L..1500L).map {
            tx(it, Bank.entries[r.nextInt(3)], if (r.nextInt(3) == 0) Direction.IN else Direction.OUT, (1 + r.nextInt(5)) * 10_000L, now - r.nextLong(20 * 3_600_000L))
        }
        val full = txs.filter { a -> txs.any { TransferMatcher.isCandidate(a, it, emptySet()) } }.map { it.id }.toSet()
        assertTrue(full.isNotEmpty() && full.size < txs.size)
        assertEquals(full, TransferMatcher.suggested(txs, emptySet()))
    }

    @Test fun foldingPlainTextGivesTheSameResultAsTheLongWay() {
        fun long(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").uppercase().replace(Regex("\\s+"), " ").trim()
        listOf("", "  ", " Grab  chuyen\txe\r\n#12 ", "MBVCB.176-a_b{z}", "\u001ca\u000bb\u007f").forEach { assertEquals(long(it), it.foldVietnamese()) }
        assertEquals("AN UONG DO XANG", "Ăn  uống Đổ xăng".foldVietnamese())
    }

    /** Cùng điều kiện với AppDao.transactionsForAlerts. */
    @Test fun alertsNeedOnlyThisPeriodPlusBillsAndIncomeChoices() {
        val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
        val category = CategoryEntity(1, "Ăn uống", planGroupId = 2)
        val yearly = MonthlyBillEntity(1, "Bảo hiểm", 6_000_000, dueDay = 5, startMonth = YearMonth.of(2025, 1).toIndex(), everyMonths = 12, dueMonth = YearMonth.of(2027, 3).toIndex(), planGroupId = 2)
        val monthly = MonthlyBillEntity(2, "Mạng", 300_000, dueDay = 25, startMonth = YearMonth.of(2025, 1).toIndex(), planGroupId = 4)
        val all = listOf(
            tx(1, direction = Direction.IN, amount = 25_000_000, time = at("2026-11-24T09:00:00"), content = "Cty ABC gui").copy(inPlan = true),
            tx(2, direction = Direction.IN, amount = 25_000_000, time = at("2026-12-20T09:00:00"), content = "Cty ABC gui"),
            tx(3, amount = 6_000_000, time = at("2026-03-04T09:00:00")).copy(billId = 1, billMonth = YearMonth.of(2026, 3).toIndex()),
            tx(4, amount = 300_000, time = at("2026-11-29T09:00:00")).copy(billId = 2, billMonth = YearMonth.of(2026, 12).toIndex()),
            tx(5, amount = 900_000, categoryId = 1), tx(6, amount = 700_000, categoryId = 1, time = at("2026-08-01T09:00:00")),
        )
        val range = BudgetCalculator.range(BudgetPeriod.MONTH, now, ZONE)
        val some = all.filter { it.occurredAt in range || it.billId != null || it.inPlan != null }
        fun plan(txs: List<vn.personal.sochitieu.data.TransactionEntity>) = MonthPlan.build(YearMonth.of(2026, 12), txs, groups, listOf(category), listOf(yearly, monthly), today, ZONE)
        assertEquals(5, some.size)
        assertEquals(25_000_000L, plan(some).income)
        assertEquals(plan(all), plan(some))
    }
}
