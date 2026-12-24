package vn.personal.sochitieu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.PlanIncome
import vn.personal.sochitieu.domain.Refunds
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.Splits
import vn.personal.sochitieu.domain.TimeRange
import vn.personal.sochitieu.domain.formatVnd

private const val MAX_CHIP = 12
private const val CUSTOM = -1

/** Trong chi tiết khoản chi: mình trả trước, chia cho mấy người, ai đã trả lại. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitCard(tx: TransactionEntity, all: List<TransactionEntity>) = GlassCard {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    var editingOwed by remember { mutableStateOf(false) }
    var takingCash by remember { mutableStateOf(false) }
    var typingPeople by remember { mutableStateOf(false) }
    val received = remember(tx, all) { all.filter { it.repaysId == tx.id } }
    val share = Splits.share(tx.amount, tx.people)
    val left = Splits.remaining(tx)

    if (picking) {
        val options = remember(tx, all) { Splits.repaymentsFor(tx, all).take(30) }
        PickDialog("Tiền nào là trả cho khoản này?", options, "Chưa có khoản tiền vào nào từ hôm đó. Khi có người chuyển, app sẽ hỏi bạn.", { picking = false }) {
            c.scope.launch { c.ledger.setRepays(it.id, tx.id) }
            picking = false
        }
    }
    if (typingPeople) PeopleDialog(tx.amount, tx.people, { typingPeople = false }) {
        c.scope.launch { c.ledger.setSplit(tx.id, it) }
        typingPeople = false
    }
    if (editingOwed) AmountDialog("Tổng tiền mọi người trả lại", tx.owed, tx.amount, { editingOwed = false }) {
        c.scope.launch { c.ledger.setOwed(tx.id, it) }
        editingOwed = false
    }
    if (takingCash) AmountDialog("Nhận tiền mặt", if (share > 0) minOf(share, left) else left, null, { takingCash = false }) {
        c.scope.launch { c.ledger.receiveCash(tx.id, it) }
        takingCash = false
    }

    Text("Chia tiền với người khác", style = MaterialTheme.typography.titleSmall)
    Hint("Bạn trả trước cho cả nhóm? Chọn số người, tính cả bạn.")
    val custom = tx.people > MAX_CHIP
    Choices(
        listOf(0) + (2..MAX_CHIP) + CUSTOM, if (custom) CUSTOM else tx.people,
        { if (it == 0) "Không chia" else if (it != CUSTOM) "$it người" else if (custom) "${tx.people} người · sửa" else "Số khác…" },
        Modifier.padding(top = 8.dp),
    ) { if (it == CUSTOM) typingPeople = true else c.scope.launch { c.ledger.setSplit(tx.id, it) } }
    if (tx.owed > 0 || received.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        if (tx.people > 1 && tx.owed == Splits.owed(tx.amount, tx.people)) Text("Mỗi người trả bạn ${formatVnd(share)}", fontWeight = FontWeight.SemiBold)
        if (tx.owed > 0) MoneyLine("Mọi người trả lại", tx.owed)
        MoneyLine("Đã nhận", tx.reimbursed)
        if (left > 0) MoneyLine("Còn chờ", left)
        MoneyLine("Tính vào chi của bạn lúc này", (tx.amount - tx.reimbursed).coerceAtLeast(0), bold = true)
        received.forEach { r ->
            HorizontalDivider(Modifier.padding(top = 6.dp), color = palette.subtleDivider)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("+${formatVnd(r.amount)}", color = palette.income, fontWeight = FontWeight.SemiBold)
                    Hint("${dateTimeText(r.occurredAt)} · ${r.content}", maxLines = 2)
                }
                TextButton({ c.scope.launch { c.ledger.setRepays(r.id, null) } }) { Text("Gỡ ra") }
            }
        }
        FlowRow(Modifier.padding(top = 4.dp)) {
            if (left > 0) {
                TextButton({ picking = true }) { Text("Chọn tiền đã nhận") }
                TextButton({ takingCash = true }) { Text("Nhận tiền mặt") }
            }
            TextButton({ editingOwed = true }) { Text("Sửa số cần nhận") }
            if (left > 0) TextButton({ c.scope.launch { c.ledger.setOwed(tx.id, tx.reimbursed) } }) { Text("Thôi, không chờ nữa") }
        }
    }
}

/** Trong chi tiết khoản thu: là tiền người khác trả lại, hay là thu nhập có đem chia không. */
@Composable
fun IncomeCard(tx: TransactionEntity, all: List<TransactionEntity>) = GlassCard {
    val c = rememberContainer()
    var picking by remember { mutableStateOf(false) }
    val refund = Refunds.isRefund(tx.content)
    val expense = remember(tx, all) { all.find { it.id == tx.repaysId } }
    if (picking) {
        val options = remember(tx, all) { (Splits.waitingFor(tx, all) + if (refund) Refunds.candidates(tx, all).take(20) else emptyList()).distinctBy { it.id } }
        PickDialog("Trả lại cho khoản nào?", options, "Chưa có khoản chi nào đang chờ trả lại. Mở khoản chi đó, chọn số người chia trước.", { picking = false }, { Splits.remaining(it) }) {
            c.scope.launch { c.ledger.setRepays(tx.id, it.id) }
            picking = false
        }
    }
    if (tx.repaysId != null) {
        Text(if (refund) "Tiền hoàn lại" else "Người khác trả lại bạn", style = MaterialTheme.typography.titleSmall)
        if (expense != null) Hint("Cho khoản ${formatVnd(expense.amount)} · ${dateTimeText(expense.occurredAt)} · ${expense.content}")
        Hint("Tiền này bù vào khoản chi, không tính là thu nhập.")
        TextButton({ c.scope.launch { c.ledger.setRepays(tx.id, null) } }) { Text("Gỡ ra, đây là thu nhập") }
    } else if (Refunds.isLoose(tx)) {
        Text("Tiền hoàn lại", style = MaterialTheme.typography.titleSmall)
        Hint("Không tính là thu nhập. Chọn khoản đã bị trừ để khoản đó cũng không tính là chi.")
        TextButton({ picking = true }) { Text("Chọn khoản đã bị trừ") }
        TextButton({ c.scope.launch { c.ledger.setInPlan(tx.id, false) } }) { Text("Không phải, đây là thu nhập") }
    } else {
        val counted = remember(tx, all) { PlanIncome(all).counts(tx) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Đem chia theo kế hoạch tháng", style = MaterialTheme.typography.titleSmall)
                Hint("Bật cho tiền lương. Tắt cho thưởng: vẫn là tiền thu, nhưng để riêng.")
            }
            Switch(counted, { c.scope.launch { c.ledger.setInPlan(tx.id, it) } })
        }
        TextButton({ picking = true }) { Text("Đây là tiền người khác trả lại") }
    }
}

