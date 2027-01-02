package vn.personal.sochitieu.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import vn.personal.sochitieu.R
import vn.personal.sochitieu.ui.MainActivity

object Notifications {
    const val ALERTS = "budget_alerts"
    const val REPORTS = "daily_report"
    const val ASK = "category_ask"
    const val REPORT_ID = 1
    const val REDACTED_ID = 2
    const val BACKUP_ID = 3

    fun createChannels(context: Context) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(ALERTS, "Cảnh báo hạn mức", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(REPORTS, "Báo cáo hàng ngày", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(ASK, "Hỏi mục chi", NotificationManager.IMPORTANCE_DEFAULT),
            ),
        )
    }

    fun builder(context: Context, channel: String, title: String, text: String, publicText: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        fun base(body: String) = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_wallet).setContentTitle(title).setContentText(body)
        // Số tiền không hiện trên màn hình khóa nếu người dùng chọn ẩn nội dung nhạy cảm.
        return base(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(base(publicText).build())
    }

    fun canPost(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, notification: Notification): Boolean {
        if (!canPost(context)) return false
        NotificationManagerCompat.from(context).notify(id, notification)
        return true
    }
}
