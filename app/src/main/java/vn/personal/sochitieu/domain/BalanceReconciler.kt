package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.BalanceCheckEntity
import vn.personal.sochitieu.data.TransactionEntity

data class BalanceGap(
    /** Số dư app tính ra từ lần đối chiếu trước. */
    val expected: Long,
    val actual: Long,
) {
    /** Âm: có khoản chi chưa ghi. Dương: có khoản thu chưa ghi. */
    val difference get() = actual - expected
}

object BalanceReconciler {
    /** @param last lần đối chiếu gần nhất của ngân hàng này; giao dịch sau đó mới được cộng trừ. */
    fun expected(last: BalanceCheckEntity, all: List<TransactionEntity>): Long =
        last.balance + all.filter { it.bank == last.bank && it.occurredAt > last.checkedAt }
            .sumOf { if (it.direction == Direction.IN) it.amount else -it.amount }

    /**
     * Khoản bên ngân hàng khác giải thích được chênh lệch: thiếu vế chuyển đi (hoặc đến) của một lần
     * chuyển nội bộ, vì ngân hàng này không gửi thông báo.
     */
    fun transferCandidates(last: BalanceCheckEntity, gap: BalanceGap, all: List<TransactionEntity>): List<TransactionEntity> {
        if (gap.difference == 0L) return emptyList()
        val wanted = if (gap.difference < 0) Direction.IN else Direction.OUT
        return all.filter {
            it.bank != last.bank && it.bank != Bank.OTHER && it.direction == wanted && it.linkedTransactionId == null &&
                it.occurredAt > last.checkedAt && it.amount == kotlin.math.abs(gap.difference)
        }.sortedByDescending { it.occurredAt }.take(3)
    }
}