/** Chọn khoản thu nào trong tháng được đem chia. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanIncomeSheet(all: List<TransactionEntity>, range: TimeRange, onClose: () -> Unit) {
    val c = rememberContainer()
    val rule = remember(all) { PlanIncome(all) }
    val rows = remember(all, range) { all.filter { it.occurredAt in range && ReportBuilder.incomeOf(it) > 0 }.sortedByDescending { it.amount } }
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Khoản thu nào đem chia?", style = MaterialTheme.typography.headlineSmall)
            Hint("Bật cho tiền lương. Khoản tắt vẫn nằm trong tổng thu nhưng không đem chia. App nhớ lựa chọn cho các tháng sau.")
            GlassCard {
                rows.forEachIndexed { i, tx ->
                    if (i > 0) HorizontalDivider(color = LocalPalette.current.subtleDivider)
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            AmountText(tx.amount, prefix = "+", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Hint("${dateTimeText(tx.occurredAt)} · ${tx.bank.label} · ${tx.content}", maxLines = 2)
                        }
                        Switch(rule.counts(tx), { c.scope.launch { c.ledger.setInPlan(tx.id, it) } })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MoneyLine(label: String, amount: Long, bold: Boolean = false) = Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
    Text(formatVnd(amount), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), fontWeight = weight)
}

@Composable
private fun AmountDialog(title: String, initial: Long, max: Long?, onClose: () -> Unit, onSave: (Long) -> Unit) {
    var digits by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val amount = digits.toLongOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title) },
        text = { MoneyInputField("Số tiền", digits, { digits = it }, presets = emptyList()) },
        confirmButton = { TextButton({ onSave(amount) }, enabled = amount > 0 && (max == null || amount <= max)) { Text("Lưu") } },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}

@Composable
private fun PeopleDialog(amount: Long, initial: Int, onClose: () -> Unit, onSave: (Int) -> Unit) {
    var digits by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val people = digits.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Chia cho mấy người?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    digits, { digits = digitsOnly(it).take(3) }, Modifier.fillMaxWidth(), label = { Text("Số người, tính cả bạn") }, singleLine = true,
                    shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Hint(if (people >= 2) "Mỗi người trả bạn ${formatVnd(Splits.share(amount, people))}" else "Nhập từ 2 người trở lên.")
            }
        },
        confirmButton = { TextButton({ onSave(people) }, enabled = people >= 2) { Text("Chia") } },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}

/** @param waiting số còn chờ của mỗi khoản, nếu cần hiện. */
@Composable
private fun PickDialog(
    title: String, options: List<TransactionEntity>, empty: String, onClose: () -> Unit,
    waiting: ((TransactionEntity) -> Long)? = null, onPick: (TransactionEntity) -> Unit,
) = AlertDialog(
    onDismissRequest = onClose,
    shape = RoundedCornerShape(24.dp),
    confirmButton = { TextButton(onClose) { Text("Đóng") } },
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (options.isEmpty()) Hint(empty)
            options.forEach { item ->
                Column(Modifier.fillMaxWidth().clickable { onPick(item) }.padding(vertical = 10.dp)) {
                    Text(if (waiting != null) "${formatVnd(item.amount)}${if (waiting(item) > 0) " · còn chờ ${formatVnd(waiting(item))}" else ""}" else "+${formatVnd(item.amount)} · ${item.bank.label}", fontWeight = FontWeight.SemiBold)
                    Hint("${dateTimeText(item.occurredAt)} · ${item.content}", maxLines = 2)
                }
                HorizontalDivider(color = LocalPalette.current.subtleDivider)
            }
        }
    },
)
