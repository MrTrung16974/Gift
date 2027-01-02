package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity
import kotlin.math.abs

/**
 * Khoản mình trả trước rồi chia cho nhiều người. Khoản chi giữ số đã trả ([TransactionEntity.amount]);
 * mỗi khoản tiền vào được gắn với nó ([TransactionEntity.repaysId]) làm phần chi giảm đi, và không tính là thu nhập.
 *
 * Nhiều khoản chi có thể cộng lại để chia chung ([TransactionEntity.splitGroup]): chúng được xem như một khoản ([whole]) khi chia,
 * nhận tiền và gợi ý; số chờ và số đã nhận được phân về từng khoản theo tỷ lệ, nên báo cáo theo mục, theo tháng vẫn đúng.
 *
 * Người khác cũng có thể đã trả một phần của bữa ([TransactionEntity.extras]). Tiền đó không phải của mình nên không vào sổ; [settled] tính
 * ai phải đưa ai bao nhiêu, rồi chỉ ghi phần mọi người đưa cho mình vào [TransactionEntity.shares]. Nhờ vậy mọi chỗ còn lại không cần biết tới nó.
 */
object Splits {
    private const val ROUND = 1_000L

    /** Phần mỗi người trả, làm tròn lên nghìn; [people] gồm cả mình. */
    fun share(amount: Long, people: Int): Long {
        if (people < 2) return 0
        val exact = (amount + people - 1) / people
        return minOf((exact + ROUND - 1) / ROUND * ROUND, amount / (people - 1))
    }

    /** Tổng tiền những người khác phải trả lại. */
    fun owed(amount: Long, people: Int): Long = share(amount, people) * (people - 1).coerceAtLeast(0)

    /** Số từng người khác phải trả khi chia không đều; rỗng là chia đều. */
    fun customShares(tx: TransactionEntity): List<Long> = amountsIn(tx.shares)

    /** Số 0 là người không phải đưa gì cho mình, chỉ có khi người khác cũng đã trả một phần. */
    private fun amountsIn(text: String) = text.split(';').mapNotNull { it.toLongOrNull() }.filter { it >= 0 }

    /** Số từng người khác phải trả, chia đều hay không; rỗng khi không chia hoặc chỉ biết tổng số chờ nhận. */
    fun sharesOf(tx: TransactionEntity): List<Long> = customShares(tx).ifEmpty {
        if (tx.people > 1 && !isPlanned(tx) && tx.owed == owed(tx.amount, tx.people)) List(tx.people - 1) { share(tx.amount, tx.people) } else emptyList()
    }

    /** Một phần của bữa do người khác trả. @param payer vị trí của người đó theo [namesOf]. */
    data class Extra(val payer: Int, val amount: Long, val label: String)

    fun extrasOf(tx: TransactionEntity): List<Extra> = tx.extras.split(';').mapNotNull { text ->
        val (payer, amount, label) = text.split(':', limit = 3).takeIf { it.size == 3 } ?: return@mapNotNull null
        Extra(payer.toIntOrNull() ?: return@mapNotNull null, amount.toLongOrNull() ?: return@mapNotNull null, label)
            .takeIf { it.payer in 0 until tx.people - 1 && it.amount > 0 }
    }

    private fun formatExtras(extras: List<Extra>) = extras.joinToString(";") { "${it.payer}:${it.amount}:${it.label.replace(';', ',').trim()}" }

    /** Số chia cần tính qua [settled], không chỉ là chia đều số mình trả. */
    private fun isPlanned(tx: TransactionEntity) = tx.extras.isNotEmpty() || tx.solo > 0

    /** Số mình tự chịu riêng, không vượt cả bữa. */
    fun soloOf(tx: TransactionEntity): Long = tx.solo.coerceIn(0, totalOf(tx))

    /** Phần mỗi người khi chia đều, sau khi trừ [soloOf]. */
    fun evenPortion(tx: TransactionEntity, people: Int = tx.people): Long = share(totalOf(tx) - soloOf(tx), people)

    /** Cả bữa hết bao nhiêu: tiền mình trả và tiền người khác trả. */
    fun totalOf(tx: TransactionEntity): Long = tx.amount + extrasOf(tx).sumOf { it.amount }

    private fun customPortions(tx: TransactionEntity): List<Long> =
        amountsIn(tx.portions).takeIf { it.size == tx.people - 1 && it.sum() <= totalOf(tx) }.orEmpty()

    /** Phần từng người khác phải chịu trong cả bữa, chưa trừ số họ đã trả. */
    fun portionsOf(tx: TransactionEntity): List<Long> =
        if (!isPlanned(tx)) sharesOf(tx) else customPortions(tx).ifEmpty { List((tx.people - 1).coerceAtLeast(0)) { evenPortion(tx) } }

