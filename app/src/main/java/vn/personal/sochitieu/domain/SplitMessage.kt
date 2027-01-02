package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import java.time.ZoneId

/** Tin nhắn gửi cho bạn bè: đã chi những gì, mỗi người trả bao nhiêu, còn ai chưa trả, chuyển vào đâu. */
object SplitMessage {
    /** @param items các khoản chia chung, từ [Splits.groupOf]. @param paid từ [Splits.paidBy]. */
    fun of(items: List<TransactionEntity>, paid: List<Boolean>, account: String, zone: ZoneId): String {
        val tx = Splits.whole(items)
        val shares = Splits.sharesOf(tx)
        val names = Splits.namesOf(tx)
        fun name(i: Int) = names[i].ifEmpty { "Người ${i + 2}" }
        val date = tx.occurredAt.toLocalDate(zone)
        return buildList {
            add("Chia tiền ${date.dayOfMonth}/${date.monthValue}, ${tx.people} người:")
            items.forEach { add("- ${it.content.ifBlank { "Khoản chi" }}: ${formatVnd(it.amount)}") }
            if (items.size > 1) add("Tổng: ${formatVnd(tx.amount)}")
            when {
                shares.isEmpty() -> add("Còn phải trả: ${formatVnd(Splits.remaining(tx))}")
                shares.distinct().size == 1 -> {
                    add("Mỗi người: ${formatVnd(shares.first())}")
                    // Chưa đặt tên thì "Người 2" không có nghĩa gì với người nhận.
                    val waiting = shares.indices.filter { !paid[it] && names[it].isNotEmpty() }
                    if (waiting.isNotEmpty()) add("Còn chờ: ${waiting.joinToString(", ") { names[it] }}")
                }
                else -> shares.forEachIndexed { i, share -> add("- ${name(i)}: ${formatVnd(share)}${if (paid[i]) " (đã trả)" else ""}") }
            }
            if (account.isNotBlank()) add(accountLine(account))
        }.joinToString("\n")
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
