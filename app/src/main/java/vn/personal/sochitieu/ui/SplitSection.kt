package vn.personal.sochitieu.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.PlanIncome
import vn.personal.sochitieu.domain.Refunds
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.SplitMessage
import vn.personal.sochitieu.domain.Splits
import vn.personal.sochitieu.domain.TimeRange
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.foldVietnamese
import vn.personal.sochitieu.domain.formatVnd
import java.time.ZoneId

private const val MAX_CHIP = 12
private const val CUSTOM = -1
private const val FEW_PEOPLE = 4
private const val FEW_EXPENSES = 5
private const val SAME_OUTING = 12 * 3_600_000L

/** Lấy chữ cái đầu tên gọi (từ cuối cùng trong tên tiếng Việt) hoặc số thứ tự dự phòng. */
internal fun initialOf(name: String, fallbackNumber: Int): String =
    name.trim().substringAfterLast(' ').firstOrNull()?.uppercaseChar()?.toString() ?: fallbackNumber.toString()

/** Ảnh đại diện tròn nhỏ gọn cho từng người trong nhóm chia tiền. */
@Composable
internal fun PersonAvatar(
    label: String,
    paid: Boolean? = null,
    size: Dp = 32.dp,
) {
    val palette = LocalPalette.current
    val (bg, fg) = when (paid) {
        true -> palette.incomeContainer to palette.income
        false -> palette.warningContainer to palette.warning
        null -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        if (paid == true) {
            Icon(AppIcons.Check, null, tint = fg, modifier = Modifier.size(size * 0.48f))
        } else {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** Ô tích bo tròn đồng bộ ngôn ngữ Sapphire Glass (dùng trong danh sách chọn khoản, chọn người trả). */
@Composable
internal fun RoundedCheckBox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    locked: Boolean = false,
    size: Dp = 22.dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(
        targetValue = when {
            locked -> primary.copy(alpha = 0.2f)
            checked -> primary
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "check_bg",
    )
    val border by animateColorAsState(
        targetValue = when {
            locked -> primary.copy(alpha = 0.45f)
            checked -> primary
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(180),
        label = "check_border",
    )
    val shape = RoundedCornerShape((size.value * 0.32f).dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .border(1.5.dp, border, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked || locked) {
            Icon(
                AppIcons.Check,
                null,
                tint = if (locked) primary else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(size * 0.62f),
            )
        }
    }
}

/** Trong chi tiết khoản chi: mình trả trước, chia cho mấy người, ai đã trả lại. Khoản được chia chung thì hiện số của cả nhóm. */
@Composable
fun SplitCard(opened: TransactionEntity, all: List<TransactionEntity>) = GlassCard {
    val items = remember(opened, all) { Splits.groupOf(opened, all) }
    val tx = remember(items) { Splits.whole(items) }
    var joining by remember { mutableStateOf(false) }
    val c = rememberContainer()
    val palette = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    var editingOwed by remember { mutableStateOf(false) }
    var takingCash by remember { mutableStateOf(false) }
    var typingPeople by remember { mutableStateOf(false) }
    var editingShares by remember { mutableStateOf(false) }
    val received = remember(tx, all) { Splits.receivedFor(items, all) }
    val shares = Splits.sharesOf(tx)
    val uneven = Splits.customShares(tx).isNotEmpty()
    val names = Splits.namesOf(tx)
    val named = names.any { it.isNotEmpty() }
    val paid = Splits.paidBy(tx, received)
    var naming by remember { mutableStateOf(false) }
    var messaging by remember { mutableStateOf(false) }
    var person by remember { mutableStateOf<Int?>(null) }
    var assigning by remember { mutableStateOf<TransactionEntity?>(null) }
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
    if (joining) TogetherSheet(opened, items, all, { joining = false }) { others, people ->
        c.scope.launch { c.ledger.splitTogether(opened.id, others, people) }
        joining = false
    }
    if (naming) NamesSheet(names, shares, remember(all) { Splits.frequentNames(all) }, { naming = false }) {
        c.scope.launch { c.ledger.setNames(tx.id, it) }
        naming = false
    }
    if (messaging) MessageSheet("Nhắn mọi người trả tiền", { SplitMessage.of(items, paid, it, ZoneId.systemDefault()) }) { messaging = false }
    assigning?.let { income ->
        PayerDialog(income, names, shares, Splits.payersOf(income, tx), { assigning = null }) {
            c.scope.launch { c.ledger.setPayer(income.id, it) }
            assigning = null
        }
    }
    person?.takeIf { it in shares.indices }?.let { i ->
        val displayName = names[i].ifEmpty { "Người ${i + 2}" }
        val shareAmount = shares[i]
        AlertDialog(
            onDismissRequest = { person = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PersonAvatar(initialOf(names[i], i + 2), paid = false, size = 36.dp)
                    Column(Modifier.weight(1f)) {
                        Text(displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "Cần trả ${formatVnd(shareAmount)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = palette.warning,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Hint("Chọn cách ghi nhận cho $displayName:")
                    Button(
                        onClick = {
                            c.scope.launch { c.ledger.receiveCash(tx.id, shareAmount.coerceAtMost(left), names[i]) }
                            person = null
                        },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(AppIcons.Wallet, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Đã trả tiền mặt (${formatVnd(shareAmount.coerceAtMost(left))})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = { person = null; picking = true },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(AppIcons.ArrowDownLeft, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Chọn khoản chuyển khoản")
                    }
                }
            },
            confirmButton = {
                TextButton({ person = null; naming = true }) {
                    Text(if (names[i].isEmpty()) "Đặt tên" else "Đổi tên")
                }
            },
            dismissButton = { TextButton({ person = null }) { Text("Đóng") } },
        )
    }
    if (typingPeople) PeopleDialog(tx.amount, tx.people, { typingPeople = false }) {
        c.scope.launch { c.ledger.setSplit(tx.id, it) }
        typingPeople = false
    }
    if (editingShares) SharesSheet(tx, items.size, { editingShares = false }) { others, who ->
        c.scope.launch { c.ledger.setShares(tx.id, others, who) }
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

    // 1. Tiêu đề thẻ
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
                    !active -> "Trả trước cho nhóm? Chọn số người (tính cả bạn)."
                    shares.isEmpty() -> "Trả trước ${formatVnd(tx.amount)}"
                    uneven -> "${tx.people} người · mỗi người một số"
                    else -> "${tx.people} người · mỗi người ${formatVnd(shares.first())}"
                },
            )
        }
        when {
            active && left == 0L -> StatusPill("Đã đủ", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
            items.size > 1 -> StatusPill("${items.size} khoản", MaterialTheme.colorScheme.primary)
        }
    }

    // 2. Chọn nhanh số người — luôn đứng ngay dưới đầu thẻ để không bị nhảy chỗ khi chạm liên tiếp.
    PeopleChoices(tx.people, Modifier.padding(top = 10.dp), none = "Không chia", onType = { typingPeople = true }) {
        c.scope.launch { c.ledger.setSplit(tx.id, it) }
    }

    if (!active) {
        if (items.size > 1) {
            Spacer(Modifier.height(10.dp))
            GroupedExpensesBox(opened, items, tx.amount) { joining = true }
        } else {
            OutlinedButton(
                onClick = { joining = true },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                shape = RoundedCornerShape(13.dp),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cộng thêm khoản khác để chia chung", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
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
        val settled = left == 0L

        // 3. Bảng trạng thái & danh sách từng người — nổi bật ngay dưới hàng chọn số người.
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (settled) palette.incomeContainer.copy(alpha = if (palette.isDark) 0.24f else 0.36f)
            else MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(
                1.dp,
                if (settled) palette.income.copy(alpha = 0.32f) else palette.cardBorder,
            ),
        ) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            if (left > 0) "Còn chờ trả lại" else "Đã nhận đủ",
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
                    when {
                        unpaid > 0 -> StatusPill("$unpaid/${shares.size} chưa trả", palette.warning, background = palette.warningContainer)
                        shares.isNotEmpty() -> StatusPill("Đủ ${shares.size}/${shares.size}", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
                    }
                }

                if (targetTotal > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Đã nhận ${formatVnd(tx.reimbursed)} / ${formatVnd(tx.owed)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "${(paidFraction * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (settled) palette.income else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (shares.isNotEmpty()) {
                    HorizontalDivider(color = palette.subtleDivider)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Từng người (${shares.size})",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                        StatusPill(
                            text = if (named) "Sửa tên" else "Đặt tên",
                            color = MaterialTheme.colorScheme.primary,
                            icon = AppIcons.UserCard,
                            onClick = { naming = true },
                        )
                        StatusPill(
                            text = if (uneven) "Sửa số" else "Chia riêng",
                            color = MaterialTheme.colorScheme.primary,
                            icon = AppIcons.Sliders,
                            onClick = { editingShares = true },
                        )
                    }

                    // Người chưa trả đứng trước; nhóm đông thì thu gọn.
                    val order = shares.indices.sortedBy { paid[it] }
                    val shownIndices = if (showAll || shares.size <= FEW_PEOPLE + 1) order else order.take(FEW_PEOPLE)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        shownIndices.forEach { i ->
                            PersonLine(
                                name = names[i].ifEmpty { "Người ${i + 2}" },
                                avatar = initialOf(names[i], i + 2),
                                amount = shares[i],
                                paid = paid[i],
                            ) {
                                if (paid[i]) naming = true else person = i
                            }
                        }
                    }

                    if (shares.size > FEW_PEOPLE + 1) {
                        TextButton(
                            onClick = { showAll = !showAll },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        ) {
                            Text(if (showAll) "Thu gọn" else "Xem thêm ${shares.size - FEW_PEOPLE} người")
                        }
                    }

                    if (left > 0 && unmatched > 0) {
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
                                    "Có ${formatVnd(unmatched)} đã nhận nhưng chưa khớp số của ai.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                } else if (tx.people > 1) {
                    HorizontalDivider(color = palette.subtleDivider)
                    FilledTonalButton(
                        onClick = { editingShares = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(AppIcons.Sliders, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Đặt số tiền cho từng người")
                    }
                }

                HorizontalDivider(color = palette.subtleDivider)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (tx.owed > 0 && (left > 0 || tx.reimbursed != tx.owed)) {
                        MoneyLine("Phần của bạn", (tx.amount - tx.owed).coerceAtLeast(0))
                        MoneyLine("Tính vào chi lúc này", (tx.amount - tx.reimbursed).coerceAtLeast(0), bold = true)
                    } else {
                        MoneyLine("Phần tính vào chi của bạn", (tx.amount - tx.reimbursed).coerceAtLeast(0), bold = true)
                    }
                }
            }
        }

        // 4. Hành động chính: nhắc trả tiền & ghi nhận tiền nhận về
        if (left > 0) {
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { messaging = true },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(AppIcons.Send, null, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Nhắn mọi người trả tiền", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { picking = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(AppIcons.ArrowDownLeft, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Chọn tiền nhận", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { takingCash = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(13.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(AppIcons.Wallet, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nhận tiền mặt", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // 5. Danh sách các khoản đang chia chung (hoặc nút cộng thêm khoản)
        Spacer(Modifier.height(10.dp))
        if (items.size > 1) {
            GroupedExpensesBox(opened, items, tx.amount) { joining = true }
        } else {
            OutlinedButton(
                onClick = { joining = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(13.dp),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cộng thêm khoản khác để chia chung", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // 6. Các khoản tiền đã nhận lại
        if (received.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                "Khoản đã nhận lại (${received.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    received.forEachIndexed { idx, r ->
                        if (idx > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconSquircle(AppIcons.ArrowDownLeft, palette.income, size = 34.dp, iconSize = 16.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "+${formatVnd(r.amount)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = palette.income,
                                    fontWeight = FontWeight.Bold,
                                )
                                Hint("${dateTimeText(r.occurredAt)} · ${r.content}", maxLines = 2)
                                all.find { it.id == r.id }?.takeIf { it.amount > r.amount }?.let { Hint("Một phần của ${formatVnd(it.amount)} trả cho nhiều bữa") }
                                if (named) {
                                    val who = Splits.payersOf(r, tx).map { names[it].ifEmpty { "Người ${it + 2}" } }
                                    StatusPill(
                                        text = if (who.isEmpty()) "Của ai? Chọn" else who.joinToString(", "),
                                        color = if (who.isEmpty()) palette.warning else MaterialTheme.colorScheme.primary,
                                        background = if (who.isEmpty()) palette.warningContainer else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        icon = AppIcons.UserCard,
                                        modifier = Modifier.padding(top = 3.dp),
                                        onClick = { assigning = r },
                                    )
                                }
                            }
                            TextButton(
                                onClick = { c.scope.launch { c.ledger.setRepays(r.id, null) } },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text("Gỡ", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // 7. Điều chỉnh phụ
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = if (left > 0) Arrangement.SpaceBetween else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { editingOwed = true },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
            ) { Text("Sửa tổng cần nhận") }
            if (left > 0) {
                TextButton(
                    onClick = { c.scope.launch { c.ledger.setOwed(tx.id, tx.reimbursed) } },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) { Text("Thôi, không chờ nữa", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

/** Hộp liệt kê các khoản chi đang cộng lại để chia chung, đánh dấu khoản đang mở. */
@Composable
private fun GroupedExpensesBox(
    opened: TransactionEntity,
    items: List<TransactionEntity>,
    total: Long,
    onEdit: () -> Unit,
) {
    val palette = LocalPalette.current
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
                Icon(AppIcons.Receipt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(
                    "Đang chia chung ${items.size} khoản",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                StatusPill("Thêm, bớt", MaterialTheme.colorScheme.primary, onClick = onEdit)
            }
            HorizontalDivider(color = palette.subtleDivider)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items.forEach { item ->
                    val current = item.id == opened.id
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    item.content.ifBlank { "Không có nội dung" },
                                    Modifier.weight(1f, fill = false),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (current) {
                                    Text(
                                        "· đang xem",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            Text(
                                "${dateTimeText(item.occurredAt)} · ${item.bank.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        AmountText(
                            item.amount,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                            respectPrivacy = false,
                        )
                    }
                }
            }
            HorizontalDivider(color = palette.subtleDivider)
            MoneyLine("Tổng ${items.size} khoản", total, bold = true)
        }
    }
}

/** Chọn số người, gồm cả mình. @param none nhãn của lựa chọn 0 người; null thì không có. */
@Composable
private fun PeopleChoices(people: Int, modifier: Modifier = Modifier, none: String? = null, onType: () -> Unit, onPick: (Int) -> Unit) {
    val custom = people > MAX_CHIP
    Choices(
        options = listOfNotNull(0.takeIf { none != null }) + (2..MAX_CHIP) + CUSTOM,
        selected = if (custom) CUSTOM else people,
        label = { if (it == 0) none.orEmpty() else if (it != CUSTOM) "$it người" else if (custom) "$people người · sửa" else "Số khác…" },
        modifier = modifier,
    ) { if (it == CUSTOM) onType() else onPick(it) }
}

/** Cộng nhiều khoản chi (một bữa ăn trả nhiều lần) rồi chia một lần: chọn khoản, chọn số người, thấy ngay mỗi người trả bao nhiêu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TogetherSheet(
    opened: TransactionEntity,
    items: List<TransactionEntity>,
    all: List<TransactionEntity>,
    onClose: () -> Unit,
    /** Các khoản đã chọn trong sổ; null thì bắt đầu từ nhóm đang có. */
    selected: Set<Long>? = null,
    onSave: (Set<Long>, Int) -> Unit,
) {
    val palette = LocalPalette.current
    val before = remember { Splits.whole(items) }
    val initial = remember { items.map { it.id }.toSet() - opened.id }
    var picked by remember { mutableStateOf(selected?.minus(opened.id) ?: initial) }
    var people by remember { mutableStateOf(before.people) }
    var typingPeople by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }

    val options = remember(opened, all) { Splits.joinable(opened, all) }
    // Khoản đã chọn lúc mở luôn hiện sẵn; chọn thêm thì không làm danh sách nhảy chỗ.
    val (near, far) = remember(options) { options.partition { it.id in initial || it.id in picked || kotlin.math.abs(it.occurredAt - opened.occurredAt) <= SAME_OUTING } }
    val chosen = options.filter { it.id in picked }
    val count = chosen.size + 1
    val total = opened.amount + chosen.sumOf { it.amount }
    val plan = Splits.planned(before, total, people)
    val shares = Splits.sharesOf(plan)
    val toggle = { id: Long -> picked = if (id in picked) picked - id else picked + id }

    if (typingPeople) PeopleDialog(total, people, { typingPeople = false }) { people = it; typingPeople = false }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.Users, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Cộng lại để chia chung", style = MaterialTheme.typography.headlineSmall)
                    Hint("Chọn các khoản cùng bữa, cùng chuyến đi")
                }
                StatusPill("$count khoản", MaterialTheme.colorScheme.primary)
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Nhóm 1: Khoản đang xem + các khoản cùng buổi / gần lúc đó
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (near.isNotEmpty()) "Cùng buổi · gần lúc đó" else "Khoản đang chọn",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            ExpenseCheck(opened, checked = true, onToggle = null)
                            near.forEach { tx ->
                                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                                ExpenseCheck(tx, tx.id in picked) { toggle(tx.id) }
                            }
                        }
                    }
                }

                if (options.isEmpty()) {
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
                            IconSquircle(AppIcons.Receipt, MaterialTheme.colorScheme.onSurfaceVariant, size = 34.dp, iconSize = 16.dp)
                            Hint(
                                "Chưa có khoản chi nào khác gần đây. Nếu có khoản trả tiền mặt, hãy bấm \"Ghi giao dịch\" trước rồi cộng chung.",
                                Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Nhóm 2: Các khoản khác trong 45 ngày
                if (far.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Các khoản khác (${far.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val visibleFar = if (showAll) far else far.take(FEW_EXPENSES)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.cardSurface,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                visibleFar.forEachIndexed { idx, tx ->
                                    if (idx > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                                    ExpenseCheck(tx, tx.id in picked) { toggle(tx.id) }
                                }
                            }
                        }
                        if (!showAll && far.size > FEW_EXPENSES) {
                            TextButton(
                                onClick = { showAll = true },
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            ) { Text("Xem thêm ${far.size - FEW_EXPENSES} khoản") }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            // Bảng tổng kết & chia người luôn cố định phía dưới khi cuộn
            HorizontalDivider(color = palette.subtleDivider)
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tổng $count khoản", style = MaterialTheme.typography.titleSmall)
                AmountText(total, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, respectPrivacy = false)
            }
            Text(
                "Chia cho mấy người? (tính cả bạn)",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PeopleChoices(people, Modifier.padding(top = 6.dp), onType = { typingPeople = true }) { people = it }

            if (people >= 2) {
                Surface(
                    modifier = Modifier.padding(top = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.42f else 0.58f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (plan.shares.isNotEmpty()) "Mọi người trả (${plan.people - 1})" else "Mỗi người trả (×${people - 1})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                                AmountText(
                                    amount = if (plan.shares.isNotEmpty()) plan.owed else shares.firstOrNull() ?: 0,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    respectPrivacy = false,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "Phần của bạn",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                                AmountText(
                                    amount = (total - plan.owed).coerceAtLeast(0),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    respectPrivacy = false,
                                )
                            }
                        }
                        if (plan.shares.isNotEmpty()) {
                            Text(
                                "Giữ nguyên số từng người đã nhập trước đó.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                            )
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.padding(top = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Users, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(
                            "Chọn số người ở trên để xem ngay mỗi người cần trả bao nhiêu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Button(
                onClick = { onSave(picked, people) },
                enabled = people >= 2,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    if (count > 1) "Chia chung $count khoản" else if (initial.isNotEmpty()) "Tách ra, chỉ chia khoản này" else "Chia khoản này",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** @param onToggle null là khoản đang mở, luôn có trong nhóm. */
@Composable
private fun ExpenseCheck(tx: TransactionEntity, checked: Boolean, onToggle: (() -> Unit)?) {
    val palette = LocalPalette.current
    val locked = onToggle == null
    val rowBg by animateColorAsState(
        targetValue = when {
            checked && !locked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.24f else 0.34f)
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "expense_check_bg",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(rowBg)
            .toggleable(checked, enabled = !locked, role = Role.Checkbox) { onToggle?.invoke() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundedCheckBox(checked = checked, locked = locked)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tx.content.ifBlank { "Không có nội dung" },
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (checked || locked) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (locked) {
                    StatusPill("Đang xem", MaterialTheme.colorScheme.primary)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${dateTimeText(tx.occurredAt)} · ${tx.bank.label}",
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!locked && tx.people > 1 && tx.splitGroup == null) {
                    Text(
                        "· đang chia ${tx.people} người",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.warning,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
        AmountText(
            tx.amount,
            style = MaterialTheme.typography.titleSmall,
            color = if (checked || locked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            respectPrivacy = false,
        )
    }
}

/** Trong chi tiết khoản thu: là tiền người khác trả lại, hay là thu nhập có đem chia không. */
@Composable
fun IncomeCard(tx: TransactionEntity, all: List<TransactionEntity>) = GlassCard {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var picking by remember { mutableStateOf(false) }
    val refund = Refunds.isRefund(tx.content)
    val expenseItems = remember(tx, all) { all.find { it.id == tx.repaysId }?.let { Splits.groupOf(it, all) }.orEmpty() }
    // Một lần chuyển trả nhiều bữa: từng bữa và phần của nó.
    val repaid = remember(tx, all) {
        Splits.pieces(tx).takeIf { it.size > 1 }.orEmpty().mapNotNull { part -> all.find { it.id == part.repaysId }?.let { Splits.whole(Splits.groupOf(it, all)) to part.amount } }
            .sortedBy { it.first.occurredAt }
    }
    val debt = remember(tx, all) { Splits.debtFor(tx, all) }
    val expense = remember(expenseItems) { expenseItems.takeIf { it.isNotEmpty() }?.let(Splits::whole) }

    if (picking) {
        val options = remember(tx, all) {
            (Splits.waitingFor(tx, all) + (if (refund) Refunds.candidates(tx, all).filter { it.splitGroup == null }.take(20) else emptyList()) + Splits.recentExpenses(tx, all).take(30)).distinctBy { it.id }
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
            if (repaid.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text("Trả cho ${repaid.size} bữa", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        repaid.forEach { (meal, amount) -> MoneyLine(meal.content.ifBlank { "Không có nội dung" }, amount) }
                    }
                }
            } else if (expense != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            (if (expenseItems.size > 1) "Nhóm ${expenseItems.size} khoản chi" else "Khoản chi gốc") + " · ${formatVnd(expense.amount)}",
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
            if (debt != null) {
                Button(
                    onClick = { c.scope.launch { c.ledger.settleDebt(debt.name, tx.id) } },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("${debt.name} trả ${debt.meals.size} bữa còn nợ", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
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

/** Một người trong nhóm: ảnh chữ cái, tên, trạng thái trả và số tiền — gọn đẹp kể cả với tên dài. */
@Composable
private fun PersonLine(name: String, avatar: String, amount: Long, paid: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (paid) Color.Transparent
                else palette.cardSurface.copy(alpha = if (palette.isDark) 0.55f else 0.78f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PersonAvatar(label = avatar, paid = paid, size = 32.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (paid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (paid) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (paid) "Đã trả" else "Chưa trả · chạm để ghi nhận",
                style = MaterialTheme.typography.labelSmall,
                color = if (paid) palette.income else palette.warning,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AmountText(
            amount = amount,
            style = MaterialTheme.typography.titleSmall,
            color = if (paid) palette.income else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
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
private fun SharesSheet(tx: TransactionEntity, itemCount: Int, onClose: () -> Unit, onSave: (List<Long>, List<String>) -> Unit) {
    val palette = LocalPalette.current
    var digits by remember {
        mutableStateOf(Splits.sharesOf(tx).ifEmpty { List((tx.people - 1).coerceAtLeast(1)) { 0L } }.map { if (it > 0) it.toString() else "" })
    }
    var names by remember { mutableStateOf(Splits.namesOf(tx).let { known -> List(digits.size) { known.getOrElse(it) { "" } } }) }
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
                        Hint(
                            (if (itemCount > 1) "Tổng $itemCount khoản · " else "") +
                                "${digits.size + 1} người · nhập phần từng người, app tự tính phần bạn",
                        )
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PersonAvatar(initialOf(names[i], i + 2), size = 28.dp)
                                Text(
                                    names[i].ifEmpty { "Người ${i + 2}" },
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (digits.size > 1) {
                                    IconButton({ digits = digits.filterIndexed { j, _ -> j != i }; names = names.filterIndexed { j, _ -> j != i } }, Modifier.size(34.dp)) {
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
                    onClick = { digits = digits + ""; names = names + "" },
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
                onClick = { onSave(amounts, names) },
                enabled = problem == null,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu cách chia", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Đặt tên từng người: gõ, hoặc chạm tên hay đi cùng để điền vào chỗ trống đầu tiên. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NamesSheet(
    initial: List<String>,
    shares: List<Long>,
    frequent: List<String>,
    onClose: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    val palette = LocalPalette.current
    var names by remember { mutableStateOf(initial) }
    var fullTip by remember { mutableStateOf(false) }
    val folded = names.map { it.foldVietnamese() }
    val repeated = folded.filter { it.isNotEmpty() }.let { it.size != it.distinct().size }
    val filledCount = names.count { it.isNotBlank() }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.UserCard, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Chia với những ai?", style = MaterialTheme.typography.headlineSmall)
                    Hint(
                        if (frequent.isEmpty()) "Đặt tên để theo dõi ai đã trả · app nhớ cho lần sau"
                        else "Chạm tên gợi ý để điền nhanh, hoặc gõ tên mới",
                    )
                }
                if (filledCount > 0) {
                    StatusPill("$filledCount/${names.size}", MaterialTheme.colorScheme.primary)
                }
            }

            if (frequent.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Sparkles, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                    Text("Hay chia cùng", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    frequent.take(20).forEach { name ->
                        val at = folded.indexOf(name.foldVietnamese())
                        StyledFilterChip(selected = at >= 0, label = name, onClick = {
                            val slot = if (at >= 0) at else names.indexOfFirst { it.isBlank() }
                            if (slot >= 0) {
                                fullTip = false
                                names = names.mapIndexed { i, old -> if (i != slot) old else if (at >= 0) "" else name }
                            } else {
                                fullTip = true
                            }
                        })
                    }
                }
                AnimatedVisibility(
                    visible = fullTip && names.none { it.isBlank() },
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Hint("Đã điền đủ ${names.size} ô — chạm tên đang chọn để bỏ bớt trước.", Modifier.padding(top = 4.dp))
                }
            }

            AnimatedVisibility(
                visible = repeated,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    modifier = Modifier.padding(top = 10.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = palette.criticalContainer.copy(alpha = if (palette.isDark) 0.55f else 0.78f),
                    border = BorderStroke(1.dp, palette.critical.copy(alpha = 0.45f)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.AlertTriangle, null, tint = palette.critical, modifier = Modifier.size(16.dp))
                        Text(
                            "Có hai người trùng tên — thêm họ hoặc biệt danh để dễ phân biệt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.critical,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                names.forEachIndexed { i, name ->
                    val share = shares.getOrNull(i)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PersonAvatar(initialOf(name, i + 2), size = 34.dp)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { text ->
                                fullTip = false
                                names = names.mapIndexed { j, old -> if (j == i) text.replace(";", "").take(30) else old }
                            },
                            modifier = Modifier.weight(1f),
                            label = { Text(if (share != null && share > 0) "Người ${i + 2} · ${formatVnd(share)}" else "Người ${i + 2}") },
                            placeholder = { Text("Ví dụ: Nam, Minh Anh…") },
                            trailingIcon = {
                                if (name.isNotEmpty()) {
                                    IconButton({ names = names.mapIndexed { j, old -> if (j == i) "" else old } }) {
                                        Icon(Icons.Default.Close, "Xóa tên", Modifier.size(17.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = if (i < names.lastIndex) ImeAction.Next else ImeAction.Done,
                            ),
                            colors = appTextFieldColors(),
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.subtleDivider)
            Button(
                onClick = { onSave(names.map { it.trim() }) },
                enabled = !repeated,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu tên", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Khoản tiền nhận được là của ai; chọn nhiều người khi một người chuyển gộp. */
@Composable
private fun PayerDialog(
    income: TransactionEntity,
    names: List<String>,
    shares: List<Long>,
    initial: List<Int>,
    onClose: () -> Unit,
    onSave: (List<String>) -> Unit,
) {
    val palette = LocalPalette.current
    var picked by remember { mutableStateOf(initial.map { names[it] }.filter { it.isNotEmpty() }.toSet()) }
    val namedEntries = remember(names, shares) {
        names.mapIndexedNotNull { i, n -> if (n.isNotEmpty()) Triple(i, n, shares.getOrNull(i) ?: 0L) else null }
    }
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        title = { Text("${formatVnd(income.amount)} này của ai?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "${dateTimeText(income.occurredAt)} · ${income.bank.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            income.content.ifBlank { "Không có nội dung" },
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Hint("Nếu một người chuyển gộp cho nhiều người, chọn tất cả những người đó.")
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        namedEntries.forEachIndexed { idx, (i, name, share) ->
                            if (idx > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                            val selected = name in picked
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.25f else 0.35f) else Color.Transparent)
                                    .toggleable(selected, role = Role.Checkbox) { picked = if (it) picked + name else picked - name }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RoundedCheckBox(checked = selected)
                                PersonAvatar(initialOf(name, i + 2), size = 28.dp)
                                Text(
                                    name,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (share > 0) {
                                    AmountText(share, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, respectPrivacy = false)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button({ onSave(names.filter { it in picked }) }, enabled = picked.isNotEmpty(), shape = RoundedCornerShape(12.dp)) {
                Text("Lưu")
            }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}

/** Xem và sửa tin nhắn trước khi gửi; app không tự gửi đi đâu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageSheet(
    title: String,
    /** Soạn mẫu tin nhắn với tài khoản nhận tiền. */
    template: (String) -> String,
    onClose: () -> Unit,
) {
    val c = rememberContainer()
    val context = LocalContext.current
    val palette = LocalPalette.current
    val own by observe { it.observeOwnAccounts() }
    var account by remember { mutableStateOf(c.settings.receiveAccount) }
    var text by remember { mutableStateOf(template(account)) }
    val defaultText = remember(account) { template(account) }
    // Chỉ thay dòng tài khoản để không mất chữ người dùng đã sửa.
    val setAccount = { next: String ->
        val rest = if (account.isBlank()) text else text.replace(SplitMessage.accountLine(account), "").trimEnd()
        text = if (next.isBlank()) rest else "$rest\n${SplitMessage.accountLine(next)}"
        account = next
    }
    val known = remember(own) {
        own.mapNotNull { a -> TransferMatcher.accountDigits(a.value)?.let { listOfNotNull(a.bank?.label, it).joinToString(" ") } }.distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.Send, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    Hint("Xem trước, sửa nếu cần rồi gửi qua Zalo hoặc sao chép")
                }
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = account,
                        onValueChange = { setAccount(it.replace("\n", " ").take(120)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Tài khoản nhận tiền của bạn") },
                        placeholder = { Text("MB 0123456789 NGUYEN VAN A") },
                        leadingIcon = { Icon(AppIcons.Bank, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (account.isNotEmpty()) {
                                IconButton({ setAccount("") }) { Icon(Icons.Default.Close, "Xóa tài khoản", Modifier.size(17.dp)) }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = appTextFieldColors(),
                    )
                    if (known.isNotEmpty()) {
                        Text(
                            "Chọn nhanh tài khoản đã lưu",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Choices(known, account.trim(), { it }) { setAccount(it) }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Nội dung tin nhắn",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (text != defaultText) {
                            StatusPill(
                                text = "Đặt lại mẫu",
                                color = MaterialTheme.colorScheme.primary,
                                icon = AppIcons.Undo,
                                onClick = { text = defaultText },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                        maxLines = 10,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.cardSurface,
                            unfocusedContainerColor = palette.cardSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = palette.cardBorder,
                        ),
                    )
                }
            }

            HorizontalDivider(color = palette.subtleDivider)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        c.settings.receiveAccount = account
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Chia tiền", text))
                        context.toast("Đã sao chép tin nhắn.")
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(AppIcons.Copy, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Sao chép", style = MaterialTheme.typography.titleSmall)
                }
                Button(
                    onClick = {
                        c.settings.receiveAccount = account
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Gửi tin nhắn"))
                        onClose()
                    },
                    enabled = text.isNotBlank(),
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(AppIcons.Send, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Gửi ngay", style = MaterialTheme.typography.titleSmall)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** @param waiting số còn chờ của mỗi khoản, nếu cần hiện. */
@Composable
internal fun PickDialog(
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
                            icon = if (waiting != null && item.splitGroup != null) AppIcons.Users else if (waiting != null) AppIcons.ArrowUpRight else AppIcons.ArrowDownLeft,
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