    fun hasCustomPortions(tx: TransactionEntity) = if (!isPlanned(tx)) customShares(tx).isNotEmpty() else customPortions(tx).isNotEmpty()

    /** [from] đưa [to] bao nhiêu thì hết nợ nhau; vị trí theo [namesOf], null là mình. */
    data class Transfer(val from: Int?, val to: Int?, val amount: Long)

    /** Ai đưa ai bao nhiêu để mỗi người chịu đúng phần của mình: người thiếu nhiều nhất đưa cho người đã trả dư nhiều nhất. */
    fun transfers(tx: TransactionEntity): List<Transfer> {
        val portions = portionsOf(tx)
        val extras = extrasOf(tx)
        // Vị trí 0 là mình. Dương là còn phải đưa, âm là đã trả dư.
        val net = (listOf(totalOf(tx) - portions.sum() - tx.amount) + portions.mapIndexed { i, part -> part - extras.filter { it.payer == i }.sumOf { it.amount } }).toLongArray()
        fun person(i: Int) = if (i == 0) null else i - 1
        return buildList {
            while (true) {
                val from = net.indices.maxByOrNull { net[it] } ?: break
                val to = net.indices.minByOrNull { net[it] } ?: break
                val amount = minOf(net[from], -net[to])
                if (amount <= 0) break
                net[from] -= amount
                net[to] += amount
                add(Transfer(person(from), person(to), amount))
            }
        }.sortedWith(compareBy({ it.from ?: -1 }, { it.to ?: -1 }))
    }

    /** Tổng mỗi người còn phải đưa, cho mình hay cho ai khác; khác [sharesOf] khi có người đưa cho hai nơi. */
    fun givenBy(tx: TransactionEntity): List<Long> =
        if (!isSettled(tx)) sharesOf(tx) else transfers(tx).let { all -> List(tx.people - 1) { i -> all.filter { it.from == i }.sumOf { it.amount } } }

    /** Tính lại số mỗi người đưa cho mình khi có người khác trả hoặc mình chịu riêng một phần. Không bao giờ vượt số mình đã trả. */
    private fun settled(tx: TransactionEntity): TransactionEntity {
        val toMe = transfers(tx).filter { it.to == null }
        val shares = List(tx.people - 1) { i -> toMe.filter { it.from == i }.sumOf { it.amount } }
        return tx.copy(owed = shares.sum(), shares = shares.joinToString(";"), portions = if (customPortions(tx).isEmpty()) "" else tx.portions)
    }

    /** Số chờ nhận đang đúng theo [transfers]; false khi người dùng đã sửa tay tổng hoặc thôi chờ. */
    fun isSettled(tx: TransactionEntity) = isPlanned(tx) && tx.shares.isNotEmpty()

    /** Đổi số người, gồm cả mình. Bớt người thì giữ những ai đã trả một phần, nên có thể còn nhiều hơn [people]. */
    private fun resized(tx: TransactionEntity, people: Int): TransactionEntity {
        val extras = extrasOf(tx)
        val payers = extras.map { it.payer }.distinct()
        val names = namesOf(tx)
        val size = maxOf(people - 1, payers.size)
        val kept = (payers + names.indices).distinct().take(size).sorted()
        return tx.copy(
            people = size + 1, names = formatNames(kept.map { names[it] }), portions = "",
            extras = formatExtras(extras.map { it.copy(payer = kept.indexOf(it.payer)) }),
        )
    }

    /** Chia đều cho [people] người, gồm cả mình; dưới 2 là thôi chia. */
    fun split(tx: TransactionEntity, people: Int): TransactionEntity = when {
        people < 2 -> tx.copy(people = 0, owed = 0, shares = "", extras = "", portions = "", solo = 0)
        isPlanned(tx) -> settled(resized(tx, people))
        else -> tx.copy(people = people, owed = owed(tx.amount, people), shares = "")
    }

    /**
     * Thêm tiền [name] đã trả cho cùng bữa; người chưa có trong nhóm thì điền vào chỗ chưa đặt tên, hết chỗ thì thêm người.
     * Số chờ nhận chưa đổi cho tới khi gọi [planned].
     */
    fun addExtra(tx: TransactionEntity, name: String, amount: Long, label: String): TransactionEntity {
        val names = namesOf(tx)
        val extras = extrasOf(tx)
        val known = names.indexOfFirst { it.isNotEmpty() && it.foldVietnamese() == name.trim().foldVietnamese() }
        val slot = if (known >= 0) known else names.indices.firstOrNull { i -> names[i].isEmpty() && extras.none { it.payer == i } } ?: names.size
        val next = if (slot < names.size) names.mapIndexed { i, old -> if (i == slot && known < 0) name else old } else names + name
        return tx.copy(
            people = next.size + 1, names = formatNames(next), extras = formatExtras(extras + Extra(slot, amount, label)),
            // Chưa có ai trả hộ thì số từng người phải đưa cũng chính là phần của họ.
            portions = if (next.size != names.size) "" else if (!isPlanned(tx)) tx.shares else tx.portions, shares = "",
        )
    }

