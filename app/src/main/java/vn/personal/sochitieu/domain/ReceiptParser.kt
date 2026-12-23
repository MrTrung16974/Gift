package vn.personal.sochitieu.domain

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Một dòng chữ nhận dạng được trên ảnh, kèm vị trí. */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height get() = bottom - top
}

data class ReceiptDraft(
    /** Số tiền có khả năng nhất đứng đầu; rỗng nếu không thấy. */
    val amounts: List<Long>,
    /** null nếu ảnh không có ngày; giờ trên thanh trạng thái không được dùng. */
    val occurredAt: Long?,
    val recipient: String?,
    val note: String?,
    /** Biên lai ghi thất bại hoặc đang xử lý. */
    val notCompleted: Boolean,
    /** Toàn bộ chữ đọc được, để tìm số tài khoản của mình. */
    val fullText: String,
) {
    val content get() = listOfNotNull(note, recipient).joinToString(" - ")
}

/**
 * Đọc ảnh biên lai chuyển khoản theo nhãn và vị trí chữ, không theo mẫu riêng của ngân hàng nào.
 * Kết quả luôn được người dùng xem lại trước khi lưu.
 */
class ReceiptParser(private val zone: ZoneId = ZoneId.systemDefault()) {

    private class Row(val lines: List<OcrLine>) {
        val text = lines.joinToString(" ") { it.text.trim() }
        val folded = text.foldVietnamese()
        val left = lines.first().left
        val height = lines.maxOf { it.height }
    }

    fun parse(lines: List<OcrLine>, now: Long): ReceiptDraft {
        val rows = toRows(lines.filter { it.text.isNotBlank() })
        return ReceiptDraft(
            amounts = amounts(rows),
            occurredAt = time(rows, now),
            recipient = valueOf(rows, RECIPIENT)?.takeIf { v -> v.any(Char::isLetter) },
            note = valueOf(rows, NOTE),
            notCompleted = rows.any { r -> NOT_COMPLETED.any { it in r.folded } },
            fullText = rows.joinToString("\n") { it.text },
        )
    }

    /** Ghép nhãn bên trái và giá trị bên phải thành một hàng. */
    private fun toRows(lines: List<OcrLine>): List<Row> {
        val groups = mutableListOf<MutableList<OcrLine>>()
        lines.sortedBy { it.top + it.bottom }.forEach { line ->
            val group = groups.lastOrNull()?.takeIf { g ->
                g.any { o -> min(o.bottom, line.bottom) - max(o.top, line.top) > min(o.height, line.height) / 2 }
            }
            if (group != null) group += line else groups += mutableListOf(line)
        }
        return groups.map { g -> Row(g.sortedBy { it.left }) }
    }

