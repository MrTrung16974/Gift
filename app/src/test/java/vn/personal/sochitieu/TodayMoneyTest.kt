package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.BackupSchedule
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.TodayMoney
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class TodayMoneyTest {
    private val today = LocalDate.of(2026, 12, 22) // Còn 10 ngày kể cả hôm nay.
    private val groups = listOf(
        PlanGroupEntity(1, "Nhà", fixedAmount = 10_000_000), PlanGroupEntity(2, "Tiêu dùng", percent = 50), PlanGroupEntity(3, "Tiết kiệm", percent = 50, isSavings = true),
    )
    private val categories = listOf(CategoryEntity(1, "Tiền nhà", planGroupId = 1), CategoryEntity(2, "Ăn uống", planGroupId = 2))
    private val salary = tx(100, direction = Direction.IN, amount = 20_000_000, time = at("2026-12-01T08:00:00"), content = "Luong thang 12")
    private val before = tx(1, amount = 1_000_000, categoryId = 2, time = at("2026-12-10T08:00:00"))
    private fun spentToday(id: Long, amount: Long, category: Long? = 2) = tx(id, amount = amount, categoryId = category)
    private fun money(vararg txs: TransactionEntity, budgets: List<BudgetEntity> = emptyList(), plan: List<PlanGroupEntity> = groups) =
        TodayMoney.of(txs.toList(), budgets, plan, categories, emptyList<MonthlyBillEntity>(), today, ZONE, MonthCycle())

    @Test fun planShareStaysStillWhileSpendingToday() {
        // 20 − nhà 10 − để dành 5 − đã tiêu 1 = 4 triệu cho 10 ngày.
        assertEquals(TodayMoney(0, 400_000, 9_000_000), money(salary, before))
        val after = money(salary, before, spentToday(2, 150_000))
        assertEquals(TodayMoney(150_000, 400_000, 8_850_000), after)
        assertEquals(250_000L, after.left)
        assertEquals("tiêu quá", -100_000L, money(salary, before, spentToday(2, 500_000)).left)
        assertEquals("trả tiền nhà hôm nay không đụng tới", 400_000L, money(salary, before, spentToday(3, 10_000_000, 1)).left)
        assertEquals("hết tiền", 0L, money(salary, before.copy(amount = 6_000_000)).limit)
    }

    @Test fun dailyBudgetComesFirstAndNothingToCountShowsSpendingOnly() {
        val daily = BudgetEntity(1, BudgetPeriod.DAY, null, 200_000)
        assertEquals(50_000L, money(salary, before, spentToday(2, 150_000), budgets = listOf(daily)).left)
        assertEquals("không có kế hoạch", TodayMoney(150_000, 200_000, null), money(spentToday(2, 150_000), budgets = listOf(daily), plan = emptyList()))
        assertEquals("hạn mức của một mục không phải của cả ngày", 400_000L, money(salary, before, budgets = listOf(daily.copy(categoryId = 2))).limit)
        assertEquals("chưa có lương", TodayMoney(150_000, null, null), money(before, spentToday(2, 150_000)))
    }

    @Test fun backsUpWeeklyAndKeepsTheNewestFour() {
        val now = 1_800_000_000_000L
        fun ago(days: Long) = now - TimeUnit.DAYS.toMillis(days)
        assertTrue(BackupSchedule.isDue(0, now))
        assertFalse(BackupSchedule.isDue(ago(6), now))
        assertTrue("chạy sớm vài giờ", BackupSchedule.isDue(ago(7) + TimeUnit.HOURS.toMillis(3), now))
        assertTrue("đồng hồ từng chạy sai", BackupSchedule.isDue(now + 1, now))
        assertEquals(listOf("a") to emptyList<String>(), BackupSchedule.split(emptyList(), "a"))
        assertEquals(listOf("c", "d", "e", "f") to listOf("a", "b"), BackupSchedule.split(listOf("a", "b", "c", "d", "e"), "f"))
        assertEquals("tên cũ được dùng lại", listOf("b", "c", "d", "a") to emptyList<String>(), BackupSchedule.split(listOf("a", "b", "c", "d"), "a"))
    }
}
