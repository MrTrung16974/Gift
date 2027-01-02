package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import kotlin.math.abs

/**
 * Tiền hoàn lại: Grab, MoMo... giữ tiền trước rồi hoàn, hoặc hủy đơn. Không phải thu nhập;
 * tìm được khoản đã trừ thì gắn vào đó (repaysId) để khoản chi cũng về 0.
 */
object Refunds {
    private val WORDS = Regex("""\b(?:HOAN (?:LAI )?TIEN|HOAN TRA|REFUND|REVERSAL|HUY GIAO DICH|HUY GD)\b""")

    fun isRefund(content: String) = WORDS.containsMatchIn(content.foldVietnamese())

    /** Chưa gắn với khoản chi nào, và người dùng chưa nói đây là thu nhập ([TransactionEntity.inPlan] còn trống). */
    fun isLoose(tx: TransactionEntity) = tx.type == TxType.INCOME && tx.repaysId == null && tx.inPlan == null && isRefund(tx.content)

    /** Mã giao dịch: đủ dài, có cả chữ lẫn số; số thuần có thể chỉ là số điện thoại hoặc ngày. */
    private fun codes(content: String) = content.uppercase().split(Regex("[^A-Z0-9]+"))
        .filter { w -> w.length >= 8 && w.any { it in 'A'..'Z' } && w.any { it in '0'..'9' } }.toSet()

    /** Các khoản chi có thể là gốc của [refund], gần nhất trước. */
    fun candidates(refund: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> = all.filter {
        it.type == TxType.EXPENSE && it.bank == refund.bank && it.amount - it.reimbursed >= refund.amount &&
            refund.occurredAt - it.occurredAt in -LOOK_AHEAD..LOOK_BACK
    }.sortedBy { abs(refund.occurredAt - it.occurredAt) }

    /** Khoản chi được hoàn: trùng mã giao dịch, hoặc trùng đúng số tiền trong 7 ngày. */
    fun match(refund: TransactionEntity, all: List<TransactionEntity>): TransactionEntity? {
        if (!isLoose(refund)) return null
        val options = candidates(refund, all)
        val codes = codes(refund.content)
        options.firstOrNull { e -> codes(e.content).any { it in codes } }?.let { return it }
        // Bạn bè cũng hay ghi "hoàn tiền": đang có khoản chờ trả thì để người dùng chọn.
        if (Splits.worthAsking(refund, all).isNotEmpty() || Splits.debtFor(refund, all) != null) return null
        return options.firstOrNull { it.amount == refund.amount && it.reimbursed == 0L && it.people == 0 && refund.occurredAt - it.occurredAt <= 7 * DAY }
    }

    private const val MINUTE = 60_000L
    private const val DAY = 86_400_000L

    /** Khoản gốc nằm trong khoảng này quanh lúc hoàn. */
    const val LOOK_BACK = 45 * DAY
    const val LOOK_AHEAD = 5 * MINUTE
}
