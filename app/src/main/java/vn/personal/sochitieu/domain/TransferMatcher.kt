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

    fun isCandidate(a: TransactionEntity, b: TransactionEntity, rejected: Set<RejectedPairEntity>) =
        a.id != b.id &&
            a.bank != b.bank &&
            a.direction != b.direction &&
            a.amount == b.amount &&
            a.linkedTransactionId == null && b.linkedTransactionId == null &&
            timeGap(a, b) <= WINDOW_MS &&
            pairOf(a.id, b.id) !in rejected

    /**
     * Giờ trong nội dung thường chỉ chính xác đến phút, còn thông báo có thể đến trễ. Chỉ so giờ
     * trong nội dung khi cả hai bên đều có; ngược lại so giờ đăng.
     */
    private fun timeGap(a: TransactionEntity, b: TransactionEntity) =
        if (a.timeFromText && b.timeFromText) abs(a.occurredAt - b.occurredAt) else abs(a.postedAt - b.postedAt)

    fun pairOf(a: Long, b: Long) = RejectedPairEntity(minOf(a, b), maxOf(a, b))

    /** Nội dung có nhắc đến tài khoản/tên của mình không. Chỉ đủ để hoãn cảnh báo, không đủ để kết luận. */
    fun mentionsOwnAccount(content: String, own: List<OwnAccountEntity>): Boolean {
        val folded = content.foldVietnamese()
        return own.any { containsWord(folded, it.value.foldVietnamese()) }
    }
}
