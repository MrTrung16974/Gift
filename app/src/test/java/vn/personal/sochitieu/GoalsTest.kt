package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.GoalEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.Goals
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

class GoalsTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val goal = GoalEntity(1, "Quỹ dự phòng", 43_000_000, saved = 20_000_000, since = at("2026-12-10T00:00:00"))
    private val groups = MonthPlan.DEFAULTS.mapIndexed { i, g -> g.copy(id = i + 1L, goalId = if (g.name in setOf("Tiết kiệm", "Đầu tư")) 1 else null) }
    private val invest = CategoryEntity(1, "Đầu tư", planGroupId = groups.single { it.name == "Đầu tư" }.id)
    private val food = CategoryEntity(2, "Ăn uống", planGroupId = groups.single { it.name == "Thực phẩm" }.id)
    private fun goals(txs: List<TransactionEntity>, bills: List<MonthlyBillEntity> = emptyList()) = Goals(txs, groups, listOf(invest, food), bills, ZONE)
    private fun save(id: Long, amount: Long, time: String, direction: Direction = Direction.OUT) =
        tx(id, direction = direction, amount = amount, time = at(time), type = TxType.SAVING)

    @Test fun addsOnlyLinkedMoneySinceTheLastSettlement() {
        val bill = MonthlyBillEntity(7, "Chứng chỉ quỹ", 3_000_000, 5, startMonth = YearMonth.of(2026, 12).toIndex(), planGroupId = invest.planGroupId)
        val rows = listOf(
            save(1, 9_000_000, "2026-12-09T10:00:00"), // Đã nằm trong 20 triệu.
            save(2, 5_000_000, "2026-12-11T10:00:00"),
            save(3, 1_000_000, "2026-12-12T10:00:00", Direction.IN),
            tx(4, amount = 2_000_000, categoryId = 1),
            tx(5, amount = 700_000, categoryId = 2),
            tx(6, amount = 800_000, categoryId = 1, review = true),
            tx(7, amount = 3_000_000).copy(billId = 7),
            tx(8, direction = Direction.IN, amount = 30_000_000),
        )
        assertEquals(29_000_000L, goals(rows, listOf(bill)).saved(goal))
        assertEquals("rút quá số đang có", 0L, goals(listOf(save(1, 90_000_000, "2026-12-11T10:00:00", Direction.IN))).saved(goal))
    }

    @Test fun finishFollowsThePlanUntilThereIsHistory() {
        val income = tx(1, direction = Direction.IN, amount = 29_500_000, content = "Luong thang 12")
        val p = goals(listOf(income)).progress(goal, today)
        // 19,5 triệu để chia: tiết kiệm và đầu tư chiếm 32/65 = 9,6 triệu.
        assertEquals(9_600_000L, p.pace)
        assertTrue(!p.paceIsActual)
        assertEquals("23 triệu: tháng này 9,6, còn 2 tháng", YearMonth.of(2027, 2), p.finish)
        assertNull(goals(emptyList()).progress(goal, today).finish)

        // Rút 7 triệu trước lúc chốt rồi gửi 5: còn 18 triệu, tháng này chỉ thêm được 4,6.
        val rows = listOf(income, save(2, 7_000_000, "2026-12-05T10:00:00", Direction.IN), save(3, 5_000_000, "2026-12-20T10:00:00"))
        assertEquals(YearMonth.of(2027, 2), goals(rows).progress(goal, today).finish)
    }

    @Test fun finishUsesTheAverageOfFullMonths() {
        val rows = listOf(
            tx(1, amount = 1, time = at("2026-09-20T10:00:00")), // Tháng đầu, bỏ qua.
            save(2, 4_000_000, "2026-10-05T10:00:00"), save(3, 6_000_000, "2026-11-05T10:00:00"), save(4, 5_000_000, "2026-12-11T10:00:00"),
        )
        val p = goals(rows).progress(goal, today)
        assertEquals(listOf(25_000_000L, 18_000_000L, 5_000_000L), listOf(p.saved, p.left, p.pace))
        assertTrue(p.paceIsActual)
        assertEquals("tháng này đã đủ mức", YearMonth.of(2027, 4), p.finish)
        val done = goals(rows).progress(goal.copy(target = 25_000_000), today)
        assertTrue(done.isDone && done.finish == null)
    }
}
