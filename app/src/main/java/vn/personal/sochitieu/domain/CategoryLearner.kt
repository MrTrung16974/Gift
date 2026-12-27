package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ln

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

    /** Số tiền gấp hoặc kém nhau tối đa 1,6 lần, và cách nhau tối đa 2 giờ thì coi là cùng hoàn cảnh. */
    private val AMOUNT_GAP = ln(1.6)
    private const val HOUR_GAP = 2.0

    /** @param suggestions danh mục nên hỏi trước nếu [categoryId] là null. */
    data class Guess(val categoryId: Long?, val source: CategorySource, val suggestions: List<Long>)

    fun guess(tx: TransactionEntity, history: List<TransactionEntity>, rules: List<CategoryRuleEntity>, ownNames: List<String>): Guess =
        Habits(history, rules, ownNames).guess(tx)

    /** Những lần người dùng đã chọn, đọc sẵn một lần để đoán cho nhiều giao dịch. */
    class Habits(history: List<TransactionEntity>, private val rules: List<CategoryRuleEntity>, private val ownNames: List<String>, private val zone: ZoneId = ZoneId.systemDefault()) {
        private data class Pick(val tx: TransactionEntity, val key: String?)

        private val picks = history.filter { it.categorySource == CategorySource.MANUAL && it.categoryId != null && it.billId == null }
            .sortedWith(compareByDescending<TransactionEntity> { it.occurredAt }.thenByDescending { it.id })
            .map { Pick(it, contentKey(it.content, ownNames)) }

        fun guess(tx: TransactionEntity): Guess {
            val key = contentKey(tx.content, ownNames)
            val others = picks.filter { it.tx.id != tx.id }
            val byPayee = count(others.filter { Payee.same(it.tx.payee, tx.payee) }.map { it.tx })
            val byContent = if (key == null) emptyMap() else count(others.filter { it.key == key }.map { it.tx })
            val rule = Categorizer.match(tx.content, rules)
            val suggestions = (ranked(byPayee) + ranked(byContent) + listOfNotNull(rule?.categoryId)).distinct()
            val context = byContext(tx, others)

            // Người từng nhận tiền cho nhiều việc khác nhau (người nhà): luôn hỏi.
            if (byPayee.size > 1) return Guess(null, CategorySource.NONE, (suggestions + context).distinct())
            val learned = sure(byPayee) ?: sure(byContent)?.takeIf { byPayee.isEmpty() || it in byPayee }
            return when {
                learned != null -> Guess(learned, CategorySource.LEARNED, suggestions)
                rule != null && !corrected(rule, byPayee.keys + byContent.keys, others) -> Guess(rule.categoryId, CategorySource.KEYWORD, suggestions)
                else -> Guess(null, CategorySource.NONE, (suggestions + listOfNotNull(rule?.let { lastPick(it, others) }) + context).distinct())
            }
        }

        /**
         * Mục bạn hay chọn cho số tiền cỡ này vào giờ này, chỉ để xếp thứ tự gợi ý: nhiều loại chi trùng giờ và số tiền nên không đủ để tự xếp.
         * Cần ít nhất [ENOUGH] lần; càng gần số tiền và giờ thì càng nặng.
         */
        private fun byContext(tx: TransactionEntity, others: List<Pick>): List<Long> {
            if (tx.amount <= 0) return emptyList()
            val hour = hourOf(tx.occurredAt)
            val near = mutableMapOf<Long, MutableList<Double>>()
            others.forEach { (pick) ->
                val gap = abs(ln(pick.amount.coerceAtLeast(1).toDouble() / tx.amount)) / AMOUNT_GAP
                val away = abs(hourOf(pick.occurredAt) - hour).let { minOf(it, 24 - it) } / HOUR_GAP
                if (gap <= 1 && away <= 1) near.getOrPut(pick.categoryId!!) { mutableListOf() } += (1 - gap / 2) * (1 - away / 2)
            }
            return near.filterValues { it.size >= ENOUGH }.entries.sortedByDescending { it.value.sum() }.map { it.key }
        }

        private fun hourOf(at: Long) = Instant.ofEpochMilli(at).atZone(zone).let { it.hour + it.minute / 60.0 }

        /** Từ khóa vừa bị người dùng sửa sang mục khác thì hỏi lại, đến khi họ chọn đúng mục của từ khóa. */
        private fun corrected(rule: CategoryRuleEntity, same: Set<Long>, others: List<Pick>) =
            same.any { it != rule.categoryId } || lastPick(rule, others).let { it != null && it != rule.categoryId }

        /** Lần chọn gần nhất cho một khoản do chính từ khóa này quyết định. */
        private fun lastPick(rule: CategoryRuleEntity, others: List<Pick>): Long? {
            val word = listOf(rule)
            return others.firstOrNull { Categorizer.match(it.tx.content, word) != null && Categorizer.match(it.tx.content, rules)?.id == rule.id }?.tx?.categoryId
        }
    }

    /** Khoản chi còn thiếu danh mục. */
    fun isOpen(tx: TransactionEntity) = tx.categoryId == null && canFill(tx)

    private fun canFill(tx: TransactionEntity) = tx.type == TxType.EXPENSE && tx.billId == null && tx.parts.isEmpty() &&
        tx.reimbursed < tx.amount && tx.transferState != TransferState.PENDING

    /** Các khoản cùng thói quen với [tx] nên theo danh mục [tx] vừa được chọn. Khoản người dùng đã tự chọn thì không đụng tới. */
    fun similar(tx: TransactionEntity, all: List<TransactionEntity>, ownNames: List<String>): List<TransactionEntity> {
        val category = tx.categoryId ?: return emptyList()
        val key = contentKey(tx.content, ownNames)
        return all.filter {
            it.id != tx.id && canFill(it) && it.categoryId != category &&
                (it.categoryId == null || it.categorySource == CategorySource.KEYWORD || it.categorySource == CategorySource.LEARNED) &&
                (Payee.same(it.payee, tx.payee) || (key != null && contentKey(it.content, ownNames) == key))
        }.sortedByDescending { it.occurredAt }
    }

    /** Các khoản nên được hỏi chung một lần; [mixed] là cùng người nhận nhưng nội dung khác nhau, cần xem kỹ. */
    data class Group(val title: String, val txs: List<TransactionEntity>, val mixed: Boolean, val suggestions: List<Long>)

    /** Gom các khoản chưa phân loại theo người nhận, không có thì theo nội dung; nhóm nhiều khoản đứng trước. */
    fun groups(all: List<TransactionEntity>, rules: List<CategoryRuleEntity>, ownNames: List<String>): List<Group> {
        val habits = Habits(all, rules, ownNames)
        val groups = mutableListOf<MutableList<TransactionEntity>>()
        val byName = mutableMapOf<String, MutableList<TransactionEntity>>()
        all.filter(::isOpen).sortedByDescending { it.occurredAt }.forEach { tx ->
            // Chỉ nối qua người nhận hoặc qua nội dung, không nối cả hai, để hai người khác nhau không bị gom vì cùng ghi "an trua".
            val names = Payee.parts(tx.payee).map { "p:$it" }.ifEmpty { listOfNotNull(contentKey(tx.content, ownNames)?.let { "c:$it" }) }
            val found = names.mapNotNull(byName::get).distinctBy { System.identityHashCode(it) }
            val group = found.firstOrNull() ?: mutableListOf<TransactionEntity>().also { groups += it }
            found.drop(1).forEach { other ->
                group += other
                groups.removeAll { it === other }
                byName.entries.filter { it.value === other }.forEach { it.setValue(group) }
            }
            group += tx
            names.forEach { byName[it] = group }
        }
        return groups.map { list ->
            val txs = list.sortedByDescending { it.occurredAt }
            val name = txs.flatMap { Payee.parts(it.payee) }.firstOrNull { it.any(Char::isLetter) }
            Group(
                title = name ?: txs.first().content.ifBlank { txs.flatMap { Payee.parts(it.payee) }.firstOrNull() ?: "Không có nội dung" },
                txs = txs,
                mixed = txs.mapNotNull { contentKey(it.content, ownNames) }.distinct().size > 1,
                suggestions = habits.guess(txs.first()).suggestions,
            )
        }.sortedWith(compareByDescending<Group> { it.txs.size }.thenByDescending { it.txs.first().occurredAt })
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
