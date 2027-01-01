package vn.personal.sochitieu.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
private const val FEW_PEOPLE = 4

/** Trong chi tiết khoản chi: mình trả trước, chia cho mấy người, ai đã trả lại. */
@Composable
fun SplitCard(tx: TransactionEntity, all: List<TransactionEntity>) = GlassCard {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    var editingOwed by remember { mutableStateOf(false) }
    var takingCash by remember { mutableStateOf(false) }
    var typingPeople by remember { mutableStateOf(false) }
    var editingShares by remember { mutableStateOf(false) }
    val received = remember(tx, all) { all.filter { it.repaysId == tx.id } }
    val shares = Splits.sharesOf(tx)
    val uneven = Splits.customShares(tx).isNotEmpty()
    val paid = Splits.paidShares(tx, received.map { it.amount })
    val left = Splits.remaining(tx)
    val unpaid = paid.count { !it }
    val unmatched = tx.reimbursed - shares.filterIndexed { i, _ -> paid[i] }.sum()
    var showAll by remember(tx.id) { mutableStateOf(false) }
    val active = tx.owed > 0 || received.isNotEmpty()

    if (picking) {
        val options = remember(tx, all) { Splits.repaymentsFor(tx, all).take(30) }
        PickDialog(
            title = "Tiền nào là trả cho khoản này?",
            options = options,
            empty = "Chưa có khoản tiền vào nào từ hôm đó. Khi có người chuyển, app sẽ hỏi bạn.",
            onClose = { picking = false },
        ) {
            c.scope.launch { c.ledger.setRepays(it.id, tx.id) }
            picking = false
        }
    }
    if (typingPeople) PeopleDialog(tx.amount, tx.people, { typingPeople = false }) {
        c.scope.launch { c.ledger.setSplit(tx.id, it) }
        typingPeople = false
    }
    if (editingShares) SharesSheet(tx, { editingShares = false }) {
        c.scope.launch { c.ledger.setShares(tx.id, it) }
        editingShares = false
    }
    if (editingOwed) AmountDialog("Tổng tiền mọi người trả lại", tx.owed, tx.amount, { editingOwed = false }) {
        c.scope.launch { c.ledger.setOwed(tx.id, it) }
        editingOwed = false
    }
    if (takingCash) AmountDialog("Nhận tiền mặt", shares.filterIndexed { i, _ -> !paid[i] }.firstOrNull()?.coerceAtMost(left) ?: left, null, { takingCash = false }) {
        c.scope.launch { c.ledger.receiveCash(tx.id, it) }
        takingCash = false
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(
            icon = AppIcons.Users,
            tint = if (active && left == 0L) palette.income else MaterialTheme.colorScheme.primary,
            size = 38.dp,
            iconSize = 18.dp,
        )
        Column(Modifier.weight(1f)) {
            Text("Chia tiền với người khác", style = MaterialTheme.typography.titleSmall)
            Hint(
                when {
                    !active -> "Bạn trả trước cho cả nhóm? Chọn số người (gồm bạn)."
                    shares.isEmpty() -> "Bạn đã trả trước ${formatVnd(tx.amount)}"
                    uneven -> "${tx.people} người · mỗi người một số"
                    else -> "${tx.people} người · mỗi người ${formatVnd(shares.first())}"
                },
            )
        }
        if (active && left == 0L) StatusPill("Đã đủ", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
    }

    val custom = tx.people > MAX_CHIP
    Choices(
        options = listOf(0) + (2..MAX_CHIP) + CUSTOM,
        selected = if (custom) CUSTOM else tx.people,
        label = { if (it == 0) "Không chia" else if (it != CUSTOM) "$it người" else if (custom) "${tx.people} người · sửa" else "Số khác…" },
        modifier = Modifier.padding(top = 10.dp),
    ) { if (it == CUSTOM) typingPeople = true else c.scope.launch { c.ledger.setSplit(tx.id, it) } }

    if (tx.people > 1) {
        FilledTonalButton(
            onClick = { editingShares = true },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(if (uneven) AppIcons.EditPen else AppIcons.Users, null, Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uneven) "Sửa số của từng người" else "Mỗi người một số khác nhau", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    if (active) {
        Spacer(Modifier.height(12.dp))
        val targetTotal = tx.owed.coerceAtLeast(tx.reimbursed)
        val paidFraction by animateFloatAsState(
            targetValue = if (targetTotal > 0) (tx.reimbursed.toFloat() / targetTotal).coerceIn(0f, 1f) else 0f,
            animationSpec = tween(650, easing = FastOutSlowInEasing),
            label = "split_progress",
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (left > 0) "Còn chờ" else "Đã nhận đủ",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AmountText(
                            amount = if (left > 0) left else tx.reimbursed,
                            style = MaterialTheme.typography.titleLarge,
                            color = if (left > 0) palette.warning else palette.income,
                            fontWeight = FontWeight.Bold,
                            respectPrivacy = false,
                        )
                    }
                    if (unpaid > 0) {
                        StatusPill("$unpaid/${shares.size} người chưa trả", palette.warning, background = palette.warningContainer)
                    }
                }

                if (targetTotal > 0) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.track),
                    ) {
                        if (paidFraction > 0f) {
                            Box(
                                Modifier
                                    .fillMaxWidth(paidFraction.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Brush.horizontalGradient(listOf(palette.income.copy(alpha = 0.78f), palette.income))),
                            )
                        }
                    }
                }

                if (left > 0) Hint("Đã nhận ${formatVnd(tx.reimbursed)} / ${formatVnd(tx.owed)}")

                if (shares.isNotEmpty()) {
                    HorizontalDivider(color = palette.subtleDivider)
                    // Người chưa trả đứng trước; nhóm đông thì thu gọn.
                    val order = shares.indices.sortedBy { paid[it] }
                    (if (showAll || shares.size <= FEW_PEOPLE + 1) order else order.take(FEW_PEOPLE)).forEach { PersonLine(it + 2, shares[it], paid[it]) }
                    if (shares.size > FEW_PEOPLE + 1) {
                        TextButton(
                            onClick = { showAll = !showAll },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        ) { Text(if (showAll) "Thu gọn" else "Xem thêm ${shares.size - FEW_PEOPLE} người") }
                    }
                    if (left > 0 && unmatched > 0) Hint("Có ${formatVnd(unmatched)} đã nhận nhưng chưa khớp số của ai.")
                }

                HorizontalDivider(color = palette.subtleDivider)
                if (tx.owed > 0) MoneyLine("Phần của bạn", (tx.amount - tx.owed).coerceAtLeast(0))
                MoneyLine(
                    "Tính vào chi của bạn lúc này",
                    (tx.amount - tx.reimbursed).coerceAtLeast(0),
                    bold = true,
                )
            }
        }

        if (received.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Khoản đã nhận lại (${received.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            received.forEachIndexed { idx, r ->
                if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.ArrowDownLeft, palette.income, size = 32.dp, iconSize = 15.dp)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "+${formatVnd(r.amount)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            color = palette.income,
                            fontWeight = FontWeight.Bold,
                        )
                        Hint("${dateTimeText(r.occurredAt)} · ${r.content}", maxLines = 2)
                    }
                    TextButton(
                        onClick = { c.scope.launch { c.ledger.setRepays(r.id, null) } },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("Gỡ ra", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (left > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { picking = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Chọn tiền nhận", maxLines = 1) }
                OutlinedButton(
                    onClick = { takingCash = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Nhận tiền mặt", maxLines = 1) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = if (left > 0) Arrangement.SpaceBetween else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { editingOwed = true },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            ) { Text("Sửa số cần nhận") }
            if (left > 0) {
                TextButton(
                    onClick = { c.scope.launch { c.ledger.setOwed(tx.id, tx.reimbursed) } },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) { Text("Thôi, không chờ nữa", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

/** Trong chi tiết khoản thu: là tiền người khác trả lại, hay là thu nhập có đem chia không. */
@Composable
fun IncomeCard(tx: TransactionEntity, all: List<TransactionEntity>) = GlassCard {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    val refund = Refunds.isRefund(tx.content)
    val expense = remember(tx, all) { all.find { it.id == tx.repaysId } }

    if (picking) {
        val options = remember(tx, all) {
            (Splits.waitingFor(tx, all) + (if (refund) Refunds.candidates(tx, all).take(20) else emptyList()) + Splits.recentExpenses(tx, all).take(30)).distinctBy { it.id }
        }
        PickDialog(
            title = "Trả lại cho khoản nào?",
            options = options,
            empty = "Không có khoản chi nào trong 45 ngày trước khoản tiền này.",
            onClose = { picking = false },
            waiting = { Splits.remaining(it) },
        ) {
            c.scope.launch { c.ledger.setRepays(tx.id, it.id) }
            picking = false
        }
    }

    if (tx.repaysId != null) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(if (refund) AppIcons.SwapHorizontal else AppIcons.Users, palette.transfer, size = 38.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (refund) "Tiền hoàn lại" else "Người khác trả lại bạn", style = MaterialTheme.typography.titleSmall)
                    Hint("Bù vào khoản chi, không tính là thu nhập.")
                }
                StatusPill("Đã ghép", palette.income, background = palette.incomeContainer)
            }
            if (expense != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Khoản chi gốc · ${formatVnd(expense.amount)}",
                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Hint("${dateTimeText(expense.occurredAt)} · ${expense.content}", maxLines = 2)
                    }
                }
            }
            OutlinedButton(
                onClick = { c.scope.launch { c.ledger.setRepays(tx.id, null) } },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Gỡ ra, đây là thu nhập") }
        }
    } else if (Refunds.isLoose(tx)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(AppIcons.SwapHorizontal, palette.warning, size = 38.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text("Tiền hoàn lại", style = MaterialTheme.typography.titleSmall)
                    Hint("Không tính là thu nhập. Chọn khoản đã bị trừ để khoản đó cũng không tính là chi.")
                }
            }
            FilledTonalButton(
                onClick = { picking = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Chọn khoản đã bị trừ") }
            TextButton(
                onClick = { c.scope.launch { c.ledger.setInPlan(tx.id, false) } },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Không phải, đây là thu nhập") }
        }
    } else {
        val counted = remember(tx, all) { PlanIncome(all).counts(tx) }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconSquircle(
                    icon = AppIcons.PieChart,
                    tint = if (counted) palette.income else MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 38.dp,
                    iconSize = 18.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text("Đem chia theo kế hoạch tháng", style = MaterialTheme.typography.titleSmall)
                    Hint("Bật cho tiền lương. Tắt cho thưởng: vẫn là tiền thu, nhưng để riêng.")
                }
                Switch(counted, { c.scope.launch { c.ledger.setInPlan(tx.id, it) } })
            }
            HorizontalDivider(color = palette.subtleDivider)
            OutlinedButton(
                onClick = { picking = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(AppIcons.Users, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Đây là tiền người khác trả lại")
            }
        }
    }
}

/** Chọn khoản thu nào trong tháng được đem chia. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanIncomeSheet(all: List<TransactionEntity>, range: TimeRange, onClose: () -> Unit) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    val rule = remember(all) { PlanIncome(all) }
    val rows = remember(all, range) { all.filter { it.occurredAt in range && ReportBuilder.incomeOf(it) > 0 }.sortedByDescending { it.amount } }
    val includedTotal = rows.sumOf { if (rule.counts(it)) it.amount else 0L }
    val excludedTotal = rows.sumOf { if (!rule.counts(it)) it.amount else 0L }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(AppIcons.PieChart, palette.income, size = 42.dp, iconSize = 20.dp)
                Column {
                    Text("Khoản thu nào đem chia?", style = MaterialTheme.typography.headlineSmall)
                    Hint("Bật cho tiền lương · app nhớ cho các tháng sau")
                }
            }

            if (rows.isEmpty()) {
                EmptyStateCard(
                    icon = AppIcons.ArrowDownLeft,
                    title = "Chưa có khoản thu trong tháng",
                    subtitle = "Khi có tiền lương hoặc khoản thu vào, bạn có thể chọn khoản nào đem chia tại đây.",
                )
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = palette.incomeContainer.copy(alpha = if (palette.isDark) 0.5f else 0.75f),
                        border = BorderStroke(1.dp, palette.income.copy(alpha = 0.25f)),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Đem chia", style = MaterialTheme.typography.labelMedium, color = palette.income)
                            AmountText(includedTotal, style = MaterialTheme.typography.titleMedium, color = palette.income, fontWeight = FontWeight.Bold, respectPrivacy = false)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Để riêng", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AmountText(excludedTotal, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, respectPrivacy = false)
                        }
                    }
                }

                Hint("Khoản tắt vẫn nằm trong tổng thu nhưng để riêng, không chia vào ngân sách hàng tháng.")

                GlassCard(contentPadding = 12.dp) {
                    rows.forEachIndexed { i, tx ->
                        val counted = rule.counts(tx)
                        if (i > 0) HorizontalDivider(color = palette.subtleDivider)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { c.scope.launch { c.ledger.setInPlan(tx.id, !counted) } }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            IconSquircle(
                                icon = AppIcons.ArrowDownLeft,
                                tint = if (counted) palette.income else MaterialTheme.colorScheme.onSurfaceVariant,
                                size = 36.dp,
                                iconSize = 17.dp,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                AmountText(
                                    tx.amount,
                                    prefix = "+",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (counted) palette.income else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    respectPrivacy = false,
                                )
                                Hint("${dateTimeText(tx.occurredAt)} · ${tx.bank.label} · ${tx.content}", maxLines = 2)
                            }
                            Switch(counted, { c.scope.launch { c.ledger.setInPlan(tx.id, it) } })
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Một người trong nhóm: phải trả bao nhiêu, đã trả chưa. */
@Composable
private fun PersonLine(number: Int, amount: Long, paid: Boolean) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Người $number", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        StatusPill(
            text = if (paid) "Đã trả" else "Chưa trả",
            color = if (paid) palette.income else palette.warning,
            background = if (paid) palette.incomeContainer else palette.warningContainer,
            icon = if (paid) AppIcons.Check else null,
        )
        Spacer(Modifier.weight(1f))
        AmountText(
            amount = amount,
            style = MaterialTheme.typography.bodyMedium,
            color = if (paid) palette.income else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            respectPrivacy = false,
        )
    }
}

@Composable
private fun MoneyLine(label: String, amount: Long, bold: Boolean = false, valueColor: Color = Color.Unspecified) =
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val weight = if (bold) FontWeight.Bold else FontWeight.Normal
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = weight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        AmountText(
            amount = amount,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = if (bold || valueColor != Color.Unspecified) FontWeight.SemiBold else weight,
            respectPrivacy = false,
        )
    }

@Composable
private fun AmountDialog(title: String, initial: Long, max: Long?, onClose: () -> Unit, onSave: (Long) -> Unit) {
    var digits by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val amount = digits.toLongOrNull() ?: 0
    val tooBig = max != null && amount > max
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyInputField("Số tiền", digits, { digits = it }, presets = emptyList())
                if (tooBig) {
                    Text(
                        "Không thể vượt quá tổng giao dịch (${formatVnd(max)}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(amount) },
                enabled = amount > 0 && !tooBig,
                shape = RoundedCornerShape(12.dp),
            ) { Text("Lưu") }
        },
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = digits,
                    onValueChange = { digits = digitsOnly(it).take(3) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Số người, tính cả bạn") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = appTextFieldColors(),
                )
                if (people >= 2) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    ) {
                        Text(
                            "Mỗi người trả bạn ${formatVnd(Splits.share(amount, people))}",
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    Hint("Nhập từ 2 người trở lên.")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(people) },
                enabled = people >= 2,
                shape = RoundedCornerShape(12.dp),
            ) { Text("Chia") }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}

/** Chia không đều: nhập số từng người khác phải trả, phần còn lại là của mình. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharesSheet(tx: TransactionEntity, onClose: () -> Unit, onSave: (List<Long>) -> Unit) {
    val palette = LocalPalette.current
    var digits by remember {
        mutableStateOf(Splits.sharesOf(tx).ifEmpty { List((tx.people - 1).coerceAtLeast(1)) { 0L } }.map { if (it > 0) it.toString() else "" })
    }
    val amounts = digits.map { it.toLongOrNull() ?: 0 }
    val othersSum = amounts.sum()
    val mine = tx.amount - othersSum
    val isOver = mine < 0
    val problem = when {
        isOver -> "Tổng đang vượt khoản chi ${formatVnd(-mine)}."
        amounts.any { it <= 0 } -> "Nhập số tiền cho từng người, hoặc bỏ người không phải trả."
        else -> null
    }
    val othersRatio by animateFloatAsState(
        targetValue = if (tx.amount > 0) (othersSum.toFloat() / tx.amount).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(450, easing = FastOutSlowInEasing),
        label = "shares_ratio",
    )

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.Users, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Chia ${formatVnd(tx.amount)}", style = MaterialTheme.typography.headlineSmall)
                        Hint("${digits.size + 1} người · nhập phần của từng người, app tự tính phần bạn")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isOver) palette.criticalContainer.copy(alpha = if (palette.isDark) 0.55f else 0.78f)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (isOver) palette.critical else palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (isOver) "Đang vượt tổng khoản chi" else "Phần của bạn",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOver) palette.critical else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                AmountText(
                                    amount = kotlin.math.abs(mine),
                                    prefix = if (isOver) "−" else "",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (isOver) palette.critical else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold,
                                    respectPrivacy = false,
                                )
                            }
                            StatusPill(
                                text = "Chia đều",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    val even = Splits.share(tx.amount, digits.size + 1)
                                    digits = List(digits.size) { if (even > 0) even.toString() else "" }
                                },
                            )
                        }

                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.track),
                        ) {
                            if (othersRatio > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(othersRatio.coerceAtLeast(0.03f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (isOver) palette.critical else MaterialTheme.colorScheme.primary),
                                )
                            }
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "Mọi người trả: ${formatVnd(othersSum)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Tổng: ${formatVnd(tx.amount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Để cảnh báo ở trên vì bàn phím che phần dưới của bảng.
                        if (problem != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isOver) {
                                    Icon(AppIcons.AlertTriangle, null, tint = palette.critical, modifier = Modifier.size(15.dp))
                                }
                                Text(
                                    problem,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOver) palette.critical else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isOver) FontWeight.Medium else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                digits.forEachIndexed { i, value ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "${i + 2}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Text(
                                    "Người ${i + 2}",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (digits.size > 1) {
                                    IconButton({ digits = digits.filterIndexed { j, _ -> j != i } }, Modifier.size(34.dp)) {
                                        Icon(AppIcons.Trash, "Bỏ người này", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            MoneyInputField(
                                label = "Số tiền cần trả",
                                digits = value,
                                onDigitsChange = { next -> digits = digits.mapIndexed { j, old -> if (j == i) next else old } },
                                presets = emptyList(),
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { digits = digits + "" },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm người")
                }
                Spacer(Modifier.height(4.dp))
            }

            HorizontalDivider(color = palette.subtleDivider)
            Button(
                onClick = { onSave(amounts) },
                enabled = problem == null,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu cách chia", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** @param waiting số còn chờ của mỗi khoản, nếu cần hiện. */
@Composable
private fun PickDialog(
    title: String,
    options: List<TransactionEntity>,
    empty: String,
    onClose: () -> Unit,
    waiting: ((TransactionEntity) -> Long)? = null,
    onPick: (TransactionEntity) -> Unit,
) {
    val palette = LocalPalette.current
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        confirmButton = { TextButton(onClose) { Text("Đóng") } },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (options.isEmpty()) {
                    Hint(empty, Modifier.padding(vertical = 8.dp))
                }
                options.forEachIndexed { idx, item ->
                    val waitAmount = waiting?.invoke(item) ?: 0L
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPick(item) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(
                            icon = if (waiting != null) AppIcons.ArrowUpRight else AppIcons.ArrowDownLeft,
                            tint = if (waiting != null) palette.expense else palette.income,
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (waiting != null) formatVnd(item.amount) else "+${formatVnd(item.amount)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (waiting != null) palette.expense else palette.income,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (waitAmount > 0) {
                                    StatusPill("Chờ ${formatVnd(waitAmount)}", palette.warning, background = palette.warningContainer)
                                } else if (waiting == null) {
                                    Hint(item.bank.label)
                                }
                            }
                            Hint("${dateTimeText(item.occurredAt)} · ${item.content}", maxLines = 2)
                        }
                    }
                    if (idx < options.lastIndex) HorizontalDivider(color = palette.subtleDivider)
                }
            }
        },
    )
}
