package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/**
 * Khoản mình trả trước rồi chia cho nhiều người. Khoản chi giữ số đã trả ([TransactionEntity.amount]);
 * mỗi khoản tiền vào được gắn với nó ([TransactionEntity.repaysId]) làm phần chi giảm đi, và không tính là thu nhập.
 */
object Splits {
    private const val ROUND = 1_000L

    /** Phần mỗi người trả, làm tròn lên nghìn; [people] gồm cả mình. */
    fun share(amount: Long, people: Int): Long {
        if (people < 2) return 0
        val exact = (amount + people - 1) / people
        return minOf((exact + ROUND - 1) / ROUND * ROUND, amount / (people - 1))
    }

    /** Tổng tiền những người khác phải trả lại. */
    fun owed(amount: Long, people: Int): Long = share(amount, people) * (people - 1).coerceAtLeast(0)

    /** Còn chờ bao nhiêu. */
    fun remaining(tx: TransactionEntity): Long = if (tx.type == TxType.EXPENSE) (tx.owed - tx.reimbursed).coerceAtLeast(0) else 0

    /** Tiền vào không phải thu nhập: người khác trả lại, hoặc cửa hàng hoàn tiền. */
    fun isRepayment(tx: TransactionEntity) = tx.type == TxType.INCOME && (tx.repaysId != null || Refunds.isLoose(tx))

    private fun looksLike(amount: Long, expense: TransactionEntity) = amount == share(expense.amount, expense.people) || amount == remaining(expense)

    /** Các khoản đang chờ mà [income] có thể là tiền trả lại: khớp số tiền trước, rồi gần nhất. */
    fun waitingFor(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        all.filter { remaining(it) > 0 && it.occurredAt <= income.occurredAt + DAY }
            .sortedWith(compareByDescending<TransactionEntity> { looksLike(income.amount, it) }.thenByDescending { it.occurredAt })

    /** Các khoản tiền vào có thể là người khác trả cho [expense]. */
    fun repaymentsFor(expense: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        all.filter {
            it.type == TxType.INCOME && it.repaysId == null && it.occurredAt >= expense.occurredAt - DAY && it.inPlan != true && !PlanIncome.isSalary(it.content)
        }.sortedWith(compareByDescending<TransactionEntity> { looksLike(it.amount, expense) }.thenBy { it.occurredAt })

    /** Đáng hỏi ngay khi tiền vừa vào: không lớn hơn hẳn số đang chờ (người ta hay chuyển tròn). */
    fun worthAsking(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        if (income.type != TxType.INCOME || income.repaysId != null || PlanIncome.isSalary(income.content)) emptyList()
        else waitingFor(income, all).filter { income.amount <= remaining(it) * 12 / 10 }

    /**
     * Sửa cho số liệu chia tiền luôn khớp, sau khi giao dịch bị xóa, sửa số tiền, đổi loại hay ghép nội bộ.
     * @param txs mọi giao dịch có dính tới chia tiền, gồm cả khoản chi được trả lại.
     * @return những giao dịch phải ghi lại.
     */
    fun repair(txs: List<TransactionEntity>): List<TransactionEntity> {
        val expenses = txs.filter { it.type == TxType.EXPENSE }.map { it.id }.toSet()
        val linked = txs.map { if (it.repaysId != null && (it.type != TxType.INCOME || it.repaysId !in expenses)) it.copy(repaysId = null) else it }
        val paid = linked.filter { it.repaysId != null }.groupBy { it.repaysId }.mapValues { (_, list) -> list.sumOf { it.amount } }
        val fixed = linked.map {
            if (it.id !in expenses) it.copy(people = 0, owed = 0, reimbursed = 0)
            else it.copy(owed = it.owed.coerceIn(0, it.amount), reimbursed = paid[it.id] ?: 0)
        }
        return fixed.zip(txs).filter { (new, old) -> new != old }.map { it.first }
    }

    private const val DAY = 86_400_000L
}
