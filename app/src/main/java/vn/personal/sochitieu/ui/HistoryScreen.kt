package vn.personal.sochitieu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.service.BankNotificationListener
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.monthText
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private enum class Filter(val label: String) { ALL("Tất cả"), INCOME("Thu"), EXPENSE("Chi"), TRANSFER("Chuyển nội bộ"), REVIEW("Cần xem lại") }

@Composable
fun HistoryScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val txs by observe { it.observeTransactions() }
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }
    val rejected by observe { it.observeRejected() }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    val byId = remember(txs) { txs.associateBy { it.id } }
    val suggested = remember(txs, rejected) {
        val set = rejected.toSet()
        txs.filter { it.linkedTransactionId == null }.groupBy { it.amount }.values
            .flatMap { g -> g.filter { a -> g.any { TransferMatcher.isCandidate(a, it, set) } } }.map { it.id }.toSet()
    }
    val reviewCount = txs.count { it.needsReview }
    val shown = remember(txs, filter) {
        txs.filter {
            when (filter) {
                Filter.ALL -> it.type != TxType.TRANSFER || it.direction == Direction.OUT // Mỗi cặp hiện một dòng.
                Filter.INCOME -> it.type == TxType.INCOME
                Filter.EXPENSE -> it.type == TxType.EXPENSE
                Filter.TRANSFER -> it.type == TxType.TRANSFER && it.direction == Direction.OUT
                Filter.REVIEW -> it.needsReview
            }
        }.groupBy { it.occurredAt.toLocalDate(ZoneId.systemDefault()) }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp)) {
            item { ConnectionWarning() }
            item { RedactionHelp() }
            item { Choices(Filter.entries, filter, { if (it == Filter.REVIEW && reviewCount > 0) "${it.label} ($reviewCount)" else it.label }) { filter = it } }
            if (filter == Filter.REVIEW && reviewCount > 1) {
                item { TextButton({ scope.launch { c.ledger.confirmAll() } }) { Text("Xác nhận tất cả $reviewCount giao dịch") } }
            }
            if (shown.isEmpty()) {
                item {
                    Hint(
                        if (txs.isEmpty()) "Chưa có giao dịch. Khi app ngân hàng báo biến động số dư, giao dịch sẽ hiện ở đây." else "Không có giao dịch nào trong mục này.",
                        Modifier.padding(vertical = 32.dp),
                    )
                }
            }
            shown.forEach { (date, list) ->
                item(key = date.toString()) { SectionTitle(date.show()) }
                items(list, key = { it.id }) { tx ->
                    TransactionRow(tx, tx.linkedTransactionId?.let(byId::get), categories, bills, tx.id in suggested, { openId = tx.id }) {
                        scope.launch { c.ledger.confirm(tx.id) }
                    }
                    HorizontalDivider()
                }
            }
        }
        FloatingActionButton({ adding = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Icon(Icons.Default.Add, "Thêm giao dịch") }
    }
    openId?.let(byId::get)?.let { TransactionDialog(it, txs, categories, bills) { openId = null } }
    if (adding) AddDialog(categories) { adding = false }
}

