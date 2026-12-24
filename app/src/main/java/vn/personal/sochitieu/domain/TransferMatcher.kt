package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.OwnAccountEntity
import vn.personal.sochitieu.data.RejectedPairEntity
import vn.personal.sochitieu.data.TransactionEntity
import kotlin.math.abs

object TransferMatcher {
    const val WINDOW_MS = 5 * 60_000L

    sealed interface Result {
        data object None : Result
        data class Match(val other: TransactionEntity) : Result

        /** Nhiều ứng viên: không tự ghép, để người dùng chọn. */
        data class Ambiguous(val others: List<TransactionEntity>) : Result
    }

    fun match(tx: TransactionEntity, pool: List<TransactionEntity>, rejected: Set<RejectedPairEntity>): Result {
        val found = pool.filter { isCandidate(tx, it, rejected) }
        return when (found.size) {
            0 -> Result.None
            1 -> Result.Match(found.single())
            else -> Result.Ambiguous(found)
        }
    }

    /** Các giao dịch có ít nhất một khoản khác có thể ghép thành chuyển nội bộ. */
    fun suggested(txs: List<TransactionEntity>, rejected: Set<RejectedPairEntity>): Set<Long> {
        val (into, out) = txs.filter { it.linkedTransactionId == null }.partition { it.direction == Direction.IN }
        val outByAmount = out.groupBy { it.amount }
        return into.flatMap { a -> outByAmount[a.amount].orEmpty().filter { isCandidate(a, it, rejected) }.flatMap { listOf(a.id, it.id) } }.toSet()
    }

    fun isCandidate(a: TransactionEntity, b: TransactionEntity, rejected: Set<RejectedPairEntity>) =
        a.id != b.id &&
            a.bank != b.bank &&
            a.direction != b.direction &&
            a.amount == b.amount &&
            a.linkedTransactionId == null && b.linkedTransactionId == null &&
            a.repaysId == null && b.repaysId == null && a.people == 0 && b.people == 0 &&
            timeGap(a, b) <= WINDOW_MS &&
            pairOf(a.id, b.id) !in rejected &&
            !Refunds.isRefund((if (a.direction == Direction.IN) a else b).content)

    /**
     * Giờ trong nội dung thường chỉ chính xác đến phút, còn thông báo có thể đến trễ. Chỉ so giờ
     * trong nội dung khi cả hai bên đều có; ngược lại so giờ đăng.
     */
    private fun timeGap(a: TransactionEntity, b: TransactionEntity) =
        if (a.timeFromText && b.timeFromText) abs(a.occurredAt - b.occurredAt) else abs(a.postedAt - b.postedAt)

    fun pairOf(a: Long, b: Long) = RejectedPairEntity(minOf(a, b), maxOf(a, b))

    private const val MIN_ACCOUNT_DIGITS = 6
    private val MASKED = Regex("""(?<![\p{L}\d*])(\d*)[xX*•]{2,}(\d*)(?![\p{L}\d*])""")

    /** Số tài khoản (không phải tên): đủ chắc để tự kết luận là chuyển cho chính mình. */
    fun accountDigits(value: String): String? =
        value.filterNot { it == ' ' || it == '.' || it == '-' }.takeIf { v -> v.length >= MIN_ACCOUNT_DIGITS && v.all { it in '0'..'9' } }

    /**
     * Ngân hàng khác của mình có số tài khoản xuất hiện trong thông báo.
     * @return null nếu không có, hoặc có từ hai ngân hàng trở lên nên không biết chọn bên nào.
     */
    fun ownCounterpart(text: String, bank: Bank, own: List<OwnAccountEntity>): Bank? =
        own.filter { it.bank != null && it.bank != bank }
            .filter { a -> accountDigits(a.value)?.let { containsAccount(text, it) } == true }
            .mapNotNull { it.bank }.distinct().singleOrNull()

    enum class Evidence { CONFIRMED, UNKNOWN, CONFLICT }

    private const val ACCOUNT_TOKEN = """\b[^\d\n]{0,40}?(?<![\dX*])[\dX*]{8,19}(?![\dX*])"""
    private val DESTINATION = Regex("""\b(?:DEN|TOI|CHO|NGUOI NHAN|TK NHAN|TAI KHOAN NHAN)$ACCOUNT_TOKEN""")
    private val SOURCE = Regex("""\b(?:TU|NGUOI CHUYEN|NGUOI GUI|TK CHUYEN|TK GUI|TAI KHOAN CHUYEN)$ACCOUNT_TOKEN""")

    /**
     * Số tài khoản trong thông báo của hai bên nói gì về một cặp cùng số tiền, cùng lúc.
     * CONFLICT khi thông báo ghi rõ tài khoản bên kia mà không phải của mình; chỉ kết luận được nếu
     * người dùng đã khai số tài khoản ở ngân hàng đó.
     */
    fun evidence(outText: String, outBank: Bank, inText: String, inBank: Bank, own: List<OwnAccountEntity>): Evidence {
        fun numbers(bank: Bank) = own.filter { it.bank == bank }.mapNotNull { accountDigits(it.value) }
        val from = numbers(outBank)
        val to = numbers(inBank)
        if (to.any { containsAccount(outText, it) } || from.any { containsAccount(inText, it) }) return Evidence.CONFIRMED
        val wrongTarget = to.isNotEmpty() && DESTINATION.containsMatchIn(outText.foldVietnamese())
        val wrongSource = from.isNotEmpty() && SOURCE.containsMatchIn(inText.foldVietnamese())
        return if (wrongTarget || wrongSource) Evidence.CONFLICT else Evidence.UNKNOWN
    }

    /** Khớp cả số bị che một phần như 1903xxxx8888, miễn còn thấy ít nhất 4 số cuối hoặc 6 số tổng cộng. */
    private fun containsAccount(text: String, digits: String): Boolean {
        if (Regex("(?<!\\d)$digits(?!\\d)").containsMatchIn(text)) return true
        return MASKED.findAll(text).any { m ->
            val (head, tail) = m.destructured
            (tail.length >= 4 || (tail.length >= 3 && head.length + tail.length >= 6)) &&
                head.length + tail.length < digits.length && digits.startsWith(head) && digits.endsWith(tail)
        }
    }

    /** Nội dung có nhắc đến tài khoản/tên của mình không. Chỉ đủ để hoãn cảnh báo, không đủ để kết luận. */
    fun mentionsOwnAccount(content: String, own: List<OwnAccountEntity>): Boolean {
        val folded = content.foldVietnamese()
        return own.any { containsWord(folded, it.value.foldVietnamese()) }
    }
}
