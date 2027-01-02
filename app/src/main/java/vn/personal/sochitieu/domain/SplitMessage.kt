package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import java.time.ZoneId

/** Tin nhắn gửi cho bạn bè: rõ ràng, tự nhiên, không lặp lại thông tin thừa. */
object SplitMessage {
    enum class Style {
        /** Đầy đủ: danh sách từng khoản, tổng, cách chia và số từng người cần chuyển. */
        FULL,
        /** Gọn: bỏ liệt kê từng khoản, chỉ giữ tổng và phần cần chuyển. */
        SHORT,
        /** Chỉ nhắc những người chưa chuyển cho mình. */
        UNPAID_ONLY,
    }

    /**
     * Soạn tin nhắn chia tiền cho nhóm theo [style].
     * @param items các khoản chia chung, từ [Splits.groupOf]. @param paid từ [Splits.paidBy].
     */
    fun of(
        items: List<TransactionEntity>,
        paid: List<Boolean>,
        account: String,
        zone: ZoneId,
        style: Style = Style.FULL,
    ): String {
        val tx = Splits.whole(items)
        val names = Splits.namesOf(tx)
        val extras = Splits.extrasOf(tx)
        val solo = Splits.soloOf(tx)
        val total = Splits.totalOf(tx)
        val portions = Splits.portionsOf(tx)
        val uneven = Splits.hasCustomPortions(tx)
        val known = Splits.sharesOf(tx).isNotEmpty() // Tổng đã sửa tay thì không còn biết ai nợ bao nhiêu.
        val date = tx.occurredAt.toLocalDate(zone)
        val day = "${date.dayOfMonth}/${date.monthValue}"

        if (style == Style.UNPAID_ONLY && known) {
            val lines = transferLines(tx, paid, onlyUnpaid = true)
            if (lines.isNotEmpty()) {
                return buildList {
                    add("Nhắc chia tiền $day:")
                    addAll(lines)
                    if (account.isNotBlank()) { add(""); add(accountLine(account)) }
                }.joinToString("\n")
            }
        }

        val multiPayer = extras.isNotEmpty()
        val lines = if (known) transferLines(tx, paid, onlyUnpaid = false) else emptyList()
        val trivialEqual = known && !uneven && !multiPayer && solo == 0L && names.all { it.isEmpty() } && paid.none { it }

        return buildList {
            if (style == Style.SHORT) {
                add("Chia tiền $day (${tx.people} người) · tổng ${formatVnd(total)}")
                if (known && solo > 0) add("Mình chịu riêng ${formatVnd(solo)} · chia đều ${formatVnd(total - solo)}")
                if (known) {
                    if (trivialEqual) {
                        add("→ Mỗi người: ${formatVnd(portions.first())}")
                    } else {
                        if (uneven || solo > 0) add("Phần của mình: ${formatVnd(total - portions.sum())}")
                        addAll(lines)
                    }
                } else {
                    add("Còn phải trả: ${formatVnd(Splits.remaining(tx))}")
                }
            } else {
                add("Chia tiền $day (${tx.people} người)")
                items.forEach {
                    val label = it.content.ifBlank { "Khoản chi" }
                    add("• $label: ${formatVnd(it.amount)}${if (multiPayer) " (mình trả)" else ""}")
                }
                extras.forEach {
                    val label = it.label.ifBlank { "Khoản khác" }
                    add("• $label: ${formatVnd(it.amount)} (${names[it.payer].ifEmpty { "bạn khác" }} trả)")
                }
                val multiItems = items.size + extras.size > 1
                when {
                    known && solo > 0 -> {
                        if (multiItems) add("Tổng: ${formatVnd(total)}")
                        add("(Mình chịu riêng ${formatVnd(solo)} · chia đều ${formatVnd(total - solo)} → mỗi người ${formatVnd(portions.first())})")
                    }
                    multiItems && known && !uneven -> add("Tổng: ${formatVnd(total)} · mỗi người ${formatVnd(portions.first())}")
                    multiItems -> add("Tổng: ${formatVnd(total)}")
                    trivialEqual -> add("→ Mỗi người: ${formatVnd(portions.first())}")
                    known && !uneven -> add("Mỗi người: ${formatVnd(portions.first())}")
                }
                if (known) {
                    if (!trivialEqual) {
                        add("")
                        if (uneven || solo > 0) add("Phần của mình: ${formatVnd(total - portions.sum())}")
                        if (lines.isNotEmpty()) { add("Cần chuyển:"); addAll(lines) }
                    }
                } else {
                    add("")
                    add("Còn phải trả: ${formatVnd(Splits.remaining(tx))}")
                }
            }
            if (account.isNotBlank()) { add(""); add(accountLine(account)) }
        }.joinToString("\n")
    }

