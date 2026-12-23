package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/** Tiền gửi và rút tiết kiệm: vẫn là tiền của mình, nên không phải thu, không phải chi và không tính vào hạn mức. */
object Savings {
    private val DEPOSIT = Regex("""\b(?:TIET KIEM|TICH KIEM|TIETKIEM|TIEN GUI (?:CO )?KY HAN|TIEN GUI ONLINE|TAT TOAN (?:SO|TIEN GUI))\b""")
    private val INTEREST = Regex("""\bLAI\b""")
    private val PRINCIPAL = Regex("""\b(?:GOC|TAT TOAN|RUT)\b""")

    fun matches(direction: Direction, content: String): Boolean {
        val text = content.foldVietnamese()
        if (!DEPOSIT.containsMatchIn(text)) return false
        // Tiền lãi là thu nhập thật; chỉ khi trả cả gốc mới là rút tiết kiệm.
        return direction == Direction.OUT || !INTEREST.containsMatchIn(text) || PRINCIPAL.containsMatchIn(text)
    }

    fun typeOf(direction: Direction, content: String): TxType = if (matches(direction, content)) TxType.SAVING else direction.defaultType()
}

/** Tên loại giao dịch để hiển thị và xuất file. */
fun TransactionEntity.typeLabel(): String = when (type) {
    TxType.INCOME -> "Thu"
    TxType.EXPENSE -> "Chi"
    TxType.TRANSFER -> "Chuyển nội bộ"
    TxType.SAVING -> if (direction == Direction.OUT) "Gửi tiết kiệm" else "Rút tiết kiệm"
}