    /** Mình chịu riêng [amount], phần còn lại chia đều; số đã nhập cho từng người không còn dùng. Cần gọi [planned] sau đó. */
    fun withSolo(tx: TransactionEntity, amount: Long): TransactionEntity = tx.copy(solo = amount.coerceAtLeast(0), shares = "", portions = "")

    fun removeExtra(tx: TransactionEntity, index: Int): TransactionEntity {
        val left = extrasOf(tx).filterIndexed { i, _ -> i != index }
        if (left.isNotEmpty() || tx.solo > 0) return tx.copy(extras = formatExtras(left))
        val custom = customPortions(tx).takeIf { all -> all.all { it > 0 } && all.sum() <= tx.amount }.orEmpty()
        return tx.copy(extras = "", portions = "", shares = custom.joinToString(";"))
    }

    /** Ghi cách chia mỗi người một số; [others] không gồm mình. null khi có người chưa có số tiền hoặc tổng lớn hơn khoản chi. */
    fun withShares(tx: TransactionEntity, others: List<Long>): TransactionEntity? =
        if (isPlanned(tx)) {
            // [others] là phần phải chịu trong cả bữa; có người đã trả hộ thì được phép là 0.
            val even = others.all { it == evenPortion(tx, others.size + 1) }
            // Đã nhập số từng người thì phần còn lại là của mình, không cần số chịu riêng nữa.
            if (!even && tx.solo > 0) withShares(tx.copy(solo = 0, shares = ""), others)
            else if (others.size != tx.people - 1 || others.any { it < 0 } || others.sum() > totalOf(tx)) null
            else settled(tx.copy(portions = if (even) "" else others.joinToString(";")))
        } else if (others.isEmpty() || others.any { it <= 0 } || others.sum() > tx.amount) null
        else tx.copy(people = others.size + 1, owed = others.sum(), shares = others.joinToString(";"))

    /** Số chờ nhận sau khi khoản chi đổi thành [amount]: chia đều thì tính lại, số đã nhập tay thì giữ. */
    fun owedAfter(tx: TransactionEntity, amount: Long): Long =
        if (!isPlanned(tx) && customShares(tx).isEmpty() && tx.owed == owed(tx.amount, tx.people)) owed(amount, tx.people) else tx.owed

    /** Tên từng người theo thứ tự [sharesOf], "" là chưa đặt tên. */
    fun namesOf(tx: TransactionEntity): List<String> = tx.names.split(';').let { all -> List((tx.people - 1).coerceAtLeast(0)) { all.getOrElse(it) { "" } } }

    /** Bỏ bớt hoặc thêm người: [origins] là vị trí cũ của từng người mới, null là người vừa thêm. Người đã trả hộ không được bỏ. */
    fun reseated(tx: TransactionEntity, origins: List<Int?>, names: List<String>): TransactionEntity {
        val extras = extrasOf(tx).mapNotNull { e -> origins.indexOf(e.payer).takeIf { it >= 0 }?.let { e.copy(payer = it) } }
        return tx.copy(people = names.size + 1, names = formatNames(names), extras = formatExtras(extras))
    }

    fun formatNames(names: List<String>): String = names.joinToString(";") { it.replace(';', ' ').trim() }.trimEnd(';')

    /** Những người hay chia cùng, nhiều lần nhất trước. */
    fun frequentNames(all: List<TransactionEntity>): List<String> = all.filter { it.names.isNotEmpty() && it.type == TxType.EXPENSE }
        .distinctBy { it.splitGroup ?: it.id }.sortedByDescending { it.occurredAt }.flatMap(::namesOf).filter { it.isNotEmpty() }
        .groupBy { it.foldVietnamese() }.values.sortedByDescending { it.size }.map { it.first() }

    /** Tên trùng với chữ hay gặp trong nội dung chuyển tiền ("tra tien an") thì không đoán theo nội dung. */
    private val COMMON_WORDS = setOf("AN", "ANH", "BA", "BAN", "CHI", "EM", "HAI", "ME", "TIEN")

    private fun mentioned(income: TransactionEntity, names: List<String>): List<Int> {
        val text = "${income.content} ${income.payee}".foldVietnamese()
        return names.indices.filter { i -> names[i].foldVietnamese().let { it.isNotEmpty() && it !in COMMON_WORDS && containsWord(text, it) } }
    }

