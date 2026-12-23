package vn.personal.sochitieu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.BillState
import vn.personal.sochitieu.domain.BillStatus
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun BillsScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val bills by observe { it.observeBills() }
    val txs by observe { it.observeTransactions() }
    val categories by observe { it.observeCategories() }
    val today = LocalDate.now()
    val current = YearMonth.from(today).toIndex()
    var month by rememberSaveable { mutableIntStateOf(current) }
    var editing by remember { mutableStateOf<MonthlyBillEntity?>(null) }
    var paying by remember { mutableStateOf<BillStatus?>(null) }
    val list = remember(bills, txs, month, today) { MonthlyBills.statuses(bills, month, txs, today) }
    val open = list.filter { it.isOpen }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ month-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tháng trước") }
            Text("Tháng ${monthText(month)}", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            IconButton({ month++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau") }
        }
        if (list.isEmpty()) {
            Hint(
                if (bills.isEmpty()) "Thêm các khoản phải đóng đều đặn như tiền nhà, điện, internet, học phí, trả góp. App sẽ nhận ra lần đóng qua từ khóa và nhắc khi gần đến hạn."
                else "Không có khoản nào phải đóng trong tháng này.",
                Modifier.padding(vertical = 24.dp),
            )
        } else {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Hint("Còn phải đóng")
                    Text(formatVnd(open.sumOf { it.bill.expectedAmount }), style = MaterialTheme.typography.headlineSmall)
                }
                Column(Modifier.weight(1f)) {
                    Hint("Đã đóng")
                    Text(formatVnd(list.sumOf { it.paid }), style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
        list.forEach { s ->
            Column(Modifier.padding(top = 16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(s.bill.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text(if (s.state == BillState.PAID) formatVnd(s.paid) else "~${formatVnd(s.bill.expectedAmount)}")
                }
                val dueText = MonthlyBills.dueText(s.due, today)
                when (s.state) {
                    BillState.PAID -> Hint("✓ Đã đóng" + if (s.paid != s.bill.expectedAmount) ", dự kiến ${formatVnd(s.bill.expectedAmount)}" else "")
                    BillState.REVIEW -> Hint("Đã thấy khoản khớp, cần xác nhận ở mục Giao dịch")
                    BillState.OVERDUE -> Text("⚠ Chưa đóng, $dueText", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    BillState.DUE_SOON -> Text("Chưa đóng, $dueText", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    BillState.UPCOMING -> Hint("Chưa đóng, $dueText")
                }
                Row {
                    if (s.isOpen) TextButton({ paying = s }) { Text("Ghi đã đóng") }
                    TextButton({ editing = s.bill }) { Text("Sửa") }
                }
                HorizontalDivider()
            }
        }
        Button({ editing = MonthlyBillEntity(name = "", expectedAmount = 0, dueDay = 0, startMonth = current) }, Modifier.padding(top = 24.dp)) {
            Text("Thêm khoản hàng tháng")
        }
    }
    editing?.let { b ->
        BillDialog(b, month, categories, { editing = null }, onDelete = { editing = null; scope.launch { c.ledger.deleteBill(b) } }) {
            editing = null
            scope.launch { c.ledger.saveBill(it) }
        }
    }
    paying?.let { s ->
        PayDialog(s, { paying = null }) { amount ->
            paying = null
            scope.launch { c.ledger.payBillManually(s.bill, s.month, amount) }
        }
    }
}

@Composable
private fun PayDialog(status: BillStatus, onClose: () -> Unit, onPay: (Long) -> Unit) {
    var amount by remember { mutableStateOf(status.bill.expectedAmount.toString()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("${status.bill.name}, tháng ${monthText(status.month)}") },
        confirmButton = { TextButton({ onPay(amount.toLong()) }, enabled = (amount.toLongOrNull() ?: 0) > 0) { Text("Lưu") } },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint("Dùng khi trả tiền mặt hoặc không có thông báo. Nếu giao dịch đã có trong danh sách, hãy mở giao dịch đó và chọn khoản này, để không bị tính hai lần.")
                MoneyField("Số đã đóng", amount) { amount = it }
            }
        },
    )
}

@Composable
private fun MoneyField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(digitsOnly(it)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
    supportingText = { Text(value.toLongOrNull()?.let(::formatVnd).orEmpty()) },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
)

@Composable
private fun BillDialog(
    initial: MonthlyBillEntity, viewedMonth: Int, categories: List<CategoryEntity>,
    onClose: () -> Unit, onDelete: () -> Unit, onSave: (MonthlyBillEntity) -> Unit,
) {
    val isNew = initial.id == 0L
    var bill by remember { mutableStateOf(initial) }
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Xóa ${initial.name}?") },
            text = { Text("Các lần đã đóng vẫn còn trong danh sách giao dịch nhưng không còn được tính là khoản hàng tháng. Nếu chỉ không phải đóng nữa, hãy chọn ngừng để giữ lịch sử.") },
            confirmButton = { TextButton(onDelete) { Text("Xóa") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Hủy") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (isNew) "Thêm khoản hàng tháng" else "Sửa khoản hàng tháng") },
        confirmButton = {
            TextButton(
                { onSave(bill.copy(name = bill.name.trim(), keywords = bill.keywords.trim())) },
                enabled = bill.name.isNotBlank() && bill.expectedAmount > 0 && bill.dueDay in 1..31,
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(bill.name, { bill = bill.copy(name = it) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Tên, ví dụ Tiền nhà") })
                MoneyField("Số tiền dự kiến", if (bill.expectedAmount == 0L) "" else bill.expectedAmount.toString()) {
                    bill = bill.copy(expectedAmount = it.toLongOrNull() ?: 0)
                }
                OutlinedTextField(
                    if (bill.dueDay == 0) "" else bill.dueDay.toString(), { bill = bill.copy(dueDay = digitsOnly(it).take(2).toIntOrNull() ?: 0) },
                    Modifier.fillMaxWidth(), singleLine = true, label = { Text("Hạn đóng, ngày trong tháng") }, isError = bill.dueDay > 31,
                    supportingText = { Text("Từ 1 đến 31. Tháng ngắn hơn thì lấy ngày cuối tháng.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    bill.keywords, { bill = bill.copy(keywords = it) }, Modifier.fillMaxWidth(), label = { Text("Từ khóa trong nội dung") },
                    supportingText = { Text("Cách nhau bằng dấu phẩy, ví dụ: tien nha, thue phong. Để trống thì bạn tự gắn từng giao dịch.") },
                )
                Hint("Danh mục")
                Choices<CategoryEntity?>(listOf(null) + categories, categories.find { it.id == bill.categoryId }, { it?.name ?: "Tự động" }) {
                    bill = bill.copy(categoryId = it?.id)
                }
                if (isNew) {
                    Hint("Bắt đầu tính từ")
                    Choices(listOf(initial.startMonth, initial.startMonth + 1), bill.startMonth, { "Tháng ${monthText(it)}" }) { bill = bill.copy(startMonth = it) }
                } else {
                    val end = bill.endMonth
                    if (end == null) {
                        TextButton({ bill = bill.copy(endMonth = maxOf(viewedMonth, bill.startMonth)) }) { Text("Ngừng sau tháng ${monthText(viewedMonth)}") }
                    } else {
                        Hint("Tháng cuối phải đóng: ${monthText(end)}")
                        TextButton({ bill = bill.copy(endMonth = null) }) { Text("Tiếp tục đóng") }
                    }
                    TextButton({ confirmDelete = true }) { Text("Xóa khoản này") }
                }
            }
        },
    )
}
