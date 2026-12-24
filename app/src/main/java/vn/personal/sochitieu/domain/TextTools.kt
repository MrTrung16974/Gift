package vn.personal.sochitieu.domain

import java.text.Normalizer

private val COMBINING = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")

/** Bỏ dấu tiếng Việt, viết hoa, gộp khoảng trắng: dùng để so sánh nội dung. */
fun String.foldVietnamese(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(COMBINING, "")
        .replace('đ', 'd').replace('Đ', 'D')
        .uppercase()
        .replace(SPACES, " ")
        .trim()

fun formatVnd(amount: Long): String {
    val digits = kotlin.math.abs(amount).toString()
    val grouped = digits.reversed().chunked(3).joinToString(".").reversed()
    return (if (amount < 0) "-" else "") + grouped + " đ"
}

/** Định dạng ngắn gọn cho trục biểu đồ hoặc nhãn hẹp: 1,5 tr / 250k / 500 đ. */
fun formatVndCompact(amount: Long): String {
    val sign = if (amount < 0) "-" else ""
    val abs = kotlin.math.abs(amount)
    return when {
        abs >= 1_000_000_000L -> {
            val v = abs / 100_000_000L
            val whole = v / 10
            val frac = v % 10
            if (frac == 0L) "${sign}${whole} tỷ" else "${sign}${whole},${frac} tỷ"
        }
        abs >= 1_000_000L -> {
            val v = abs / 100_000L
            val whole = v / 10
            val frac = v % 10
            if (frac == 0L) "${sign}${whole} tr" else "${sign}${whole},${frac} tr"
        }
        abs >= 1_000L -> "${sign}${abs / 1_000L}k"
        else -> "${sign}${abs} đ"
    }
}

/** Nhóm chữ số bằng dấu chấm hàng nghìn khi nhập tiền: "1500000" -> "1.500.000". */
fun formatDigitsGrouped(digits: String): String {
    if (digits.isEmpty()) return ""
    return digits.reversed().chunked(3).joinToString(".").reversed()
}

/** Ẩn số tiền khi bật chế độ riêng tư. */
fun displayVnd(amount: Long, hidden: Boolean, signedPrefix: String = ""): String =
    if (hidden) "•••••• đ" else "$signedPrefix${formatVnd(amount)}"

/** Câu của ngân hàng, không phải tiền mạng: "GD THE TREN INTERNET". */
private val ONLINE = Regex("""\b(?:TREN|QUA) INTERNET\b|\bINTERNET BANKING\b""")

/** Nội dung đã bỏ dấu, dùng để dò từ khóa. */
fun String.foldForKeywords() = foldVietnamese().replace(ONLINE, " ")

/** Khớp nguyên từ, để "BE" không khớp trong "BEN THANH". Cả hai tham số đã foldVietnamese. */
fun containsWord(haystack: String, needle: String): Boolean {
    if (needle.isEmpty()) return false
    var i = haystack.indexOf(needle)
    while (i >= 0) {
        val before = haystack.getOrNull(i - 1)
        val after = haystack.getOrNull(i + needle.length)
        if (before?.isLetterOrDigit() != true && after?.isLetterOrDigit() != true) return true
        i = haystack.indexOf(needle, i + 1)
    }
    return false
}
