package vn.personal.sochitieu.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    val palette = LocalPalette.current
    val checks by observe { it.observeBalanceChecks() }
    val txs by observeAllTransactions()
    var checking by remember { mutableStateOf<Bank?>(null) }
    var forgetting by remember { mutableStateOf<Bank?>(null) }

    val checkByBank = remember(checks) { checks.associateBy { it.bank } }
    val activeBanks = remember(txs) { txs.map { it.bank }.toSet() }
    val tracked = Bank.entries.filter { it in checkByBank }
    val untracked = Bank.entries.filter { it !in checkByBank }.sortedByDescending { it in activeBanks }
    val trackedTotal = remember(tracked, checkByBank, txs) {
        tracked.sumOf { bank -> BalanceReconciler.expected(checkByBank.getValue(bank), txs) }
    }

    HeroBannerCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Scale, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Text("Đối chiếu số dư", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Color.White)
                StatusPill(
                    text = "${tracked.size}/${Bank.entries.size} đang theo dõi",
                    color = Color.White,
                    background = Color.White.copy(alpha = 0.18f),
                )
            }
            if (tracked.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Tổng số dư theo sổ", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                    AmountText(
                        amount = trackedTotal,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                if (tracked.isEmpty()) {
                    "Lần đầu, nhập số dư hiện tại để đặt mốc. Những lần sau, app so số dư thật với sổ để phát hiện khoản bị sót."
                } else {
                    "Mở app ngân hàng rồi bấm Đối chiếu. Nếu có nhiều tài khoản ở cùng một ngân hàng, nhập tổng số dư."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.86f),
            )
        }
    }

    if (tracked.isNotEmpty()) {
        SectionTitle("Đang theo dõi", Modifier.padding(top = 8.dp, bottom = 0.dp))
        tracked.forEach { bank ->
            val last = checkByBank.getValue(bank)
            val expected = remember(last, txs) { BalanceReconciler.expected(last, txs) }
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(
                            icon = if (bank == Bank.OTHER) AppIcons.Wallet else AppIcons.Bank,
                            tint = palette.income,
                            size = 42.dp,
                            iconSize = 20.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(bankName(bank), style = MaterialTheme.typography.titleMedium)
                            Hint("Đối chiếu gần nhất: ${dateTimeText(last.checkedAt)}")
                        }
                        StatusPill("Đang theo dõi", palette.income, background = palette.incomeContainer)
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Hint("Số dư theo sổ")
                            AmountText(expected, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { checking = bank },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("Đối chiếu ngay") }
                        OutlinedButton(
                            onClick = { forgetting = bank },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                        ) {
                            Icon(AppIcons.Trash, "Bỏ theo dõi", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (untracked.isNotEmpty()) {
        SectionTitle(
            if (tracked.isEmpty()) "Chọn ngân hàng để đặt mốc" else "Chưa theo dõi",
            Modifier.padding(top = 8.dp, bottom = 0.dp),
        )
        GlassCard {
            untracked.forEachIndexed { idx, bank ->
                SettingRow(
                    title = bankName(bank),
                    detail = if (bank in activeBanks) "Đã có giao dịch trong sổ · Chưa đặt mốc" else "Chưa đặt mốc số dư",
                    icon = if (bank == Bank.OTHER) AppIcons.Wallet else AppIcons.Bank,
                    iconTint = if (bank in activeBanks) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { checking = bank },
                ) {
                    FilledTonalButton(
                        onClick = { checking = bank },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("Đặt mốc", style = MaterialTheme.typography.labelLarge) }
                }
                if (idx < untracked.lastIndex) HorizontalDivider(color = palette.subtleDivider)
            }
        }
    }

    forgetting?.let { bank ->
        ConfirmDeleteDialog(
            title = "Bỏ theo dõi ${bankName(bank)}?",
            message = "Mốc đối chiếu của ${bankName(bank)} sẽ bị xóa. Các giao dịch đã ghi vẫn được giữ nguyên.",
            confirmLabel = "Bỏ theo dõi",
            onDismiss = { forgetting = null },
            onConfirm = {
                forgetting = null
                scope.launch { c.ledger.forgetBalance(bank) }
            },
        )
    }

    checking?.let { bank ->
        BalanceCheckSheet(bank, checkByBank[bank], txs) { checking = null }
    }
}

private fun bankName(bank: Bank) = if (bank == Bank.OTHER) "Tiền mặt / Khác" else bank.label

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BalanceCheckSheet(bank: Bank, last: BalanceCheckEntity?, txs: List<TransactionEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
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

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        AnimatedContent(targetState = result, label = "balance_check_step") { gap ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (gap == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconSquircle(
                            icon = if (bank == Bank.OTHER) AppIcons.Wallet else AppIcons.Bank,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 42.dp,
                            iconSize = 20.dp,
                        )
                        Column {
                            Text("Số dư ${bankName(bank)}", style = MaterialTheme.typography.headlineSmall)
                            Hint(if (last == null) "Đặt mốc số dư ban đầu" else "So với số dư trên app ngân hàng")
                        }
                    }

                    if (last != null) {
                        val expected = remember(last, txs) { BalanceReconciler.expected(last, txs) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Hint("Theo sổ lúc này")
                                AmountText(expected, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, respectPrivacy = false)
                            }
                        }
                    }

                    Hint("Mở app ngân hàng và nhập đúng số dư đang hiện. Nếu có nhiều tài khoản, nhập tổng số dư.")
                    MoneyInputField("Số dư hiện tại", digits, { digits = it }, presets = emptyList(), showZeroZeroZero = false)

                    Button(
                        onClick = {
                            val actual = digits.toLong()
                            val found = last?.let { BalanceGap(BalanceReconciler.expected(it, txs), actual) }
                            when {
                                found == null -> finish("Đã lưu mốc số dư.") { c.ledger.setBalance(bank, actual); true }
                                found.difference == 0L -> finish("Khớp, không sót giao dịch nào.") { c.ledger.setBalance(bank, actual); true }
                                else -> result = found
                            }
                        },
                        enabled = digits.isNotEmpty() && !busy,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(if (last == null) "Lưu mốc số dư" else "So sánh số dư", style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    val spent = gap.difference < 0
                    val diffColor = if (spent) palette.expense else palette.income
                    val amount = formatVnd(kotlin.math.abs(gap.difference))
                    val transfers = remember(last, gap, txs) {
                        last?.let { BalanceReconciler.transferCandidates(it, gap, txs) }.orEmpty()
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton({ result = null }, Modifier.size(36.dp), enabled = !busy) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Nhập lại")
                        }
                        Column(Modifier.weight(1f)) {
                            Text(if (spent) "Thiếu khoản chi chưa ghi" else "Thiếu khoản thu chưa ghi", style = MaterialTheme.typography.headlineSmall)
                            Hint("Đây có thể là một hoặc tổng của nhiều khoản bị sót.")
                        }
                    }

                    // Thẻ so sánh trực quan 2 cột
                    GlassCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Hint("Theo sổ")
                                AmountText(gap.expected, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, respectPrivacy = false)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Hint("Thực tế")
                                AmountText(gap.actual, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, respectPrivacy = false)
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = palette.subtleDivider)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Chênh lệch", style = MaterialTheme.typography.titleSmall)
                            StatusPill(
                                text = "${if (spent) "−" else "+"}$amount",
                                color = diffColor,
                                background = if (spent) palette.expenseContainer else palette.incomeContainer,
                            )
                        }
                    }

                    Text("Chọn cách xử lý", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

                    transfers.forEach { t ->
                        GapActionCard(
                            icon = AppIcons.SwapHorizontal,
                            tint = palette.transfer,
                            title = if (spent) "Là chuyển nội bộ sang ${t.bank.label}" else "Là chuyển nội bộ từ ${t.bank.label}",
                            detail = "Khớp giao dịch lúc ${dateTimeText(t.occurredAt)} · không tính trùng thu chi",
                            enabled = !busy,
                            highlighted = true,
                        ) {
                            finish("Đã ghi là chuyển nội bộ.") { c.ledger.recordGap(bank, gap, t.id) }
                        }
                    }

                    GapActionCard(
                        icon = AppIcons.EditPen,
                        tint = MaterialTheme.colorScheme.primary,
                        title = if (spent) "Ghi là \"Chi chưa rõ\"" else "Ghi là \"Thu chưa rõ\"",
                        detail = "Nếu sau này nhớ ra, hãy sửa khoản đó thay vì thêm mới để tránh tính hai lần.",
                        enabled = !busy,
                    ) {
                        finish("Đã ghi phần chênh lệch.") { c.ledger.recordGap(bank, gap) }
                    }

                    GapActionCard(
                        icon = AppIcons.Scale,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        title = "Bỏ qua phần lệch, đặt mốc mới",
                        detail = "Giữ số ${formatVnd(gap.actual)} làm mốc từ bây giờ, không thêm giao dịch.",
                        enabled = !busy,
                    ) {
                        finish("Đã lưu mốc mới.") { c.ledger.setBalance(bank, gap.actual); true }
                    }

                    TextButton(
                        onClick = onClose,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Để tôi tự thêm giao dịch sau") }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun GapActionCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    detail: String,
    enabled: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (highlighted) tint.copy(alpha = if (palette.isDark) 0.16f else 0.08f) else palette.cardSurface,
        border = BorderStroke(1.dp, if (highlighted) tint.copy(alpha = 0.45f) else palette.cardBorder),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(icon = icon, tint = tint, size = 38.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Hint(detail)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
