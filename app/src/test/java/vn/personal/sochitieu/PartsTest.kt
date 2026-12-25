package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.Categorizer
import vn.personal.sochitieu.domain.Csv
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.Part
import vn.personal.sochitieu.domain.Parts
import vn.personal.sochitieu.domain.PeriodKind
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.ReportPeriod
import vn.personal.sochitieu.domain.TxType
import java.time.LocalDate
import java.time.YearMonth

class PartsTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L) }
    private val spending = groups.single { it.name == "Tiêu dùng" }.id
    private val food = CategoryEntity(1, "Ăn uống", planGroupId = 2)
    private val wedding = CategoryEntity(2, "Cưới hỏi, hiếu hỉ", planGroupId = spending)
    private val outside = CategoryEntity(3, "Chi tiêu ngoài", planGroupId = spending)
    private val categories = listOf(food, wedding, outside)

    /** Chuyển 700k: 500k tiền cưới, 200k tiền ăn. */
    private val transfer = tx(1, amount = 700_000, categoryId = 2).copy(parts = "1:200000")

    @Test fun oneTransferCountsInEachOfItsCategories() {
        val r = PeriodReport.build(ReportPeriod.of(PeriodKind.MONTH, today), listOf(transfer), categories, emptyList(), today, ZONE, groups = groups)
        assertEquals(700_000L, r.expense)
        assertEquals("vẫn là một giao dịch", 1, r.txs.size)
        assertEquals(mapOf("Cưới hỏi, hiếu hỉ" to 500_000L, "Ăn uống" to 200_000L), r.items.associate { it.name to it.amount })
        assertEquals(mapOf("Tiêu dùng" to 500_000L, "Thực phẩm" to 200_000L), r.planItems.associate { it.name to it.amount })
        val plan = MonthPlan.build(YearMonth.of(2026, 12), listOf(transfer), groups, categories, emptyList(), today, ZONE)
        assertEquals(mapOf("Tiêu dùng" to 500_000L, "Thực phẩm" to 200_000L), plan.lines.filter { it.used > 0 }.associate { it.group.name to it.used })
        assertTrue(Csv.export(listOf(transfer), categories, emptyList(), ZONE).contains("Cưới hỏi, hiếu hỉ: 500000; Ăn uống: 200000"))
    }

    @Test fun limitsCountOnlyTheirOwnPart() {
        val fixed = FixedCosts(groups, categories, emptyList())
        val budgets = listOf(null, 1L, 2L).mapIndexed { i, id -> BudgetEntity(i + 1L, BudgetPeriod.MONTH, id, 1_000_000) }
        val expected = listOf(700_000L, 200_000L, 500_000L)
        assertEquals(expected, BudgetCalculator.snapshots(budgets, listOf(transfer), today, ZONE, MonthCycle(), fixed).map { it.spent })
        val range = BudgetCalculator.range(BudgetPeriod.MONTH, today, ZONE)
        assertEquals("thông báo khớp với màn hình", expected, budgets.map { BudgetCalculator.spent(it, listOf(transfer), range, fixed) })
    }

    @Test fun twoPartsInOneGroupKeepDifferentRowKeys() {
        val both = tx(1, amount = 700_000, categoryId = 2).copy(parts = "3:200000")
        val line = MonthPlan.build(YearMonth.of(2026, 12), listOf(both), groups, categories, emptyList(), today, ZONE).lines.single { it.group.id == spending }
        assertEquals(700_000L, line.used)
        assertEquals(2, line.entries.map { "${it.tx.id}_${it.tx.categoryId}" }.distinct().size)
    }

    @Test fun theTotalNeverChanges() {
        val odd = tx(1, amount = 700_001, categoryId = 2).copy(parts = "1:200000;3:99999")
        for (paid in listOf(0L, 100_000L, 333_333L, 700_001L, 900_000L)) {
            val t = odd.copy(reimbursed = paid)
            val rows = Parts.expand(t)
            assertEquals(BudgetCalculator.spentOf(t), rows.sumOf(BudgetCalculator::spentOf))
            assertTrue(rows.all { it.reimbursed in 0..it.amount })
            assertEquals("tách rồi thì không tách nữa", rows, Parts.expand(rows))
        }
        assertEquals("sửa số tiền nhỏ hơn phần đã chia", listOf(Part(1, 150_000)), Parts.of(transfer.copy(amount = 150_000)))
        assertEquals("trùng mục chính thì gộp lại", listOf(Part(1, 700_000)), Parts.of(transfer.copy(categoryId = 1)))
        assertEquals(listOf(Part(null, 5), Part(2, 7)), Parts.parse(Parts.format(listOf(Part(null, 5), Part(2, 7), Part(3, 0)))))
        assertEquals(emptyList<Part>(), Parts.parse("") + Parts.parse("a:b;1;2:-5"))
    }

    @Test fun billsTransfersAndSavingsAreNeverSplit() {
        listOf(transfer.copy(billId = 9, billMonth = 1), transfer.copy(type = TxType.TRANSFER), transfer.copy(type = TxType.SAVING)).forEach {
            assertEquals(listOf(it), Parts.expand(it))
            assertNull(Parts.names(it) { "x" })
        }
    }

    @Test fun weddingKeywordsDoNotCatchEndOfMonth() {
        val rules = MonthPlan.SPENDING_TAGS.first().second.mapIndexed { i, k -> vn.personal.sochitieu.data.CategoryRuleEntity(i + 1L, k, 2) }
        assertEquals(2L, Categorizer.categorize("Mừng cưới Lan Hùng", rules))
        assertNull(Categorizer.categorize("tien cuoi thang 12", rules))
    }
}