    /**
     * [income] là của ai trong [tx] (vị trí theo [namesOf]): người dùng đã chọn, không thì một người có tên trong nội dung,
     * không thì người duy nhất phải trả đúng số đó. Rỗng là chưa biết.
     */
    fun payersOf(income: TransactionEntity, tx: TransactionEntity): List<Int> {
        val names = namesOf(tx)
        val chosen = income.payer.split(';').filter { it.isNotEmpty() }
        names.indices.filter { names[it] in chosen }.ifEmpty { null }?.let { return it }
        mentioned(income, names).singleOrNull()?.let { return listOf(it) }
        return if (names.size == 1) listOf(0) else listOfNotNull(sharesOf(tx).withIndex().filter { it.value == income.amount }.singleOrNull()?.index)
    }

    private fun partsOf(income: TransactionEntity): List<Pair<Long, Long>> = income.repayParts.split(';').mapNotNull { part ->
        val id = part.substringBefore(':').toLongOrNull()
        val amount = part.substringAfter(':', "").toLongOrNull()
        if (id != null && amount != null && amount > 0) id to amount else null
    }

    /** Tách một khoản tiền vào thành phần trả cho từng khoản chi; các phần cộng lại luôn bằng số tiền đã nhận. */
    fun pieces(income: TransactionEntity): List<TransactionEntity> {
        if (income.repaysId == null || income.repayParts.isEmpty()) return listOf(income)
        var left = income.amount
        val parts = partsOf(income).mapNotNull { (id, amount) ->
            val part = minOf(amount, left)
            left -= part
            income.copy(repaysId = id, amount = part, repayParts = "").takeIf { part > 0 }
        }
        return if (left > 0) listOf(income.copy(amount = left, repayParts = "")) + parts else parts
    }

    /** Các khoản (hoặc phần của khoản) tiền vào đã gắn với [items]. */
    fun receivedFor(items: List<TransactionEntity>, all: List<TransactionEntity>): List<TransactionEntity> {
        val ids = items.map { it.id }.toSet()
        return all.filter { it.repaysId != null }.flatMap(::pieces).filter { it.repaysId in ids }
    }

    /** Đổi khoản chi mà [income] trả theo [move]; null là khoản chi không còn, phần của nó dồn vào khoản còn lại. */
    private fun retarget(income: TransactionEntity, move: (Long) -> Long?): TransactionEntity {
        if (income.repaysId == null) return income
        val parts = partsOf(income).mapNotNull { (id, amount) -> move(id)?.let { it to amount } }
        val main = move(income.repaysId) ?: parts.firstOrNull()?.first
        val rest = parts.filter { it.first != main }.groupBy({ it.first }, { it.second }).map { (id, amounts) -> "$id:${amounts.sum()}" }
        return income.copy(repaysId = main, repayParts = if (main == null) "" else rest.joinToString(";"))
    }

    /** Một bữa (hoặc nhóm khoản chia chung, xem [whole]) mà một người còn thiếu [left]; [name] là tên đã đặt ở bữa đó. */
    class Owing(val tx: TransactionEntity, val name: String, val left: Long)

    /** Mọi bữa một người còn nợ, cũ nhất trước. */
    class Debt(val meals: List<Owing>) {
        val name = meals.last().name
        val total = meals.sumOf { it.left }
    }

    /** Ai còn nợ bao nhiêu, gom theo tên, nợ nhiều nhất trước. */
    fun debts(all: List<TransactionEntity>): List<Debt> {
        val waiting = wholes(all).filter { remaining(it) > 0 && it.names.isNotEmpty() }.ifEmpty { return emptyList() }
        val received = all.filter { it.repaysId != null }.flatMap(::pieces).groupBy { it.repaysId }
        return waiting.sortedWith(ORDER).flatMap { tx ->
            val names = namesOf(tx)
            leftOf(tx, groupOf(tx, all).flatMap { received[it.id].orEmpty() }).mapIndexedNotNull { i, left -> if (left > 0 && names[i].isNotEmpty()) Owing(tx, names[i], left) else null }
        }.groupBy { it.name.foldVietnamese() }.values.map(::Debt).sortedByDescending { it.total }
    }

    /** Ghi [income] là tiền trả cho các bữa trong [debt], bữa cũ trước; trả dư thì tính vào bữa cuối được trả. */
    fun settle(income: TransactionEntity, debt: Debt): TransactionEntity {
        var left = income.amount
        val paid = debt.meals.mapNotNull { meal -> minOf(left, meal.left).also { left -= it }.takeIf { it > 0 }?.let { meal.tx.id to it } }
        if (paid.isEmpty()) return income
        return income.copy(
            repaysId = paid.last().first, repayParts = paid.dropLast(1).joinToString(";") { (id, amount) -> "$id:$amount" },
            payer = formatNames(debt.meals.map { it.name }.distinct()), needsReview = false,
        )
    }

