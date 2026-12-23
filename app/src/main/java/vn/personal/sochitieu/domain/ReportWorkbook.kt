package vn.personal.sochitieu.domain

import vn.personal.sochitieu.domain.Xlsx.Cell
import vn.personal.sochitieu.domain.Xlsx.Money
import vn.personal.sochitieu.domain.Xlsx.Percent
import vn.personal.sochitieu.domain.Xlsx.Text
import vn.personal.sochitieu.domain.Xlsx.Time
import java.time.Instant
import java.time.ZoneId

/** Báo cáo một kỳ thành ba trang tính: chi theo mục, theo thời gian, và từng giao dịch. */
object ReportWorkbook {
    fun sheets(report: PeriodReport, zone: ZoneId): List<Xlsx.Sheet> {
        fun header(vararg names: String): List<Cell> = names.map { Text(it, bold = true) }
        val itemOf = report.items.flatMap { item -> item.txs.map { it.id to item.name } }.toMap()

        val summary = buildList<List<Cell?>> {
            add(listOf(Text("Báo cáo chi tiêu · ${report.period.label}", bold = true)))
            add(emptyList())
            add(listOf(Text("Tổng thu"), Money(report.income)))
            add(listOf(Text("Tổng chi"), Money(report.expense, bold = true)))
            add(listOf(Text("Chênh lệch"), Money(report.net)))
            add(listOf(Text("Gửi tiết kiệm (không tính vào chi)"), Money(report.savingsIn)))
            add(listOf(Text("Rút tiết kiệm (không tính vào thu)"), Money(report.savingsOut)))
            add(listOf(Text("Kỳ trước (${report.previous.label})"), Money(report.previousExpense)))
            if (report.needsReview > 0) add(listOf(Text("${report.needsReview} giao dịch chưa xác nhận, chưa tính vào tổng")))
            add(emptyList())
            add(header("Mục chi", "Số tiền", "Tỷ lệ", "Số giao dịch", "Kỳ trước"))
            report.items.forEach {
                add(listOf(Text(it.name), Money(it.amount), Percent(it.amount.toDouble() / report.expense), Money(it.txs.size.toLong()), Money(it.previous)))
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
        return listOf(
            Xlsx.Sheet("Chi theo mục", listOf(34, 16, 10, 14, 16), summary),
            Xlsx.Sheet("Theo thời gian", listOf(18, 16, 16), byTime, frozen = 1),
            Xlsx.Sheet("Giao dịch", listOf(18, 15, 20, 44, 14, 14, 14, 16), details, frozen = 1),
        )
    }
}
