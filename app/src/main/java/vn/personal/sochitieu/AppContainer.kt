package vn.personal.sochitieu

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import vn.personal.sochitieu.data.AppDatabase
import vn.personal.sochitieu.data.Backup
import vn.personal.sochitieu.data.ReceiptStore
import vn.personal.sochitieu.data.Settings
import vn.personal.sochitieu.service.AlertManager
import vn.personal.sochitieu.service.AutoBackup
import vn.personal.sochitieu.service.CategoryAsker
import vn.personal.sochitieu.service.Ledger
import vn.personal.sochitieu.service.Notifications
import vn.personal.sochitieu.ui.TodayWidget
import vn.personal.sochitieu.work.Work
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.TransactionEntity

class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = Settings(context)
    val db by lazy { AppDatabase.open(context) }
    val dao by lazy { db.dao() }
    /**
     * Cả sổ, mới nhất trước; null khi chưa nạp xong lần đầu. Dùng chung cho mọi màn hình,
     * vì đọc lại hàng chục nghìn dòng mỗi lần đổi tab là phần chậm nhất của app.
     */
    val transactions: StateFlow<List<TransactionEntity>?> by lazy {
        dao.observeTransactions().stateIn(scope, SharingStarted.WhileSubscribed(60_000), null)
    }
    val receipts by lazy { ReceiptStore(context) }
    val alerts by lazy { AlertManager(context, dao, settings) }
    val asker by lazy { CategoryAsker(context, dao) }
    val ledger by lazy { Ledger(context, db, settings, alerts, asker, receipts, scope) }
    val backup by lazy { Backup(context, db, receipts, settings) }
    val autoBackup by lazy { AutoBackup(context, backup) }
}

class App : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        Work.ensureScheduled(this, container.settings)
        container.scope.launch {
            container.ledger.seedCategories()
            container.ledger.syncBillMonths()
            container.ledger.settlePending()
            container.ledger.reclassifyOnce()
            container.ledger.labelOldCategories()
            container.ledger.matchRefunds()
            container.alerts.evaluate()
            container.scope.launch { container.settings.hideAmounts.drop(1).collect { TodayWidget.refresh(this@App) } }
            container.scope.launch { container.settings.accentTheme.drop(1).collect { TodayWidget.refresh(this@App) } }
        }
    }
}

val Context.container: AppContainer get() = (applicationContext as App).container
