package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.TransactionEntity

/** Ai đã xếp danh mục cho giao dịch. Chỉ [MANUAL] được dùng để học, nên app không tự học theo chính nó. */
enum class CategorySource {
    NONE,
    KEYWORD,
    LEARNED,
    MANUAL,

    /** Người dùng chọn, nhưng đã bảo app quên: danh mục giữ nguyên, không dùng để đoán nữa. */
    FORGOTTEN,
}

/** Đoán danh mục từ những lần người dùng đã tự chọn, rồi mới đến từ khóa. */
object CategoryLearner {
    /** Số lần chọn giống nhau để được tự xếp; ít hơn thì chỉ gợi ý. */
    const val ENOUGH = 2

    /** @param suggestions danh mục nên hỏi trước nếu [categoryId] là null. */
    data class Guess(val categoryId: Long?, val source: CategorySource, val suggestions: List<Long>)

    fun guess(tx: TransactionEntity, history: List<TransactionEntity>, rules: List<CategoryRuleEntity>, ownNames: List<String>): Guess {
        val picks = history.filter { it.id != tx.id && it.categorySource == CategorySource.MANUAL && it.categoryId != null && it.billId == null }
        val key = contentKey(tx.content, ownNames)
        val byPayee = count(picks.filter { Payee.same(it.payee, tx.payee) })
        val byContent = if (key == null) emptyMap() else count(picks.filter { contentKey(it.content, ownNames) == key })
        val keyword = Categorizer.categorize(tx.content, rules)
        val suggestions = (ranked(byPayee) + ranked(byContent) + listOfNotNull(keyword)).distinct()

        // Người từng nhận tiền cho nhiều việc khác nhau (người nhà): luôn hỏi.
        if (byPayee.size > 1) return Guess(null, CategorySource.NONE, suggestions)
        val learned = sure(byPayee) ?: sure(byContent)?.takeIf { byPayee.isEmpty() || it in byPayee }
        return when {
            learned != null -> Guess(learned, CategorySource.LEARNED, suggestions)
            keyword != null -> Guess(keyword, CategorySource.KEYWORD, suggestions)
            else -> Guess(null, CategorySource.NONE, suggestions)
        }
    }

    /** Hai giao dịch được coi là cùng một thói quen: cùng người nhận hoặc cùng nội dung. */
    fun sameHabit(a: TransactionEntity, b: TransactionEntity, ownNames: List<String>): Boolean =
        Payee.same(a.payee, b.payee) || contentKey(a.content, ownNames).let { it != null && it == contentKey(b.content, ownNames) }

    private fun count(picks: List<TransactionEntity>): Map<Long, Int> = picks.groupingBy { it.categoryId!! }.eachCount()
    private fun ranked(counts: Map<Long, Int>) = counts.entries.sortedByDescending { it.value }.map { it.key }
    private fun sure(counts: Map<Long, Int>) = counts.entries.singleOrNull()?.takeIf { it.value >= ENOUGH }?.key

    /** Không có nhãn nội dung thì bộ đọc giữ cả câu của ngân hàng; câu đó giống nhau ở mọi giao dịch. */
    private val BANK_SENTENCE = Regex("""\b(?:SO DU|SD|VND|BIEN DONG)\b""")
    private const val SURNAMES = "NGUYEN|TRAN|LE|PHAM|HOANG|HUYNH|PHAN|VU|VO|DANG|BUI|DO|HO|NGO|DUONG|LY|DINH|TRINH|MAI|LAM|TRUONG|DAO|DOAN|CAO|TA|LUU|LUONG|CHU|HA|THAI|TO|QUACH"

    /** "NGUYEN VAN A chuyen tien": ngân hàng tự điền tên người gửi, tức là chính người dùng. */
    private val SENDER = Regex("""^(?:$SURNAMES)(?: [A-Z]+){1,4}? (?=(?:CHUYEN|CK|CT|TT|THANH TOAN)\b)""")
    private val NOISE = Regex(
        """\b(?:CHUYEN TIEN|CHUYEN KHOAN|CHUYEN NHANH|THANH TOAN|GIAO DICH|NOI DUNG|NGAN HANG|TAI KHOAN|MA GD|SO TK|TECHCOMBANK|""" +
            """CHUYEN|TIEN|CK|CT|TT|GD|ND|TK|STK|NAPAS|IBFT|MBVCB|FT|CHO|DEN|TOI|TU|QUA|NGAY|LUC)\b""",
    )

    /** Phần có nghĩa của nội dung, không kể thứ tự từ, ngày, mã giao dịch; null nếu không còn gì để so. */
    fun contentKey(content: String, ownNames: List<String>): String? {
        val folded = content.foldVietnamese()
        if (BANK_SENTENCE.containsMatchIn(folded)) return null
        val words = ownNames.map { it.foldVietnamese() }.filter { n -> n.any(Char::isLetter) }
            .fold(folded.split(Regex("[^A-Z0-9]+")).filter { w -> w.isNotEmpty() && w.none(Char::isDigit) }.joinToString(" ")) { s, name ->
                s.replace(Regex("""\b${Regex.escape(name)}\b"""), " ").trim()
            }
        return words.replace(SENDER, "").replace(NOISE, " ").split(' ').filter { it.isNotEmpty() }.toSortedSet()
            .joinToString(" ").takeIf { it.count(Char::isLetter) >= 3 }
    }
}
