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

    /** Số từng người khác phải trả khi chia không đều; rỗng là chia đều. */
    fun customShares(tx: TransactionEntity): List<Long> = tx.shares.split(';').mapNotNull { it.toLongOrNull() }.filter { it > 0 }

    /** Số từng người khác phải trả, chia đều hay không; rỗng khi không chia hoặc chỉ biết tổng số chờ nhận. */
    fun sharesOf(tx: TransactionEntity): List<Long> = customShares(tx).ifEmpty {
        if (tx.people > 1 && tx.owed == owed(tx.amount, tx.people)) List(tx.people - 1) { share(tx.amount, tx.people) } else emptyList()
    }

    /** Ghi cách chia mỗi người một số; [others] không gồm mình. null khi có người chưa có số tiền hoặc tổng lớn hơn khoản chi. */
    fun withShares(tx: TransactionEntity, others: List<Long>): TransactionEntity? =
        if (others.isEmpty() || others.any { it <= 0 } || others.sum() > tx.amount) null
        else tx.copy(people = others.size + 1, owed = others.sum(), shares = others.joinToString(";"))

    /** Số chờ nhận sau khi khoản chi đổi thành [amount]: chia đều thì tính lại, số đã nhập tay thì giữ. */
    fun owedAfter(tx: TransactionEntity, amount: Long): Long =
        if (customShares(tx).isEmpty() && tx.owed == owed(tx.amount, tx.people)) owed(amount, tx.people) else tx.owed

    /**
     * Phần nào của [sharesOf] đã có người chuyển đúng số đó; mỗi khoản nhận chỉ tính cho một người. Nhận đủ tổng thì ai cũng đã trả.
     * Ai cũng trả số như nhau thì đếm theo tổng đã nhận, vì một người có thể chuyển gộp cho nhiều người.
     */
    fun paidShares(tx: TransactionEntity, received: List<Long>): List<Boolean> {
        val shares = sharesOf(tx)
        val each = shares.distinct().singleOrNull() ?: 0
        if (each > 0) return shares.indices.map { it < received.sum() / each || remaining(tx) == 0L }
        val left = received.toMutableList()
        return shares.map { left.remove(it) || remaining(tx) == 0L }
    }

    /** Còn chờ bao nhiêu. */
    fun remaining(tx: TransactionEntity): Long = if (tx.type == TxType.EXPENSE) (tx.owed - tx.reimbursed).coerceAtLeast(0) else 0

    /** Tiền vào không phải thu nhập: người khác trả lại, hoặc cửa hàng hoàn tiền. */
    fun isRepayment(tx: TransactionEntity) = tx.type == TxType.INCOME && (tx.repaysId != null || Refunds.isLoose(tx))

    private fun looksLike(amount: Long, expense: TransactionEntity) = (customShares(expense).ifEmpty { listOf(share(expense.amount, expense.people)) }).contains(amount) || amount == remaining(expense)

    /** Các khoản đang chờ mà [income] có thể là tiền trả lại: khớp số tiền trước, rồi gần nhất. */
    fun waitingFor(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        all.filter { remaining(it) > 0 && it.occurredAt <= income.occurredAt + DAY }
            .sortedWith(compareByDescending<TransactionEntity> { looksLike(income.amount, it) }.thenByDescending { it.occurredAt })

    /** Để chọn tay khi khoản chi chưa được chia trước: các khoản chi 45 ngày gần đây chưa được trả hết, mới nhất trước. */
    fun recentExpenses(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        all.filter { it.type == TxType.EXPENSE && it.reimbursed < it.amount && income.occurredAt - it.occurredAt in -DAY..Refunds.LOOK_BACK }
            .sortedByDescending { it.occurredAt }

    /** Một khoản tiền trả lại: [applied] làm khoản chi giảm, [surplus] là phần không có khoản chi nào để trừ. */
    private class Returned(val income: TransactionEntity, val expense: TransactionEntity?, val applied: Long, val surplus: Long)

    private fun returned(all: List<TransactionEntity>): List<Returned> {
        val expenses = all.filter { it.type == TxType.EXPENSE }.associateBy { it.id }
        val room = mutableMapOf<Long, Long>()
        return all.filter { isRepayment(it) && !it.needsReview }.sortedWith(compareBy({ it.occurredAt }, { it.id })).mapNotNull { tx ->
            if (tx.repaysId == null) return@mapNotNull Returned(tx, null, 0, tx.amount)
            val expense = expenses[tx.repaysId] ?: return@mapNotNull null
            val applied = minOf(tx.amount, room[expense.id] ?: expense.amount)
            room[expense.id] = (room[expense.id] ?: expense.amount) - applied
            Returned(tx, expense, applied, tx.amount - applied)
        }
    }

    /** Tiền trả lại không làm giảm được khoản chi nào (trả dư, hoặc hoàn tiền chưa gắn), tính vào ngày nhận. */
    fun surplus(range: TimeRange?, all: List<TransactionEntity>, bank: Bank? = null): Long =
        returned(all).filter { (range == null || it.income.occurredAt in range) && (bank == null || it.income.bank == bank) }.sumOf { it.surplus }

    /**
     * Phải cộng thêm vào tiền còn được tiêu của tháng [range] để mỗi khoản trả lại được tính đúng một lần, ở tháng nhận tiền:
     * cộng tiền nhận trong tháng mà không làm giảm chi của tháng, trừ phần đã làm giảm chi nhưng nhận ở tháng khác.
     * @param at khoản chi được tính vào lúc nào, xem [MonthlyBills.reportedAt].
     */
    fun carried(range: TimeRange, all: List<TransactionEntity>, at: (TransactionEntity) -> Long = { it.occurredAt }): Long = returned(all).sumOf { r ->
        val received = r.income.occurredAt in range
        val applied = if (r.expense == null || r.expense.needsReview) 0 else r.applied
        val reduces = r.expense != null && at(r.expense) in range
        (if (received) r.surplus else 0) + (if (received && !reduces) applied else if (reduces && !received) -applied else 0)
    }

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
            if (it.id !in expenses) it.copy(people = 0, owed = 0, reimbursed = 0, shares = "")
            else {
                val owed = it.owed.coerceIn(0, it.amount)
                // Tổng đã bị sửa khác đi (sửa số tiền, thôi chờ) thì không còn biết ai nợ bao nhiêu.
                it.copy(owed = owed, reimbursed = paid[it.id] ?: 0, shares = if (customShares(it).sum() == owed) it.shares else "")
            }
        }
        return fixed.zip(txs).filter { (new, old) -> new != old }.map { it.first }
    }

    private const val DAY = 86_400_000L
}