@Composable
private fun ConnectionWarning() {
    val context = LocalContext.current
    val connected by BankNotificationListener.connected.collectAsStateWithLifecycle()
    // Sau khi mở app, hệ thống cần vài giây để nối lại service.
    var waited by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { delay(5_000); waited = true }
    if (connected || !waited) return
    Card(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Chưa đọc được thông báo", fontWeight = FontWeight.SemiBold)
            Hint(
                if (BankNotificationListener.hasAccess(context)) "Hệ thống đã ngắt kết nối. Hãy tắt rồi bật lại quyền đọc thông báo."
                else "Giao dịch mới sẽ không được ghi cho đến khi bạn cấp quyền đọc thông báo.",
            )
            TextButton({ context.open(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { Text("Mở cài đặt") }
        }
    }
}

@Composable
private fun TransactionRow(
    tx: TransactionEntity, other: TransactionEntity?, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, suggested: Boolean,
    onOpen: () -> Unit, onConfirm: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (tx.type == TxType.TRANSFER) routeText(tx, other) else tx.content.ifBlank { "Không có nội dung" },
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val bill = if (MonthlyBills.isPayment(tx)) bills.find { it.id == tx.billId }?.let { "${it.name} ${tx.billMonth?.let(::monthText).orEmpty()}" } else null
            val category = categories.find { it.id == tx.categoryId }?.name
            Hint(listOfNotNull(timeText(tx.occurredAt), tx.bank.label.takeIf { tx.type != TxType.TRANSFER }, category, bill).joinToString(" · "))
            val status = when {
                tx.transferState == TransferState.PENDING -> "Đang chờ khớp chuyển nội bộ"
                tx.transferState == TransferState.AUTO -> "Tự ghép là chuyển nội bộ"
                suggested -> "Có thể là chuyển nội bộ, chạm để chọn"
                else -> null
            }
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(signedAmount(tx), fontWeight = FontWeight.SemiBold)
            if (tx.feeAmount > 0) Hint("Phí ${formatVnd(tx.feeAmount)}")
            if (tx.needsReview) TextButton(onConfirm) { Text("Xác nhận") }
        }
    }
}

fun routeText(tx: TransactionEntity, other: TransactionEntity?): String {
    val (from, to) = if (tx.direction == Direction.OUT) tx to other else other to tx
    return "${from?.bank?.label ?: "?"} → ${to?.bank?.label ?: "?"}"
}

private fun signedAmount(tx: TransactionEntity) = when (tx.type) {
    TxType.INCOME -> "+${formatVnd(tx.amount)}"
    TxType.EXPENSE -> "-${formatVnd(tx.amount)}"
    TxType.TRANSFER -> formatVnd(tx.amount)
}

@Composable
private fun TransactionDialog(
    tx: TransactionEntity, all: List<TransactionEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, onClose: () -> Unit,
) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var merging by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val other = all.find { it.id == tx.linkedTransactionId }

    if (merging) {
        MergeDialog(tx, all, onClose = { merging = false }) { pick ->
            scope.launch {
                if (!c.ledger.linkManually(tx.id, pick.id)) context.toast("Không gộp được hai giao dịch này.")
                merging = false
            }
        }
        return
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Xóa giao dịch?") },
            text = { Text("Giao dịch ${signedAmount(tx)} và ảnh hóa đơn kèm theo sẽ bị xóa vĩnh viễn.") },
            confirmButton = { TextButton({ scope.launch { c.ledger.delete(tx.id); onClose() } }) { Text("Xóa") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Hủy") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text("Đóng") } },
        dismissButton = { TextButton({ confirmDelete = true }) { Text("Xóa") } },
        title = { Text(signedAmount(tx)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tx.content)
                Hint("${tx.bank.label} · ${dateTimeText(tx.occurredAt)}", Modifier.padding(top = 4.dp))
                tx.balance?.let { Hint("Số dư ${formatVnd(it)}") }
                if (tx.needsReview) TextButton({ scope.launch { c.ledger.confirm(tx.id) } }) { Text("Xác nhận đúng") }

                SectionTitle("Chuyển khoản nội bộ")
                if (tx.type == TxType.TRANSFER) {
                    Text(routeText(tx, other))
                    if (other != null) Hint("${dateTimeText(other.occurredAt)} · ${other.content}")
                    if (tx.feeAmount > 0) Hint("Phí ${formatVnd(tx.feeAmount)} được tính vào chi tiêu")
                    TextButton({ scope.launch { c.ledger.unlink(tx.id) } }) { Text("Tách, đây không phải chuyển nội bộ") }
                } else {
                    TextButton({ merging = true }) { Text("Gộp với giao dịch khác") }
                }
                if (tx.type == TxType.EXPENSE) {
                    SectionTitle("Danh mục")
                    Choices<CategoryEntity?>(listOf(null) + categories, categories.find { it.id == tx.categoryId }, { it?.name ?: "Chưa phân loại" }) {
                        scope.launch { c.ledger.setCategory(tx.id, it?.id) }
                    }
                    SectionTitle("Khoản hàng tháng")
                    if (bills.isEmpty()) {
                        Hint("Thêm khoản phải đóng ở mục Hàng tháng để gắn giao dịch này.")
                    } else {
                        val bill = bills.find { it.id == tx.billId }
                        Choices<MonthlyBillEntity?>(listOf(null) + bills, bill, { it?.name ?: "Không phải" }) {
                            scope.launch { c.ledger.setBill(tx.id, it) }
                        }
                        val month = tx.billMonth
                        if (bill != null && month != null) {
                            Hint("Đóng cho tháng ${monthText(month)}")
                            Row {
                                TextButton({ scope.launch { c.ledger.setBill(tx.id, bill, month - 1) } }) { Text("Tháng trước") }
                                TextButton({ scope.launch { c.ledger.setBill(tx.id, bill, month + 1) } }) { Text("Tháng sau") }
                            }
                        }
                    }
                }
                ReceiptSection(tx.id)
            }
        },
    )
}

