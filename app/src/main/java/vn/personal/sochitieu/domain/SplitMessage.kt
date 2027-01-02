package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import java.time.ZoneId

/** Tin nhắn gửi cho bạn bè: đã chi những gì, mỗi người trả bao nhiêu, còn ai chưa trả, chuyển vào đâu. */
object SplitMessage {
    /**
     * Từng khoản ai trả, mỗi người chịu bao nhiêu, rồi từng người phải chuyển bao nhiêu.
     * @param items các khoản chia chung, từ [Splits.groupOf]. @param paid từ [Splits.paidBy].
     */
    fun of(items: List<TransactionEntity>, paid: List<Boolean>, account: String, zone: ZoneId): String {
        val tx = Splits.whole(items)
        val names = Splits.namesOf(tx)
        val extras = Splits.extrasOf(tx)
        val solo = Splits.soloOf(tx)
        val total = Splits.totalOf(tx)
        val portions = Splits.portionsOf(tx)
        val uneven = Splits.hasCustomPortions(tx)
        val known = Splits.sharesOf(tx).isNotEmpty() // Tổng đã sửa tay thì không còn biết ai nợ bao nhiêu.
        val date = tx.occurredAt.toLocalDate(zone)
        return buildList {
            add("Chia tiền ${date.dayOfMonth}/${date.monthValue}, ${tx.people} người")
            add("")
            add("Các khoản:")
            items.forEach { add("- ${it.content.ifBlank { "Khoản chi" }}: ${formatVnd(it.amount)} (mình trả)") }
            extras.forEach { add("- ${it.label.ifBlank { "Khoản khác" }}: ${formatVnd(it.amount)} (${names[it.payer].ifEmpty { "bạn khác" }} trả)") }
            if (items.size + extras.size > 1) add("Tổng: ${formatVnd(total)}")
            if (known && solo > 0) add("Mình trả riêng ${formatVnd(solo)}, còn ${formatVnd(total - solo)} chia đều ${tx.people} người")
            add("")
            if (known) {
                if (!uneven) add("Mỗi người: ${formatVnd(portions.first())}")
                add("Phần của mình: ${formatVnd(total - portions.sum())}${if (solo > 0) " (gồm ${formatVnd(solo)} trả riêng)" else ""}")
                val lines = transferLines(tx, paid)
                if (lines.isNotEmpty()) { add("Cần chuyển:"); addAll(lines) }
            } else {
                add("Còn phải trả: ${formatVnd(Splits.remaining(tx))}")
            }
            if (account.isNotBlank()) { add(""); add(accountLine(account)) }
        }.joinToString("\n")
    }

    private fun transferLines(tx: TransactionEntity, paid: List<Boolean>): List<String> {
        val names = Splits.namesOf(tx)
        val extras = Splits.extrasOf(tx)
        fun who(i: Int?) = if (i == null) "mình" else names[i].ifEmpty { "bạn khác" }
        val moves = if (Splits.isSettled(tx)) Splits.transfers(tx) else Splits.sharesOf(tx).mapIndexed { i, share -> Splits.Transfer(i, null, share) }
        fun describe(list: List<Splits.Transfer>) = when {
            list.isEmpty() -> "không phải chuyển"
            list.size == 1 -> formatVnd(list.first().amount) + if (extras.isEmpty()) "" else " cho ${who(list.first().to)}"
            // Ghi tổng trước, để không ai tưởng người đưa cho hai nơi trả ít hơn người khác.
            else -> "${formatVnd(list.sumOf { it.amount })}, gồm ${list.joinToString(" và ") { "${formatVnd(it.amount)} cho ${who(it.to)}" }}"
        }
        val bodies = names.indices.map { i ->
            val mine = moves.filter { it.from == i }
            val added = extras.filter { it.payer == i }.sumOf { it.amount }
            val notes = listOfNotNull(
                if (added > 0) "đã trả hộ ${formatVnd(added)}" else null,
                if (paid.getOrElse(i) { false } && mine.any { it.to == null }) if (mine.size > 1) "đã chuyển mình" else "đã chuyển" else null,
            )
            describe(mine) + if (notes.isEmpty()) "" else " (${notes.joinToString(", ")})"
        }
        // "Người 3" không có nghĩa gì với người nhận, nên người chưa đặt tên được gộp theo số tiền.
        val named = names.indices.filter { names[it].isNotEmpty() }
        val others = names.indices.filter { names[it].isEmpty() }.groupBy { bodies[it] }
        return named.map { "- ${names[it]}: ${bodies[it]}" } +
            others.map { (body, list) ->
                val rest = if (named.isEmpty() && others.size == 1) "" else if (named.isEmpty()) "người " else "người khác "
                if (list.size == 1) "- 1 ${rest.trim().ifEmpty { "người" }}: $body" else if (rest.isEmpty()) "- Mỗi người: $body" else "- ${list.size} ${rest.trim()}, mỗi người: $body"
            } +
            moves.filter { it.from == null }.let { if (it.isEmpty()) emptyList() else listOf("- Mình: ${describe(it)}") }
    }

    /** Nhắn riêng một người về mọi bữa còn nợ. */
    fun debt(debt: Splits.Debt, account: String, zone: ZoneId): String = buildList {
        add("${debt.name} ơi, còn ${debt.meals.size} khoản chưa chuyển nhé:")
        debt.meals.forEach {
            val date = it.tx.occurredAt.toLocalDate(zone)
            add("- ${date.dayOfMonth}/${date.monthValue} ${it.tx.content.ifBlank { "Khoản chi" }}: ${formatVnd(it.left)}")
        }
        if (debt.meals.size > 1) add("Tổng: ${formatVnd(debt.total)}")
        if (account.isNotBlank()) add(accountLine(account))
    }.joinToString("\n")

    fun accountLine(account: String) = "Chuyển khoản: ${account.trim()}"
}
