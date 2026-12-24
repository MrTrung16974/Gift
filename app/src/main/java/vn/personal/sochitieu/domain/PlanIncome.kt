package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/** Khoản thu nào được đem chia trong kế hoạch tháng: chỉ tiền lương, trừ khi người dùng chọn khác. */
class PlanIncome(all: List<TransactionEntity>) {
    /** Lựa chọn gần nhất cho từng nội dung; "Luong thang 11" và "Luong thang 12" là một. */
    private val picks = all.filter { it.inPlan != null && !isBonus(it.content) }.sortedBy { it.occurredAt }
        .mapNotNull { tx -> CategoryLearner.contentKey(tx.content, emptyList())?.let { it to tx.inPlan!! } }.toMap()

    fun counts(tx: TransactionEntity): Boolean = when {
        ReportBuilder.incomeOf(tx) == 0L -> false
        tx.inPlan != null -> tx.inPlan
        isBonus(tx.content) -> false
        else -> picks[CategoryLearner.contentKey(tx.content, emptyList())] ?: isSalary(tx.content)
    }

    companion object {
        // "Lương" cũng là họ và tên người, nên phải có chữ đi kèm cho thấy đó là tiền lương.
        private val SALARY = Regex(
            """\b(?:TIEN|TRA|CHI|TT|CK|CHUYEN|THANH TOAN|NHAN|TAM UNG|UNG) LUONG\b(?! (?:VAN|THI|DUC|MINH|NGOC|QUOC|THANH|HOANG)\b)|""" +
                """\bLUONG (?:THANG|KY|CO BAN|CB|NV|NHAN VIEN|CTY|CONG TY|T ?\d|\d)|^LUONG$|""" +
                // "Chi tra thu nhap T12.2026"; tiền hoàn "thuế thu nhập" thì không phải lương.
                """\b(?:TRA|CHI|CHUYEN|TT|THANH TOAN|NHAN) THU NHAP\b|(?<!THUE )\bTHU NHAP (?:THANG|KY|T ?\d|\d)|\b(?:SALARY|PAYROLL)\b""",
        )
        private val BONUS = Regex("""\bTHUONG\b(?! (?:KY|NIEN|XUYEN)\b)|\bTHANG 13\b|\bT ?13\b|\b(?:BONUS|DAI NGO|PHUC LOI)\b""")

        fun isBonus(content: String) = BONUS.containsMatchIn(content.foldVietnamese())
        fun isSalary(content: String) = SALARY.containsMatchIn(content.foldVietnamese()) && !isBonus(content)
    }
}
