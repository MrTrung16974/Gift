package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Csv {
    private val FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    fun export(txs: List<TransactionEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, zone: ZoneId): String {
        val names = categories.associate { it.id to it.name }
        val billNames = bills.associate { it.id to it.name }
        val header = listOf("Mã", "Thời gian", "Ngân hàng", "Loại", "Chiều", "Số tiền", "Phí", "Số dư", "Danh mục", "Nội dung", "Mã liên kết", "Cần xem lại", "Khoản hàng tháng", "Đóng cho tháng", "Đã được trả lại", "Trả cho mã")
        val rows = txs.sortedBy { it.occurredAt }.map { t ->
            listOf(
                t.id.toString(),
                FORMAT.format(Instant.ofEpochMilli(t.occurredAt).atZone(zone)),
                t.bank.label,
                t.typeLabel(),
                if (t.direction == Direction.IN) "Vào" else "Ra",
                t.amount.toString(), t.feeAmount.toString(), t.balance?.toString().orEmpty(),
                if (Parts.isSplit(t)) Parts.of(t).joinToString("; ") { "${names[it.categoryId] ?: "Chưa phân loại"}: ${it.amount}" }
                else t.categoryId?.let(names::get).orEmpty(),
                t.content,
                t.linkedTransactionId?.toString().orEmpty(), if (t.needsReview) "Có" else "",
                if (MonthlyBills.isPayment(t)) t.billId?.let(billNames::get).orEmpty() else "",
                if (MonthlyBills.isPayment(t)) t.billMonth?.let { monthOf(it).toString() }.orEmpty() else "",
                if (t.reimbursed > 0) t.reimbursed.toString() else "", Splits.pieces(t).mapNotNull { it.repaysId }.joinToString(" "),
            )
        }
        // BOM để Excel nhận đúng UTF-8.
        return "\uFEFF" + (listOf(header) + rows).joinToString("\r\n") { it.joinToString(",", transform = ::cell) } + "\r\n"
    }

    /** Nội dung chuyển khoản do người khác gõ, nên phải chặn ô bắt đầu bằng ký tự công thức. */
    fun cell(value: String): String {
        val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
        return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
