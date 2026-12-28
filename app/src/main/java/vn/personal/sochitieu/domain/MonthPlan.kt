package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Một giao dịch nằm trong số đã dùng; [amount] là phần được tính, âm khi rút tiết kiệm. */
data class PlanEntry(val tx: TransactionEntity, val amount: Long)

/** Tiền đang giữ cho một khoản định kỳ chưa đóng; [setAside] là phần để ra cho kỳ 6 tháng, 1 năm. */
data class PlanDue(val bill: MonthlyBillEntity, val amount: Long, val setAside: Boolean)

/** Để dành, đầu tư, quỹ: tiền cất đi chứ không phải tiêu. */
val PlanGroupEntity.buildsUp get() = isSavings || goalId != null ||
    name.foldVietnamese().let { name -> listOf("DAU TU", "TIET KIEM", "QUY").any { containsWord(name, it) } }

/** Cho nợ, trả nợ: tiền ra nhưng không phải tiêu hàng tháng. */
val PlanGroupEntity.isDebt get() = isDebtName(name)

fun isDebtName(name: String) = name.foldVietnamese().let { folded -> listOf("CHO NO", "CHO VAY", "TRA NO").any { containsWord(folded, it) } }

/** Giao dịch thuộc nhóm nào của kế hoạch; dùng chung cho Chia lương và Chi vào mục nào để hai danh sách luôn cùng nhóm. */
class PlanPlacement(private val groups: List<PlanGroupEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>) {
    private val groupIds = groups.map { it.id }.toSet()
    private val groupOfCategory = categories.associate { c -> c.id to c.planGroupId?.takeIf { it in groupIds } }
    private val billById = bills.associateBy { it.id }
    private val feeGroup = MonthPlan.guessGroup("Khác", groups)?.id

    fun billOf(tx: TransactionEntity): MonthlyBillEntity? = if (MonthlyBills.isPayment(tx)) billById[tx.billId] else null
    fun groupOf(bill: MonthlyBillEntity): Long? = bill.planGroupId?.takeIf { it in groupIds } ?: groupOfCategory[bill.categoryId]

    /**
     * Tiền gửi tiết kiệm mặc định vào nhóm Tiết kiệm; người dùng chọn tay danh mục của một nhóm để dành khác (Quỹ ngắn hạn…)
     * thì theo nhóm đó. Danh mục do từ khóa tự gắn thì bỏ qua.
     */
    fun savingGroupOf(tx: TransactionEntity): Long? =
        groupOfCategory[tx.categoryId]?.takeIf { id -> tx.categorySource == CategorySource.MANUAL && groups.any { it.id == id && it.buildsUp } }
            ?: groups.find { it.isSavings }?.id

    /** Nhóm của một khoản chi hoặc phí chuyển khoản; null là khoản định kỳ khác hoặc chưa xếp. */
    fun groupOf(tx: TransactionEntity): Long? = billOf(tx).let { bill ->
        if (bill != null) groupOf(bill) else if (tx.type == TxType.TRANSFER) feeGroup else groupOfCategory[tx.categoryId]
    }
}

/** Một khoản trong kế hoạch tháng. */
data class PlanLine(
    val group: PlanGroupEntity,
    /** Số tiền được chia: số cố định, hoặc phần theo tỷ lệ. */
    val planned: Long,
    val used: Long,
    /** Khoản định kỳ thuộc nhóm này còn phải đóng trong tháng, gồm cả [setAside]. */
    val due: Long,
    /** Phần để ra cho khoản đóng theo 6 tháng hoặc năm. */
    val setAside: Long = 0,
    /** Từng giao dịch làm nên [used], mới nhất trước. */
    val entries: List<PlanEntry> = emptyList(),
    /** Từng khoản làm nên [due]. */
    val dues: List<PlanDue> = emptyList(),
    /** Khoản định kỳ của nhóm này trong tháng, đã đóng hay chưa, không quá số dự kiến: luôn do lương trả. */
    val regular: Long = 0,
    /** Phần vượt được trả bằng thưởng, thu khác nên không trừ vào lương; xem [MonthPlan.build]. */
    val fromExtra: Long = 0,
) {
    val isFixed get() = group.fixedAmount != null
    val remaining get() = planned - used - due

    /** Vượt phần được chia mà thưởng, thu khác không bù hết. */
    val isShort get() = remaining + fromExtra < 0

    /** Phần vượt có thể lấy từ thưởng, thu khác. Chi tiêu hàng ngày thì không: vượt là vượt vào lương. */
    val coverable get() = if (isFixed || buildsUp || group.isDebt) (used + due - maxOf(planned, regular)).coerceAtLeast(0) else 0

    /** Để dành, đầu tư, quỹ: dùng hết phần được chia là đạt kế hoạch, không phải sắp hết tiền. */
    val buildsUp get() = group.buildsUp

    /** Mức cảnh báo của khoản chi được chia tiền; tiền đang giữ cho khoản định kỳ cũng coi như đã dùng. */
    val level get() = if (isFixed || buildsUp) BudgetCalculator.NONE else BudgetCalculator.level(used + due, planned)
}

