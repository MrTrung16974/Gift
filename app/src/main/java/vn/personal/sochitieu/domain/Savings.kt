package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/** Tiền gửi và rút tiết kiệm: vẫn là tiền của mình, nên không phải thu, không phải chi và không tính vào hạn mức. */
object Savings {
    private val DEPOSIT = Regex("""\b(?:TIET KIEM|TICH KIEM|TIETKIEM|MO TIEN GUI|TIEN GUI (?:(?:CO )?KY HAN|ONLINE|SO|TICH LUY)|TAT TOAN (?:SO|TIEN GUI))\b""")
    private val INTEREST = Regex("""\bLAI\b""")
    private val PRINCIPAL = Regex("""\b(?:GOC|TAT TOAN|RUT)\b""")

    private val OPENING = Regex("""\bMO (?:SO|TIEN GUI|TK|TAI KHOAN)\b|(?<!TIEN )\bGUI (?:THEM |TIEN )?(?:TIET|TICH|GOP|VAO)\b""")
    private val CLOSING = Regex("""\b(?:TAT TOAN|RUT)\b""")

    /**
     * Ngân hàng báo cả biến động của chính sổ tiết kiệm: sổ được cộng khi gửi, bị trừ khi tất toán.
     * Đó là mặt kia của cùng một lần gửi hoặc rút, không phải tiền vào hay ra tài khoản thanh toán.
     */
    fun isSavingsAccountSide(direction: Direction, content: String): Boolean {
        val text = content.foldVietnamese()
        if (!DEPOSIT.containsMatchIn(text)) return false
        val closing = CLOSING.containsMatchIn(text)
        return if (direction == Direction.IN) !closing && OPENING.containsMatchIn(text) else closing
    }

    fun matches(direction: Direction, content: String): Boolean {
        val text = content.foldVietnamese()
        if (!DEPOSIT.containsMatchIn(text)) return false
        // Tiền lãi là thu nhập thật; chỉ khi trả cả gốc mới là rút tiết kiệm.
        return direction == Direction.OUT || !INTEREST.containsMatchIn(text) || PRINCIPAL.containsMatchIn(text)
    }

    fun typeOf(direction: Direction, content: String): TxType = if (matches(direction, content)) TxType.SAVING else direction.defaultType()

    /**
     * Tiền đã cất vào tiết kiệm, đã bù phần rút ra; phải trừ khỏi chênh lệch vì không còn để tiêu.
     * Rút nhiều hơn gửi thì là 0: rút sổ cũ không phải khoản thu nên không làm chênh lệch tăng lên.
     */
    fun setAside(txs: List<TransactionEntity>): Long = txs.filter { it.type == TxType.SAVING && !it.needsReview }
        .sumOf { if (it.direction == Direction.OUT) it.amount else -it.amount }.coerceAtLeast(0)
}

/** Tên loại giao dịch để hiển thị và xuất file. */
fun TransactionEntity.typeLabel(): String = when (type) {
    TxType.INCOME -> "Thu"
    TxType.EXPENSE -> "Chi"
    TxType.TRANSFER -> "Chuyển nội bộ"
    TxType.SAVING -> if (direction == Direction.OUT) "Gửi tiết kiệm" else "Rút tiết kiệm"
}
