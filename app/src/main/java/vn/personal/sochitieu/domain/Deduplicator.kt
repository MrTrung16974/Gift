package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.parser.ParsedTransaction
import kotlin.math.abs

object Deduplicator {
    private const val NO_KEY_WINDOW = 2 * 60_000L
    private const val BALANCE_WINDOW = 10 * 60_000L

    fun fingerprint(bank: Bank, direction: Direction, amount: Long, content: String) =
        "$bank|$direction|$amount|${content.foldVietnamese()}"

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
