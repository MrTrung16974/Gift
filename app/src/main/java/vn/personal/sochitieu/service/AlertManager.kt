package vn.personal.sochitieu.service

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.personal.sochitieu.data.AlertStateEntity
import vn.personal.sochitieu.data.AppDao
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.formatVnd
import java.time.ZoneId

/** Giữ thông báo hạn mức khớp với tổng chi hiện tại: bắn khi tăng mức, hạ hoặc hủy khi giảm. */
class AlertManager(private val context: Context, private val dao: AppDao) {
    private val mutex = Mutex()

    suspend fun evaluate(now: Long = System.currentTimeMillis()) = mutex.withLock {
        dao.budgets().forEach { evaluate(it, now) }
    }

    fun cancel(budget: BudgetEntity) = NotificationManagerCompat.from(context).cancel(idOf(budget))

    private suspend fun evaluate(budget: BudgetEntity, now: Long) {
        val range = BudgetCalculator.range(budget.period, now, ZoneId.systemDefault())
        // Khoản nghi là chuyển nội bộ được hoãn cảnh báo trong lúc chờ thông báo đối ứng.
        val txs = dao.transactionsBetween(range.start, range.end)
            .filterNot { it.transferState == TransferState.PENDING && now - it.postedAt < DEFER_MS }
        val spent = BudgetCalculator.spent(budget, txs, range)
        val level = BudgetCalculator.level(spent, budget.limitAmount)
        val previous = dao.alertLevel(budget.id, range.start) ?: BudgetCalculator.NONE
        if (level == previous) {
            // Cập nhật số tiền nếu thông báo còn hiện; không dựng lại cái người dùng đã gạt đi.
            if (level != BudgetCalculator.NONE && isShowing(budget)) notify(budget, level, spent, silent = true)
            return
        }

        if (level == BudgetCalculator.NONE) {
            cancel(budget)
        } else if (!notify(budget, level, spent, silent = level < previous)) {
            return // Chưa có quyền gửi: không ghi nhận, để lần sau thử lại.
        }
        dao.upsert(AlertStateEntity(budget.id, range.start, level))
    }

    private suspend fun notify(budget: BudgetEntity, level: Int, spent: Long, silent: Boolean): Boolean {
        val category = budget.categoryId?.let { id -> dao.categories().find { it.id == id }?.name } ?: "Tổng chi"
        val exceeded = level == BudgetCalculator.EXCEEDED
        val scope = "$category · ${budget.period.label.lowercase()}"
        val title = if (exceeded) "Vượt hạn mức: $scope" else "Sắp hết hạn mức: $scope"
        val percent = spent * 100 / budget.limitAmount
        val text = "Đã chi ${formatVnd(spent)} / ${formatVnd(budget.limitAmount)} ($percent%)"
        val notification = Notifications.builder(context, Notifications.ALERTS, title, text, "Mở ứng dụng để xem chi tiết")
            .setColor(if (exceeded) 0xFFDC3C3D.toInt() else 0xFFFBB315.toInt())
            .setSilent(silent)
            .build()
        return Notifications.post(context, idOf(budget), notification)
    }

    private fun isShowing(budget: BudgetEntity) =
        context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == idOf(budget) }

    private fun idOf(budget: BudgetEntity) = 1000 + budget.id.toInt()

    companion object { const val DEFER_MS = 60_000L }
}
