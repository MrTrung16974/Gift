package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.parser.ParsedTransaction
import kotlin.math.abs

object Deduplicator {
    private const val NO_KEY_WINDOW = 2 * 60_000L
    private const val BALANCE_WINDOW = 10 * 60_000L

    fun fingerprint(bank: Bank, direction: Direction, amount: Long, content: String) =
        "$bank|$direction|$amount|${content.foldVietnamese()}"

    /** Dấu của khoản ghi từ biên lai: thông báo đến sau của cùng giao dịch được gộp vào, không tạo khoản mới. */
    fun receiptFingerprint(bank: Bank, amount: Long, content: String) =
        RECEIPT + fingerprint(bank, Direction.OUT, amount, content)

    /** Dấu của vế chuyển khoản app tự tạo vì ngân hàng đó không gửi thông báo. */
    fun inferredFingerprint(bank: Bank, direction: Direction, amount: Long, content: String) =
        INFERRED + fingerprint(bank, direction, amount, content)

    fun isInferred(tx: TransactionEntity) = tx.fingerprint.startsWith(INFERRED)

    const val INFERRED = "inferred|"
    const val RECEIPT = "receipt|"
    const val AWAIT_WINDOW = 5 * 60_000L

    /** @param sameFingerprint các giao dịch đã lưu có cùng [fingerprint]. */
    fun isDuplicate(new: ParsedTransaction, postedAt: Long, sameFingerprint: List<TransactionEntity>) =
        sameFingerprint.any { old ->
            val bothBalances = new.balance != null && old.balance != null
            val bothTimes = new.timeFromText && old.timeFromText
            when {
                // Số dư khác nhau chứng tỏ là hai giao dịch thật, dù mọi thứ khác giống hệt.
                bothBalances && new.balance != old.balance -> false
                bothTimes -> new.occurredAt == old.occurredAt
                bothBalances -> abs(postedAt - old.postedAt) <= BALANCE_WINDOW
                else -> abs(postedAt - old.postedAt) <= NO_KEY_WINDOW
            }
        }
}
