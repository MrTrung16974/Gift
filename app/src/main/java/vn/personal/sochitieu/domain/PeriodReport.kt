package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private val WEEKDAYS = listOf("Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ Nhật")
fun weekday(date: LocalDate): String = WEEKDAYS[date.dayOfWeek.value - 1]
private fun weekdayShort(date: LocalDate) = if (date.dayOfWeek == DayOfWeek.SUNDAY) "CN" else "T${date.dayOfWeek.value + 1}"

enum class PeriodKind(val label: String) { DAY("Ngày"), WEEK("Tuần"), MONTH("Tháng"), YEAR("Năm"), CUSTOM("Tùy chọn") }

/** Kỳ báo cáo, gồm cả ngày đầu và ngày cuối. */
data class ReportPeriod(val kind: PeriodKind, val from: LocalDate, val to: LocalDate, val cycle: MonthCycle = MonthCycle()) {
    /** Tháng đang xem; với kỳ năm là tháng đầu năm. */
    val month: YearMonth get() = cycle.monthOf(from)

    val days: Long get() = ChronoUnit.DAYS.between(from, to) + 1

    operator fun contains(date: LocalDate) = date in from..to

    fun range(zone: ZoneId): TimeRange = rangeOf(from, to.plusDays(1), zone)

    val label: String get() = when (kind) {
        PeriodKind.DAY -> "Ngày ${full(from)}"
        PeriodKind.WEEK -> "Tuần ${short(from)} – ${full(to)}"
        PeriodKind.MONTH -> "Tháng ${monthText(month.toIndex())}" + (cycle.daysText(month)?.let { " ($it)" } ?: "")
        PeriodKind.YEAR -> "Năm ${month.year}" + if (from.dayOfYear == 1 && to == from.with(TemporalAdjusters.lastDayOfYear())) "" else " (${full(from)} – ${full(to)})"
        PeriodKind.CUSTOM -> if (from == to) full(from) else "${if (from.year == to.year) short(from) else full(from)} – ${full(to)}"
    }

    val fileName: String get() = "bao-cao-" + when (kind) {
        PeriodKind.DAY -> "ngay-$from"
        PeriodKind.WEEK -> "tuan-$from"
        PeriodKind.MONTH -> "thang-$month"
        PeriodKind.YEAR -> "nam-${month.year}"
        PeriodKind.CUSTOM -> "$from-den-$to"
    }

    /** Khoảng tùy chọn gồm trọn một hay nhiều tháng theo [by] thì là tháng đầu và số tháng. */
    private fun wholeMonths(by: MonthCycle): Pair<YearMonth, Long>? {
        val first = by.monthOf(from)
        val last = by.monthOf(to)
        return if (by.start(first) == from && by.end(last) == to) first to ChronoUnit.MONTHS.between(first, last) + 1 else null
    }

    /** Hóa đơn nằm ở tháng nó đóng cho: xem tháng, năm, hoặc khoảng tùy chọn đúng trọn tháng, để cùng khoảng ngày luôn ra cùng số. */
    val byMonth: Boolean get() = kind == PeriodKind.MONTH || kind == PeriodKind.YEAR || (kind == PeriodKind.CUSTOM && wholeMonths(cycle) != null)

    /** Lùi hoặc tiến [step] kỳ. Khoảng tùy chọn trọn tháng thì đi theo tháng: 1/11 – 30/11 lùi về 1/10 – 31/10. */
    fun shifted(step: Long): ReportPeriod = when (kind) {
        PeriodKind.DAY -> copy(from = from.plusDays(step), to = to.plusDays(step))
        PeriodKind.WEEK -> copy(from = from.plusWeeks(step), to = to.plusWeeks(step))
        PeriodKind.MONTH -> of(kind, cycle.start(month.plusMonths(step)), cycle)
        PeriodKind.YEAR -> of(kind, cycle.start(month.plusYears(step)), cycle)
        PeriodKind.CUSTOM -> listOf(cycle, MonthCycle()).firstNotNullOfOrNull { by ->
            wholeMonths(by)?.let { (first, count) ->
                val start = first.plusMonths(count * step)
                copy(from = by.start(start), to = by.end(start.plusMonths(count - 1)))
            }
        } ?: copy(from = from.plusDays(days * step), to = to.plusDays(days * step))
    }

