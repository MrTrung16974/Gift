package vn.personal.sochitieu.domain.parser

import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Direction

data class ParsedTransaction(
    val direction: Direction,
    val amount: Long,
    val balance: Long?,
    val occurredAt: Long,
    /** true nếu thời gian lấy từ nội dung, false nếu dùng giờ đăng thông báo. */
    val timeFromText: Boolean,
    val content: String,
    /** false với bộ đọc chung: cần người dùng xác nhận trước khi tính vào tổng. */
    val confident: Boolean,
)

fun interface BankParser {
    /** @return null nếu đây không phải thông báo biến động số dư. */
    fun parse(title: String, text: String, postedAt: Long): ParsedTransaction?
}

/**
 * Chọn bộ đọc theo ngân hàng. Bộ đọc riêng của MB, Techcombank và Timo sẽ được đăng ký ở đây
 * khi có mẫu thông báo thật; hiện mọi ngân hàng dùng [GenericParser].
 */
class ParserRegistry(
    private val specific: Map<Bank, BankParser> = emptyMap(),
    private val fallback: BankParser = GenericParser(),
) {
    fun parse(bank: Bank, title: String, text: String, postedAt: Long): ParsedTransaction? =
        specific[bank]?.parse(title, text, postedAt) ?: fallback.parse(title, text, postedAt)
}