    /** [income] có vẻ là một người trả nhiều bữa một lần: có tên người đó, hoặc đúng tổng số nợ của chỉ một người. */
    fun debtFor(income: TransactionEntity, all: List<TransactionEntity>): Debt? {
        if (income.type != TxType.INCOME || income.repaysId != null || PlanIncome.isSalary(income.content)) return null
        val options = debts(all).filter { debt -> debt.meals.size > 1 && income.amount > debt.meals.maxOf { it.left } && income.amount <= debt.total * 12 / 10 }
        return options.filter { mentioned(income, listOf(it.name)).isNotEmpty() }.singleOrNull() ?: options.filter { it.total == income.amount }.singleOrNull()
    }

    /** Ai đã trả đủ. Có tên thì tính theo người trả ([payersOf]), không tự nhận là của ai khi chưa biết; chưa đặt tên ai thì như [paidShares]. */
    fun paidBy(tx: TransactionEntity, received: List<TransactionEntity>): List<Boolean> {
        val names = namesOf(tx)
        if (names.all { it.isEmpty() } || remaining(tx) == 0L) return paidShares(tx, received.map { it.amount })
        return leftOf(tx, received).map { it == 0L }
    }

    /** Mỗi người còn thiếu bao nhiêu, theo thứ tự [sharesOf]; dùng khi đã đặt tên và còn chờ tiền. */
    private fun leftOf(tx: TransactionEntity, received: List<TransactionEntity>): List<Long> {
        val names = namesOf(tx)
        val shares = sharesOf(tx)
        val credit = LongArray(shares.size)
        val unknown = mutableListOf<Long>()
        for (income in received) {
            val payers = payersOf(income, tx).filter { it in shares.indices }
            if (payers.isEmpty()) unknown += income.amount
            var left = income.amount
            payers.forEachIndexed { k, i ->
                val part = if (k == payers.lastIndex) left else minOf(left, (shares[i] - credit[i]).coerceAtLeast(0))
                credit[i] += part
                left -= part
            }
        }
        val left = shares.indices.map { (shares[it] - credit[it]).coerceAtLeast(0) }.toMutableList()
        // Tiền chưa rõ của ai chỉ tính cho người chưa đặt tên.
        for (i in shares.indices) if (left[i] > 0 && names[i].isEmpty() && unknown.remove(shares[i])) left[i] = 0
        return left
    }

    private val ORDER = compareBy<TransactionEntity>({ it.occurredAt }, { it.id })