@Composable
private fun MergeDialog(tx: TransactionEntity, all: List<TransactionEntity>, onClose: () -> Unit, onPick: (TransactionEntity) -> Unit) {
    val options = remember(tx, all) {
        all.filter {
            it.direction != tx.direction && it.linkedTransactionId == null && kotlin.math.abs(it.occurredAt - tx.occurredAt) <= 3 * 86_400_000L
        }.sortedBy { kotlin.math.abs(it.amount - tx.amount) }.take(30)
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClose) { Text("Hủy") } },
        title = { Text("Gộp ${signedAmount(tx)} với") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (options.isEmpty()) Hint("Không có giao dịch ngược chiều nào trong vòng 3 ngày.")
                options.forEach {
                    Column(Modifier.fillMaxWidth().clickable { onPick(it) }.padding(vertical = 10.dp)) {
                        Text("${signedAmount(it)} · ${it.bank.label}")
                        Hint("${dateTimeText(it.occurredAt)} · ${it.content}")
                    }
                    HorizontalDivider()
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddDialog(categories: List<CategoryEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    var amount by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var bank by rememberSaveable { mutableStateOf(Bank.OTHER) }
    var direction by rememberSaveable { mutableStateOf(Direction.OUT) }
    var categoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var at by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()

    if (pickingDate) {
        val state = rememberDatePickerState(at.toLocalDate(zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { pickingDate = false }, confirmButton = {
            TextButton({
                state.selectedDateMillis?.let {
                    val date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    at = date.atTime(LocalTime.now()).atZone(zone).toInstant().toEpochMilli()
                }
                pickingDate = false
            }) { Text("Chọn") }
        }) { DatePicker(state) }
        return
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Thêm giao dịch") },
        confirmButton = {
            TextButton(enabled = (amount.toLongOrNull() ?: 0) > 0, onClick = {
                scope.launch { c.ledger.addManual(bank, direction, amount.toLong(), at, content.trim(), categoryId); onClose() }
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choices(listOf(Direction.OUT, Direction.IN), direction, { if (it == Direction.OUT) "Chi" else "Thu" }) { direction = it }
                OutlinedTextField(
                    amount, { amount = digitsOnly(it) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Số tiền") },
                    supportingText = { Text(amount.toLongOrNull()?.let(::formatVnd).orEmpty()) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(content, { content = it }, Modifier.fillMaxWidth(), label = { Text("Nội dung") })
                TextButton({ pickingDate = true }) { Text("Ngày: ${at.toLocalDate(zone).show()}") }
                Hint("Nguồn tiền")
                Choices(Bank.entries, bank, { if (it == Bank.OTHER) "Tiền mặt/khác" else it.label }) { bank = it }
                if (direction == Direction.OUT) {
                    Hint("Danh mục")
                    Choices<CategoryEntity?>(listOf(null) + categories, categories.find { it.id == categoryId }, { it?.name ?: "Tự động" }) { categoryId = it?.id }
                }
            }
        },
    )
}
