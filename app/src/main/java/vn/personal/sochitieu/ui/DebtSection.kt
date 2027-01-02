package vn.personal.sochitieu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.SplitMessage
import vn.personal.sochitieu.domain.Splits
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.foldVietnamese
import vn.personal.sochitieu.domain.formatVnd
import java.time.ZoneId

/** Ai còn nợ bao nhiêu, gom mọi bữa theo tên. @param waiting tổng đang chờ, gồm cả người chưa đặt tên. */
@Composable
internal fun DebtsCard(all: List<TransactionEntity>, waiting: Long, onOpen: (Long) -> Unit) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val debts = remember(all) { Splits.debts(all) }
    var open by remember { mutableStateOf<String?>(null) }
    val rest = waiting - debts.sumOf { it.total }

    // Trả hết thì người đó rời danh sách và bảng tự đóng.
    debts.find { it.name.foldVietnamese() == open }?.let { debt -> DebtSheet(debt, all, { open = null }) { open = null; onOpen(it) } }

    GlassCard {
        Text("Ai đang nợ bạn", style = MaterialTheme.typography.titleSmall)
        if (debts.isEmpty()) {
            Hint("Mở một khoản bên dưới và đặt tên từng người để biết ai còn nợ bao nhiêu.", Modifier.padding(top = 4.dp))
            return@GlassCard
        }
        debts.forEachIndexed { i, debt ->
            if (i > 0) HorizontalDivider(color = palette.subtleDivider)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { open = debt.name.foldVietnamese() }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersonAvatar(initialOf(debt.name, i + 1), size = 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(debt.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint(if (debt.meals.size > 1) "${debt.meals.size} bữa" else debt.meals.single().tx.content, maxLines = 1)
                }
                AmountText(debt.total, style = MaterialTheme.typography.titleSmall, color = palette.warning, fontWeight = FontWeight.Bold)
            }
        }
        if (rest > 0) Hint("Còn ${displayVnd(rest, hidden)} của người chưa đặt tên.", Modifier.padding(top = 4.dp))
        if (rest < 0) Hint("Đã nhận ${displayVnd(-rest, hidden)} chưa rõ của ai. Mở bữa đó rồi chạm \"Của ai?\" để chọn.", Modifier.padding(top = 4.dp))
    }
}

/** Các bữa một người còn nợ, và ghi nhận khi người đó trả một lần cho tất cả. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtSheet(debt: Splits.Debt, all: List<TransactionEntity>, onClose: () -> Unit, onOpen: (Long) -> Unit) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var messaging by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var cash by remember { mutableStateOf(false) }

    if (messaging) MessageSheet("Nhắn ${debt.name}", { SplitMessage.debt(debt, it, ZoneId.systemDefault()) }) { messaging = false }
    if (picking) {
        val options = remember(debt, all) { Splits.repaymentsFor(debt.meals.first().tx, all).sortedByDescending { it.amount == debt.total }.take(30) }
        PickDialog(
            title = "${debt.name} đã chuyển khoản nào?",
            options = options,
            empty = "Chưa có khoản tiền vào nào từ bữa đầu tiên. Khi có người chuyển, app sẽ hỏi bạn.",
            onClose = { picking = false },
        ) {
            c.scope.launch { c.ledger.settleDebt(debt.name, it.id) }
            picking = false
        }
    }
    if (cash) AlertDialog(
        onDismissRequest = { cash = false },
        shape = RoundedCornerShape(24.dp),
        title = { Text("${debt.name} đã trả ${formatVnd(debt.total)}?") },
        text = { Text("Ghi một khoản tiền mặt trả cho ${debt.meals.size} bữa.") },
        confirmButton = {
            Button({ c.scope.launch { c.ledger.settleDebtInCash(debt.name) }; cash = false }, shape = RoundedCornerShape(12.dp)) { Text("Đã trả hết") }
        },
        dismissButton = { TextButton({ cash = false }) { Text("Hủy") } },
    )

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(initialOf(debt.name, 1), size = 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(debt.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint("Còn nợ ${debt.meals.size} bữa")
                }
                AmountText(debt.total, style = MaterialTheme.typography.titleLarge, color = palette.warning, fontWeight = FontWeight.Bold, respectPrivacy = false)
            }
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = 10.dp).verticalScroll(rememberScrollState())) {
                debt.meals.forEachIndexed { i, meal ->
                    if (i > 0) HorizontalDivider(color = palette.subtleDivider)
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(meal.tx.id) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(meal.tx.content.ifBlank { "Không có nội dung" }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint("${dateTimeText(meal.tx.occurredAt)} · cả nhóm ${formatVnd(meal.tx.amount)}", maxLines = 1)
                        }
                        AmountText(meal.left, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, respectPrivacy = false)
                    }
                }
            }
            Button({ messaging = true }, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(AppIcons.Send, null, Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text("Nhắn ${debt.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ picking = true }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("Đã chuyển khoản", maxLines = 1) }
                OutlinedButton({ cash = true }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Text("Trả tiền mặt", maxLines = 1) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
