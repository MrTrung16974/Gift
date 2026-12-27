package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.QuickEntry

class QuickEntryTest {
    private val now = at("2026-12-27T12:00:00")
    private fun spent(id: Long, content: String, amount: Long, day: String) = tx(id, amount = amount, content = content, time = at("${day}T08:00:00"))

    @Test fun recentKeepsHandWrittenExpensesMostRepeatedFirst() {
        val all = listOf(
            spent(1, "Cafe", 35_000, "2026-12-20"), spent(2, "cafe ", 35_000, "2026-12-24"), spent(3, "Gửi xe", 5_000, "2026-12-26"), spent(4, "Cafe", 50_000, "2026-12-25"),
            spent(5, "Cũ quá", 1_000, "2026-10-01"), spent(6, "", 9_000, "2026-12-26"),
            spent(7, "ngan hang", 9_000, "2026-12-26").copy(balance = 100_000), spent(8, "tre hon", 9_000, "2026-12-26").copy(postedAt = now),
            spent(9, "Định kỳ", 9_000, "2026-12-26").copy(billId = 1), tx(10, direction = Direction.IN, content = "thu", time = now),
        )
        assertEquals(listOf(2L, 3L, 4L), QuickEntry.recent(all, now).map { it.id })
        assertEquals(1, QuickEntry.recent(all, now, limit = 1).size)
    }

    @Test fun categoriesStartWithTheSuggestedThenTheMostUsed() {
        val used = listOf(tx(1, categoryId = 3), tx(2, categoryId = 3), tx(3, categoryId = 2))
        assertEquals(listOf(4L, 3L, 2L, 1L), QuickEntry.order(listOf(1, 2, 3, 4), listOf(4, 99), used))
        assertEquals(listOf(1L, 2L), QuickEntry.order(listOf(1, 2), emptyList(), emptyList()))
    }
}
