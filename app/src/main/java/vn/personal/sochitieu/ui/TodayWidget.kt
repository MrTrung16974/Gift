package vn.personal.sochitieu.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import kotlinx.coroutines.launch
import vn.personal.sochitieu.R
import vn.personal.sochitieu.container
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.TodayMoney
import vn.personal.sochitieu.domain.formatVnd
import java.time.LocalDate
import java.time.ZoneId

/** Ô ngoài màn hình chính: hôm nay còn tiêu được bao nhiêu và nút ghi nhanh. */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        context.container.scope.launch { try { refresh(context) } finally { pending.finish() } }
    }

    companion object {
        private const val HIDDEN = "•••••• đ"

        fun component(context: Context) = ComponentName(context, TodayWidget::class.java)

        /** Gọi sau mỗi lần sổ đổi, nên chỉ dùng truy vấn hẹp và bỏ qua khi người dùng không đặt ô này. */
        suspend fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            if (manager.getAppWidgetIds(component(context)).isEmpty()) return
            val c = context.container
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val cycle = c.settings.monthCycle.value
            val month = BudgetCalculator.range(BudgetPeriod.MONTH, today, zone, cycle)
            val money = TodayMoney.of(
                c.dao.transactionsForAlerts(month.start, month.end), c.dao.budgets(), c.dao.planGroups(), c.dao.categories(), c.dao.bills(), today, zone, cycle,
            )
            manager.updateAppWidget(component(context), views(context, money, c.settings.hideAmounts.value))
        }

        private fun views(context: Context, money: TodayMoney, hidden: Boolean): RemoteViews {
            fun vnd(amount: Long) = if (hidden) HIDDEN else formatVnd(amount)
            val left = money.left
            val (title, amount) = when {
                left == null -> "Hôm nay đã chi" to money.spent
                left < 0 -> "Hôm nay đã tiêu quá" to -left
                else -> "Hôm nay còn tiêu được" to left
            }
            val detail = listOfNotNull(
                if (left != null) "Đã chi ${vnd(money.spent)}" else null,
                money.monthLeft?.let { if (it >= 0) "Tháng còn ${vnd(it)}" else "Tháng thiếu ${vnd(-it)}" },
            ).joinToString(" · ").ifEmpty { "Đặt hạn mức ngày để biết còn bao nhiêu" }
            return RemoteViews(context.packageName, R.layout.widget_today).apply {
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_amount, vnd(amount))
                setTextViewText(R.id.widget_detail, detail)
                setInt(R.id.widget_root, "setBackgroundResource", if (left != null && left < 0) R.drawable.widget_over else R.drawable.widget_background)
                setOnClickPendingIntent(R.id.widget_root, open(context, newEntry = false))
                setOnClickPendingIntent(R.id.widget_add, open(context, newEntry = true))
            }
        }

        private fun open(context: Context, newEntry: Boolean): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            // Action riêng để hai nút không dùng chung một PendingIntent.
            if (newEntry) intent.setAction(Intent.ACTION_VIEW).putExtra(MainActivity.NEW_ENTRY, true) else intent.setAction(Intent.ACTION_MAIN)
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
    }
}
