package vn.personal.sochitieu.domain.parser

import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.foldVietnamese
import java.text.Normalizer
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Bộ đọc dự phòng, dựa trên các dấu hiệu chung của thông báo biến động số dư: số tiền có dấu +/-,
 * nhãn số dư, nhãn nội dung. Kết quả luôn có confident = false.
 */
class GenericParser(private val zone: ZoneId = ZoneId.systemDefault()) : BankParser {

    override fun parse(title: String, text: String, postedAt: Long): ParsedTransaction? {
        val full = Normalizer.normalize("$title\n$text", Normalizer.Form.NFC)
            .replace('\u00A0', ' ').replace('\u202F', ' ')
        val balanceMatch = BALANCE.find(full)
        val balance = balanceMatch?.let { parseAmount(it.groupValues[1]) }
        // Có số dư thì là biến động thật, chỉ kèm lời dặn "không chia sẻ OTP".
        if (balance == null && OTP.containsMatchIn(full)) return null
        val content = CONTENT.find(full)?.groupValues?.get(1)?.trim()?.trimEnd('|', ' ')
        // Phần nội dung do người chuyển tự gõ, nên không được dùng để tìm số tiền hay số dư.
        val head = CONTENT.find(full)?.let { full.removeRange(it.range) } ?: full
        val searchable = BALANCE.find(head)?.let { head.replaceRange(it.range, " ") } ?: head

        val evidence = balance != null || content != null || ACCOUNT.containsMatchIn(full)
        if (balance == null && PROMO.containsMatchIn(full)) return null

        val (direction, amount) = findSigned(searchable, evidence)
            ?: (if (evidence) findByVerb(searchable) else null)
            ?: return null
        if (amount <= 0) return null

        val time = findTime(head, postedAt)
        return ParsedTransaction(
            direction = direction,
            amount = amount,
            balance = balance,
            occurredAt = time ?: postedAt,
            timeFromText = time != null,
            content = (content ?: text.ifBlank { title }).trim().take(MAX_CONTENT),
            confident = false,
        )
    }

    private fun findSigned(s: String, evidence: Boolean): Pair<Direction, Long>? =
        SIGNED.findAll(s).firstNotNullOfOrNull { m ->
            val raw = m.groupValues[3]
            val hasCurrency = m.groupValues[2].isNotEmpty() || m.groupValues[4].isNotEmpty()
            val grouped = raw.any { it == '.' || it == ',' }
            if (!hasCurrency && !(grouped && evidence)) return@firstNotNullOfOrNull null
            val amount = parseAmount(raw) ?: return@firstNotNullOfOrNull null
            (if (m.groupValues[1] == "+") Direction.IN else Direction.OUT) to amount
        }

    private fun findByVerb(s: String): Pair<Direction, Long>? {
        val m = VERB.find(s) ?: return null
        val amount = parseAmount(m.groupValues[2]) ?: return null
        val verb = m.groupValues[1].foldVietnamese()
        return (if (verb in IN_VERBS) Direction.IN else Direction.OUT) to amount
    }

    private fun findTime(s: String, postedAt: Long): Long? {
        val a = TIME_DATE.find(s)?.groupValues?.drop(1)
        val b = if (a == null) DATE_TIME.find(s)?.groupValues?.drop(1) else null
        val parts = when {
            a != null -> Parts(a[3], a[4], a[5], a[0], a[1], a[2])
            b != null -> Parts(b[0], b[1], b[2], b[3], b[4], b[5])
            else -> return null
        }
        return try {
            val year = parts.year.toInt().let { if (it < 100) 2000 + it else it }
            val millis = LocalDateTime.of(
                year, parts.month.toInt(), parts.day.toInt(),
                parts.hour.toInt(), parts.minute.toInt(), parts.second.toIntOrNull() ?: 0,
            ).atZone(zone).toInstant().toEpochMilli()
            // Ngày lệch xa giờ đăng thường là hạn dùng hoặc kỳ sao kê, không phải giờ giao dịch.
            millis.takeIf { abs(it - postedAt) <= MAX_TIME_DRIFT }
        } catch (_: DateTimeException) {
            null
        }
    }

    private class Parts(
        val day: String, val month: String, val year: String,
        val hour: String, val minute: String, val second: String,
    )

    companion object {
        private const val MAX_CONTENT = 300
        private const val MAX_TIME_DRIFT = 2 * 24 * 60 * 60 * 1000L

        private const val NUM = """\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{2})?(?!\d)|\d+"""
        private const val CUR = """VND|VNĐ|đồng|đ(?![\p{L}])|₫"""

        private val OTP = Regex("""\bOTP\b|mã xác (?:thực|nhận)|ma xac (?:thuc|nhan)""", RegexOption.IGNORE_CASE)
        private val PROMO = Regex(
            """khuyến mãi|khuyen mai|ưu đãi|uu dai|voucher|giảm giá|giam gia|quà tặng|trúng thưởng|hoàn tiền (?:đến|tới|lên)""",
            RegexOption.IGNORE_CASE,
        )
        private val ACCOUNT = Regex("""(?:TK|STK|tài khoản|tai khoan|account)[^\n]{0,20}?[\dxX*]{3,}""", RegexOption.IGNORE_CASE)
        private val BALANCE = Regex(
            """(?<![\p{L}])(?:SD(?:KD|C)?|số dư|so du|balance)(?![\p{L}])[^\d\n]{0,30}?($NUM)""",
            RegexOption.IGNORE_CASE,
        )
        private val CONTENT = Regex(
            """(?<![\p{L}])(?:ND|nội dung(?: GD)?|noi dung(?: GD)?|mô tả|mo ta|lời nhắn|loi nhan)\s*:\s*([^\n]+)""",
            RegexOption.IGNORE_CASE,
        )
        private val SIGNED = Regex(
            """(?<![\p{L}\d.,*/\-])([+\-−–])\s*($CUR)?\s*($NUM)\s*($CUR)?""",
            RegexOption.IGNORE_CASE,
        )
        private val VERB = Regex(
            """(tăng|tang|giảm|giam|ghi có|ghi co|ghi nợ|ghi no|cộng|cong|trừ|tru|nhận được|nhan duoc|nhận|nhan|thanh toán|thanh toan|rút|rut|chuyển|chuyen)\s*:?\s*(?:số tiền|so tien)?\s*(?:VND|VNĐ)?\s*(\d{1,3}(?:[.,]\d{3})+|\d+)\s*(?:$CUR)""",
            RegexOption.IGNORE_CASE,
        )
        private val IN_VERBS = setOf("TANG", "GHI CO", "CONG", "NHAN DUOC", "NHAN")
        private val TIME_DATE = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?[\s,\-]*(?:ngày|ngay)?\s*(\d{1,2})[/-](\d{1,2})[/-](\d{4}|\d{2})""")
        private val DATE_TIME = Regex("""(?<!\d)(\d{1,2})[/-](\d{1,2})[/-](\d{4}|\d{2})[\s,\-]*(?:lúc|luc)?\s*(\d{1,2}):(\d{2})(?::(\d{2}))?""")
        private val CENTS = Regex("""[.,]\d{2}$""")

        fun mentionsOtp(text: String) = OTP.containsMatchIn(text)

        /** "1.234.567", "1,234,567" và "1,234,567.00" đều thành 1234567. */
        fun parseAmount(raw: String): Long? {
            val whole = if (raw.count { it == '.' || it == ',' } > 0) raw.replace(CENTS, "") else raw
            return whole.filter(Char::isDigit).toLongOrNull()
        }
    }
}