    /** Kỳ trước để so sánh. Kỳ hiện tại chưa hết thì chỉ lấy đúng số ngày đã qua, nếu không lúc nào cũng thấy "giảm". */
    fun previous(today: LocalDate): ReportPeriod {
        val start = shifted(-1).from
        val lastDay = from.minusDays(1)
        val end = if (isOngoing(today)) minOf(start.plusDays(ChronoUnit.DAYS.between(from, today)), lastDay) else lastDay
        return copy(from = start, to = end)
    }

    fun isOngoing(today: LocalDate) = today in from..to && today < to

    companion object {
        fun of(kind: PeriodKind, date: LocalDate, cycle: MonthCycle = MonthCycle()): ReportPeriod = when (kind) {
            PeriodKind.DAY, PeriodKind.CUSTOM -> ReportPeriod(kind, date, date)
            PeriodKind.WEEK -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let { ReportPeriod(kind, it, it.plusDays(6)) }
            PeriodKind.MONTH -> cycle.monthOf(date).let { ReportPeriod(kind, cycle.start(it), cycle.end(it), cycle) }
            PeriodKind.YEAR -> cycle.monthOf(date).year.let { ReportPeriod(kind, cycle.start(YearMonth.of(it, 1)), cycle.end(YearMonth.of(it, 12)), cycle) }
        }

        private fun short(d: LocalDate) = "${d.dayOfMonth}/${d.monthValue}"
        private fun full(d: LocalDate) = "${short(d)}/${d.year}"
    }
}

/** Một mục chi: danh mục, khoản định kỳ chưa có danh mục, phí chuyển khoản, hoặc chưa phân loại. */
data class SpendItem(
    val key: String,
    val name: String,
    val isBill: Boolean,
    val amount: Long,
    val previous: Long,
    val txs: List<TransactionEntity>,
    /** Danh mục, khoản định kỳ nằm trong nhóm này; trống khi mục không phải là nhóm kế hoạch. */
    val parts: List<SpendItem> = emptyList(),
) {
    val isUncategorized get() = key == NONE

    companion object {
        const val NONE = "none"
        const val FEE = "fee"
        const val OTHER_BILLS = "gbills"
        const val UNASSIGNED = "gnone"
    }
}

/** Một cột của biểu đồ: một ngày, một tháng hoặc một năm. */
data class Bucket(val label: String, val title: String, val income: Long, val expense: Long)

/** Tiền ra vào một ngân hàng trong kỳ. */
data class BankFlow(
    val bank: Bank,
    val income: Long,
    val expense: Long,
    val transferIn: Long,
    /** Chưa gồm phí, vì phí đã nằm trong [expense]. */
    val transferOut: Long,
    val savingsIn: Long,
    val savingsOut: Long,
    /** Người khác trả lại khoản mình đã trả trước. */
    val repaid: Long = 0,
) {
    /** Tiền trong tài khoản tăng hay giảm bao nhiêu trong kỳ. */
    val net get() = income - expense + transferIn - transferOut - savingsIn + savingsOut + repaid
}