    /** Các khoản chi được chia chung với [tx], cũ nhất trước, gồm cả nó; chia riêng thì chỉ có nó. */
    fun groupOf(tx: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        if (tx.splitGroup == null) listOf(tx)
        else all.filter { it.splitGroup == tx.splitGroup && it.type == TxType.EXPENSE }.sortedWith(ORDER).ifEmpty { listOf(tx) }

    /** Cộng [items] (không rỗng, từ [groupOf]) thành một khoản; mang id của khoản đầu nên gắn tiền trả lại vào đó là gắn cho cả nhóm. */
    fun whole(items: List<TransactionEntity>): TransactionEntity = items.singleOrNull() ?: items.first().copy(
        amount = items.sumOf { it.amount }, owed = items.sumOf { it.owed }, reimbursed = items.sumOf { it.reimbursed },
        content = "${items.first().content} và ${items.size - 1} khoản khác",
    )

    /** Mỗi nhóm chia chung chỉ còn một khoản. */
    private fun wholes(all: List<TransactionEntity>): List<TransactionEntity> {
        val groups = all.filter { it.splitGroup != null && it.type == TxType.EXPENSE }.groupBy { it.splitGroup }.mapValues { whole(it.value.sortedWith(ORDER)) }
        if (groups.isEmpty()) return all
        return all.mapNotNull { tx -> if (tx.splitGroup == null || tx.type != TxType.EXPENSE) tx else groups[tx.splitGroup]?.takeIf { it.id == tx.id } }
    }

    /** Chia [total] theo tỷ lệ [weights], cộng lại đúng bằng [total]; không phần nào vượt [weights] khi [total] không vượt tổng của chúng. */
    private fun allot(total: Long, weights: List<Long>): List<Long> {
        val sum = weights.sum()
        if (sum <= 0) return weights.map { 0 }
        var upTo = 0L
        var given = 0L
        return weights.map { w ->
            upTo += w
            val next = (total.toBigInteger() * upTo.toBigInteger() / sum.toBigInteger()).toLong()
            (next - given).also { given = next }
        }
    }

    /** Phân số đã nhận về từng khoản: đủ phần đang chờ trước, rồi tới phần còn lại; trả dư thì dồn vào khoản đầu. */
    private fun allotReceived(received: Long, items: List<TransactionEntity>): List<Long> {
        val owed = items.map { it.owed }
        if (received <= owed.sum()) return allot(received, owed)
        val used = minOf(received, items.sumOf { it.amount })
        val more = allot(used - owed.sum(), items.map { it.amount - it.owed })
        return owed.indices.map { owed[it] + more[it] + if (it == 0) received - used else 0 }
    }

    /** Ghi cách chia của [whole] xuống từng khoản. */
    fun spread(whole: TransactionEntity, items: List<TransactionEntity>): List<TransactionEntity> {
        val owed = allot(whole.owed.coerceIn(0, items.sumOf { it.amount }), items.map { it.amount })
        return items.mapIndexed { i, tx -> tx.copy(people = whole.people, shares = whole.shares, names = whole.names, extras = whole.extras, portions = whole.portions, solo = whole.solo, owed = owed[i]) }
    }

    /** Cách chia khi nhóm [whole] có tổng mới [amount]: số nhập tay cho từng người được giữ nếu còn hợp lệ, không thì chia đều. */
    fun planned(whole: TransactionEntity, amount: Long, people: Int): TransactionEntity {
        if (isPlanned(whole)) return settled((if (people == whole.people) whole else resized(whole, people)).copy(amount = amount))
        val custom = customShares(whole)
        return if (custom.isNotEmpty() && custom.size + 1 == people && custom.sum() <= amount) whole.copy(amount = amount, owed = custom.sum())
        else whole.copy(amount = amount, people = people, owed = owed(amount, people), shares = "")
    }

    /** Các khoản có thể cộng chung với [tx], gần lúc đó nhất trước; khoản đang chia chung ở nhóm khác thì không. */
    fun joinable(tx: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> = all.filter {
        it.id != tx.id && it.type == TxType.EXPENSE && it.transferState != TransferState.PENDING &&
            if (it.splitGroup != null) it.splitGroup == tx.splitGroup else it.reimbursed < it.amount && abs(it.occurredAt - tx.occurredAt) <= Refunds.LOOK_BACK
    }.sortedBy { abs(it.occurredAt - tx.occurredAt) }

    /** Khoản đại diện cho các khoản đang chọn trong sổ: khoản đã chia chung trước, rồi cũ nhất. */
    fun opener(picked: Set<Long>, all: List<TransactionEntity>): TransactionEntity? =
        all.filter { it.id in picked && it.type == TxType.EXPENSE }.sortedWith(ORDER).let { rows -> rows.find { it.splitGroup != null } ?: rows.firstOrNull() }

    /** Chọn hoặc bỏ chọn [tx] trong sổ; chọn một khoản đang chia chung là chọn cả nhóm. null khi không chia chung được với các khoản đã chọn. */
    fun select(picked: Set<Long>, tx: TransactionEntity, all: List<TransactionEntity>): Set<Long>? {
        if (tx.id in picked) return picked - tx.id
        if (tx.type != TxType.EXPENSE || tx.transferState == TransferState.PENDING) return null
        val next = picked + groupOf(tx, all).map { it.id }
        val opener = opener(next, all) ?: return null
        return next.takeIf { joinable(opener, all).map { it.id }.containsAll(next - opener.id) }
    }

    /**
     * Chia chung khoản [id] với các khoản [others] cho [people] người. Khoản bị bỏ khỏi nhóm thì thôi chia, tiền đã gắn vào nó ở lại với nhóm.
     * @param draft nhóm hiện tại với tên và tiền người khác trả vừa sửa; null là giữ như cũ.
     * @return những giao dịch phải ghi lại, trước khi [repair].
     */
    fun together(id: Long, others: Set<Long>, people: Int, all: List<TransactionEntity>, draft: TransactionEntity? = null): List<TransactionEntity> {
        val tx = all.find { it.id == id && it.type == TxType.EXPENSE } ?: return emptyList()
        val before = groupOf(tx, all)
        val items = (listOf(tx) + joinable(tx, all).filter { it.id in others }).sortedWith(ORDER)
        val kept = items.map { it.id }.toSet()
        val removed = before.filter { it.id !in kept }
        val removedIds = removed.map { it.id }.toSet()
        return spread(planned(draft ?: whole(before), items.sumOf { it.amount }, people), items).map { it.copy(splitGroup = if (items.size > 1) id else null, needsReview = false) } +
            removed.map { it.copy(splitGroup = null, people = 0, owed = 0, shares = "", names = "", extras = "", portions = "", solo = 0) } +
            all.map { income -> retarget(income) { if (it in removedIds) id else it } }.zip(all).filter { (new, old) -> new != old }.map { it.first }
    }

    /** Những gì phải ghi lại khi xóa giao dịch [id]: phần còn lại của nhóm chia lại, tiền trả lại chuyển sang khoản còn lại. */
    fun without(id: Long, all: List<TransactionEntity>): List<TransactionEntity> =
        repair(all.map { if (it.id == id) it.copy(type = TxType.TRANSFER) else it }).filter { it.id != id }

    /**
     * Phần nào của [sharesOf] đã có người chuyển đúng số đó; mỗi khoản nhận chỉ tính cho một người. Nhận đủ tổng thì ai cũng đã trả.
     * Ai cũng trả số như nhau thì đếm theo tổng đã nhận, vì một người có thể chuyển gộp cho nhiều người.
     */
    fun paidShares(tx: TransactionEntity, received: List<Long>): List<Boolean> {
        val shares = sharesOf(tx)
        val each = shares.distinct().singleOrNull() ?: 0
        if (each > 0) return shares.indices.map { it < received.sum() / each || remaining(tx) == 0L }
        val left = received.toMutableList()
        return shares.map { it == 0L || left.remove(it) || remaining(tx) == 0L }
    }

    /** Còn chờ bao nhiêu. */
    fun remaining(tx: TransactionEntity): Long = if (tx.type == TxType.EXPENSE) (tx.owed - tx.reimbursed).coerceAtLeast(0) else 0

    /** Tiền vào không phải thu nhập: người khác trả lại, hoặc cửa hàng hoàn tiền. */
    fun isRepayment(tx: TransactionEntity) = tx.type == TxType.INCOME && (tx.repaysId != null || Refunds.isLoose(tx))

    private fun looksLike(amount: Long, expense: TransactionEntity) = (customShares(expense).ifEmpty { listOf(share(expense.amount, expense.people)) }).contains(amount) || amount == remaining(expense)

    /** Các khoản đang chờ mà [income] có thể là tiền trả lại: khớp số tiền trước, rồi gần nhất. */
    fun waitingFor(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        wholes(all).filter { remaining(it) > 0 && it.occurredAt <= income.occurredAt + DAY }
            .sortedWith(compareByDescending<TransactionEntity> { mentioned(income, namesOf(it)).isNotEmpty() }.thenByDescending { looksLike(income.amount, it) }.thenByDescending { it.occurredAt })

    /** Để chọn tay khi khoản chi chưa được chia trước: các khoản chi 45 ngày gần đây chưa được trả hết, mới nhất trước. */
    fun recentExpenses(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        wholes(all).filter { it.type == TxType.EXPENSE && it.reimbursed < it.amount && income.occurredAt - it.occurredAt in -DAY..Refunds.LOOK_BACK }
            .sortedByDescending { it.occurredAt }

    /** Một khoản tiền trả lại: [applied] làm từng khoản chi giảm bao nhiêu, [surplus] là phần không có khoản chi nào để trừ. */
    private class Returned(val income: TransactionEntity, val applied: List<Pair<TransactionEntity, Long>>, val surplus: Long)

    private fun returned(all: List<TransactionEntity>): List<Returned> {
        val expenses = all.filter { it.type == TxType.EXPENSE }.associateBy { it.id }
        val groups = expenses.values.filter { it.splitGroup != null }.groupBy { it.splitGroup }.mapValues { it.value.sortedWith(ORDER) }
        val soFar = mutableMapOf<Long, Long>()
        return all.filter { isRepayment(it) && !it.needsReview }.sortedWith(ORDER).flatMap(::pieces).mapNotNull { tx ->
            if (tx.repaysId == null) return@mapNotNull Returned(tx, emptyList(), tx.amount)
            val expense = expenses[tx.repaysId] ?: return@mapNotNull null
            val items = groups[expense.splitGroup] ?: listOf(expense)
            val before = soFar[items.first().id] ?: 0
            soFar[items.first().id] = before + tx.amount
            val (old, new) = listOf(before, before + tx.amount).map { sum -> allotReceived(sum, items).mapIndexed { i, part -> minOf(part, items[i].amount) } }
            val applied = items.mapIndexed { i, item -> item to new[i] - old[i] }
            Returned(tx, applied, tx.amount - applied.sumOf { it.second })
        }
    }

    /** Tiền trả lại không làm giảm được khoản chi nào (trả dư, hoặc hoàn tiền chưa gắn), tính vào ngày nhận. */
    fun surplus(range: TimeRange?, all: List<TransactionEntity>, bank: Bank? = null): Long =
        returned(all).filter { (range == null || it.income.occurredAt in range) && (bank == null || it.income.bank == bank) }.sumOf { it.surplus }

    /**
     * Phải cộng thêm vào tiền còn được tiêu của tháng [range] để mỗi khoản trả lại được tính đúng một lần, ở tháng nhận tiền:
     * cộng tiền nhận trong tháng mà không làm giảm chi của tháng, trừ phần đã làm giảm chi nhưng nhận ở tháng khác.
     * @param at khoản chi được tính vào lúc nào, xem [MonthlyBills.reportedAt].
     */
    fun carried(range: TimeRange, all: List<TransactionEntity>, at: (TransactionEntity) -> Long = { it.occurredAt }): Long = returned(all).sumOf { r ->
        val received = r.income.occurredAt in range
        (if (received) r.surplus else 0) + r.applied.filterNot { it.first.needsReview }.sumOf { (expense, applied) ->
            val reduces = at(expense) in range
            if (received && !reduces) applied else if (reduces && !received) -applied else 0
        }
    }

    /** Các khoản tiền vào có thể là người khác trả cho [expense]. */
    fun repaymentsFor(expense: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        all.filter {
            it.type == TxType.INCOME && it.repaysId == null && it.occurredAt >= expense.occurredAt - DAY && it.inPlan != true && !PlanIncome.isSalary(it.content)
        }.sortedWith(compareByDescending<TransactionEntity> { looksLike(it.amount, expense) }.thenBy { it.occurredAt })

    /** Đáng hỏi ngay khi tiền vừa vào: không lớn hơn hẳn số đang chờ (người ta hay chuyển tròn). */
    fun worthAsking(income: TransactionEntity, all: List<TransactionEntity>): List<TransactionEntity> =
        if (income.type != TxType.INCOME || income.repaysId != null || PlanIncome.isSalary(income.content)) emptyList()
        else waitingFor(income, all).filter { income.amount <= remaining(it) * 12 / 10 }

    /**
     * Sửa cho số liệu chia tiền luôn khớp, sau khi giao dịch bị xóa, sửa số tiền, đổi loại hay ghép nội bộ.
     * @param txs mọi giao dịch có dính tới chia tiền, gồm cả khoản chi được trả lại.
     * @return những giao dịch phải ghi lại.
     */
    fun repair(txs: List<TransactionEntity>): List<TransactionEntity> {
        val (grouped, single) = txs.partition { it.splitGroup != null }
        /** Khoản đã rời nhóm (đổi loại, ghép nội bộ) → một khoản còn lại, để tiền trả lại đi theo nhóm. */
        val movedTo = mutableMapOf<Long, Long>()
        val groups = single.filter { it.type == TxType.EXPENSE }.map { listOf(if (isSettled(it) && it.people > 1) settled(it) else it) } + grouped.groupBy { it.splitGroup }.values.mapNotNull { rows ->
            val items = rows.filter { it.type == TxType.EXPENSE }.sortedWith(ORDER).ifEmpty { return@mapNotNull null }
            (rows - items.toSet()).forEach { movedTo[it.id] = items.first().id }
            val before = whole(rows.sortedWith(ORDER))
            val amount = items.sumOf { it.amount }
            // Có tiền người khác trả hoặc phần chịu riêng thì luôn tính lại từ đầu, trừ khi tổng đã được sửa tay.
            val now = if (isSettled(before) && before.people > 1) settled(before.copy(amount = amount)) else if (items.size == rows.size) before else before.copy(amount = amount, owed = owedAfter(before, amount))
            val key = if (items.size < 2) null else items.find { it.id == it.splitGroup }?.id ?: items.first().id
            spread(now, items).map { it.copy(splitGroup = key) }
        }
        val expenses = groups.flatten().map { it.id }.toSet()
        val linked = txs.map { tx ->
            val next = retarget(tx) { id -> (movedTo[id] ?: id).takeIf { tx.type == TxType.INCOME && it in expenses } }
            if (next.repaysId == null) next.copy(payer = "", repayParts = "") else next
        }
        val paid = linked.filter { it.repaysId != null }.flatMap(::pieces).groupBy { it.repaysId }.mapValues { (_, list) -> list.sumOf { it.amount } }
        val fixed = groups.flatMap { items ->
            val spread = spread(whole(items), items)
            val owed = spread.sumOf { it.owed }
            val received = items.sumOf { paid[it.id] ?: 0 }
            val parts = allotReceived(received, spread)
            val apart = owed == 0L && received == 0L && items.first().people < 2
            spread.mapIndexed { i, tx ->
                // Tổng đã bị sửa khác đi (sửa số tiền, thôi chờ) thì không còn biết ai nợ bao nhiêu.
                tx.copy(names = formatNames(namesOf(tx)), extras = formatExtras(extrasOf(tx)), portions = if (isPlanned(tx)) tx.portions else "", reimbursed = parts[i], shares = if (customShares(tx).sum() == owed) tx.shares else "", splitGroup = if (apart) null else tx.splitGroup)
            }
        }.associateBy { it.id }
        return linked.map { fixed[it.id] ?: it.copy(people = 0, owed = 0, reimbursed = 0, shares = "", names = "", extras = "", portions = "", solo = 0, splitGroup = null) }
            .zip(txs).filter { (new, old) -> new != old }.map { it.first }
    }

    private const val DAY = 86_400_000L
}
