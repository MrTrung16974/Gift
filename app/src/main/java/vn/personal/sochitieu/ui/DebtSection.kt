package vn.personal.sochitieu.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(
                icon = AppIcons.UserCard,
                tint = if (debts.isNotEmpty()) palette.warning else MaterialTheme.colorScheme.primary,
                size = 38.dp,
                iconSize = 18.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("Ai đang nợ bạn", style = MaterialTheme.typography.titleSmall)
                Hint(
                    if (debts.isEmpty()) "Gom mọi bữa chưa trả theo tên từng người"
                    else "Chạm từng người để xem các bữa, nhắn nhắc hoặc ghi trả gộp",
                )
            }
            if (debts.isNotEmpty()) {
                StatusPill("${debts.size} người", palette.warning, background = palette.warningContainer)
            }
        }

        if (debts.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Sparkles, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(
                        "Mở một khoản đang chờ bên dưới rồi đặt tên từng người để theo dõi tổng nợ theo tên.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@GlassCard
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(Modifier.fillMaxWidth()) {
                debts.forEachIndexed { i, debt ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { open = debt.name.foldVietnamese() }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PersonAvatar(initialOf(debt.name, i + 1), paid = false, size = 38.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                debt.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Hint(
                                if (debt.meals.size > 1) "${debt.meals.size} bữa chưa trả"
                                else debt.meals.single().tx.content.ifBlank { "1 bữa chưa trả" },
                                maxLines = 1,
                            )
                        }
                        AmountText(
                            debt.total,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.warning,
                            fontWeight = FontWeight.Bold,
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        if (rest > 0) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Users, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                    Text(
                        "Còn ${displayVnd(rest, hidden)} của người chưa đặt tên.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (rest < 0) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.warningContainer.copy(alpha = if (palette.isDark) 0.42f else 0.65f),
                border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.28f)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.AlertTriangle, null, tint = palette.warning, modifier = Modifier.size(15.dp))
                    Text(
                        "Đã nhận ${displayVnd(-rest, hidden)} chưa rõ của ai. Mở bữa đó rồi chạm \"Của ai?\" để gắn tên.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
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
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                PersonAvatar(initialOf(debt.name, 1), paid = false, size = 36.dp)
                Column(Modifier.weight(1f)) {
                    Text("${debt.name} đã trả đủ?", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        formatVnd(debt.total),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = palette.income,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        },
        text = {
            Hint(
                if (debt.meals.size > 1) "App sẽ ghi một khoản tiền mặt ${formatVnd(debt.total)} và gạch nợ cả ${debt.meals.size} bữa cho ${debt.name}."
                else "App sẽ ghi một khoản tiền mặt ${formatVnd(debt.total)} cho bữa này.",
            )
        },
        confirmButton = {
            Button({ c.scope.launch { c.ledger.settleDebtInCash(debt.name) }; cash = false }, shape = RoundedCornerShape(12.dp)) {
                Text("Đã trả hết")
            }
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
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PersonAvatar(initialOf(debt.name, 1), paid = false, size = 46.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(debt.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint("Còn nợ ${debt.meals.size} bữa")
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Tổng nợ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(debt.total, style = MaterialTheme.typography.titleLarge, color = palette.warning, fontWeight = FontWeight.Bold, respectPrivacy = false)
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Các bữa chưa trả (${debt.meals.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Chạm để xem chi tiết",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().padding(vertical = 8.dp).verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        debt.meals.forEachIndexed { i, meal ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpen(meal.tx.id) }
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconSquircle(AppIcons.Receipt, palette.warning, size = 34.dp, iconSize = 16.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        meal.tx.content.ifBlank { "Không có nội dung" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Hint("${dateTimeText(meal.tx.occurredAt)} · cả bữa ${formatVnd(Splits.totalOf(meal.tx))}", maxLines = 1)
                                }
                                AmountText(
                                    meal.left,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = palette.warning,
                                    fontWeight = FontWeight.Bold,
                                    respectPrivacy = false,
                                )
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.subtleDivider)
            Spacer(Modifier.height(10.dp))
            Button({ messaging = true }, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(AppIcons.Send, null, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Nhắn ${debt.name}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { picking = true },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(AppIcons.ArrowDownLeft, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Chuyển khoản", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { cash = true },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(AppIcons.Wallet, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tiền mặt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
