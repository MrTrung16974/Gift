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
