package vn.personal.sochitieu.domain

/**
 * Tin biến động số dư gửi qua Zalo. Thông báo của Zalo gồm cả tin nhắn riêng tư, nên chỉ tin có
 * người gửi là ngân hàng mới được đọc; mọi tin khác bị bỏ qua và không lưu lại.
 */
object ChatSender {
    const val ZALO = "com.zing.zalo"

    private val EXACT = mapOf(
        Bank.MB to setOf("MB", "MBBANK", "MB BANK", "NGAN HANG MB"),
        Bank.TIMO to setOf("TIMO", "TIMO BANK", "TIMO DIGITAL BANK"),
    )
    private val COUNT = Regex("""\s*\([^)]*\)\s*$""")

    fun bankOf(title: String, text: String, enabled: Set<Bank>): Bank? {
        val sender = title.replace(COUNT, "").foldVietnamese()
        val bank = when {
            containsWord(sender, "TECHCOMBANK") -> Bank.TECHCOMBANK
            // Một số bản Zalo để tên app ở tiêu đề và người gửi ở đầu nội dung.
            sender == "ZALO" && text.foldVietnamese().startsWith("TECHCOMBANK") -> Bank.TECHCOMBANK
            else -> EXACT.entries.find { sender in it.value }?.key
        }
        return bank?.takeIf { it in enabled }
    }
}