    private fun amounts(rows: List<Row>): List<Long> {
        val tallest = rows.maxOfOrNull { it.height }?.coerceAtLeast(1) ?: return emptyList()
        val scored = mutableListOf<Pair<Long, Double>>()
        rows.forEachIndexed { i, row ->
            val label = row.folded
            // Nhãn có thể nằm riêng ở hàng trên, với điều kiện hàng đó không phải là một cặp nhãn và giá trị khác.
            val above = rows.getOrNull(i - 1)?.folded?.takeIf { a -> a.none(Char::isDigit) }.orEmpty()
            if (NOT_AMOUNT.any { containsWord(label, it) }) return@forEachIndexed
            if (row.lines.size == 1 && NOT_AMOUNT.any { containsWord(above, it) }) return@forEachIndexed
            row.lines.forEach { line ->
                MONEY.findAll(line.text.replace(O_AS_ZERO, "0")).forEach { m ->
                    val currency = m.groupValues[1].isNotEmpty() || m.groupValues[3].isNotEmpty()
                    val digits = m.groupValues[2]
                    val grouped = digits.any { it == '.' || it == ',' }
                    val value = digits.replace(CENTS, "").filter(Char::isDigit).toLongOrNull() ?: 0
                    if (value <= 0 || !(currency || grouped)) return@forEach
                    var score = 2.0 * line.height / tallest
                    if (currency) score += 2
                    if (AMOUNT.any { containsWord(label, it) }) score += 3
                    if (AMOUNT.any { containsWord(above, it) }) score += 2
                    scored += value to score
                }
            }
        }
        return scored.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }
            .entries.sortedByDescending { it.value }.map { it.key }.take(4)
    }

    private fun valueOf(rows: List<Row>, labels: List<String>): String? {
        rows.forEachIndexed { i, row ->
            val label = labels.firstOrNull { row.folded == it || row.folded.startsWith("$it ") || row.folded.startsWith("$it:") } ?: return@forEachIndexed
            val same = afterLabel(row, label)
            if (same.isNotEmpty()) {
                // Giá trị xuống dòng thì phần sau thẳng với cột giá trị, không thẳng với cột nhãn.
                val valueLeft = row.lines.getOrNull(1)?.left ?: return clean(same)
                val more = rows.drop(i + 1).takeWhile { r -> r.lines.size == 1 && r.left > (row.left + valueLeft) / 2 }.take(2)
                return clean((listOf(same) + more.map { it.text }).joinToString(" "))
            }
            val next = rows.getOrNull(i + 1) ?: return null
            return if (ALL_LABELS.any { next.folded.startsWith(it) }) null else clean(next.text)
        }
        return null
    }

    /** Bỏ nhãn ở đầu hàng; đếm theo từ vì bỏ dấu không làm đổi số từ. */
    private fun afterLabel(row: Row, label: String): String =
        row.text.trim().split(Regex("\\s+")).drop(label.count { it == ' ' } + 1).joinToString(" ").trimStart(':', ' ')

    private fun clean(s: String) = s.trim().trim(':', '|', '-').trim().take(MAX_TEXT).ifEmpty { null }

    private fun time(rows: List<Row>, now: Long): Long? {
        rows.forEachIndexed { i, row ->
            val d = DATE.find(row.folded) ?: return@forEachIndexed
            val rest = row.folded.removeRange(d.range)
            val t = TIME.find(rest) ?: rows.getOrNull(i + 1)?.takeIf { r -> DATE.find(r.folded) == null }?.let { TIME.find(it.folded) }
            try {
                val (day, month, year) = d.destructured
                val fullYear = year.toInt().let { if (it < 100) 2000 + it else it }
                val clock = t?.let { LocalTime.of(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toIntOrNull() ?: 0) }
                    ?: Instant.ofEpochMilli(now).atZone(zone).toLocalTime()
                val millis = LocalDateTime.of(LocalDateTime.of(fullYear, month.toInt(), day.toInt(), 0, 0).toLocalDate(), clock)
                    .atZone(zone).toInstant().toEpochMilli()
                if (millis <= now + CLOCK_SKEW && now - millis < MAX_AGE) return min(millis, now)
            } catch (_: DateTimeException) {
                // Số đọc sai: thử hàng khác.
            }
        }
        return null
    }

    companion object {
        private const val MAX_TEXT = 200
        private const val CLOCK_SKEW = 5 * 60_000L
        private const val MAX_AGE = 366L * 86_400_000L

        private val MONEY = Regex(
            """(?<![\p{L}\d.,/:])(?:[+\-−–]\s*)?(VND|VNĐ|₫)?\s*(\d{1,3}(?:[.,]\s?\d{3})+(?:[.,]\d{2})?|\d+)(?![\d/:])\s*(VND|VNĐ|đồng|₫|[đd](?!\p{L}))?""",
            RegexOption.IGNORE_CASE,
        )
        private val CENTS = Regex("""[.,]\d{2}$""")
        private val O_AS_ZERO = Regex("""(?<=[\d.,])[oO](?=[\d.,oO]|\b)""")
        private val DATE = Regex("""(?<!\d)(\d{1,2})\s*(?:[/.-]|THANG|THG)\s*(\d{1,2})\s*(?:[/.-]|,|NAM)\s*(\d{4}|\d{2})(?!\d)""")
        private val TIME = Regex("""(?<!\d)([01]?\d|2[0-3])[:H]([0-5]\d)(?::([0-5]\d))?(?!\d)""")

        private val AMOUNT = listOf("SO TIEN", "AMOUNT", "TONG TIEN", "TONG THANH TOAN", "DA CHUYEN", "CHUYEN THANH CONG", "THANH TOAN THANH CONG")
        private val NOT_AMOUNT = listOf(
            "PHI", "FEE", "SO DU", "BALANCE", "TAI KHOAN", "STK", "ACCOUNT", "MA GIAO DICH", "MA GD", "MA THAM CHIEU",
            "SO THAM CHIEU", "REFERENCE", "GIAM GIA", "KHUYEN MAI", "HOAN TIEN", "NOI DUNG", "LOI NHAN",
        )
        private val RECIPIENT = listOf(
            "TEN NGUOI NHAN", "TEN NGUOI THU HUONG", "NGUOI THU HUONG", "NGUOI NHAN", "TEN TAI KHOAN NHAN", "CHUYEN DEN", "CHUYEN TOI",
            "DEN TAI KHOAN", "BENEFICIARY NAME", "BENEFICIARY", "RECIPIENT", "DEN", "TOI",
        )
        private val NOTE = listOf(
            "NOI DUNG CHUYEN KHOAN", "NOI DUNG CHUYEN TIEN", "NOI DUNG GIAO DICH", "NOI DUNG", "LOI NHAN", "DIEN GIAI", "GHI CHU",
            "DESCRIPTION", "MESSAGE", "REMARK",
        )
        private val ALL_LABELS = RECIPIENT.filter { it.length > 4 } + NOTE +
            listOf("SO TIEN", "PHI", "THOI GIAN", "NGAY", "MA GIAO DICH", "NGAN HANG", "TU TAI KHOAN", "TAI KHOAN")
        private val NOT_COMPLETED = listOf("THAT BAI", "KHONG THANH CONG", "DANG XU LY", "BI TU CHOI", "FAILED", "PENDING")
    }
}

/** Tìm giao dịch đã có mà biên lai này có thể trùng. */
fun sameAsReceipt(all: List<vn.personal.sochitieu.data.TransactionEntity>, bank: Bank, amount: Long, at: Long) =
    all.filter { it.bank == bank && it.direction == Direction.OUT && it.amount == amount && abs(it.occurredAt - at) <= 10 * 60_000L }
        .minByOrNull { abs(it.occurredAt - at) }
