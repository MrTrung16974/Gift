package vn.personal.sochitieu.domain

import vn.personal.sochitieu.domain.Xlsx.Cell
import vn.personal.sochitieu.domain.Xlsx.Money
import vn.personal.sochitieu.domain.Xlsx.Percent
import vn.personal.sochitieu.domain.Xlsx.Text
import vn.personal.sochitieu.domain.Xlsx.Time
import java.time.Instant
import java.time.ZoneId

/** Báo cáo một kỳ: chi theo mục, theo thời gian, từng giao dịch; thêm kế hoạch tháng và theo ngân hàng khi có. */
object ReportWorkbook {
    fun sheets(report: PeriodReport, zone: ZoneId, plan: MonthPlan? = null): List<Xlsx.Sheet> {
        fun header(vararg names: String): List<Cell> = names.map { Text(it, bold = true) }
        val itemOf = report.items.flatMap { item -> item.txs.map { it.id to item } }.groupBy({ it.first }, { it.second })
            .mapValues { (id, items) -> if (items.size == 1) items.single().name else items.joinToString("; ") { i -> "${i.name} ${formatVnd(BudgetCalculator.spentOf(i.txs.first { it.id == id }))}" } }

        val summary = buildList<List<Cell?>> {
            add(listOf(Text("Báo cáo chi tiêu · ${report.title}", bold = true)))
            add(emptyList())
            add(listOf(Text("Tổng thu"), Money(report.income)))
            add(listOf(Text("Tổng chi"), Money(report.expense, bold = true)))
            if (report.surplus > 0) add(listOf(Text("Tiền trả dư, hoàn tiền chưa gắn"), Money(report.surplus)))
            add(listOf(Text("Chênh lệch (đã trừ tiền gửi tiết kiệm)"), Money(report.net)))
            add(listOf(Text("Gửi tiết kiệm (không tính vào chi)"), Money(report.savingsIn)))
            add(listOf(Text("Rút tiết kiệm (không tính vào thu)"), Money(report.savingsOut)))
            add(listOf(Text("Kỳ trước (${report.previous.label})"), Money(report.previousExpense)))
            if (report.needsReview > 0) add(listOf(Text("${report.needsReview} giao dịch chưa xác nhận, chưa tính vào tổng")))
            add(emptyList())
            add(header("Mục chi", "Số tiền", "Tỷ lệ", "Số giao dịch", "Kỳ trước"))
            fun row(name: String, it: SpendItem) =
                listOf(Text(name), Money(it.amount), Percent(it.amount.toDouble() / report.expense), Money(it.txs.size.toLong()), Money(it.previous))
            report.shownItems.forEach { item ->
                add(row(item.name, item))
                item.parts.forEach { add(row("    ${it.name}", it)) }
            }
        }
        val byTime = listOf(header("Thời gian", "Thu", "Chi")) + report.buckets.map { listOf(Text(it.title), Money(it.income), Money(it.expense)) }
        val details = listOf(header("Thời gian", "Loại", "Mục", "Nội dung", "Ngân hàng", "Số tiền", "Tính vào chi", "Ghi chú")) + report.txs.map { t ->
            listOf(
                Time(Instant.ofEpochMilli(t.occurredAt).atZone(zone).toLocalDateTime()),
                Text(t.typeLabel()),
                Text(itemOf[t.id].orEmpty()),
                Text(t.content),
                Text(t.bank.label),
                Money(t.amount),
                Money(BudgetCalculator.spentOf(t)),
                Text(if (t.needsReview) "Chưa xác nhận" else ""),
            )
        }
        return listOfNotNull(
            plan?.let { planSheet(it, report) },
            Xlsx.Sheet("Chi theo mục", listOf(34, 16, 10, 14, 16), summary),
            Xlsx.Sheet("Theo thời gian", listOf(18, 16, 16), byTime, frozen = 1),
            if (report.bank == null) bankSheet(report) else null,
            Xlsx.Sheet("Giao dịch", listOf(18, 15, 20, 44, 14, 14, 14, 16), details, frozen = 1),
        )
    }

    private fun planSheet(plan: MonthPlan, report: PeriodReport): Xlsx.Sheet {
        fun percent(amount: Long): Cell? = plan.percentOfIncome(amount)?.let { Percent(it) }
        val rows = buildList<List<Cell?>> {
            add(listOf(report.period.label, "Tỷ lệ", "Được chia", "Đã dùng", "Sắp đóng, để dành", "Còn lại").map { Text(it, bold = true) })
            add(listOf(Text("Tiền lương đem chia", bold = true), percent(plan.income), Money(plan.income, bold = true)))
            if (plan.otherIncome > 0) add(listOf(Text("Thưởng, thu khác (để riêng)"), null, Money(plan.otherIncome)))
            plan.lines.forEach {
                add(listOf(Text(it.group.name), percent(it.planned), Money(it.planned), Money(it.used), Money(it.due), Money(it.remaining)))
            }
            if (plan.otherBills > 0) {
                add(listOf(Text("Định kỳ khác"), percent(plan.otherBills), Money(plan.otherBills), Money(plan.otherBillsPaid), Money(plan.otherBillsDue), Money(0)))
            }
            if (plan.unassigned > 0) add(listOf(Text("Chưa xếp vào khoản nào"), null, null, Money(plan.unassigned)))
            add(emptyList())
            add(listOf(Text("Chi phí cố định"), percent(plan.fixedCost), Money(plan.fixedCost)))
            (plan.fixedFromExtra + plan.fromExtra).takeIf { it > 0 }?.let { add(listOf(Text("Trả bằng thưởng, thu khác"), null, Money(it))) }
            if (plan.returned != 0L) add(listOf(Text("Tiền trả lại, khác tháng hoặc trả dư"), null, Money(plan.returned)))
            add(listOf(Text("Số dư còn lại", bold = true), percent(plan.left), Money(plan.left, bold = true)))
        }
        return Xlsx.Sheet("Kế hoạch tháng", listOf(26, 10, 16, 16, 16, 16), rows, frozen = 1)
    }

    private fun bankSheet(report: PeriodReport) = Xlsx.Sheet(
        "Theo ngân hàng", listOf(16, 16, 16, 18, 18, 16, 16, 16, 16),
        listOf(
            listOf("Ngân hàng", "Thu", "Chi", "Nhận nội bộ", "Chuyển nội bộ", "Gửi tiết kiệm", "Rút tiết kiệm", "Được trả lại", "Biến động").map { Text(it, bold = true) },
        ) + report.banks.map {
            listOf(
                Text(it.bank.label), Money(it.income), Money(it.expense), Money(it.transferIn), Money(it.transferOut),
                Money(it.savingsIn), Money(it.savingsOut), Money(it.repaid), Money(it.net, bold = true),
            )
        },
        frozen = 1,
    )
}
