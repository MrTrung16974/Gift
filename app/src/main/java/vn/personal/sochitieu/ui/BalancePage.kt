package vn.personal.sochitieu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.BalanceCheckEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.BalanceGap
import vn.personal.sochitieu.domain.BalanceReconciler
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.formatVnd

/** So số dư thật với số dư tính từ các giao dịch đã ghi, để tìm khoản bị sót. */
@Composable
fun BalancePage() {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val checks by observe { it.observeBalanceChecks() }
    val txs by observe { it.observeTransactions() }
    var checking by remember { mutableStateOf<Bank?>(null) }

    GlassCard {
        Hint(
            "Lần đầu, nhập số dư hiện tại để làm mốc. Những lần sau, app so số dư bạn nhập với số tính từ các giao dịch đã ghi " +
                "và cho biết còn sót bao nhiêu. Nếu có nhiều tài khoản ở một ngân hàng, hãy nhập tổng số dư.",
        )
    }
    Bank.entries.forEach { bank ->
        val last = checks.firstOrNull { it.bank == bank }
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(bankName(bank), style = MaterialTheme.typography.titleMedium)
                if (last == null) {
                    Hint("Chưa có mốc số dư")
                } else {
                    Hint("Theo sổ")
                    AmountText(BalanceReconciler.expected(last, txs), style = MaterialTheme.typography.titleLarge)
                    Hint("Đối chiếu gần nhất: ${dateTimeText(last.checkedAt)}")
                }
                Button({ checking = bank }) { Text(if (last == null) "Nhập số dư ban đầu" else "Đối chiếu") }
                if (last != null) TextButton({ scope.launch { c.ledger.forgetBalance(bank) } }) { Text("Bỏ theo dõi số dư") }
            }
        }
    }
    checking?.let { bank -> CheckDialog(bank, checks.firstOrNull { it.bank == bank }, txs) { checking = null } }
}

private fun bankName(bank: Bank) = if (bank == Bank.OTHER) "Tiền mặt / Khác" else bank.label

@Composable
private fun CheckDialog(bank: Bank, last: BalanceCheckEntity?, txs: List<TransactionEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var digits by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<BalanceGap?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun finish(message: String, action: suspend () -> Boolean) {
        busy = true
        scope.launch {
            val ok = action()
            busy = false
            if (ok) onClose() else result = null
            context.toast(if (ok) message else "Vừa có giao dịch mới. Hãy đối chiếu lại.")
        }
    }

    val gap = result
    if (gap == null) {
        AlertDialog(
            onDismissRequest = onClose,
            title = { Text("Số dư ${bankName(bank)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint("Mở app ngân hàng và nhập đúng số dư đang hiện.")
                    MoneyInputField("Số dư hiện tại", digits, { digits = it }, presets = emptyList(), showZeroZeroZero = false)
                }
            },
            confirmButton = {
                TextButton(enabled = digits.isNotEmpty() && !busy, onClick = {
                    val actual = digits.toLong()
                    val found = last?.let { BalanceGap(BalanceReconciler.expected(it, txs), actual) }
                    when {
                        found == null -> finish("Đã lưu mốc số dư.") { c.ledger.setBalance(bank, actual); true }
                        found.difference == 0L -> finish("Khớp, không sót giao dịch nào.") { c.ledger.setBalance(bank, actual); true }
                        else -> result = found
                    }
                }) { Text(if (last == null) "Lưu mốc" else "So sánh") }
            },
            dismissButton = { TextButton(onClose) { Text("Hủy") } },
        )
        return
    }

    val spent = gap.difference < 0
    val amount = formatVnd(kotlin.math.abs(gap.difference))
    val transfers = last?.let { BalanceReconciler.transferCandidates(it, gap, txs) }.orEmpty()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (spent) "Còn $amount chi chưa ghi" else "Còn $amount thu chưa ghi") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint("Theo sổ ${formatVnd(gap.expected)}, thực tế ${formatVnd(gap.actual)}. Đây có thể là tổng của nhiều khoản.")
                transfers.forEach { t ->
                    Button({ finish("Đã ghi là chuyển nội bộ.") { c.ledger.recordGap(bank, gap, t.id) } }, enabled = !busy) {
                        Text(
                            if (spent) "Là tiền chuyển sang ${t.bank.label} lúc ${dateTimeText(t.occurredAt)}"
                            else "Là tiền chuyển từ ${t.bank.label} lúc ${dateTimeText(t.occurredAt)}",
                        )
                    }
                }
                OutlinedButton({ finish("Đã ghi phần chênh lệch.") { c.ledger.recordGap(bank, gap) } }, enabled = !busy) {
                    Text(if (spent) "Ghi là \"Chi chưa rõ\"" else "Ghi là \"Thu chưa rõ\"")
                }
                Hint("Nếu sau này nhớ ra, hãy sửa khoản đó thay vì thêm khoản mới, để không bị tính hai lần.")
                TextButton({ finish("Đã lưu mốc mới.") { c.ledger.setBalance(bank, gap.actual); true } }, enabled = !busy) {
                    Text("Bỏ qua phần lệch, lấy số này làm mốc")
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Để tôi tự thêm giao dịch") } },
    )
}
