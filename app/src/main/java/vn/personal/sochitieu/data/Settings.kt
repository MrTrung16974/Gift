package vn.personal.sochitieu.data

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import vn.personal.sochitieu.domain.pbkdf2
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.min

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit { putBoolean("onboarded", v) }

    var reportHour: Int
        get() = prefs.getInt("report_hour", 21)
        set(v) = prefs.edit { putInt("report_hour", v) }

    var reportMinute: Int
        get() = prefs.getInt("report_minute", 0)
        set(v) = prefs.edit { putInt("report_minute", v) }

    /** Lúc báo cáo gần nhất được tạo, để báo cáo sau nhắc các giao dịch đến muộn. */
    var lastReportAt: Long
        get() = prefs.getLong("last_report_at", 0)
        set(v) = prefs.edit { putLong("last_report_at", v) }

    /** Tính luôn kết quả của bộ đọc chung vào tổng, không chờ xác nhận. */
    var trustGenericParser: Boolean
        get() = prefs.getBoolean("trust_generic", false)
        set(v) = prefs.edit { putBoolean("trust_generic", v) }

    private val redactedState = MutableStateFlow(prefs.getLong("redacted_at", 0))

    /** Lần gần nhất Android che nội dung một thông báo ngân hàng; 0 nếu không có hoặc đã xử lý. */
    val redactedAt: StateFlow<Long> = redactedState

    fun setRedactedAt(at: Long) {
        prefs.edit { putLong("redacted_at", at) }
        redactedState.value = at
    }

    var biometricEnabled: Boolean
        get() = prefs.getBoolean("biometric", false)
        set(v) = prefs.edit { putBoolean("biometric", v) }

    val hasPin get() = prefs.contains("pin_hash")

    fun setPin(pin: String?) = prefs.edit {
        if (pin == null) {
            remove("pin_hash"); remove("pin_salt"); remove("biometric")
        } else {
            val salt = ByteArray(16).also(SecureRandom()::nextBytes)
            putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            putString("pin_hash", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
        }
        remove("pin_fails"); remove("pin_locked_until")
    }

    /** Thời gian còn phải chờ sau nhiều lần nhập sai. */
    fun pinWaitMs(now: Long = System.currentTimeMillis()): Long =
        // Chặn trên để việc chỉnh lùi đồng hồ không khóa app vô thời hạn.
        (prefs.getLong("pin_locked_until", 0) - now).coerceIn(0, MAX_WAIT)

    fun checkPin(pin: String): Boolean {
        if (pinWaitMs() > 0) return false
        val salt = Base64.decode(prefs.getString("pin_salt", null) ?: return false, Base64.NO_WRAP)
        val expected = Base64.decode(prefs.getString("pin_hash", null) ?: return false, Base64.NO_WRAP)
        val ok = MessageDigest.isEqual(hash(pin, salt), expected)
        val fails = if (ok) 0 else prefs.getInt("pin_fails", 0) + 1
        prefs.edit(commit = true) {
            putInt("pin_fails", fails)
            if (fails >= 5) putLong("pin_locked_until", System.currentTimeMillis() + min(30_000L shl min(fails - 5, 5), MAX_WAIT))
        }
        return ok
    }

    private fun hash(pin: String, salt: ByteArray) = pbkdf2(pin.toCharArray(), salt, 120_000)

    private companion object { const val MAX_WAIT = 15 * 60_000L }
}