data class PeriodReport(
    val period: ReportPeriod,
    val income: Long,
    val expense: Long,
    /** Khoảng ngày của kỳ trước và tổng chi trong đó, để so sánh. */
    val previous: ReportPeriod,
    val previousExpense: Long,
    val items: List<SpendItem>,
    val buckets: List<Bucket>,
    val transfers: List<TransferPair>,
    /** Gửi và rút tiết kiệm, mới nhất trước. */
    val savings: List<TransactionEntity>,
    val needsReview: Int,
    /** Mọi giao dịch trong kỳ, cũ nhất trước. */
    val txs: List<TransactionEntity>,
    /** Ngân hàng đang xem riêng; null = tất cả. */
    val bank: Bank? = null,
    /** Từng ngân hàng có giao dịch trong kỳ. */
    val banks: List<BankFlow> = emptyList(),
    /** Tiền trả dư hoặc hoàn tiền chưa gắn: không phải thu nhập nhưng vẫn là tiền vào. */
    val surplus: Long = 0,
    /** Cùng tổng với [items] nhưng gom theo nhóm và thứ tự của Chia lương; trống khi chưa có kế hoạch. */
    val planItems: List<SpendItem> = emptyList(),
    /** Tiền để dành trong kỳ theo từng nhóm của Chia lương, đã bù phần rút; không nằm trong tổng chi. */
    val savingItems: List<Pair<String, Long>> = emptyList(),
    /** Sổ đã có dữ liệu từ đầu kỳ trước; nếu không thì so sánh chỉ ra "tăng" giả. */
    val comparable: Boolean = true,
    /** Hóa đơn của tháng khác nhưng trả trong kỳ này; chỉ có khi xem theo ngày trả thật. */
    val otherMonthBills: Long = 0,
) {
    /** Danh sách để hiện cho người dùng. */
    val shownItems get() = planItems.ifEmpty { items }

    /** Tiền đã gửi tiết kiệm trừ tiền đã rút, không âm. */
    val setAside get() = Savings.setAside(savings)
    val net get() = income - expense - setAside + surplus
    val fileName get() = period.fileName + if (bank == null) "" else "-${bank.name.lowercase()}"
    val title get() = period.label + if (bank == null) "" else " · ${bank.label}"
    val savingsIn get() = savings.filter { it.direction == Direction.OUT }.sumOf { it.amount }
    val savingsOut get() = savings.filter { it.direction == Direction.IN }.sumOf { it.amount }
    val expenseDeltaPercent: Int? get() = if (comparable) percentChange(expense, previousExpense) else null

    companion object {
        /** Sổ phải có dữ liệu từ đầu kỳ trước, nếu không thì so sánh chỉ ra "tăng" giả. */
        fun hasDataFrom(previous: ReportPeriod, everything: List<TransactionEntity>, zone: ZoneId): Boolean {
            val firstDay = everything.minOfOrNull { it.occurredAt }?.toLocalDate(zone) ?: return false
            return firstDay <= previous.from.plusDays(previous.days / 10)
        }

        fun percentChange(now: Long, before: Long): Int? = if (before > 0) ((now - before) * 100 / before).toInt() else null

        fun build(
            period: ReportPeriod, everything: List<TransactionEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>,
            today: LocalDate, zone: ZoneId, bank: Bank? = null, groups: List<PlanGroupEntity> = emptyList(),
        ): PeriodReport {
            val all = if (bank == null) everything else everything.filter { it.bank == bank }
            val range = period.range(zone)
            // Ngày, tuần, khoảng tùy chọn không trọn tháng thì hóa đơn theo ngày trả thật.
            val reportedAt = MonthlyBills.reportedAt(bills, zone, period.cycle)
            val at = if (period.byMonth) reportedAt else { tx -> tx.occurredAt }
            val txs = all.filter { at(it) in range }.sortedBy { it.occurredAt }
            val previousPeriod = period.previous(today).copy(kind = PeriodKind.CUSTOM)
            val previousRange = previousPeriod.range(zone)
            val previous = all.filter { at(it) in previousRange }
            return PeriodReport(
                period = period,
                income = txs.sumOf(ReportBuilder::incomeOf),
                expense = txs.sumOf(BudgetCalculator::spentOf),
                previous = previousPeriod,
                previousExpense = previous.sumOf(BudgetCalculator::spentOf),
                items = spending(txs, previous, categories, bills),
                buckets = buckets(period, all, zone, at),
                transfers = ReportBuilder.transfersIn(txs, everything),
                savings = txs.filter { it.type == TxType.SAVING && !it.needsReview }.reversed(),
                needsReview = txs.count { it.needsReview },
                txs = txs,
                bank = bank,
                banks = bankFlows(txs),
                surplus = Splits.surplus(range, everything, bank),
                planItems = if (groups.isEmpty()) emptyList() else spendingByGroup(txs, previous, groups, categories, bills),
                savingItems = PlanPlacement(groups, categories, bills).let { placement ->
                    val byGroup = txs.filter { it.type == TxType.SAVING && !it.needsReview }.groupBy(placement::savingGroupOf)
                    groups.sortedWith(compareBy({ it.position }, { it.id })).map { it.name to Savings.setAside(byGroup[it.id].orEmpty()) }.filter { it.second > 0 }
                },
                comparable = hasDataFrom(previousPeriod, everything, zone),
                otherMonthBills = if (period.byMonth) 0 else txs.filter { reportedAt(it) != it.occurredAt }.sumOf(BudgetCalculator::spentOf),
            )
        }

        fun bankFlows(txs: List<TransactionEntity>): List<BankFlow> = Bank.entries.mapNotNull { bank ->
            val own = txs.filter { it.bank == bank && !it.needsReview }
            if (own.isEmpty()) return@mapNotNull null
            fun sum(type: TxType, direction: Direction) = own.filter { it.type == type && it.direction == direction }.sumOf { it.amount - it.feeAmount }
            BankFlow(
                bank = bank,
                income = own.sumOf(ReportBuilder::incomeOf),
                // Tiền thật sự ra khỏi tài khoản này; phần được trả lại có thể về ngân hàng khác.
                expense = own.sumOf { if (it.type == TxType.EXPENSE) it.amount else BudgetCalculator.spentOf(it) },
                transferIn = sum(TxType.TRANSFER, Direction.IN),
                transferOut = sum(TxType.TRANSFER, Direction.OUT),
                savingsIn = sum(TxType.SAVING, Direction.OUT),
                savingsOut = sum(TxType.SAVING, Direction.IN),
                repaid = own.filter(Splits::isRepayment).sumOf { it.amount },
            )
        }

        /** Tiền chi vào từng mục, lớn nhất trước. Tổng các mục luôn bằng tổng chi. */
        fun spending(
            txs: List<TransactionEntity>, previous: List<TransactionEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>,
        ): List<SpendItem> {
            val categoryById = categories.associateBy { it.id }
            val billById = bills.associateBy { it.id }
            fun keyOf(t: TransactionEntity) = when {
                t.type == TxType.TRANSFER -> SpendItem.FEE
                t.categoryId in categoryById -> "c${t.categoryId}"
                t.billId in billById -> "b${t.billId}"
                else -> SpendItem.NONE
            }
            val before = Parts.expand(previous).groupBy(::keyOf).mapValues { (_, list) -> list.sumOf(BudgetCalculator::spentOf) }
            return Parts.expand(txs).filter { BudgetCalculator.spentOf(it) > 0 }.groupBy(::keyOf).map { (key, list) ->
                val first = list.first()
                val category = categoryById[first.categoryId]
                SpendItem(
                    key = key,
                    name = when (key) {
                        SpendItem.FEE -> "Phí chuyển khoản"
                        SpendItem.NONE -> "Chưa phân loại"
                        else -> category?.name ?: billById.getValue(first.billId!!).name
                    },
                    isBill = if (category != null) category.isBill else key.startsWith("b"),
                    amount = list.sumOf(BudgetCalculator::spentOf),
                    previous = before[key] ?: 0,
                    txs = list.sortedByDescending { it.occurredAt },
                )
            }.sortedByDescending { it.amount }
        }

        /** Như [spending] nhưng gom theo nhóm của Chia lương; bên trong mỗi nhóm là từng khoản định kỳ và danh mục. */
        fun spendingByGroup(
            txs: List<TransactionEntity>, previous: List<TransactionEntity>, groups: List<PlanGroupEntity>,
            categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>,
        ): List<SpendItem> {
            val placement = PlanPlacement(groups, categories, bills)
            val categoryById = categories.associateBy { it.id }
            fun groupKey(t: TransactionEntity) = placement.groupOf(t)?.let { "g$it" }
                ?: if (placement.billOf(t) == null) SpendItem.UNASSIGNED else SpendItem.OTHER_BILLS
            fun part(t: TransactionEntity): Pair<String, String> {
                placement.billOf(t)?.let { return "b${it.id}" to it.name }
                if (t.type == TxType.TRANSFER) return SpendItem.FEE to "Phí chuyển khoản"
                return categoryById[t.categoryId]?.let { "c${it.id}" to it.name } ?: (SpendItem.NONE to "Chưa phân loại")
            }
            val before = Parts.expand(previous).groupBy(::groupKey)
            val now = Parts.expand(txs).filter { BudgetCalculator.spentOf(it) > 0 }.groupBy(::groupKey)
            val (fixed, flexible) = groups.sortedWith(compareBy({ it.position }, { it.id })).partition { it.fixedAmount != null }
            fun rows(list: List<PlanGroupEntity>) = list.map { Triple("g${it.id}", it.name, it.fixedAmount != null) }
            val order = rows(fixed) + Triple(SpendItem.OTHER_BILLS, "Khoản định kỳ khác", true) + rows(flexible) +
                Triple(SpendItem.UNASSIGNED, "Chưa xếp vào khoản nào", false)
            return order.mapNotNull { (key, name, isBill) ->
                val list = now[key] ?: return@mapNotNull null
                val old = before[key].orEmpty()
                val oldParts = old.groupBy { part(it).first }
                val parts = list.groupBy(::part).map { (id, inside) ->
                    SpendItem(
                        key = id.first, name = id.second, isBill = id.first.startsWith("b"), amount = inside.sumOf(BudgetCalculator::spentOf),
                        previous = oldParts[id.first].orEmpty().sumOf(BudgetCalculator::spentOf), txs = inside.sortedByDescending { it.occurredAt },
                    )
                }.sortedByDescending { it.amount }
                SpendItem(key, name, isBill, parts.sumOf { it.amount }, old.sumOf(BudgetCalculator::spentOf), list.sortedByDescending { it.occurredAt }, parts)
            }
        }

        /** Xem một ngày thì vẽ 7 ngày gần nhất; kỳ dài thì gộp theo tháng hoặc năm để cột còn đọc được. */
        fun buckets(period: ReportPeriod, all: List<TransactionEntity>, zone: ZoneId, at: (TransactionEntity) -> Long = { it.occurredAt }): List<Bucket> {
            val from = if (period.kind == PeriodKind.DAY) period.to.minusDays(6) else period.from
            val days = ChronoUnit.DAYS.between(from, period.to) + 1
            val step: (LocalDate) -> LocalDate
            val name: (LocalDate) -> Pair<String, String>
            when {
                period.kind == PeriodKind.DAY || period.kind == PeriodKind.WEEK -> {
                    step = { it.plusDays(1) }
                    name = { weekdayShort(it) to "${weekday(it)}, ${it.dayOfMonth}/${it.monthValue}" }
                }
                days <= 31 || period.kind == PeriodKind.MONTH -> {
                    step = { it.plusDays(1) }
                    name = { "${it.dayOfMonth}/${it.monthValue}" to "Ngày ${it.dayOfMonth}/${it.monthValue}" }
                }
                days <= 731 -> {
                    // Từng cột của năm phải bằng đúng báo cáo của tháng đó.
                    val cycle = if (period.byMonth) period.cycle else MonthCycle()
                    step = { cycle.start(cycle.monthOf(it).plusMonths(1)) }
                    name = { date ->
                        val month = cycle.monthOf(date)
                        val end = minOf(cycle.end(month), period.to)
                        // Tháng bị cắt ở đầu hay cuối khoảng thì ghi rõ từ ngày nào đến ngày nào.
                        val whole = date == cycle.start(month) && end == cycle.end(month)
                        "T${month.monthValue}" to if (whole) "Tháng ${month.monthValue}/${month.year}" else "${MonthCycle.dayMonth(date)} – ${MonthCycle.dayMonth(end)}/${end.year}"
                    }
                }
                else -> {
                    step = { it.withDayOfYear(1).plusYears(1) }
                    name = { "${it.year}" to "Năm ${it.year}" }
                }
            }
            return generateSequence(from) { step(it).takeIf { next -> next <= period.to } }.map { start ->
                val range = rangeOf(start, minOf(step(start), period.to.plusDays(1)), zone)
                val txs = all.filter { at(it) in range }
                val (label, title) = name(start)
                Bucket(label, title, txs.sumOf(ReportBuilder::incomeOf), txs.sumOf(BudgetCalculator::spentOf))
            }.toList()
        }
    }
}