/**
 * Tiền lương trong tháng (xem PlanIncome), trừ chi phí cố định, rồi chia phần còn lại theo tỷ lệ.
 * Tính trên mọi ngân hàng, vì tiền thường vào một nơi và chi ở nơi khác.
 */
data class MonthPlan(
    val month: YearMonth,
    val income: Long,
    val lines: List<PlanLine>,
    /** Khoản định kỳ không thuộc nhóm nào: cũng là chi phí cố định. */
    val otherBillsPaid: Long,
    val otherBillsDue: Long,
    /** Tiền đã chi nhưng mục của nó chưa được xếp vào nhóm nào. */
    val unassigned: Long,
    /** Phần của [otherBillsDue] để ra cho khoản đóng theo 6 tháng hoặc năm. */
    val otherSetAside: Long = 0,
    /** Thưởng và khoản thu khác, không đem chia. */
    val otherIncome: Long = 0,
    /** Tiền trả trước trong tháng còn chờ người khác trả lại; đang nằm trong phần đã chi. */
    val waiting: Long = 0,
    val otherEntries: List<PlanEntry> = emptyList(),
    val otherDues: List<PlanDue> = emptyList(),
    val unassignedEntries: List<PlanEntry> = emptyList(),
    /** Ngày cuối của tháng này; khác cuối tháng dương lịch khi tháng bắt đầu theo ngày lương. */
    val lastDay: LocalDate = month.atEndOfMonth(),
    /** Phần của các lần đóng kỳ dài được trả bằng tiền đã để ra từ những tháng trước, nên không nằm trong số đã dùng. */
    val paidFromBefore: Long = 0,
    /** Tiền trả lại phải cộng thêm (hoặc bớt, khi âm) vì nhận khác tháng với khoản chi, trả dư hay chưa gắn; xem [Splits.carried]. */
    val returned: Long = 0,
) {
    val otherBills get() = otherBillsPaid + otherBillsDue
    val fixedCost get() = lines.filter { it.isFixed }.sumOf(::fixedCostOf) + otherBills
    val fixedPaid get() = lines.filter { it.isFixed }.sumOf { it.used } + otherBillsPaid

    /** Phần của [fixedCost] vượt số dự định (đóng thêm tiền nhà…) được trả bằng thưởng, thu khác. */
    val fixedFromExtra get() = lines.filter { it.isFixed }.sumOf { it.fromExtra }
    val fixedFromSalary get() = fixedCost - fixedFromExtra

    /** Phần để chia theo tỷ lệ; âm khi thu chưa đủ chi phí cố định. */
    val pool get() = income - fixedFromSalary
    val flexibleUsed get() = lines.filterNot { it.isFixed }.sumOf { it.used } + unassigned
    val flexibleSetAside get() = lines.filterNot { it.isFixed }.sumOf { it.setAside }
    val flexibleDue get() = lines.filterNot { it.isFixed }.sumOf { it.due }

    /** Để dành, đầu tư, quỹ, nợ nhiều hơn kế hoạch thì phần vượt được coi là lấy từ thưởng và thu khác, không trừ vào lương. */
    val fromExtra get() = lines.filterNot { it.isFixed }.sumOf { it.fromExtra }

    /** Còn được dùng, sau khi đã giữ chỗ cho mọi khoản cố định và khoản sắp phải đóng. */
    val left get() = pool - flexibleUsed - flexibleDue + fromExtra + returned

    /** Phần của [left] theo kế hoạch là để dành, đầu tư, quỹ nhưng chưa chuyển đi. */
    val toSave get() = lines.filter { it.buildsUp && !it.isFixed }.sumOf { it.remaining.coerceAtLeast(0) }

    fun daysLeft(today: LocalDate): Long = (ChronoUnit.DAYS.between(today, lastDay) + 1).coerceAtLeast(1)

    /**
     * Phần để dành nằm trong số đã dùng, để đối chiếu với tổng chi [expense] của cùng tháng:
     * fixedPaid + flexibleUsed − savedPart + paidFromBefore = expense.
     */
    fun savedPart(expense: Long) = fixedPaid + flexibleUsed + paidFromBefore - expense

    /** Tiêu được mỗi ngày từ [today] đến hết tháng mà vẫn để dành đủ; 0 khi không còn. */
    fun perDay(today: LocalDate): Long =
        (left - toSave).coerceAtLeast(0) / daysLeft(today) / ROUND * ROUND

    fun percentOfIncome(amount: Long): Double? = if (income > 0) amount.toDouble() / income else null

    companion object {
        private const val ROUND = 1_000L

        /** Đóng ít hơn vẫn giữ đủ số cố định; đóng nhiều hơn thì tính số thật. */
        private fun fixedCostOf(line: PlanLine) = maxOf(line.planned, line.used + line.due)

        /** Tỷ lệ tính trên phần còn lại sau chi phí cố định, tự quy về 100% nên luôn chia vừa hết. */
        fun share(pool: Long, percents: List<Int>): List<Long> {
            val total = percents.sum()
            if (pool <= 0 || total <= 0) return percents.map { 0L }
            var percentSoFar = 0
            var givenSoFar = 0L
            return percents.map { p ->
                percentSoFar += p
                val upTo = if (percentSoFar == total) pool else pool * percentSoFar / total / ROUND * ROUND
                (upTo - givenSoFar).also { givenSoFar = upTo }
            }
        }

        fun build(
            month: YearMonth, all: List<TransactionEntity>, groups: List<PlanGroupEntity>,
            categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, today: LocalDate, zone: ZoneId,
            cycle: MonthCycle = MonthCycle(),
        ): MonthPlan {
            val range = cycle.range(month, zone)
            val at = MonthlyBills.reportedAt(bills, zone, cycle)
            val txs = all.filter { at(it) in range }
            val placement = PlanPlacement(groups, categories, bills)
            fun groupOf(bill: MonthlyBillEntity) = placement.groupOf(bill)

            val used = mutableMapOf<Long, Long>()
            var billsPaid = 0L
            var unassigned = 0L
            val netSaving = mutableMapOf<Long?, Long>()
            var paidFromBefore = 0L
            val paidOfBill = mutableMapOf<Long, Long>()
            val entries = mutableMapOf<Long, MutableList<PlanEntry>>()
            val billEntries = mutableListOf<PlanEntry>()
            val looseEntries = mutableListOf<PlanEntry>()
            fun entriesOf(group: Long?, other: MutableList<PlanEntry>) = if (group != null) entries.getOrPut(group) { mutableListOf() } else other
            Parts.expand(txs.filterNot { it.needsReview }).forEach { tx ->
                val amount = if (tx.type == TxType.SAVING) tx.amount else BudgetCalculator.spentOf(tx)
                if (amount == 0L) return@forEach
                val bill = placement.billOf(tx)
                if (bill != null && MonthlyBills.isPeriodic(bill)) return@forEach // Tính riêng bên dưới.
                val group = when {
                    bill != null -> groupOf(bill)
                    tx.type == TxType.SAVING -> {
                        val signed = if (tx.direction == Direction.OUT) amount else -amount
                        val into = placement.savingGroupOf(tx)
                        netSaving.merge(into, signed, Long::plus)
                        entriesOf(into, looseEntries) += PlanEntry(tx, signed)
                        return@forEach
                    }
                    else -> placement.groupOf(tx)
                }
                if (bill != null) paidOfBill.merge(bill.id, amount, Long::plus)
                entriesOf(group, if (bill != null) billEntries else looseEntries) += PlanEntry(tx, amount)
                if (group != null) used.merge(group, amount, Long::plus)
                else if (bill != null) billsPaid += amount
                else unassigned += amount
            }
            // Khoản đóng theo kỳ dài: các tháng trước đã để ra một phần, nên tháng đóng chỉ tính phần còn lại.
            bills.filter(MonthlyBills::isPeriodic).forEach { bill ->
                val payments = all.filter { it.billId == bill.id && MonthlyBills.isPayment(it) && !it.needsReview }
                payments.groupBy { MonthlyBills.dueOf(bill, it) ?: month.toIndex() }.forEach { (due, list) ->
                    val now = list.filter { it.occurredAt in range }.sumOf { it.amount - it.reimbursed }
                    val earlier = list.filter { it.occurredAt < range.start }.sumOf { it.amount - it.reimbursed }
                    val covered = (MonthlyBills.savedBefore(bill, due, month.toIndex()) - earlier).coerceAtLeast(0)
                    val charge = (now - covered).coerceAtLeast(0)
                    paidFromBefore += now - charge
                    paidOfBill.merge(bill.id, charge, Long::plus)
                    val group = groupOf(bill)
                    if (group != null) used.merge(group, charge, Long::plus) else billsPaid += charge
                    var free = covered // Phần đã để dành từ các tháng trước trừ vào lần đóng sớm nhất.
                    list.filter { it.occurredAt in range }.sortedBy { it.occurredAt }.forEach { tx ->
                        val paid = tx.amount - tx.reimbursed
                        val fromBefore = minOf(free, paid)
                        free -= fromBefore
                        entriesOf(group, billEntries) += PlanEntry(tx, paid - fromBefore)
                    }
                }
            }
            // Rút sổ gửi từ tháng trước không được tính thành "đã dùng" số âm.
            netSaving.forEach { (group, net) ->
                val saved = net.coerceAtLeast(0)
                if (group != null) used.merge(group, saved, Long::plus) else unassigned += saved
            }

            // Tháng đã qua thì chỉ còn số thật, không giữ chỗ nữa.
            val open = if (month < cycle.monthOf(today)) emptyList()
            else MonthlyBills.statuses(bills.filterNot(MonthlyBills::isPeriodic), month.toIndex(), all, today, zone, cycle).filter { it.state != BillState.PAID }
            val due = open.groupBy { groupOf(it.bill) }.mapValues { (_, list) -> list.sumOf { it.bill.expectedAmount } }

            // Tiền để ra thì tháng đã qua cũng tính, vì lần đóng sau này được trừ đi đúng số đó.
            fun setAsideOf(bill: MonthlyBillEntity) = MonthlyBills.setAside(bill, month.toIndex(), all, zone, cycle)
            val setAside = bills.filter(MonthlyBills::isPeriodic).groupBy(::groupOf)
                .mapValues { (_, list) -> list.sumOf(::setAsideOf) }
            val dues = (open.map { PlanDue(it.bill, it.bill.expectedAmount, setAside = false) } +
                bills.filter(MonthlyBills::isPeriodic).map { PlanDue(it, setAsideOf(it), setAside = true) })
                .filter { it.amount > 0 }.groupBy { groupOf(it.bill) }
            fun newestFirst(list: List<PlanEntry>?) = list.orEmpty().sortedByDescending { it.tx.occurredAt }
            fun dueIn(group: Long?) = (due[group] ?: 0) + (setAside[group] ?: 0)
            // Đóng hai lần cho cùng một tháng thì lần sau không còn là khoản hàng tháng nữa.
            val regularPaid = bills.groupBy(::groupOf).mapValues { (_, list) -> list.sumOf { minOf(paidOfBill[it.id] ?: 0, it.expectedAmount) } }

            val planIncome = PlanIncome(all)
            val (salary, extra) = txs.partition(planIncome::counts)
            val draft = MonthPlan(
                month = month,
                income = salary.sumOf(ReportBuilder::incomeOf),
                otherIncome = extra.sumOf(ReportBuilder::incomeOf),
                waiting = txs.filterNot { it.needsReview }.sumOf(Splits::remaining),
                lines = groups.sortedWith(compareBy({ it.position }, { it.id }))
                    .map {
                        PlanLine(
                            it, it.fixedAmount ?: 0, used[it.id] ?: 0, dueIn(it.id), setAside[it.id] ?: 0, newestFirst(entries[it.id]), dues[it.id].orEmpty(),
                            regular = dueIn(it.id) + (regularPaid[it.id] ?: 0),
                        )
                    },
                otherBillsPaid = billsPaid,
                otherBillsDue = dueIn(null),
                otherSetAside = setAside[null] ?: 0,
                unassigned = unassigned,
                otherEntries = newestFirst(billEntries),
                otherDues = dues[null].orEmpty(),
                unassignedEntries = newestFirst(looseEntries),
                lastDay = cycle.end(month),
                paidFromBefore = paidFromBefore,
                returned = Splits.carried(range, all, at),
            )
            // Lương chỉ gánh phần đã định và khoản định kỳ. Chuyển thêm ngoài phần đó (đóng thêm tiền nhà, để dành, đầu tư, quỹ, nợ)
            // thì lấy từ thưởng, thu khác trước, hết mới trừ vào lương. Khoản cố định đi trước vì nó quyết định phần đem chia.
            var extraLeft = draft.otherIncome
            fun cover(line: PlanLine) = minOf(line.coverable, extraLeft).let { extraLeft -= it; line.copy(fromExtra = it) }
            val fixedDone = draft.copy(lines = draft.lines.map { if (it.isFixed) cover(it) else it })
            val shares = share(fixedDone.pool, fixedDone.lines.map { if (it.isFixed) 0 else it.group.percent })
            return fixedDone.copy(lines = fixedDone.lines.mapIndexed { i, line -> if (line.isFixed) line else cover(line.copy(planned = shares[i])) })
        }

        /** Bảng phân chia người dùng đưa ra; Nhà là số tiền cố định, còn lại theo tỷ lệ. */
        val DEFAULTS = listOf(
            PlanGroupEntity(name = "Nhà", fixedAmount = 10_000_000),
            PlanGroupEntity(name = "Thực phẩm", percent = 9),
            PlanGroupEntity(name = "Đi lại", percent = 1),
            PlanGroupEntity(name = "Giải trí", percent = 3),
            PlanGroupEntity(name = "Tiết kiệm", percent = 21, isSavings = true),
            PlanGroupEntity(name = "Quỹ ngắn hạn", percent = 10),
            PlanGroupEntity(name = "Đầu tư", percent = 11),
            PlanGroupEntity(name = "Tiêu dùng", percent = 10),
            PlanGroupEntity(name = "Khác"),
            PlanGroupEntity(name = "Cho nợ"),
            PlanGroupEntity(name = "Trả nợ"),
        ).mapIndexed { i, g -> g.copy(position = i) }

        /** Tên cũ của nhóm Giải trí; nhóm này có cả xem phim, karaoke nên không chỉ là khoản cố định. */
        const val OLD_FUN_GROUP = "Giải trí cố định"
        const val FUN_GROUP = "Giải trí"

        /** Danh mục cần có thêm để xếp được giao dịch vào các nhóm trên, kèm từ khóa tự nhận diện. */
        val EXTRA_CATEGORIES = listOf(
            "Quỹ ngắn hạn" to emptyList(),
            "Đầu tư" to listOf("DAU TU", "CHUNG KHOAN"),
            "Cho nợ" to listOf("CHO VAY", "CHO NO"),
            "Trả nợ" to listOf("TRA NO", "TRA GOP"),
        )

        /** Mục chi thêm cho nhóm Tiêu dùng. Không dùng từ "CUOI" đứng riêng vì bỏ dấu thì trùng với "cuối tháng". */
        val SPENDING_TAGS = listOf(
            "Cưới hỏi, hiếu hỉ" to listOf("MUNG CUOI", "DAM CUOI", "AN CUOI", "DI CUOI", "PHUNG VIENG", "DAM TANG", "THOI NOI", "DAY THANG"),
            "Chi tiêu ngoài" to emptyList(),
        )

        // Thứ tự có ý nghĩa: "cho vay" phải xét trước "vay", "điện thoại" trước "điện".
        private val HINTS = listOf(
            "CHO NO" to listOf("CHO NO", "CHO VAY"),
            "TRA NO" to listOf("TRA NO", "TRA GOP", "KHOAN VAY", "VAY", "THE TIN DUNG"),
            "DAU TU" to listOf("DAU TU", "CHUNG KHOAN", "CO PHIEU"),
            "TIET KIEM" to listOf("TIET KIEM", "TICH KIEM"),
            "QUY NGAN HAN" to listOf("QUY"),
            "TIEU DUNG" to listOf("DIEN THOAI", "MUA SAM", "SUC KHOE", "TIEU DUNG"),
            "GIAI TRI" to listOf("GIAI TRI", "NETFLIX", "SPOTIFY", "YOUTUBE", "ICLOUD"),
            "DI LAI" to listOf("DI CHUYEN", "DI LAI", "XANG", "GUI XE"),
            "THUC PHAM" to listOf("AN UONG", "THUC PHAM", "TIEN AN", "DI CHO"),
            "NHA" to listOf("NHA", "THUE PHONG", "TIEN PHONG", "CHUNG CU", "DIEN", "NUOC", "INTERNET", "WIFI", "HOA DON"),
            "KHAC" to listOf("KHAC"),
        )

        /** Đoán nhóm theo tên danh mục hoặc khoản định kỳ; không chắc thì để trống. */
        fun guessGroup(name: String, groups: List<PlanGroupEntity>): PlanGroupEntity? {
            val folded = name.foldVietnamese()
            groups.find { it.name.foldVietnamese() == folded }?.let { return it }
            val target = HINTS.firstOrNull { (_, words) -> words.any { containsWord(folded, it) } }?.first ?: return null
            return groups.find { it.name.foldVietnamese() == target }
        }
    }
}
