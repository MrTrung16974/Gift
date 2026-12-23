package vn.personal.sochitieu.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.res.Resources
import android.annotation.SuppressLint
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import vn.personal.sochitieu.BuildConfig
import vn.personal.sochitieu.container
import vn.personal.sochitieu.data.RawNotificationEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.ChatSender

class BankNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        connectedState.value = true
        // Bắt lại những thông báo đến trong lúc service bị ngắt; bản đã lưu sẽ bị bỏ qua.
        val active = try { activeNotifications.orEmpty().toList() } catch (_: SecurityException) { emptyList() }
        active.sortedBy { it.postTime }.forEach(::handle)
    }

    override fun onListenerDisconnected() {
        connectedState.value = false
        requestRebind(ComponentName(this, BankNotificationListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        if (isZalo(sbn)) return handleChat(sbn)
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = textOf(n)
        if (title.isBlank() && text.isBlank()) return
        val container = container
        container.scope.launch {
            try {
                val bank = bankOf(sbn) ?: return@launch
                if (text == redactedText) {
                    reportRedacted(bank, sbn.postTime)
                    return@launch
                }
                container.ledger.ingest(
                    RawNotificationEntity(
                        packageName = sbn.packageName, bank = bank, title = title, text = text, postedAt = sbn.postTime,
                        dedupKey = "${sbn.key}|${sbn.postTime}|${(title + "\n" + text).hashCode()}",
                    ),
                )
            } catch (e: Exception) {
                // Không ghi nội dung thông báo ra log.
                Log.e(TAG, "Không xử lý được thông báo từ ${sbn.packageName}", e)
            }
        }
    }

    private fun isZalo(sbn: StatusBarNotification) = sbn.packageName == ChatSender.ZALO ||
        (BuildConfig.DEBUG && sbn.packageName == "com.android.shell" && sbn.tag.orEmpty().startsWith("ZALO"))

    private class ChatMessage(val sender: String, val text: String, val time: Long, val key: String)

    /** Một thông báo Zalo có thể gộp nhiều tin và được đăng lại mỗi khi có tin mới, nên tách và nhận diện từng tin. */
    private fun chatMessages(sbn: StatusBarNotification): List<ChatMessage> {
        val n = sbn.notification
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages.orEmpty()
        if (style.isNotEmpty()) {
            return style.map { m ->
                // Tin trong nhóm có tên người gửi riêng; tên đó mới quyết định, không phải tên nhóm.
                val text = m.text?.toString().orEmpty()
                val sender = m.person?.name?.toString()?.takeIf { it.isNotBlank() } ?: title
                ChatMessage(sender, text, m.timestamp.takeIf { it > 0 } ?: sbn.postTime, "$sender|${m.timestamp}|${text.hashCode()}")
            }
        }
        val text = textOf(n)
        return listOf(ChatMessage(title, text, sbn.postTime, "${sbn.key}|${sbn.postTime}|${text.hashCode()}"))
    }

    private fun handleChat(sbn: StatusBarNotification) {
        val container = container
        val enabled = container.settings.zaloBanks.value
        if (enabled.isEmpty() || sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val messages = chatMessages(sbn).mapNotNull { m -> ChatSender.bankOf(m.sender, m.text, enabled)?.let { it to m } }
        if (messages.isEmpty()) return
        container.scope.launch {
            messages.forEach { (bank, m) ->
                try {
                    if (m.text == redactedText) {
                        reportRedacted(bank, m.time)
                    } else if (m.text.isNotBlank()) {
                        container.ledger.ingest(
                            RawNotificationEntity(
                                packageName = ChatSender.ZALO, bank = bank, title = m.sender, text = m.text, postedAt = m.time,
                                dedupKey = "${ChatSender.ZALO}|${m.key}",
                            ),
                        )
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Không xử lý được tin ngân hàng qua Zalo", e)
                }
            }
        }
    }

    /**
     * Từ Android 15, hệ thống thay nội dung thông báo mà nó cho là nhạy cảm bằng một câu cố định.
     * Giao dịch đó không đọc được, nên phải báo cho người dùng thay vì lặng lẽ bỏ qua.
     */
    private fun reportRedacted(bank: Bank, postedAt: Long) {
        val settings = container.settings
        if (postedAt <= settings.redactedAt.value) return
        val first = settings.redactedAt.value == 0L
        settings.setRedactedAt(postedAt)
        if (first) {
            val text = "Android đã che nội dung thông báo từ ${bank.label}, nên giao dịch chưa được ghi. Mở ứng dụng để xem cách khắc phục."
            Notifications.post(
                this, Notifications.REDACTED_ID,
                Notifications.builder(this, Notifications.ALERTS, "Không đọc được thông báo ngân hàng", text, text).build(),
            )
        }
    }

    private fun textOf(n: Notification): String {
        val e = n.extras
        return e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
            ?: e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.takeIf { it.isNotEmpty() }?.joinToString("\n")
            ?: e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
    }

    private suspend fun bankOf(sbn: StatusBarNotification): Bank? {
        // Bản debug: `adb shell cmd notification post <TAG> ...`, tag bắt đầu bằng tên ngân hàng.
        if (BuildConfig.DEBUG && sbn.packageName == "com.android.shell") {
            return Bank.entries.find { sbn.tag.orEmpty().startsWith(it.name) }
        }
        return container.dao.source(sbn.packageName)?.bank
    }

    companion object {
        private const val TAG = "BankListener"

        /** Câu thay thế, theo ngôn ngữ của máy. */
        private val redactedText: String by lazy {
            val res = Resources.getSystem()
            @SuppressLint("DiscouragedApi")
            val id = res.getIdentifier("redacted_notification_message", "string", "android")
            if (id != 0) res.getString(id) else "Sensitive notification content hidden"
        }

        private val connectedState = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = connectedState

        fun hasAccess(context: Context) = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        fun ensureBound(context: Context) {
            if (hasAccess(context) && !connected.value) requestRebind(ComponentName(context, BankNotificationListener::class.java))
        }
    }
}
