package vn.personal.sochitieu.service

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.personal.sochitieu.data.AlertStateEntity
import vn.personal.sochitieu.data.AppDao
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.Settings
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.DailyShares
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.ui.TodayWidget
import java.time.ZoneId

/** Giữ thông báo hạn mức và thông báo từng khoản trong kế hoạch tháng khớp với tổng chi hiện tại: bắn khi tăng mức, hạ hoặc hủy khi giảm. */
class AlertManager(private val context: Context, private val dao: AppDao, private val settings: Settings) {
    private val mutex = Mutex()

    suspend fun evaluate(now: Long = System.currentTimeMillis()) {
        checkLimits(now)
        TodayWidget.refresh(context) // Ô ngoài màn hình chính dựa vào đúng những gì vừa được tính lại.
    }

    private suspend fun checkLimits(now: Long) = mutex.withLock {
        val zone = ZoneId.systemDefault()
        // Khoản nghi là chuyển nội bộ được hoãn cảnh báo trong lúc chờ thông báo đối ứng.
        val budgets = dao.budgets()
        val cycle = settings.monthCycle.value
        val month = BudgetCalculator.range(BudgetPeriod.MONTH, now, zone, cycle)
        val ranges = budgets.map { BudgetCalculator.range(it.period, now, zone, cycle) } + month
        val txs = dao.transactionsForAlerts(ranges.minOf { it.start }, ranges.maxOf { it.end }).filterNot { it.transferState == TransferState.PENDING && now - it.postedAt < DEFER_MS }
        val categories = dao.categories()
        val groups = dao.planGroups()
        val bills = dao.bills()
        val fixed = FixedCosts(groups, categories, bills)
        val today = now.toLocalDate(zone)
        val shares = DailyShares(groups, categories, bills, zone, cycle)
        budgets.forEach { b ->
            val range = BudgetCalculator.range(b.period, now, zone, cycle)
            val spent = BudgetCalculator.spent(b, txs, range, fixed)
            val limit = shares.limitOf(b, budgets, txs, today)
            val name = categories.find { it.id == b.categoryId }?.name ?: "Tổng chi"
            evaluate(Watched(b.id, "$name · ${b.period.label.lowercase()}", spent, limit ?: 0, BudgetCalculator.level(b, spent, limit), range.start))
        }
        if (groups.isEmpty()) return@withLock
        MonthPlan.build(cycle.monthOf(today), txs, groups, categories, bills, today, zone, cycle).lines.forEach {
            evaluate(Watched(planKey(it.group.id), it.group.name, it.used + it.due, it.planned, it.level, month.start))
        }
    }

    fun cancel(budget: BudgetEntity) = NotificationManagerCompat.from(context).cancel(idOf(budget.id))

    suspend fun forgetPlanGroup(id: Long) {
        NotificationManagerCompat.from(context).cancel(idOf(planKey(id)))
        dao.deleteAlertState(planKey(id))
    }

    /** @param key khóa trong alert_state: hạn mức dùng id của nó, khoản kế hoạch dùng số âm. */
    private class Watched(val key: Long, val name: String, val spent: Long, val limit: Long, val level: Int, val periodStart: Long)

    private suspend fun evaluate(item: Watched) {
        val level = item.level
        val previous = dao.alertLevel(item.key, item.periodStart) ?: BudgetCalculator.NONE
        if (level == previous) {
            // Cập nhật số tiền nếu thông báo còn hiện; không dựng lại cái người dùng đã gạt đi.
            if (level != BudgetCalculator.NONE && isShowing(item.key)) notify(item, silent = true)
            return
        }

        if (level == BudgetCalculator.NONE) {
            NotificationManagerCompat.from(context).cancel(idOf(item.key))
        } else if (!notify(item, silent = level < previous)) {
            return // Chưa có quyền gửi: không ghi nhận, để lần sau thử lại.
        }
        dao.upsert(AlertStateEntity(item.key, item.periodStart, level))
    }

    private fun notify(item: Watched, silent: Boolean): Boolean {
        val left = item.limit - item.spent
        val title = when {
            left < 0 -> "🔴 Đã vượt: ${item.name}"
            left == 0L -> "🔴 Đã hết: ${item.name}"
            else -> "🔴 Sắp hết: ${item.name}"
        }
        val used = "Đã dùng ${formatVnd(item.spent)} / ${formatVnd(item.limit)}" +
            if (item.limit > 0) " (${item.spent * 100 / item.limit}%)" else ""
        val text = (if (left > 0) "Chỉ còn ${formatVnd(left)}. " else if (left < 0) "Vượt ${formatVnd(-left)}. " else "") + used
        val notification = Notifications.builder(context, Notifications.ALERTS, title, text, "Mở ứng dụng để xem chi tiết")
            .setColor(0xFFD12B38.toInt())
            .setSilent(silent)
            .build()
        return Notifications.post(context, idOf(item.key), notification)
    }

    private fun isShowing(key: Long) =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == idOf(key) }

    private fun planKey(groupId: Long) = -groupId

    private fun idOf(key: Long) = if (key >= 0) 1000 + key.toInt() else PLAN_BASE_ID - key.toInt()

    companion object {
        const val DEFER_MS = 60_000L
        private const val PLAN_BASE_ID = 500_000
    }
}