    private fun transferLines(tx: TransactionEntity, paid: List<Boolean>, onlyUnpaid: Boolean): List<String> {
        val names = Splits.namesOf(tx)
        val extras = Splits.extrasOf(tx)
        val multiPayer = extras.isNotEmpty()
        fun who(i: Int?) = if (i == null) "mình" else names[i].ifEmpty { "bạn khác" }
        val moves = if (Splits.isSettled(tx)) Splits.transfers(tx) else Splits.sharesOf(tx).mapIndexed { i, share -> Splits.Transfer(i, null, share) }

        fun describe(list: List<Splits.Transfer>, isPaid: Boolean, perPerson: Boolean = false): String = when {
            list.isEmpty() -> "không cần chuyển"
            list.size == 1 -> {
                val t = list.first()
                val unit = if (perPerson) "/người" else ""
                val dest = if (!multiPayer) "" else " → ${who(t.to)}"
                val tick = if (isPaid && t.to == null) " ✓" else ""
                "${formatVnd(t.amount)}$unit$dest$tick"
            }
            // Ghi tổng trước, để không ai tưởng người đưa cho hai nơi trả ít hơn người khác.
            else -> {
                val unit = if (perPerson) "/người" else ""
                val parts = list.joinToString(" + ") { t ->
                    val tick = if (isPaid && t.to == null) " ✓" else ""
                    "${formatVnd(t.amount)} → ${who(t.to)}$tick"
                }
                "${formatVnd(list.sumOf { it.amount })}$unit ($parts)"
            }
        }

        fun noteFor(i: Int): String {
            val added = extras.filter { it.payer == i }.sumOf { it.amount }
            val back = moves.filter { it.to == i }.sumOf { it.amount }
            val notes = listOfNotNull(
                if (added > 0) "đã trả hộ ${formatVnd(added)}" else null,
                if (back > 0) "nhận lại ${formatVnd(back)}" else null,
            )
            return if (notes.isEmpty()) "" else " (${notes.joinToString(", ")})"
        }

        val indices = if (onlyUnpaid) {
            names.indices.filter { i -> !paid.getOrElse(i) { false } && moves.any { it.from == i && it.to == null } }
        } else {
            names.indices.toList()
        }

        val named = indices.filter { names[it].isNotEmpty() }
        val namedLines = named.map { i ->
            val mine = moves.filter { it.from == i }.let { if (onlyUnpaid) it.filter { m -> m.to == null } else it }
            "• ${names[i]}: ${describe(mine, paid.getOrElse(i) { false })}${if (onlyUnpaid) "" else noteFor(i)}"
        }

        // "Người 3" không có nghĩa gì với người nhận, nên người chưa đặt tên được gộp theo nội dung giống nhau.
        val unnamed = indices.filter { names[it].isEmpty() }
        val grouped = unnamed.groupBy { i ->
            val mine = moves.filter { it.from == i }.let { if (onlyUnpaid) it.filter { m -> m.to == null } else it }
            Triple(mine.map { it.to to it.amount }, paid.getOrElse(i) { false }, if (onlyUnpaid) "" else noteFor(i))
        }
        val unnamedLines = grouped.map { (_, group) ->
            val sample = group.first()
            val mine = moves.filter { it.from == sample }.let { if (onlyUnpaid) it.filter { m -> m.to == null } else it }
            val isPaid = paid.getOrElse(sample) { false }
            val note = if (onlyUnpaid) "" else noteFor(sample)
            val prefix = when {
                named.isEmpty() && grouped.size == 1 && group.size > 1 -> "Mỗi người"
                named.isEmpty() && group.size == 1 -> "1 người"
                named.isEmpty() -> "${group.size} người"
                group.size == 1 -> "1 người khác"
                else -> "${group.size} người khác"
            }
            "• $prefix: ${describe(mine, isPaid, perPerson = group.size > 1 && prefix != "Mỗi người")}$note"
        }

        val myLines = if (onlyUnpaid) emptyList()
        else moves.filter { it.from == null }.let { if (it.isEmpty()) emptyList() else listOf("• Mình: ${describe(it, isPaid = false)}") }

        return namedLines + unnamedLines + myLines
    }

    /** Nhắn riêng một người về mọi bữa còn nợ. */
    fun debt(debt: Splits.Debt, account: String, zone: ZoneId): String = buildList {
        val who = debt.name.replaceFirstChar(Char::uppercase)
        if (debt.meals.size == 1) {
            val meal = debt.meals.single()
            val date = meal.tx.occurredAt.toLocalDate(zone)
            add("$who ơi, mình gửi lại khoản chia tiền ${date.dayOfMonth}/${date.monthValue} nhé:")
            add("• ${meal.tx.content.ifBlank { "Khoản chi" }}: ${formatVnd(meal.left)}")
        } else {
            add("$who ơi, mình gửi lại ${debt.meals.size} khoản chia tiền nhé:")
            debt.meals.forEach {
                val date = it.tx.occurredAt.toLocalDate(zone)
                add("• ${date.dayOfMonth}/${date.monthValue} · ${it.tx.content.ifBlank { "Khoản chi" }}: ${formatVnd(it.left)}")
            }
            add("Tổng: ${formatVnd(debt.total)}")
        }
        if (account.isNotBlank()) { add(""); add(accountLine(account)) }
    }.joinToString("\n")

    fun accountLine(account: String) = "Chuyển khoản: ${account.trim()}"
}
