package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/** Một phần của khoản chi thuộc một mục; [categoryId] null là chưa phân loại. */
data class Part(val categoryId: Long?, val amount: Long)

/**
 * Một lần chuyển gồm nhiều khoản (700k = 500k tiền cưới + 200k tiền ăn). Sổ vẫn giữ một giao dịch với đúng số tiền ngân hàng báo;
 * [TransactionEntity.parts] ghi các phần tách ra, phần còn lại thuộc danh mục chính. Chỉ lúc tính theo mục mới tách bằng [expand].
 */
object Parts {
    private const val NO_CATEGORY = 0L

    fun parse(text: String): List<Part> = text.split(';').mapNotNull { item ->
        val (id, amount) = item.split(':').takeIf { it.size == 2 }?.map { it.toLongOrNull() ?: return@mapNotNull null } ?: return@mapNotNull null
        Part(id.takeIf { it != NO_CATEGORY }, amount).takeIf { amount > 0 }
    }

    fun format(parts: List<Part>): String = parts.filter { it.amount > 0 }.joinToString(";") { "${it.categoryId ?: NO_CATEGORY}:${it.amount}" }

    /** Khoản định kỳ, chuyển nội bộ, tiết kiệm luôn tính trọn, nên cách chia đã ghi tạm không dùng. */
    private fun applies(tx: TransactionEntity) = tx.parts.isNotEmpty() && tx.type == TxType.EXPENSE && tx.billId == null

    /** Mọi phần của giao dịch, danh mục chính trước; tổng luôn đúng bằng số tiền, kể cả khi số tiền đã bị sửa nhỏ đi. */
    fun of(tx: TransactionEntity): List<Part> {
        if (!applies(tx)) return listOf(Part(tx.categoryId, tx.amount))
        var room = tx.amount
        val extra = parse(tx.parts).map { p -> p.copy(amount = minOf(p.amount, room)).also { room -= it.amount } }
        return (listOf(Part(tx.categoryId, room)) + extra).filter { it.amount > 0 }
            .groupBy { it.categoryId }.map { (id, list) -> Part(id, list.sumOf { it.amount }) }
    }

    fun isSplit(tx: TransactionEntity) = applies(tx) && of(tx).size > 1

    /** Tách thành từng khoản theo mục, giữ nguyên id; tiền người khác trả lại được trừ đều theo tỷ lệ. */
    fun expand(tx: TransactionEntity): List<TransactionEntity> {
        if (!applies(tx)) return listOf(tx)
        val paid = minOf(tx.reimbursed, tx.amount)
        var amountSoFar = 0L
        var paidSoFar = 0L
        return of(tx).map { part ->
            amountSoFar += part.amount
            val upTo = paid * amountSoFar / tx.amount
            tx.copy(categoryId = part.categoryId, amount = part.amount, reimbursed = upTo - paidSoFar, people = 0, owed = 0, parts = "", shares = "")
                .also { paidSoFar = upTo }
        }
    }

    fun expand(txs: List<TransactionEntity>): List<TransactionEntity> = if (txs.none(::applies)) txs else txs.flatMap(::expand)

    /** "Cưới hỏi, Ăn uống"; null khi không chia. */
    fun names(tx: TransactionEntity, nameOf: (Long) -> String?): String? =
        if (!isSplit(tx)) null else of(tx).joinToString(" + ") { p -> p.categoryId?.let(nameOf) ?: "Chưa phân loại" }
}
