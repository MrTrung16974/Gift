package vn.personal.sochitieu.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import vn.personal.sochitieu.container
import vn.personal.sochitieu.data.AppDao
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.ui.MainActivity

/** Hỏi ngay trên thông báo khi không đoán được danh mục của một khoản chi vừa ghi. */
class CategoryAsker(private val context: Context, private val dao: AppDao) {

    private fun open(tx: TransactionEntity?) = tx != null && tx.type == TxType.EXPENSE && tx.categoryId == null && tx.billId == null &&
        tx.transferState != TransferState.PENDING

    /** @param suggestions danh mục hợp nhất đứng trước; thiếu thì thêm các danh mục hay dùng. */
    suspend fun ask(id: Long, suggestions: List<Long>, now: Long = System.currentTimeMillis()) {
        val tx = dao.transaction(id)
        // Khoản cũ được đọc bù (vừa bật lại quyền, khởi động lại máy) thì không hỏi dồn.
        if (tx == null || !open(tx) || now - tx.postedAt > MAX_AGE) return
        val categories = dao.categories().associateBy { it.id }
        val common = dao.transactions().mapNotNull { it.categoryId }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
        val choices = (suggestions + common + categories.keys).distinct().mapNotNull(categories::get).take(BUTTONS)
        val title = "Vừa chi ${formatVnd(tx.amount)}, vào mục nào?"
        val builder = Notifications.builder(context, Notifications.ASK, title, "${tx.content}\nMục khác: chạm vào đây.", "Mở ứng dụng để chọn mục")
            .setContentIntent(
                PendingIntent.getActivity(
                    context, id.toInt(),
                    Intent(context, MainActivity::class.java).setData("sochitieu:tx/$id".toUri()).putExtra(MainActivity.OPEN_TX, id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        choices.forEach { c ->
            val pick = Intent(context, CategoryPickReceiver::class.java).setData("sochitieu:tx/$id/${c.id}".toUri())
                .putExtra(CategoryPickReceiver.TX, id).putExtra(CategoryPickReceiver.CATEGORY, c.id)
            builder.addAction(0, c.name, PendingIntent.getBroadcast(context, 0, pick, PendingIntent.FLAG_IMMUTABLE))
        }
        Notifications.post(context, idOf(id), builder.build())
        refresh() // Có thể vừa được ghép thành chuyển nội bộ trong lúc dựng thông báo.
    }

    /** Gỡ câu hỏi đã có lời đáp: đã chọn mục, đã xóa, hoặc hóa ra là chuyển nội bộ, tiết kiệm. */
    suspend fun refresh() {
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.id >= BASE_ID && it.notification.channelId == Notifications.ASK }
            .forEach { if (!open(dao.transaction((it.id - BASE_ID).toLong()))) NotificationManagerCompat.from(context).cancel(it.id) }
    }

    private fun idOf(txId: Long) = BASE_ID + txId.toInt()

    private companion object {
        /** Cách xa số của thông báo hạn mức. */
        const val BASE_ID = 1_000_000
        const val BUTTONS = 3
        const val MAX_AGE = 12 * 60 * 60_000L
    }
}

/** Nút chọn danh mục trên thông báo. */
class CategoryPickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val tx = intent.getLongExtra(TX, 0)
        val category = intent.getLongExtra(CATEGORY, 0)
        val container = context.container
        val pending = goAsync()
        container.scope.launch {
            try {
                container.ledger.pickCategory(tx, category)
            } catch (e: Exception) {
                Log.e("CategoryPick", "Không lưu được danh mục", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object { const val TX = "tx"; const val CATEGORY = "category" }
}
