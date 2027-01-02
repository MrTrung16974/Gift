package vn.personal.sochitieu.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.launch
import vn.personal.sochitieu.container
import vn.personal.sochitieu.data.Settings
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.DailyShares
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.dayRange
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.domain.typeLabel
import vn.personal.sochitieu.service.Notifications
import vn.personal.sochitieu.ui.TodayWidget
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object Work {
    private const val REPORT = "daily_report"
    const val KEY_DATE = "date"

    fun ensureScheduled(context: Context, settings: Settings) {
        scheduleReport(context, settings, ExistingWorkPolicy.KEEP)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "cleanup", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<CleanupWorker>(1, TimeUnit.DAYS).build(),
        )
        // Mỗi ngày xem đã đến hạn tuần chưa, nên lần hỏng hay lần máy tắt được thử lại ngay hôm sau.
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "auto_backup", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS).build(),
        )
    }

    /** Công việc một lần cho lần báo cáo kế tiếp; worker tự đặt lại nên giờ chạy không trôi dần. */
    fun scheduleReport(context: Context, settings: Settings, policy: ExistingWorkPolicy) {
        val now = ZonedDateTime.now()
        val next = nextRun(now, LocalTime.of(settings.reportHour, settings.reportMinute))
        val request = OneTimeWorkRequestBuilder<DailyReportWorker>()
            .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_DATE to next.toLocalDate().toString()))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(REPORT, policy, request)
    }

    fun nextRun(now: ZonedDateTime, at: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(at).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(at).atZone(now.zone)
    }

    /** Báo cáo buổi sáng tổng kết ngày hôm trước, vì ngày hôm nay mới bắt đầu. */
    fun reportDate(runDate: LocalDate, hour: Int): LocalDate = if (hour < 12) runDate.minusDays(1) else runDate

    fun runReportNow(context: Context) {
        WorkManager.getInstance(context).enqueue(
            OneTimeWorkRequestBuilder<DailyReportWorker>().setInputData(workDataOf("once" to true)).build(),
        )
    }

    fun schedulePendingCheck(context: Context) {
        val wm = WorkManager.getInstance(context)
        listOf("pending_alert" to 65_000L, "pending_settle" to TransferMatcher.WINDOW_MS + 5_000L).forEach { (name, delay) ->
            wm.enqueueUniqueWork(
                name, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<PendingTransferWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
            )
        }
    }
}

class DailyReportWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        // Máy tắt lúc 21:00 thì worker chạy muộn, nhưng vẫn báo cáo cho đúng ngày đã hẹn.
        val date = inputData.getString(Work.KEY_DATE)?.let { Work.reportDate(LocalDate.parse(it), c.settings.reportHour) } ?: LocalDate.now(zone)
        val all = c.dao.transactions()
        val categories = c.dao.categories()
        // Cùng cách xếp ngày với trang Báo cáo, để hai nơi ra cùng số.
        val at = MonthlyBills.reportedAt(c.dao.bills(), zone, c.settings.monthCycle.value)
        val report = ReportBuilder.daily(date, all, categories, zone, at)

        val late = c.settings.lastReportAt.takeIf { it > 0 }?.let { last ->
            val lastDay = dayRange(last.toLocalDate(zone), zone)
            all.filter { it.occurredAt in lastDay && it.postedAt > last && last < dayRange(date, zone).start }.sumOf(BudgetCalculator::spentOf)
        } ?: 0

        val lines = buildList {
            add("Thu ${formatVnd(report.income)} · Chi ${formatVnd(report.expense)}")
            val day = dayRange(date, zone)
            val dayTxs = all.filter { at(it) in day }
            val elsewhere = all.filter { it.occurredAt in day && at(it) !in day }.sumOf(BudgetCalculator::spentOf)
            if (elsewhere > 0) add("Trả khoản định kỳ của tháng khác: ${formatVnd(elsewhere)}, tính ở tháng đó")
            val items = PeriodReport.spending(dayTxs, emptyList(), categories, c.dao.bills())
            items.take(4).forEach { add("• ${it.name}: ${formatVnd(it.amount)}") }
            if (items.size > 4) add("• ${items.size - 4} mục khác: ${formatVnd(items.drop(4).sumOf { it.amount })}")
            if (report.bills.isNotEmpty()) add("Hóa đơn: ${report.bills.size} khoản, ${formatVnd(report.bills.sumOf { it.amount })}")
            dayTxs.filter { it.type == TxType.SAVING && !it.needsReview }.groupBy { it.typeLabel() }
                .forEach { (label, list) -> add("$label: ${formatVnd(list.sumOf { it.amount })}") }
            if (report.transfers.isNotEmpty()) add("Chuyển nội bộ: ${report.transfers.size} lần, ${formatVnd(report.transfers.sumOf { it.amount })}")
            val fixed = FixedCosts(c.dao.planGroups(), categories, c.dao.bills())
            val budgets = c.dao.budgets()
            val shares = DailyShares(c.dao.planGroups(), categories, c.dao.bills(), zone, c.settings.monthCycle.value)
            budgets.forEach { b ->
                val limit = shares.limitOf(b, budgets, all, date) ?: return@forEach
                val range = BudgetCalculator.range(b.period, dayRange(date, zone).start, zone, c.settings.monthCycle.value)
                val left = limit - BudgetCalculator.spent(b, all, range, fixed)
                val name = b.categoryId?.let { id -> categories.find { it.id == id }?.name } ?: "Tổng"
                add("Hạn mức $name/${b.period.label.lowercase()}: " + if (left >= 0) (if (limit > 0) "còn ${left * 100 / limit}%" else "không có tiền để chia") else "vượt ${formatVnd(-left)}")
            }
            val today = LocalDate.now(zone)
            MonthlyBills.needingAttention(c.dao.bills(), all, today, c.settings.monthCycle.value).forEach {
                add("${it.bill.name}: ${MonthlyBills.dueText(it.due, today)}, khoảng ${formatVnd(it.bill.expectedAmount)}")
            }
            if (late > 0) add("Chi thêm sau báo cáo trước: ${formatVnd(late)}")
            if (report.needsReview > 0) add("${report.needsReview} giao dịch cần xem lại, chưa tính vào tổng")
        }
        val title = "Báo cáo ngày ${"%02d/%02d".format(date.dayOfMonth, date.monthValue)}"
        Notifications.post(
            applicationContext, Notifications.REPORT_ID,
            Notifications.builder(applicationContext, Notifications.REPORTS, title, lines.joinToString("\n"), "Mở ứng dụng để xem báo cáo").build(),
        )
        if (!inputData.getBoolean("once", false)) {
            c.settings.lastReportAt = now
            Work.scheduleReport(applicationContext, c.settings, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}

class PendingTransferWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.container.ledger.settlePending() // Cũng tính lại cảnh báo.
        return Result.success()
    }
}

class CleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val dao = applicationContext.container.dao
        val now = System.currentTimeMillis()
        dao.deleteRawBefore(now - TimeUnit.DAYS.toMillis(14))
        dao.deleteAlertStateBefore(now - TimeUnit.DAYS.toMillis(62)) // Kỳ dài nhất là một tháng.
        return Result.success()
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.container.autoBackup.runIfDue()
        return Result.success()
    }
}

/** Đổi giờ hoặc múi giờ làm sai khoảng chờ đã tính, nên phải đặt lại lịch. */
class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED) {
            Work.scheduleReport(context, context.container.settings, ExistingWorkPolicy.REPLACE)
            val pending = goAsync()
            context.container.scope.launch { try { TodayWidget.refresh(context) } finally { pending.finish() } }
        }
    }
}
