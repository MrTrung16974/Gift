package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/** Những thứ giúp ghi tay nhanh: khoản hay ghi, và thứ tự danh mục. */
object QuickEntry {
    private const val DAY = 86_400_000L
    private const val LOOK_BACK = 60 * DAY
    private const val MAX_LENGTH = 24

    /** Khoản chi ghi tay: giờ ghi là giờ giao dịch và không có số dư ngân hàng báo. */
    private fun byHand(tx: TransactionEntity) = tx.type == TxType.EXPENSE && tx.balance == null && !tx.timeFromText && tx.postedAt == tx.occurredAt &&
        tx.billId == null && tx.parts.isEmpty() && !tx.needsReview && tx.content.isNotBlank() && tx.content.length <= MAX_LENGTH

    /** Khoản ghi tay trong 60 ngày để ghi lại; cùng nội dung và số tiền là một, ghi nhiều lần đứng trước, rồi mới nhất. */
    fun recent(all: List<TransactionEntity>, now: Long, limit: Int = 6): List<TransactionEntity> =
        all.filter { byHand(it) && now - it.occurredAt in -DAY..LOOK_BACK }
            .groupBy { it.content.trim().foldVietnamese() to it.amount }.values
            .sortedWith(compareByDescending<List<TransactionEntity>> { it.size }.thenByDescending { list -> list.maxOf { it.occurredAt } })
            .take(limit).map { list -> list.maxBy { it.occurredAt } }

    /** Danh mục nên hiện trước: mục hợp với nội dung đang gõ, rồi mục hay dùng, rồi các mục còn lại. */
    fun order(categories: List<Long>, suggestions: List<Long>, all: List<TransactionEntity>): List<Long> {
        val used = all.mapNotNull { it.categoryId }.groupingBy { it }.eachCount()
        return (suggestions + categories.sortedByDescending { used[it] ?: 0 }).distinct().filter { it in categories }
    }
}
