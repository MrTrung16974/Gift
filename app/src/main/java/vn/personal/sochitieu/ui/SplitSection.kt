package vn.personal.sochitieu.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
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
import vn.personal.sochitieu.service.Ledger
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
    val uneven = Splits.hasCustomPortions(tx)
    val extras = Splits.extrasOf(tx)
    val settledPlan = Splits.isSettled(tx)
    val portions = Splits.portionsOf(tx)
    val solo = Splits.soloOf(tx)
    var editingSolo by remember { mutableStateOf(false) }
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
    val active = tx.owed > 0 || received.isNotEmpty() || settledPlan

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
    if (joining) TogetherSheet(opened, items, all, { joining = false }) { others, draft, cash ->
        c.scope.launch { c.ledger.splitTogether(opened.id, others, draft, cash) }
        joining = false
    }
    if (editingSolo) SoloDialog(solo, Splits.totalOf(tx), tx.people, uneven, { editingSolo = false }) {
        c.scope.launch { c.ledger.setSolo(tx.id, it) }
        editingSolo = false
    }
    if (naming) NamesSheet(names, Splits.givenBy(tx), remember(all) { Splits.frequentNames(all) }, { naming = false }) {
        c.scope.launch { c.ledger.setNames(tx.id, it) }
        naming = false
    }
    if (messaging) {
        val zone = ZoneId.systemDefault()
        val modes = buildList<Pair<String, (String) -> String>> {
            add("Đầy đủ" to { acct -> SplitMessage.of(items, paid, acct, zone, SplitMessage.Style.FULL) })
            add("Gọn" to { acct -> SplitMessage.of(items, paid, acct, zone, SplitMessage.Style.SHORT) })
            if (left > 0 && unpaid in 1 until shares.size) {
                add("Chưa trả ($unpaid)" to { acct -> SplitMessage.of(items, paid, acct, zone, SplitMessage.Style.UNPAID_ONLY) })
            }
        }
        MessageSheet(
            title = if (left > 0) "Nhắn mọi người trả tiền" else "Gửi bảng chia cho nhóm",
            template = modes.first().second,
            modes = modes,
        ) { messaging = false }
    }
    assigning?.let { income ->
        PayerDialog(income, names, shares, Splits.payersOf(income, tx), { assigning = null }) {
            c.scope.launch { c.ledger.setPayer(income.id, it) }
            assigning = null
        }
    }
    person?.takeIf { it in shares.indices }?.let { i ->
        val displayName = names[i].ifEmpty { "Người ${i + 2}" }
        val shareAmount = shares[i]
        val otherMoves = if (settledPlan) Splits.transfers(tx).filter { it.from == i && it.to != null } else emptyList()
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
                            if (settledPlan) "Cần đưa bạn ${formatVnd(shareAmount)}" else "Cần trả ${formatVnd(shareAmount)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = palette.warning,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (otherMoves.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Text(
                                "Ngoài ra cần đưa ${otherMoves.joinToString(", ") { "${nameOf(names, it.to!!)} ${formatVnd(it.amount)}" }}. App chỉ theo dõi phần đưa cho bạn.",
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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
    if (typingPeople) PeopleDialog(Splits.totalOf(tx) - solo, tx.people, { typingPeople = false }) {
        c.scope.launch { c.ledger.setSplit(tx.id, it) }
        typingPeople = false
    }
    if (editingShares) SharesSheet(tx, items.size + extras.size, { editingShares = false }) { others, who, origins ->
        c.scope.launch { c.ledger.setShares(tx.id, others, who, origins) }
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

    val elsewhere = remember(tx, settledPlan) { if (settledPlan) Splits.transfers(tx).filter { it.to != null } else emptyList() }
    val youOwe = remember(elsewhere) { elsewhere.filter { it.from == null }.sumOf { it.amount } }

    // 1. Tiêu đề thẻ
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(
            icon = AppIcons.Users,
            tint = when {
                active && left == 0L && youOwe == 0L -> palette.income
                active && youOwe > 0 -> palette.warning
                else -> MaterialTheme.colorScheme.primary
            },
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
                    solo > 0 -> "Bạn riêng ${formatVnd(solo)}, còn lại mỗi người ${formatVnd(portions.first())}"
                    else -> "${tx.people} người · mỗi người ${formatVnd(portions.first())}"
                },
            )
        }
        when {
            active && tx.owed == 0L && received.isEmpty() && youOwe > 0 -> StatusPill("Cần đưa lại", palette.warning, background = palette.warningContainer)
            active && tx.owed == 0L && received.isEmpty() -> StatusPill("Đã cân bằng", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
            active && left == 0L -> StatusPill("Đã đủ", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
            items.size + extras.size > 1 -> StatusPill("${items.size + extras.size} khoản", MaterialTheme.colorScheme.primary)
        }
    }

    // 2. Chọn nhanh số người — luôn đứng ngay dưới đầu thẻ để không bị nhảy chỗ khi chạm liên tiếp.
    PeopleChoices(tx.people, Modifier.padding(top = 10.dp), none = "Không chia", onType = { typingPeople = true }) {
        c.scope.launch { c.ledger.setSplit(tx.id, it) }
    }
    if (tx.people > 1 && active) SoloPill(solo, Modifier.padding(top = 8.dp)) { editingSolo = true }

    if (!active) {
        if (items.size > 1) {
            Spacer(Modifier.height(10.dp))
            GroupedExpensesBox(opened, items, tx) { joining = true }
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
        val settled = left == 0L && youOwe == 0L
        val owesFriend = left == 0L && tx.owed == 0L && received.isEmpty() && youOwe > 0

        // 3. Bảng trạng thái & danh sách từng người — nổi bật ngay dưới hàng chọn số người.
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = when {
                settled -> palette.incomeContainer.copy(alpha = if (palette.isDark) 0.24f else 0.36f)
                owesFriend -> palette.warningContainer.copy(alpha = if (palette.isDark) 0.26f else 0.42f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                1.dp,
                when {
                    settled -> palette.income.copy(alpha = 0.32f)
                    owesFriend -> palette.warning.copy(alpha = 0.35f)
                    else -> palette.cardBorder
                },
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
                            when {
                                left > 0 -> "Còn chờ trả lại"
                                owesFriend -> "Bạn cần đưa lại"
                                tx.owed == 0L && received.isEmpty() -> "Đã cân bằng"
                                else -> "Đã nhận đủ"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AmountText(
                            amount = when {
                                left > 0 -> left
                                owesFriend -> youOwe
                                else -> tx.reimbursed
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (left > 0 || owesFriend) palette.warning else palette.income,
                            fontWeight = FontWeight.Bold,
                            respectPrivacy = false,
                        )
                    }
                    when {
                        unpaid > 0 -> StatusPill("$unpaid/${shares.size} chưa trả", palette.warning, background = palette.warningContainer)
                        shares.isNotEmpty() && !owesFriend -> StatusPill("Đủ ${shares.size}/${shares.size}", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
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
                    val given = Splits.givenBy(tx)
                    val moves = if (settledPlan) Splits.transfers(tx) else emptyList()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        shownIndices.forEach { i ->
                            val toOthers = moves.filter { it.from == i && it.to != null }
                            val added = extras.filter { it.payer == i }.sumOf { it.amount }
                            val onlyPaysOther = toOthers.isNotEmpty() && shares[i] == 0L
                            PersonLine(
                                name = names[i].ifEmpty { "Người ${i + 2}" },
                                avatar = initialOf(names[i], i + 2),
                                amount = given[i],
                                paid = if (onlyPaysOther) null else paid[i],
                                zeroTag = if (given[i] == 0L && added > 0) "Đã góp" else null,
                                status = when {
                                    toOthers.isNotEmpty() -> listOfNotNull(
                                        if (shares[i] > 0) "${if (paid[i]) "Đã đưa" else "Đưa"} bạn ${formatVnd(shares[i])}" else null,
                                    ).plus(toOthers.map { "đưa ${nameOf(names, it.to!!)} ${formatVnd(it.amount)}" }).joinToString(" · ").replaceFirstChar(Char::uppercase)
                                    added > 0 -> "Đã góp ${formatVnd(added)}" + if (shares[i] == 0L) " · không phải đưa thêm" else if (paid[i]) " · đã trả" else " · chưa trả"
                                    shares[i] == 0L -> "Không phải đưa bạn"
                                    else -> null
                                },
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

                if (settledPlan && tx.reimbursed > tx.owed) {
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
                                "Bạn đã nhận dư ${formatVnd(tx.reimbursed - tx.owed)} so với cách chia này, nhớ đưa lại.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // Những lần đưa tiền không qua tay mình, hoặc mình phải đưa thêm.
                if (elsewhere.isNotEmpty()) {
                    HorizontalDivider(color = palette.subtleDivider)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Cấn trừ giữa mọi người",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                        TransferLines(elsewhere, names)
                        if (elsewhere.any { it.from == null }) {
                            Hint("Khi bạn chuyển, app ghi khoản đó là chi như bình thường — đừng cộng nó vào nhóm này.")
                        }
                    }
                }

                HorizontalDivider(color = palette.subtleDivider)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (settledPlan) {
                        MoneyLine(if (solo > 0) "Phần của bạn (gồm ${formatVnd(solo)} trả riêng)" else "Phần của bạn", Splits.totalOf(tx) - portions.sum())
                        MoneyLine("Tính vào chi lúc này", (tx.amount - tx.reimbursed).coerceAtLeast(0), bold = true)
                    } else if (tx.owed > 0 && (left > 0 || tx.reimbursed != tx.owed)) {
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
        } else if (elsewhere.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(
                onClick = { messaging = true },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(AppIcons.Send, null, Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Gửi bảng chia cho nhóm", style = MaterialTheme.typography.titleSmall)
            }
        }

        // 5. Danh sách các khoản đang chia chung (hoặc nút cộng thêm khoản)
        Spacer(Modifier.height(10.dp))
        if (items.size > 1 || extras.isNotEmpty()) {
            GroupedExpensesBox(opened, items, tx) { joining = true }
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
    whole: TransactionEntity,
    onEdit: () -> Unit,
) {
    val palette = LocalPalette.current
    val extras = Splits.extrasOf(whole)
    val names = Splits.namesOf(whole)
    val count = items.size + extras.size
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
                    "Đang chia chung $count khoản",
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
                extras.forEach { OutsideLine(it.label, "${nameOf(names, it.payer)} trả · không tính vào chi của bạn", it.amount) }
            }
            HorizontalDivider(color = palette.subtleDivider)
            if (extras.isNotEmpty()) {
                Column {
                    MoneyLine("Bạn đã trả", whole.amount)
                    MoneyLine("Người khác đã trả", extras.sumOf { it.amount })
                }
            }
            MoneyLine(if (extras.isEmpty()) "Tổng $count khoản" else "Cả bữa", Splits.totalOf(whole), bold = true)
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
    /** Các khoản chọn thêm, cách chia, tiền mặt của mình chưa có trong sổ. */
    onSave: (Set<Long>, TransactionEntity, List<Ledger.Cash>) -> Unit,
) {
    val palette = LocalPalette.current
    val before = remember { Splits.whole(items) }
    val initial = remember { items.map { it.id }.toSet() - opened.id }
    var picked by remember { mutableStateOf(selected?.minus(opened.id) ?: initial) }
    var draft by remember { mutableStateOf(before) }
    var cash by remember { mutableStateOf(emptyList<Ledger.Cash>()) }
    var adding by remember { mutableStateOf(false) }
    var editingSolo by remember { mutableStateOf(false) }
    var typingPeople by remember { mutableStateOf(false) }
    var showAll by remember { mutableStateOf(false) }

    val options = remember(opened, all) { Splits.joinable(opened, all) }
    // Khoản đã chọn lúc mở luôn hiện sẵn; chọn thêm thì không làm danh sách nhảy chỗ.
    val (near, far) = remember(options) { options.partition { it.id in initial || it.id in picked || kotlin.math.abs(it.occurredAt - opened.occurredAt) <= SAME_OUTING } }
    val chosen = options.filter { it.id in picked }
    val mine = opened.amount + chosen.sumOf { it.amount } + cash.sumOf { it.amount }
    val people = draft.people
    val plan = Splits.planned(draft, mine, people)
    val shares = Splits.sharesOf(plan)
    val extras = Splits.extrasOf(plan)
    val names = Splits.namesOf(plan)
    val solo = Splits.soloOf(plan)
    val settledPlan = Splits.isSettled(plan)
    val uneven = Splits.hasCustomPortions(plan)
    val total = Splits.totalOf(plan)
    val myPart = total - Splits.portionsOf(plan).sum()
    val count = chosen.size + 1 + cash.size + extras.size
    fun setPeople(next: Int) { draft = if (extras.isNotEmpty() || draft.solo > 0) Splits.split(draft.copy(amount = mine), next) else draft.copy(people = next) }
    val toggle = { id: Long -> picked = if (id in picked) picked - id else picked + id }

    if (typingPeople) PeopleDialog(total - solo, people, { typingPeople = false }) { setPeople(it); typingPeople = false }
    if (editingSolo) SoloDialog(solo, total, people, uneven, { editingSolo = false }) { draft = Splits.withSolo(draft, it); editingSolo = false }
    if (adding) OutsideSheet(names, remember(all) { Splits.frequentNames(all) }, { adding = false }) { who, amount, label ->
        if (who == null) cash = cash + Ledger.Cash(amount, label) else draft = Splits.addExtra(draft, who, amount, label)
        adding = false
    }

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
                                "Chưa có khoản chi nào khác gần đây. Tiền mặt hoặc tiền người khác trả thì thêm ở dưới.",
                                Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Tiền chưa có trong sổ: tiền mặt của mình, tiền người khác trả
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Tiền chưa có trong sổ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (cash.isNotEmpty() || extras.isNotEmpty()) {
                            StatusPill("${cash.size + extras.size} khoản", MaterialTheme.colorScheme.primary)
                        }
                    }
                    Surface(shape = RoundedCornerShape(16.dp), color = palette.cardSurface, border = BorderStroke(1.dp, palette.cardBorder)) {
                        Column(Modifier.fillMaxWidth()) {
                            cash.forEachIndexed { i, item ->
                                OutsideLine(
                                    label = item.label,
                                    who = "Tiền mặt của bạn · sẽ ghi vào sổ",
                                    amount = item.amount,
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                    isMine = true,
                                ) { cash = cash.filterIndexed { j, _ -> j != i } }
                                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                            }
                            extras.forEachIndexed { i, item ->
                                val payerName = nameOf(names, item.payer)
                                OutsideLine(
                                    label = item.label,
                                    who = "$payerName trả · ngoài sổ",
                                    amount = item.amount,
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp),
                                    isMine = false,
                                    avatar = initialOf(names.getOrNull(item.payer).orEmpty(), item.payer + 2),
                                ) { draft = Splits.removeExtra(draft, i) }
                                HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { adding = true }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Thêm tiền mặt hoặc khoản người khác trả",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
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
                Column(Modifier.weight(1f)) {
                    Text(if (extras.isEmpty()) "Tổng $count khoản" else "Cả bữa, $count khoản", style = MaterialTheme.typography.titleSmall)
                    if (extras.isNotEmpty()) Hint("Bạn trả ${formatVnd(mine)} · người khác ${formatVnd(total - mine)}", maxLines = 1)
                }
                AmountText(total, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, respectPrivacy = false)
            }
            Text(
                "Chia cho mấy người? (tính cả bạn)",
                Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PeopleChoices(people, Modifier.padding(top = 6.dp), onType = { typingPeople = true }, onPick = ::setPeople)
            if (people >= 2) SoloPill(solo, Modifier.padding(top = 8.dp)) { editingSolo = true }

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
                                    if (uneven) "Mọi người chịu (${people - 1})" else if (settledPlan) "Mỗi người chịu" else "Mỗi người trả (×${people - 1})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                )
                                AmountText(
                                    amount = Splits.portionsOf(plan).let { if (uneven) it.sum() else it.firstOrNull() ?: 0 },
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
                                    amount = myPart.coerceAtLeast(0),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                    respectPrivacy = false,
                                )
                            }
                        }
                        if (extras.isNotEmpty()) TransferLines(Splits.transfers(plan), names, limit = 3)
                        if (uneven) {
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
                onClick = { onSave(picked, draft, cash) },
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
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Receipt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                            Text("Đã bù cho ${repaid.size} bữa", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider(color = palette.subtleDivider)
                        repaid.forEachIndexed { idx, (meal, amount) ->
                            if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        meal.content.ifBlank { "Không có nội dung" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        dateTimeText(meal.occurredAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                AmountText(amount, style = MaterialTheme.typography.titleSmall, color = palette.income, fontWeight = FontWeight.SemiBold, respectPrivacy = false)
                            }
                        }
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
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.42f else 0.58f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconSquircle(AppIcons.Sparkles, MaterialTheme.colorScheme.primary, size = 34.dp, iconSize = 16.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    "Khớp khoản nợ của ${debt.name}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                                Text(
                                    "Bù cho ${debt.meals.size} bữa · tổng ${formatVnd(debt.total)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                                )
                            }
                        }
                        Button(
                            onClick = { c.scope.launch { c.ledger.settleDebt(debt.name, tx.id) } },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(AppIcons.Check, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("${debt.name} trả ${debt.meals.size} bữa còn nợ", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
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

/**
 * Một người trong nhóm: ảnh chữ cái, tên, trạng thái trả và số tiền — gọn đẹp kể cả với tên dài.
 * @param paid true = đã trả bạn, false = còn nợ bạn, null = chỉ đưa cho người khác (app không theo dõi).
 */
@Composable
private fun PersonLine(
    name: String,
    avatar: String,
    amount: Long,
    paid: Boolean?,
    zeroTag: String? = null,
    status: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val settled = paid == true
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (settled) Color.Transparent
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
                color = if (settled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (settled) FontWeight.Normal else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                status ?: if (settled) "Đã trả" else "Chưa trả · chạm để ghi nhận",
                style = MaterialTheme.typography.labelSmall,
                color = when (paid) {
                    true -> palette.income
                    false -> palette.warning
                    null -> MaterialTheme.colorScheme.primary
                },
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (zeroTag != null) {
            StatusPill(zeroTag, palette.income, background = palette.incomeContainer)
        } else {
            AmountText(
                amount = amount,
                style = MaterialTheme.typography.titleSmall,
                color = if (settled) palette.income else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                respectPrivacy = false,
            )
        }
    }
}

private fun nameOf(names: List<String>, i: Int) = names.getOrNull(i).orEmpty().ifEmpty { "Người ${i + 2}" }

/** Khoản không có trong sổ lúc này: nội dung, của ai, số tiền. */
@Composable
private fun OutsideLine(
    label: String,
    who: String,
    amount: Long,
    modifier: Modifier = Modifier,
    isMine: Boolean = false,
    avatar: String? = null,
    onRemove: (() -> Unit)? = null,
) {
    val palette = LocalPalette.current
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            onRemove == null -> Box(Modifier.size(7.dp).border(1.5.dp, palette.transfer, CircleShape))
            isMine -> IconSquircle(AppIcons.Wallet, palette.expense, size = 34.dp, iconSize = 16.dp)
            avatar != null -> PersonAvatar(avatar, size = 34.dp)
            else -> IconSquircle(AppIcons.Users, palette.transfer, size = 34.dp, iconSize = 16.dp)
        }
        Column(Modifier.weight(1f).padding(vertical = if (onRemove == null) 0.dp else 9.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                label.ifBlank { "Khoản khác" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (onRemove != null) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(who, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        AmountText(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, respectPrivacy = false)
        if (onRemove != null) {
            IconButton(onRemove, Modifier.size(34.dp)) {
                Icon(AppIcons.Trash, "Bỏ $label", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** "Lan đưa bạn 200.000 đ"; phân biệt trực quan chiều bạn phải đưa, bạn nhận về, và cấn trừ giữa bạn bè. */
@Composable
private fun TransferLines(transfers: List<Splits.Transfer>, names: List<String>, limit: Int = Int.MAX_VALUE) {
    val palette = LocalPalette.current
    fun who(i: Int?) = if (i == null) "bạn" else nameOf(names, i)
    // Một người đưa cho hai nơi thì gộp một dòng theo tổng, để thấy ai cũng trả như nhau.
    val sorted = transfers.groupBy { it.from }.values.sortedBy { if (it.first().from == null) 0 else if (it.size > 1) 1 else if (it.first().to == null) 2 else 3 }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        sorted.take(limit).forEach { list ->
            val t = list.first()
            val iPay = t.from == null
            val iReceive = list.any { it.to == null }
            val icon = when {
                iPay -> AppIcons.ArrowUpRight
                iReceive -> AppIcons.ArrowDownLeft
                else -> AppIcons.SwapHorizontal
            }
            val tint = when {
                iPay -> palette.warning
                iReceive -> palette.income
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val rowBg = if (iPay) palette.warningContainer.copy(alpha = if (palette.isDark) 0.35f else 0.55f) else Color.Transparent
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(rowBg)
                    .padding(horizontal = if (iPay) 8.dp else 2.dp, vertical = if (iPay) 6.dp else 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
                Text(
                    "${who(t.from).replaceFirstChar(Char::uppercase)} đưa " +
                        if (list.size == 1) who(t.to) else list.joinToString(" + ") { "${who(it.to)} ${formatVnd(it.amount)}" },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (iPay) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                AmountText(
                    list.sumOf { it.amount },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (iPay) palette.warning else if (iReceive) palette.income else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    respectPrivacy = false,
                )
            }
        }
        if (sorted.size > limit) Hint("và ${sorted.size - limit} người nữa")
    }
}

/** Phần mình muốn tự chịu, trừ ra trước khi chia đều. */
@Composable
private fun SoloPill(solo: Long, modifier: Modifier = Modifier, onClick: () -> Unit) = StatusPill(
    text = if (solo > 0) "Bạn trả riêng ${formatVnd(solo)} · sửa" else "Có khoản tôi trả riêng…",
    color = if (solo > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    background = if (solo > 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (LocalPalette.current.isDark) 0.55f else 0.72f)
    else MaterialTheme.colorScheme.surfaceContainerHigh,
    icon = if (solo > 0) AppIcons.EditPen else AppIcons.UserCard,
    modifier = modifier,
    onClick = onClick,
)

@Composable
private fun SoloDialog(initial: Long, total: Long, people: Int, replaces: Boolean, onClose: () -> Unit, onSave: (Long) -> Unit) {
    val palette = LocalPalette.current
    var digits by remember { mutableStateOf(if (initial > 0) initial.toString() else "") }
    val amount = digits.toLongOrNull() ?: 0
    val sharedPool = (total - amount).coerceAtLeast(0)
    val eachShare = if (people >= 2 && amount in 1..total) Splits.share(sharedPool, people) else 0L
    val myTotal = if (people >= 2 && amount in 1..total) amount + (sharedPool - Splits.owed(sharedPool, people)) else 0L

    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Tôi trả riêng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Hint("Khoản bạn tự chịu riêng được trừ ra trước; phần còn lại mới chia đều cho cả nhóm (gồm bạn).")
                MoneyInputField("Số tiền bạn trả riêng", digits, { digits = it })
                if (amount > total) {
                    Text(
                        "Không thể vượt tổng cả bữa (${formatVnd(total)}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (amount > 0 && people >= 2) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.42f else 0.58f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            MoneyLine("Phần chia đều ($people người)", sharedPool)
                            MoneyLine("Mỗi người khác chịu", eachShare, valueColor = MaterialTheme.colorScheme.primary)
                            MoneyLine("Tổng phần của bạn", myTotal, bold = true)
                        }
                    }
                }
                if (replaces) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.warningContainer.copy(alpha = if (palette.isDark) 0.4f else 0.6f),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AppIcons.AlertTriangle, null, tint = palette.warning, modifier = Modifier.size(14.dp))
                            Text(
                                "Số đã nhập riêng cho từng người sẽ chuyển về chia đều phần còn lại.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                if (initial > 0) {
                    TextButton(
                        onClick = { onSave(0) },
                        modifier = Modifier.align(Alignment.Start),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    ) { Text("Bỏ phần trả riêng này", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = { Button({ onSave(amount) }, enabled = amount in 1..total, shape = RoundedCornerShape(12.dp)) { Text("Lưu") } },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}

/** Thêm một khoản chưa có trong sổ: chọn rõ Tiền mặt của tôi hoặc Người khác trả hộ. @param onSave người trả null là mình. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OutsideSheet(
    names: List<String>,
    frequent: List<String>,
    onClose: () -> Unit,
    onSave: (String?, Long, String) -> Unit,
) {
    val palette = LocalPalette.current
    var digits by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var mine by remember { mutableStateOf(true) }
    var who by remember { mutableStateOf("") }
    val amount = digits.toLongOrNull() ?: 0
    val people = remember { (names.filter { it.isNotEmpty() } + frequent).distinctBy { it.foldVietnamese() }.take(10) }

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
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(
                    icon = if (mine) AppIcons.Wallet else AppIcons.Users,
                    tint = if (mine) palette.expense else palette.transfer,
                    size = 42.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Thêm khoản ngoài sổ", style = MaterialTheme.typography.headlineSmall)
                    Hint("Tiền mặt bạn trả hoặc khoản bạn bè đã trả hộ")
                }
            }

            Column(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Chọn 2 chế độ rõ ràng: Tiền mặt của tôi / Người khác trả
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(true to "Tiền mặt của tôi", false to "Người khác trả").forEach { (isMine, title) ->
                        val active = mine == isMine
                        val activeBg = if (isMine) MaterialTheme.colorScheme.primary else palette.transfer
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) activeBg else Color.Transparent)
                                .clickable { mine = isMine }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !mine,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (people.isNotEmpty()) {
                            Text("Ai đã trả?", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                people.forEach { name ->
                                    StyledFilterChip(
                                        selected = who == name,
                                        label = name,
                                        onClick = { who = if (who == name) "" else name },
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = who,
                            onValueChange = { who = it.replace(";", "").take(30) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Tên người đã trả") },
                            placeholder = { Text("Ví dụ: Nam, Linh…") },
                            leadingIcon = { Icon(AppIcons.UserCard, null, Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (who.isNotEmpty()) {
                                    IconButton({ who = "" }) { Icon(Icons.Default.Close, "Xóa tên", Modifier.size(17.dp)) }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                            colors = appTextFieldColors(),
                        )
                    }
                }

                MoneyInputField("Số tiền", digits, { digits = it })

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.replace(";", ",").take(60) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Khoản gì?") },
                    placeholder = { Text(if (mine) "Ví dụ: Gửi xe, trà đá, tiền mặt…" else "Ví dụ: Taxi, bia, tráng miệng…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    colors = appTextFieldColors(),
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = (if (mine) MaterialTheme.colorScheme.primaryContainer else palette.transferContainer).copy(alpha = if (palette.isDark) 0.4f else 0.62f),
                    border = BorderStroke(1.dp, (if (mine) MaterialTheme.colorScheme.primary else palette.transfer).copy(alpha = 0.25f)),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (mine) AppIcons.Wallet else AppIcons.Users,
                            null,
                            tint = if (mine) MaterialTheme.colorScheme.primary else palette.transfer,
                            modifier = Modifier.size(17.dp),
                        )
                        Text(
                            if (mine) "Khoản tiền mặt của bạn: app sẽ ghi thêm 1 khoản chi vào sổ và cộng vào nhóm chia này."
                            else "Không phải tiền của bạn: không tính vào chi tiêu, chỉ cộng vào tổng bữa và trừ vào phần người đó phải trả.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.subtleDivider)
            Button(
                onClick = { onSave(if (mine) null else who.trim(), amount, label.trim().ifEmpty { if (mine) "Tiền mặt" else "Khoản khác" }) },
                enabled = amount > 0 && (mine || who.isNotBlank()),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    if (mine) "Thêm khoản tiền mặt" else "Thêm khoản ${who.trim().ifEmpty { "người khác" }} trả",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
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
                            "Mỗi người ${formatVnd(Splits.share(amount, people))}",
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
private fun SharesSheet(tx: TransactionEntity, itemCount: Int, onClose: () -> Unit, onSave: (List<Long>, List<String>, List<Int?>) -> Unit) {
    val palette = LocalPalette.current
    val extras = remember(tx) { Splits.extrasOf(tx) }
    val total = Splits.totalOf(tx)
    var digits by remember {
        mutableStateOf(Splits.portionsOf(tx).ifEmpty { List((tx.people - 1).coerceAtLeast(1)) { 0L } }.map { if (it > 0) it.toString() else "" })
    }
    var names by remember { mutableStateOf(Splits.namesOf(tx).let { known -> List(digits.size) { known.getOrElse(it) { "" } } }) }
    var origins by remember { mutableStateOf<List<Int?>>(digits.indices.toList()) }
    val amounts = digits.map { it.toLongOrNull() ?: 0 }
    val othersSum = amounts.sum()
    val mine = total - othersSum
    val isOver = mine < 0
    val problem = when {
        isOver -> "Tổng đang vượt khoản chi ${formatVnd(-mine)}."
        extras.isEmpty() && amounts.any { it <= 0 } -> "Nhập số tiền cho từng người, hoặc bỏ người không phải trả."
        else -> null
    }
    val othersRatio by animateFloatAsState(
        targetValue = if (total > 0) (othersSum.toFloat() / total).coerceIn(0f, 1f) else 0f,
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
                        Text("Chia ${formatVnd(total)}", style = MaterialTheme.typography.headlineSmall)
                        Hint(
                            (if (itemCount > 1) "Tổng $itemCount khoản · " else "") +
                                "${digits.size + 1} người · nhập phần từng người, app tự tính phần bạn" +
                                if (extras.isNotEmpty()) ". Số ai đã trả hộ được trừ sau." else "",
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
                                    val even = Splits.evenPortion(tx, digits.size + 1)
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
                                "Mọi người chịu: ${formatVnd(othersSum)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Tổng: ${formatVnd(total)}",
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
                                if (digits.size > 1 && extras.none { it.payer == origins[i] }) {
                                    IconButton({ digits = digits.filterIndexed { j, _ -> j != i }; names = names.filterIndexed { j, _ -> j != i }; origins = origins.filterIndexed { j, _ -> j != i } }, Modifier.size(34.dp)) {
                                        Icon(AppIcons.Trash, "Bỏ người này", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            MoneyInputField(
                                label = extras.filter { it.payer == origins[i] }.sumOf { it.amount }.let { if (it > 0) "Phần phải chịu · đã trả hộ ${formatVnd(it)}" else "Phần phải chịu" },
                                digits = value,
                                onDigitsChange = { next -> digits = digits.mapIndexed { j, old -> if (j == i) next else old } },
                                presets = emptyList(),
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { digits = digits + ""; names = names + ""; origins = origins + null },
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
                onClick = { onSave(amounts, names, origins) },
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

/** App nhắn tin có nút riêng khi máy đã cài; app khác vẫn gửi được qua bảng chia sẻ của máy. */
private val CHAT_APPS = listOf("Zalo" to "com.zing.zalo", "Messenger" to "com.facebook.orca")

/** Xem và sửa tin nhắn trong khung bong bóng chat trước khi gửi; app không tự gửi đi đâu. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageSheet(
    title: String,
    /** Soạn mẫu tin nhắn với tài khoản nhận tiền. */
    template: (String) -> String,
    /** Các kiểu nội dung (vd: Đầy đủ / Gọn / Chưa trả); rỗng thì chỉ dùng [template]. */
    modes: List<Pair<String, (String) -> String>> = emptyList(),
    onClose: () -> Unit,
) {
    val c = rememberContainer()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalPalette.current
    val own by observe { it.observeOwnAccounts() }
    var modeIndex by remember { mutableIntStateOf(0) }
    val activeTemplate = modes.getOrNull(modeIndex)?.second ?: template
    var account by remember { mutableStateOf(c.settings.receiveAccount) }
    var editingAccount by remember { mutableStateOf(account.isBlank()) }
    var text by remember { mutableStateOf(activeTemplate(account)) }
    val defaultText = remember(modeIndex, account) { activeTemplate(account) }
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800)
            copied = false
        }
    }

    // Chỉ thay dòng tài khoản (giữ đúng khoảng trống 1 dòng phía trên) để không mất chữ người dùng đã sửa.
    val setAccount = { next: String ->
        val rest = if (account.isBlank()) text.trimEnd() else text.replace(SplitMessage.accountLine(account), "").trimEnd()
        text = if (next.isBlank()) rest else "$rest\n\n${SplitMessage.accountLine(next)}"
        account = next
    }
    val known = remember(own) {
        own.mapNotNull { a -> TransferMatcher.accountDigits(a.value)?.let { listOfNotNull(a.bank?.label, it).joinToString(" ") } }.distinct()
    }
    val copyNow = {
        c.settings.receiveAccount = account
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Chia tiền", text))
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        copied = true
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
                    Hint("Xem trước, chạm để sửa rồi gửi ngay")
                }
            }

            if (modes.size > 1) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    modes.forEachIndexed { idx, (label, gen) ->
                        StyledFilterChip(
                            selected = idx == modeIndex,
                            label = label,
                            onClick = {
                                if (idx != modeIndex) {
                                    modeIndex = idx
                                    text = gen(account)
                                }
                            },
                        )
                    }
                }
            }

            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Khung xem trước kiểu bong bóng tin nhắn — chạm trực tiếp để sửa
                Surface(
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (palette.isDark) 0.34f else 0.22f)),
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(AppIcons.EditPen, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                                Text(
                                    "Xem trước · chạm để sửa",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (text != defaultText) {
                                StatusPill(
                                    text = "Đặt lại mẫu",
                                    color = MaterialTheme.colorScheme.primary,
                                    icon = AppIcons.Undo,
                                    onClick = { text = defaultText },
                                )
                            }
                        }
                        HorizontalDivider(color = palette.subtleDivider)
                        BasicTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 21.sp,
                                fontFeatureSettings = "tnum",
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        )
                    }
                }

                // Thanh tài khoản nhận tiền gọn 1 dòng khi đã lưu; chạm "Đổi" để mở rộng chỉnh sửa.
                if (account.isNotBlank() && !editingAccount) {
                    Surface(
                        onClick = { editingAccount = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(AppIcons.Bank, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                            Text(
                                account.trim(),
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            StatusPill("Đổi STK", MaterialTheme.colorScheme.primary)
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Tài khoản nhận tiền",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (account.isNotBlank()) {
                                    StatusPill(
                                        "Xong",
                                        palette.income,
                                        background = palette.incomeContainer,
                                        icon = AppIcons.Check,
                                        onClick = {
                                            c.settings.receiveAccount = account
                                            editingAccount = false
                                        },
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = account,
                                onValueChange = { setAccount(it.replace("\n", " ").take(120)) },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("MB 0123456789 NGUYEN VAN A") },
                                leadingIcon = { Icon(AppIcons.Bank, null, Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (account.isNotEmpty()) {
                                        IconButton({ setAccount("") }) { Icon(Icons.Default.Close, "Xóa tài khoản", Modifier.size(17.dp)) }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = palette.cardSurface,
                                    unfocusedContainerColor = palette.cardSurface,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = palette.cardBorder,
                                ),
                            )
                            if (known.isNotEmpty()) {
                                Choices(known, account.trim(), { it }) {
                                    setAccount(it)
                                    c.settings.receiveAccount = it
                                }
                            }
                        }
                    }
                }

                ReceiveQr(account) {
                    setAccount(it)
                    c.settings.receiveAccount = it
                    editingAccount = false
                }
            }

            HorizontalDivider(color = palette.subtleDivider)
            val share = { app: String? ->
                c.settings.receiveAccount = account
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                try {
                    context.startActivity(if (app == null) Intent.createChooser(send, "Gửi tin nhắn") else send.setPackage(app))
                    onClose()
                } catch (_: ActivityNotFoundException) {
                    context.toast("Không mở được app này, hãy chọn App khác hoặc Sao chép.")
                }
            }
            val chats = remember { CHAT_APPS.filter { (_, app) -> Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(app).resolveActivity(context.packageManager) != null } }
            if (chats.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    chats.forEach { (label, app) ->
                        val brandColor = when (app) {
                            "com.zing.zalo" -> Color(0xFF0068FF)
                            "com.facebook.orca" -> Color(0xFF5B5CE6)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Button(
                            onClick = { share(app) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            enabled = text.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = brandColor, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                        ) {
                            Icon(AppIcons.Send, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = copyNow,
                        enabled = text.isNotBlank(),
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (copied) palette.income else palette.cardBorder),
                    ) {
                        AnimatedContent(copied, label = "copy_state") { done ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    if (done) AppIcons.Check else AppIcons.Copy,
                                    null,
                                    tint = if (done) palette.income else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    if (done) "Đã chép" else "Sao chép",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (done) palette.income else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = { share(null) },
                        modifier = Modifier.weight(1f).height(44.dp),
                        enabled = text.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(AppIcons.ArrowUpRight, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("App khác…", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = copyNow,
                        enabled = text.isNotBlank(),
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (copied) palette.income else palette.cardBorder),
                    ) {
                        AnimatedContent(copied, label = "copy_state_fallback") { done ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Icon(
                                    if (done) AppIcons.Check else AppIcons.Copy,
                                    null,
                                    tint = if (done) palette.income else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    if (done) "Đã chép" else "Sao chép",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (done) palette.income else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    Button(
                        onClick = { share(null) },
                        modifier = Modifier.weight(1f).height(50.dp),
                        enabled = text.isNotBlank(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(AppIcons.Send, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Gửi qua app…", style = MaterialTheme.typography.titleSmall)
                    }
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
