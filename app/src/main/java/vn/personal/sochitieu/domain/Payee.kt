package vn.personal.sochitieu.domain

/** Người nhận tiền đọc được từ thông báo hoặc biên lai: số tài khoản, tên, hoặc cả hai, cách nhau bằng dấu |. */
object Payee {
    private const val WHO = """(?:TEN |TK |TAI KHOAN |SO TAI KHOAN )?(?:NGUOI NHAN|NGUOI THU HUONG|NHAN|THU HUONG)|CHUYEN (?:DEN|TOI)|DEN|TOI|CHO"""
    private val ACCOUNT = Regex("""\b(?:$WHO)\b[^\d]{0,40}?(?<![\dX*])(\d[\dX*]{6,17}\d)(?![\dX*])""")
    private val NAME = Regex("""\b(?:$WHO)\s*:\s*(?:\d[\dX*]{4,18}\s*[-,(]?\s*)?([A-Z][A-Z ]{2,40})""")
    private val NOT_NAME = Regex("""^(?:TK|STK|SO|TAI KHOAN|NGAN HANG|NGAY|LUC|VND)\b""")
    private val BANKS = Bank.entries.flatMap { listOf(it.name, it.label.foldVietnamese()) }.toSet()

    /** @param own số tài khoản và tên của chính người dùng, không bao giờ là người nhận. */
    fun of(text: String, own: List<String>): String {
        val mine = own.map { it.foldVietnamese() }.toSet() + own.mapNotNull(TransferMatcher::accountDigits)
        return text.lines().map { it.foldVietnamese() }.flatMap { line ->
            val accounts = ACCOUNT.findAll(line).map { it.groupValues[1] }
            val names = NAME.findAll(line).map { it.groupValues[1].trim() }.filter { !NOT_NAME.containsMatchIn(it) && it !in BANKS }
            accounts + names
        }.filter { it !in mine }.distinct().joinToString("|")
    }

    fun parts(payee: String): Set<String> = payee.split('|').filter { it.isNotEmpty() }.toSet()

    fun merge(a: String, b: String): String = (parts(a) + parts(b)).joinToString("|")

    fun same(a: String, b: String): Boolean = parts(a).any { it in parts(b) }
}
