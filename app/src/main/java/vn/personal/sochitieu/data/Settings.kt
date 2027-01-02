package vn.personal.sochitieu.data

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import vn.personal.sochitieu.domain.pbkdf2
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.MonthCycle
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import kotlin.math.min

enum class ThemeMode(val label: String) {
    SYSTEM("Hệ thống"),
    LIGHT("Sáng"),
    DARK("Tối"),
}

enum class AccentTheme(val label: String) {
    SAPPHIRE("Lam Ngọc"),
    EMERALD("Lục Bảo"),
    AMETHYST("Thiên Hà"),
    AMBER("Hổ Phách"),
    ROSE("Thạch Anh"),
}

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit { putBoolean("onboarded", v) }

    private val reportTimeState = MutableStateFlow(prefs.getInt("report_hour", 21) to prefs.getInt("report_minute", 0))
    val reportTime: StateFlow<Pair<Int, Int>> = reportTimeState

    var reportHour: Int
        get() = reportTimeState.value.first
        set(v) {
            prefs.edit { putInt("report_hour", v) }
            reportTimeState.value = v to reportTimeState.value.second
        }

    var reportMinute: Int
        get() = reportTimeState.value.second
        set(v) {
            prefs.edit { putInt("report_minute", v) }
            reportTimeState.value = reportTimeState.value.first to v
        }

    private val themeModeState = MutableStateFlow(
        ThemeMode.entries.find { it.name == prefs.getString("theme_mode", null) } ?: ThemeMode.SYSTEM,
    )
    val themeMode: StateFlow<ThemeMode> = themeModeState

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit { putString("theme_mode", mode.name) }
        themeModeState.value = mode
    }

    private val accentThemeState = MutableStateFlow(
        AccentTheme.entries.find { it.name == prefs.getString("accent_theme", null) } ?: AccentTheme.SAPPHIRE,
    )
    val accentTheme: StateFlow<AccentTheme> = accentThemeState

    fun setAccentTheme(accent: AccentTheme) {
        prefs.edit { putString("accent_theme", accent.name) }
        accentThemeState.value = accent
    }

    private val displayNameState = MutableStateFlow(prefs.getString("display_name", "").orEmpty())
    val displayName: StateFlow<String> = displayNameState

    fun setDisplayName(name: String) {
        val clean = name.trim().take(32)
        prefs.edit { putString("display_name", clean) }
        displayNameState.value = clean
    }

    /** Tài khoản ghi trong tin nhắn nhờ trả tiền, người dùng tự nhập. */
    var receiveAccount: String
        get() = prefs.getString("receive_account", "").orEmpty()
        set(value) = prefs.edit { putString("receive_account", value.trim().take(120)) }

    /** Nội dung mã QR nhận tiền của người dùng; trống là chưa có. */
    var receiveQr: String
        get() = prefs.getString("receive_qr", "").orEmpty()
        set(value) = prefs.edit { putString("receive_qr", value) }

    private fun readCycle(prefix: String) = MonthCycle(
        prefs.getInt("${prefix}month_start_day", 1).coerceIn(1, 31),
        prefs.getStringSet("${prefix}month_starts", null).orEmpty().associate { it.substringBefore('=').toInt() to LocalDate.parse(it.substringAfter('=')) },
    )

    private fun writeCycle(prefix: String, cycle: MonthCycle) = prefs.edit {
        putInt("${prefix}month_start_day", cycle.startDay)
        putStringSet("${prefix}month_starts", cycle.exceptions.map { (month, date) -> "$month=$date" }.toSet())
    }

    private val monthCycleState = MutableStateFlow(readCycle(""))

    /** Tháng bắt đầu từ ngày nào, kể cả những tháng lệch thường lệ. */
    val monthCycle: StateFlow<MonthCycle> = monthCycleState

    fun setMonthCycle(cycle: MonthCycle) {
        writeCycle("", cycle)
        monthCycleState.value = cycle
    }

    /** Tháng của các lần đóng định kỳ trong sổ đang ghi theo cách chia nào; khác [monthCycle] thì Ledger.syncBillMonths phải chuyển. */
    var billCycle: MonthCycle
        get() = readCycle("bill_")
        set(v) = writeCycle("bill_", v)

    private val hideAmountsState = MutableStateFlow(prefs.getBoolean("hide_amounts", false))
    val hideAmounts: StateFlow<Boolean> = hideAmountsState

    fun setHideAmounts(hidden: Boolean) {
        prefs.edit { putBoolean("hide_amounts", hidden) }
        hideAmountsState.value = hidden
    }

    fun toggleHideAmounts() = setHideAmounts(!hideAmountsState.value)

    /** Ngân hàng chọn ở lần ghi biên lai trước, dùng khi không biết ảnh đến từ app nào. */
    var lastReceiptBank: Bank?
        get() = Bank.entries.find { it.name == prefs.getString("last_receipt_bank", null) }
        set(v) = prefs.edit { putString("last_receipt_bank", v?.name) }

    /** Lúc báo cáo gần nhất được tạo, để báo cáo sau nhắc các giao dịch đến muộn. */
    var lastReportAt: Long
        get() = prefs.getLong("last_report_at", 0)
        set(v) = prefs.edit { putLong("last_report_at", v) }

    private val zaloBanksState = MutableStateFlow(
        prefs.getStringSet("zalo_banks", setOf(Bank.TECHCOMBANK.name)).orEmpty().mapNotNull { n -> Bank.entries.find { it.name == n } }.toSet(),
    )

    /** Ngân hàng được đọc biến động số dư qua tin Zalo. */
    val zaloBanks: StateFlow<Set<Bank>> = zaloBanksState

    fun setZaloBank(bank: Bank, on: Boolean) {
        val next = if (on) zaloBanksState.value + bank else zaloBanksState.value - bank
        prefs.edit { putStringSet("zalo_banks", next.map { it.name }.toSet()) }
        zaloBanksState.value = next
    }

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

    /** Đã áp dụng một lần cách phân loại mới (tiền vào không chờ xác nhận, tiết kiệm riêng) cho sổ cũ. */
    var reclassifiedVersion: Int
        get() = prefs.getInt("reclassified_version", 0)
        set(v) = prefs.edit { putInt("reclassified_version", v) }

    /** Đã thêm một lần các mục chi mới cho Tiêu dùng; người dùng xóa đi thì không tạo lại. */
    var spendingTagsAdded: Boolean
        get() = prefs.getBoolean("spending_tags_added", false)
        set(v) = prefs.edit { putBoolean("spending_tags_added", v) }

    /** Đã thêm một lần các từ khóa của Categorizer.MORE; người dùng xóa đi thì không thêm lại. */
    var moreKeywordsAdded: Boolean
        get() = prefs.getBoolean("more_keywords_added", false)
        set(v) = prefs.edit { putBoolean("more_keywords_added", v) }

    /** Đã tách một lần mục Đi chợ, siêu thị khỏi Mua sắm và đổi tên nhóm Giải trí; người dùng sửa lại thì giữ. */
    var groceriesSplit: Boolean
        get() = prefs.getBoolean("groceries_split", false)
        set(v) = prefs.edit { putBoolean("groceries_split", v) }

    /** Mặc định bật: đã đặt PIN và máy có vân tay thì hỏi vân tay ngay khi mở app. */
    var biometricEnabled: Boolean
        get() = prefs.getBoolean("biometric", true)
        set(v) = prefs.edit { putBoolean("biometric", v) }

    val hasPin get() = prefs.contains("pin_hash")

    /** Độ dài mã PIN khi được đặt mới; 0 với PIN cũ không lưu độ dài. */
    val pinLength get() = prefs.getInt("pin_length", 0)

    fun setPin(pin: String?) = prefs.edit {
        if (pin == null) {
            remove("pin_hash"); remove("pin_salt"); remove("pin_length"); remove("biometric")
        } else {
            val salt = ByteArray(16).also(SecureRandom()::nextBytes)
            putString("pin_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            putString("pin_hash", Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            putInt("pin_length", pin.length)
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
