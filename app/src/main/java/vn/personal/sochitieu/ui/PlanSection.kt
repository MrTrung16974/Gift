package vn.personal.sochitieu.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.PlanDue
import vn.personal.sochitieu.domain.PlanEntry
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.displayVnd
import java.time.LocalDate

/** Dòng đầu trang báo cáo tháng: thu vào, trừ cố định, trừ đã dùng, còn lại bao nhiêu. */
@Composable
fun PlanHero(plan: MonthPlan, needsReview: Int, today: LocalDate? = null) = HeroBannerCard {
    val palette = LocalPalette.current
    val faded = Color.White.copy(alpha = 0.85f)
    val hidden = LocalHideAmounts.current
    val deficit = plan.left < 0 && plan.income > 0

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when {
                    plan.left >= 0 -> "Còn được dùng trong tháng"
                    plan.income == 0L -> "Cần có trong tháng"
                    else -> "Đang thiếu trong tháng"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = faded,
                modifier = Modifier.weight(1f),
            )
            when {
                deficit -> StatusPill("Thiếu lương", Color.White, background = palette.alarmFill)
                plan.income > 0 -> {
                    val leftPct = (plan.left * 100 / plan.income).toInt().coerceIn(0, 100)
                    StatusPill("Còn $leftPct%", Color.White, background = Color.White.copy(alpha = 0.18f))
                }
            }
        }

        AmountText(
            amount = kotlin.math.abs(plan.left),
            prefix = if (deficit) "−" else "",
            style = MaterialTheme.typography.displaySmall,
            color = if (deficit) Color(0xFFFCA5A5) else Color.White,
            fontWeight = FontWeight.Bold,
        )

        if (today != null && plan.income > 0 && plan.left > 0) {
            val perDay = plan.perDay(today)
            val daysLeft = plan.daysLeft(today)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.15f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (perDay > 0) AppIcons.Sparkles else AppIcons.Savings,
                        contentDescription = null,
                        tint = Color(0xFF6EE7B7),
                        modifier = Modifier.size(18.dp),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (perDay > 0) "Mức tiêu gợi ý: ~${displayVnd(perDay, hidden)}/ngày"
                            else "Phần còn lại dành cho để dành, đầu tư",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (perDay > 0) {
                            Text(
                                if (plan.toSave > 0) "Còn $daysLeft ngày · đã trừ ${displayVnd(plan.toSave, hidden)} định để dành, đầu tư"
                                else "Chia đều cho $daysLeft ngày còn lại của tháng",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        }

        if (plan.income == 0L) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color.White.copy(alpha = 0.15f)) {
                Text(
                    "Tháng này chưa có tiền lương. Khi có lương, kế hoạch sẽ tự chia.",
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFDE68A),
                )
            }
        }

        // Bảng tóm tắt kính mờ bên trong Hero
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.11f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroRow(
                    label = "Tiền lương",
                    amount = plan.income,
                    sign = "+",
                    color = Color(0xFF6EE7B7),
                    detail = if (plan.otherIncome > 0) "Chưa kể ${displayVnd(plan.otherIncome, hidden)} thưởng, thu khác" else null,
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                HeroRow(
                    label = "Phải đóng",
                    amount = plan.fixedFromSalary,
                    sign = "−",
                    color = Color.White,
                    detail = "Đã đóng ${displayVnd((plan.fixedPaid - plan.fixedFromExtra).coerceAtLeast(0), hidden)}" +
                        if (plan.fixedFromExtra > 0) "\nChưa kể ${displayVnd(plan.fixedFromExtra, hidden)} lấy từ thưởng, thu khác" else "",
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                HeroRow(
                    label = "Đã chi và để dành",
                    amount = plan.flexibleUsed - plan.fromExtra,
                    sign = "−",
                    color = Color.White,
                    detail = listOfNotNull(
                        if (plan.fromExtra > 0) "Chưa kể ${displayVnd(plan.fromExtra, hidden)} lấy từ thưởng, thu khác" else null,
                        if (plan.waiting > 0) "Đang chờ người khác trả lại ${displayVnd(plan.waiting, hidden)}" else null,
                    ).joinToString("\n").ifEmpty { null },
                )
                if (plan.returned != 0L) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                    HeroRow(
                        label = "Tiền trả lại",
                        amount = kotlin.math.abs(plan.returned),
                        sign = if (plan.returned > 0) "+" else "−",
                        color = if (plan.returned > 0) Color(0xFF6EE7B7) else Color.White,
                        detail = if (plan.returned > 0) "Trả cho khoản chi tháng khác, trả dư hoặc hoàn tiền" else "Nhận ở tháng khác nên tính vào tháng đó",
                    )
                }
                if (plan.flexibleDue > 0) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                    HeroRow(
                        label = "Định kỳ sắp phải đóng",
                        amount = plan.flexibleDue,
                        sign = "−",
                        color = Color.White,
                        detail = if (plan.flexibleSetAside > 0) "Gồm ${displayVnd(plan.flexibleSetAside, hidden)} để ra cho kỳ 6 tháng, 1 năm" else null,
                    )
                }
            }
        }

        if (needsReview > 0) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFD97706).copy(alpha = 0.38f)) {
                Text(
                    "Có $needsReview giao dịch chưa xác nhận, chưa tính vào đây.",
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFEF3C7),
                )
            }
        }
    }
}

@Composable
private fun HeroRow(label: String, amount: Long, sign: String, color: Color, detail: String? = null) =
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f))
            if (detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.72f))
        }
        AmountText(
            amount = amount,
            prefix = if (amount > 0) sign else "",
            style = MaterialTheme.typography.titleSmall,
            color = color,
            fontWeight = FontWeight.Bold,
        )
    }

/** Mỗi khoản một con số chính: khoản cố định là số phải đóng, khoản còn lại là số còn được tiêu. */
@Composable
fun PlanCard(plan: MonthPlan, onPickIncome: () -> Unit, onOpen: (Long) -> Unit, onEdit: () -> Unit) = GlassCard {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    fun money(amount: Long) = displayVnd(amount, hidden)
    val (fixed, flexible) = plan.lines.partition { it.isFixed }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(AppIcons.PieChart, MaterialTheme.colorScheme.primary, size = 40.dp, iconSize = 19.dp)
        Column(Modifier.weight(1f)) {
            Text("Chia lương tháng này", style = MaterialTheme.typography.titleMedium)
            Hint("Chạm vào từng khoản để xem giao dịch bên trong")
        }
        FilledTonalButton(
            onClick = onEdit,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(AppIcons.EditPen, null, Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text("Sửa", style = MaterialTheme.typography.labelLarge)
        }
    }

    if (plan.income + plan.otherIncome > 0) {
        Spacer(Modifier.height(12.dp))
        Surface(
            onClick = onPickIncome,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(
                    icon = AppIcons.ArrowDownLeft,
                    tint = if (plan.income > 0) palette.income else palette.warning,
                    size = 34.dp,
                    iconSize = 16.dp,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        if (plan.income > 0) "Đem chia ${money(plan.income)} tiền lương" else "Chưa thấy tiền lương tháng này",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (plan.otherIncome > 0) {
                        val spentExtra = plan.fixedFromExtra + plan.fromExtra
                        Hint("Để riêng ${money(plan.otherIncome)} thưởng và thu khác" + if (spentExtra > 0) ", đã dùng ${money(spentExtra)}" else "")
                    } else {
                        Hint("Chạm để chọn khoản thu đem chia")
                    }
                }
                StatusPill("Chọn", MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (fixed.isNotEmpty() || plan.otherBills > 0) {
        Spacer(Modifier.height(14.dp))
        PlanStepHeader(
            step = 1,
            title = "Phải đóng",
            detail = "Giữ riêng ${money(plan.fixedFromSalary)} tiền lương, không tiêu vào",
            badge = money(plan.fixedFromSalary),
        )
        Spacer(Modifier.height(4.dp))
        fixed.forEachIndexed { idx, line ->
            if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
            // Phần trả bằng thưởng, thu khác tính riêng, không nằm trong số của lương.
            val cost = maxOf(line.planned, line.used + line.due) - line.fromExtra
            val paid = (line.used - line.fromExtra).coerceAtLeast(0)
            val visual = categoryVisual(line.group.name, palette, isBill = true)
            PlanRow(
                name = line.group.name,
                icon = visual.icon,
                accent = visual.color,
                value = money(cost),
                done = paid,
                total = cost,
                detail = "Đã đóng ${money(paid)}${countText(line.entries)}" + if (cost > line.planned) ", vượt ${money(cost - line.planned)} so với dự định" else "",
                warn = line.isShort,
                onClick = { onOpen(line.group.id) },
                note = extraNote(line.fromExtra, ::money),
            )
        }
        if (plan.otherBills > 0) {
            if (fixed.isNotEmpty()) HorizontalDivider(color = palette.subtleDivider)
            PlanRow(
                name = "Khoản định kỳ khác",
                icon = AppIcons.CalendarCheck,
                accent = palette.categoryColors[5],
                value = money(plan.otherBills),
                done = plan.otherBillsPaid,
                total = plan.otherBills,
                detail = "Đã đóng ${money(plan.otherBillsPaid)}${countText(plan.otherEntries)}",
                onClick = { onOpen(PLAN_OTHER_BILLS) },
                note = listOfNotNull(
                    plan.otherDues.filterNot { it.setAside }.takeIf { it.isNotEmpty() }
                        ?.joinToString("\n", "Chưa đóng:\n") { "${it.bill.name} ${money(it.amount)}" },
                    if (plan.otherSetAside > 0) "Có ${money(plan.otherSetAside)} để dành cho kỳ 6 tháng, 1 năm" else null,
                ).joinToString("\n").ifEmpty { null },
            )
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = palette.subtleDivider)
    } else {
        Spacer(Modifier.height(14.dp))
    }

    // Chưa có tiền để chia thì chỉ hiện khoản đã phát sinh, tránh một loạt dòng 0 đ.
    val canSplit = plan.pool > 0
    PlanStepHeader(
        step = 2,
        title = "Chi tiêu và để dành",
        detail = if (canSplit) "Có ${money(plan.pool)} sau khi trừ phần phải đóng" else null,
        badge = if (canSplit) money(plan.pool) else null,
    )

    if (!canSplit) {
        Spacer(Modifier.height(8.dp))
        val msg = when {
            plan.income == 0L -> if (plan.otherIncome > 0) "Chưa có tiền lương nên chưa chia. Bấm Chọn ở trên nếu khoản thu nào là lương."
            else "Chưa có tiền lương nên chưa chia. Có lương, app sẽ tự chia."
            plan.pool == 0L -> "Tiền lương vừa đủ phần phải đóng nên không còn để chia."
            else -> "Tiền lương còn thiếu ${money(-plan.pool)} mới đủ phần phải đóng nên chưa chia."
        }
        NoticeBanner(
            icon = if (plan.pool < 0) AppIcons.AlertTriangle else AppIcons.PieChart,
            tint = if (plan.pool < 0) palette.warning else MaterialTheme.colorScheme.primary,
            container = if (plan.pool < 0) palette.warningContainer else MaterialTheme.colorScheme.primaryContainer,
            title = if (plan.pool < 0) "Chưa đủ để chia thêm" else "Chưa chia các khoản linh hoạt",
            detail = msg,
        )
    }

    Spacer(Modifier.height(4.dp))
    val activeFlexible = flexible.filter { it.planned > 0 || it.used > 0 || it.due > 0 }
    activeFlexible.forEachIndexed { idx, line ->
        val savings = line.group.isSavings
        // Để dành, đầu tư, quỹ: vượt phần được chia là tốt, nên hiện xanh.
        val buildsUp = line.buildsUp
        val spent = "${if (buildsUp) "Đã để dành" else "Đã dùng"} ${money((line.used - line.fromExtra).coerceAtLeast(0))}"
        val remaining = line.remaining + line.fromExtra
        val paidBack = line.entries.sumOf { minOf(it.tx.reimbursed, it.tx.amount) }
        val over = line.planned > 0 && remaining < 0 && !buildsUp
        val alarm = when {
            line.level == BudgetCalculator.NONE -> null
            line.remaining < 0 -> "ĐÃ VƯỢT"
            line.remaining == 0L -> "ĐÃ HẾT"
            else -> "SẮP HẾT"
        }
        val prevHadAlarm = idx > 0 && activeFlexible[idx - 1].level != BudgetCalculator.NONE
        if (idx > 0 && alarm == null && !prevHadAlarm) HorizontalDivider(color = palette.subtleDivider)
        val visual = if (savings) CategoryVisual(AppIcons.Savings, palette.income)
        else categoryVisual(line.group.name, palette)
        val savingsDone = buildsUp && line.planned > 0 && line.remaining <= 0

        PlanRow(
            name = line.group.name,
            icon = visual.icon,
            accent = visual.color,
            value = when {
                line.planned == 0L -> money(line.used + line.due - line.fromExtra)
                over -> "Vượt ${money(-remaining)}"
                savingsDone -> if (remaining < 0) "✓ Vượt ${money(-remaining)}" else "✓ Đã đủ"
                buildsUp -> "Cần thêm ${money(line.remaining)}"
                else -> "Còn ${money(remaining)}"
            },
            done = line.used + line.due - line.fromExtra,
            total = line.planned,
            detail = if (line.planned > 0) "$spent / ${money(line.planned)}" else "$spent, khoản này không được chia tiền",
            note = listOfNotNull(
                if (paidBack > 0) "Đã cộng lại ${money(paidBack)} người khác trả" else null,
                if (line.due > 0) "Đang giữ ${money(line.due)} cho khoản định kỳ" else null,
                extraNote(line.fromExtra, ::money),
            ).joinToString("\n").ifEmpty { null },
            warn = over || line.level != BudgetCalculator.NONE,
            positive = savingsDone,
            alarm = alarm,
            onClick = { onOpen(line.group.id) },
        )
    }
    if (plan.unassigned > 0) {
        if (activeFlexible.isNotEmpty()) HorizontalDivider(color = palette.subtleDivider)
        PlanRow(
            name = "Chưa xếp vào khoản nào",
            icon = AppIcons.AlertTriangle,
            accent = palette.warning,
            value = money(plan.unassigned),
            done = 0,
            total = 0,
            detail = "Chạm để xem và chọn mục cho từng giao dịch",
            warn = true,
            onClick = { onOpen(PLAN_UNASSIGNED) },
        )
    }
}

@Composable
private fun PlanStepHeader(step: Int, title: String, detail: String?, badge: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                step.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Bold,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
            if (detail != null) Hint(detail)
        }
        if (badge != null) {
            StatusPill(badge, MaterialTheme.colorScheme.primary)
        }
    }
}

/** [total] bằng 0 thì không vẽ thanh. */
@Composable
private fun PlanRow(
    name: String,
    icon: ImageVector,
    accent: Color,
    value: String,
    done: Long,
    total: Long,
    detail: String,
    note: String? = null,
    warn: Boolean = false,
    positive: Boolean = false,
    alarm: String? = null,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val red = if (alarm != null) palette.alarm else palette.critical
    val barColor = when {
        warn -> red
        positive -> palette.income
        else -> accent
    }
    val targetFraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "plan_bar_$name",
    )

    val frame = if (alarm == null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Xem giao dịch", onClick = onClick).padding(vertical = 9.dp)
    else Modifier
        .padding(vertical = 5.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(palette.alarmSurface)
        .border(1.dp, palette.alarmBorder, RoundedCornerShape(16.dp))
        .clickable(onClickLabel = "Xem giao dịch", onClick = onClick)
        .padding(12.dp)

    Column(Modifier.fillMaxWidth().then(frame), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconSquircle(
                icon = icon,
                tint = if (warn) red else accent,
                size = 38.dp,
                iconSize = 18.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (alarm != null) {
                        StatusPill(alarm, Color.White, background = palette.alarmFill)
                    }
                }
                FitText(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        warn -> red
                        positive -> palette.income
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    minFontSizeSp = 10f,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(18.dp),
            )
        }

        if (total > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.track),
            ) {
                if (animatedFraction > 0f) {
                    Box(
                        Modifier
                            .fillMaxWidth(animatedFraction.coerceAtLeast(0.025f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.78f), barColor))),
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                detail,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = if (warn) red.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (total > 0) {
                val pct = ((done * 100L) / total).coerceAtLeast(0L)
                Text(
                    if (pct > 999L) "999%+" else "$pct%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = when {
                        warn -> red
                        positive -> palette.income
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        if (note != null) {
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Các dòng không phải nhóm trong kế hoạch, dùng chung chỗ với mã nhóm. */
const val PLAN_OTHER_BILLS = -1L
const val PLAN_UNASSIGNED = -2L

private fun extraNote(amount: Long, money: (Long) -> String): String? =
    if (amount > 0) "Thêm ${money(amount)} từ thưởng, thu khác: tính riêng, không trừ vào lương" else null

private fun countText(entries: List<PlanEntry>) = if (entries.isEmpty()) "" else " · ${entries.size} giao dịch"

/** Mọi giao dịch và khoản chưa đóng làm nên con số của một dòng trong kế hoạch. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanEntriesSheet(
    plan: MonthPlan, key: Long, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>,
    onOpenTx: (Long) -> Unit, onClose: () -> Unit,
) {
    val container = rememberContainer()
    val hidden = LocalHideAmounts.current
    val palette = LocalPalette.current
    val line = plan.lines.find { it.group.id == key }
    val name: String
    val entries: List<PlanEntry>
    val dues: List<PlanDue>
    val headerVisual: CategoryVisual
    when {
        line != null -> {
            name = line.group.name
            entries = line.entries
            dues = line.dues
            headerVisual = if (line.group.isSavings) CategoryVisual(AppIcons.Savings, palette.income)
            else categoryVisual(line.group.name, palette, isBill = line.isFixed)
        }
        key == PLAN_OTHER_BILLS -> {
            name = "Khoản định kỳ khác"
            entries = plan.otherEntries
            dues = plan.otherDues
            headerVisual = CategoryVisual(AppIcons.CalendarCheck, palette.categoryColors[5])
        }
        key == PLAN_UNASSIGNED -> {
            name = "Chưa xếp vào khoản nào"
            entries = plan.unassignedEntries
            dues = emptyList()
            headerVisual = CategoryVisual(AppIcons.AlertTriangle, palette.warning)
        }
        else -> return
    }
    val categoryNames = remember(categories) { categories.associate { it.id to it.name } }
    val billNames = remember(bills) { bills.associate { it.id to it.name } }
    val savingColor = palette.categoryColors[6]

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(headerVisual.icon, headerVisual.color, size = 42.dp, iconSize = 20.dp)
                        Column(Modifier.weight(1f)) {
                            Text(name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Hint("Tháng ${plan.month.monthValue}/${plan.month.year} · chạm giao dịch để xem hoặc đổi mục")
                        }
                    }

                    // Thẻ tóm tắt tiến độ của khoản (khi có định mức chia)
                    if (line != null && line.planned > 0) {
                        val isAlarm = line.level != BudgetCalculator.NONE
                        val isOver = line.isShort && !line.buildsUp
                        val isPositive = line.buildsUp && line.remaining <= 0
                        val accent = when {
                            isAlarm -> palette.alarm
                            isOver -> palette.critical
                            isPositive -> palette.income
                            else -> headerVisual.color
                        }
                        val done = line.used + line.due
                        val pctRaw = ((done * 100L) / line.planned).coerceAtLeast(0L)
                        val pctLabel = if (pctRaw > 999L) "999%+" else "$pctRaw%"
                        val statusBadge = when {
                            isAlarm && line.remaining < 0 -> "ĐÃ VƯỢT $pctLabel"
                            isAlarm && line.remaining == 0L -> "ĐÃ HẾT $pctLabel"
                            isAlarm -> "SẮP HẾT $pctLabel"
                            isOver -> "VƯỢT $pctLabel"
                            isPositive -> "Đã đủ · $pctLabel"
                            else -> pctLabel
                        }
                        val frac by animateFloatAsState(
                            targetValue = (done.toFloat() / line.planned).coerceIn(0f, 1f),
                            animationSpec = tween(650, easing = FastOutSlowInEasing),
                            label = "entries_summary_bar",
                        )
                        GlassCard(
                            containerColor = if (isAlarm) palette.alarmSurface else palette.cardSurface,
                            borderColor = if (isAlarm) palette.alarmBorder else palette.cardBorder,
                            contentPadding = 14.dp,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Tiến độ tháng ${plan.month.monthValue}",
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    StatusPill(
                                        text = statusBadge,
                                        color = when {
                                            isAlarm || isOver -> Color.White
                                            isPositive -> palette.income
                                            else -> accent
                                        },
                                        background = when {
                                            isAlarm -> palette.alarmFill
                                            isOver -> palette.critical
                                            isPositive -> palette.incomeContainer
                                            else -> accent.copy(alpha = if (palette.isDark) 0.2f else 0.13f)
                                        },
                                        icon = if (isPositive) AppIcons.Check else null,
                                    )
                                }

                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            if (line.isFixed) "Dự định" else "Được chia",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        AmountText(line.planned, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            if (line.buildsUp) "Đã để dành" else "Đã dùng",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        AmountText(line.used, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            if (line.remaining < 0) "Vượt" else if (!line.buildsUp) "Còn lại" else if (line.remaining == 0L) "Đã đủ" else "Cần thêm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOver || isAlarm) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontWeight = if (isOver || isAlarm) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        AmountText(
                                            amount = kotlin.math.abs(line.remaining),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isOver || isAlarm) accent else if (isPositive) palette.income else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }

                                Box(
                                    Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)).background(palette.track),
                                ) {
                                    if (frac > 0f) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.78f), accent))),
                                        )
                                    }
                                }

                                if (line.due > 0 || line.fromExtra > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isAlarm) palette.cardSurface else MaterialTheme.colorScheme.surfaceContainerLow,
                                    ) {
                                        Column(
                                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            if (line.due > 0) {
                                                Text(
                                                    "Đang giữ ${displayVnd(line.due, hidden)} cho khoản định kỳ chưa đóng.",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (line.fromExtra > 0) {
                                                Text(
                                                    "Gồm ${displayVnd(line.fromExtra, hidden)} từ thưởng, thu khác · không trừ vào lương.",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (line != null && line.fromExtra > 0) {
                        Hint("Gồm ${displayVnd(line.fromExtra, hidden)} từ thưởng, thu khác: tính riêng, không trừ vào lương.")
                    }

                    EntriesHeader(
                        title = if (line?.buildsUp == true) "Đã để dành" else "Đã chi",
                        count = entries.size,
                        total = entries.sumOf { it.amount },
                    )
                    if (entries.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Hint(if (dues.isEmpty()) "Chưa có giao dịch nào trong tháng này." else "Tháng này chưa đóng khoản nào.", Modifier.fillMaxWidth().padding(16.dp))
                        }
                    }
                }
            }

            items(entries, key = { "${it.tx.id}_${it.tx.categoryId}" }) { (tx, amount) ->
                val isTransferFee = tx.type == TxType.TRANSFER
                val isBillTx = tx.billId != null && tx.billId in billNames
                val isSavingTx = tx.type == TxType.SAVING
                val isUncat = !isTransferFee && !isBillTx && !isSavingTx && tx.categoryId !in categoryNames
                val reason = when {
                    isTransferFee -> "Phí chuyển khoản"
                    isBillTx -> "Định kỳ: ${billNames[tx.billId]} ${tx.billMonth?.let(::monthText).orEmpty()}".trim()
                    isSavingTx -> if (amount < 0) "Rút tiết kiệm" else "Gửi tiết kiệm"
                    else -> categoryNames[tx.categoryId] ?: "Chưa chọn mục"
                }
                val (rowIcon, rowTint) = when {
                    isTransferFee -> AppIcons.SwapHorizontal to palette.transfer
                    isSavingTx -> AppIcons.Savings to savingColor
                    isBillTx -> AppIcons.CalendarCheck to palette.categoryColors[5]
                    else -> categoryVisual(categoryNames[tx.categoryId], palette).let { it.icon to it.color }
                }

                GlassCard(
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = 12.dp,
                    onClick = { onOpenTx(tx.id) },
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(rowIcon, rowTint, size = 36.dp, iconSize = 17.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                tx.content.ifBlank { "Không có nội dung" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Hint("${dateTimeText(tx.occurredAt)} · ${tx.bank.label}", maxLines = 1)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusPill(
                                    text = reason,
                                    color = if (isUncat) palette.warning else rowTint,
                                    background = if (isUncat) palette.warningContainer else rowTint.copy(alpha = if (palette.isDark) 0.18f else 0.11f),
                                )
                            }
                            if (kotlin.math.abs(amount) != tx.amount) {
                                Hint("Chỉ tính một phần của giao dịch ${displayVnd(tx.amount, hidden)}")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AmountText(
                                amount = kotlin.math.abs(amount),
                                prefix = if (amount < 0) "−" else "",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (amount < 0) palette.income else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Tiền gửi mặc định vào Tiết kiệm: cho chuyển sang quỹ này ngay tại đây.
            val deposits = if (line == null || !line.buildsUp || line.group.isSavings) emptyList()
            else plan.lines.filter { it.group.isSavings }.flatMap { it.entries }.filter { it.amount > 0 && it.tx.type == TxType.SAVING }
            if (line != null && deposits.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    EntriesHeader("Tiền gửi đang ở Tiết kiệm", deposits.size, deposits.sumOf { it.amount })
                    Hint("Khoản nào là gửi cho ${line.group.name} thì bấm chuyển sang.")
                }
                items(deposits, key = { "deposit_${it.tx.id}" }) { (tx, amount) ->
                    GlassCard(shape = RoundedCornerShape(18.dp), contentPadding = 12.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                AmountText(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(tx.content.ifBlank { "Không có nội dung" }, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Hint("${dateTimeText(tx.occurredAt)} · ${tx.bank.label}", maxLines = 1)
                            }
                            StatusPill(
                                text = "Chuyển vào đây",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = { container.scope.launch { container.ledger.setSavingGroup(tx.id, line.group.id) } },
                            )
                        }
                    }
                }
            }

            if (dues.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(6.dp))
                    EntriesHeader("Chưa đóng, đang giữ tiền", dues.size, dues.sumOf { it.amount })
                }
                items(dues, key = { "due_${it.bill.id}" }) { due ->
                    GlassCard(shape = RoundedCornerShape(18.dp), contentPadding = 12.dp) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconSquircle(
                                icon = if (due.setAside) AppIcons.Savings else AppIcons.CalendarCheck,
                                tint = if (due.setAside) savingColor else MaterialTheme.colorScheme.primary,
                                size = 36.dp,
                                iconSize = 17.dp,
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(due.bill.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                Hint(if (due.setAside) "Để ra tháng này cho kỳ ${due.bill.everyMonths} tháng" else "Hạn ngày ${due.bill.dueDay} · sửa ở tab Định kỳ")
                            }
                            AmountText(due.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntriesHeader(title: String, count: Int, total: Long) = Row(
    Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(
        Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        StatusPill("$count", MaterialTheme.colorScheme.primary)
    }
    AmountText(kotlin.math.abs(total), prefix = if (total < 0) "−" else "", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

/** Danh sách các khoản; chạm vào một khoản để sửa số tiền, tỷ lệ và những gì thuộc về nó. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanEditorSheet(groups: List<PlanGroupEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var editing by remember { mutableStateOf<PlanGroupEntity?>(null) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        AnimatedContent(targetState = editing, label = "plan_editor_step") { current ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (current != null) {
                    PlanGroupForm(
                        current, groups, categories, bills,
                        onBack = { editing = null },
                        onDelete = { c.scope.launch { c.ledger.deletePlanGroup(current.id) }; editing = null },
                    ) { group, categoryIds, billIds ->
                        c.scope.launch { c.ledger.savePlanGroup(group, categoryIds, billIds) }
                        editing = null
                    }
                } else {
                    val total = groups.filter { it.fixedAmount == null }.sumOf { it.percent }
                    val fixedCount = groups.count { it.fixedAmount != null }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconSquircle(AppIcons.PieChart, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Cách chia lương", style = MaterialTheme.typography.headlineSmall)
                            Hint("Chạm vào từng khoản để chỉnh sửa")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (fixedCount > 0) StatusPill("$fixedCount khoản cố định", MaterialTheme.colorScheme.primary)
                        StatusPill("Tổng tỷ lệ: $total% → quy 100%", palette.income, background = palette.incomeContainer)
                    }

                    Hint("Khoản cố định được trừ trước. Các tỷ lệ còn lại tự quy về 100% của phần còn lại, nên lương nhiều hay ít vẫn chia vừa hết.")

                    GlassCard(contentPadding = 12.dp) {
                        groups.forEachIndexed { i, g ->
                            val members = categories.filter { it.planGroupId == g.id }.map { it.name } + bills.filter { it.planGroupId == g.id }.map { it.name }
                            val visual = if (g.isSavings) CategoryVisual(AppIcons.Savings, palette.income)
                            else categoryVisual(g.name, palette, isBill = g.fixedAmount != null)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClickLabel = "Sửa") { editing = g }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                IconSquircle(visual.icon, visual.color, size = 36.dp, iconSize = 17.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(g.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                    Hint(
                                        (listOfNotNull("Tiền gửi tiết kiệm".takeIf { g.isSavings }) + members.distinct()).joinToString(", ").ifEmpty { "Chưa có mục nào" },
                                        maxLines = 2,
                                    )
                                }
                                if (g.fixedAmount != null) {
                                    AmountText(
                                        g.fixedAmount,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        respectPrivacy = false,
                                    )
                                } else {
                                    StatusPill(
                                        "${g.percent}%",
                                        if (g.percent > 0) visual.color else MaterialTheme.colorScheme.onSurfaceVariant,
                                        background = if (g.percent > 0) visual.color.copy(alpha = if (palette.isDark) 0.2f else 0.13f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (i < groups.lastIndex) HorizontalDivider(color = palette.subtleDivider)
                        }
                    }

                    OutlinedButton(
                        onClick = { editing = PlanGroupEntity(name = "") },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Thêm khoản mới")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanGroupForm(
    initial: PlanGroupEntity, groups: List<PlanGroupEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>,
    onBack: () -> Unit, onDelete: () -> Unit, onSave: (PlanGroupEntity, Set<Long>, Set<Long>) -> Unit,
) {
    val isNew = initial.id == 0L
    var name by remember { mutableStateOf(initial.name) }
    var fixed by remember { mutableStateOf(initial.fixedAmount != null) }
    var amount by remember { mutableStateOf(initial.fixedAmount?.toString().orEmpty()) }
    var percent by remember { mutableStateOf(initial.percent.toString()) }
    var categoryIds by remember { mutableStateOf(categories.filter { !isNew && it.planGroupId == initial.id }.map { it.id }.toSet()) }
    var billIds by remember { mutableStateOf(bills.filter { !isNew && it.planGroupId == initial.id }.map { it.id }.toSet()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val names = groups.associate { it.id to it.name }
    fun elsewhere(groupId: Long?) = names[groupId]?.takeIf { groupId != initial.id }?.let { " (ở $it)" }.orEmpty()

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Xóa khoản ${initial.name}?",
            message = "Giao dịch vẫn được giữ. Các mục thuộc khoản này sẽ thành chưa xếp.",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() },
        )
    }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onBack, Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Quay lại")
        }
        Text(if (isNew) "Thêm khoản mới" else "Sửa khoản", style = MaterialTheme.typography.headlineSmall)
    }

    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(40) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Tên khoản") },
        placeholder = { Text("Ví dụ: Nhà, Thực phẩm, Quỹ dự phòng…") },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = appTextFieldColors(),
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Kiểu phân bổ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Choices(listOf(false, true), fixed, { if (it) "Số tiền cố định" else "Theo tỷ lệ (%)" }) { fixed = it }
    }

    if (fixed) {
        MoneyInputField(
            label = "Số tiền mỗi tháng",
            digits = amount,
            onDigitsChange = { amount = it },
            presets = listOf("1 tr" to 1_000_000L, "3 tr" to 3_000_000L, "5 tr" to 5_000_000L, "10 tr" to 10_000_000L),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = percent,
                onValueChange = { percent = digitsOnly(it).take(3) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tỷ lệ chia") },
                suffix = { Text("%", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = appTextFieldColors(),
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(5, 10, 15, 20, 25, 30).forEach { pct ->
                    val active = percent == pct.toString()
                    Surface(
                        onClick = { percent = pct.toString() },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            "$pct%",
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }

    if (categories.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Mục chi thuộc khoản này", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { cat ->
                    val on = cat.id in categoryIds
                    StyledFilterChip(
                        selected = on,
                        label = cat.name + if (on) "" else elsewhere(cat.planGroupId),
                        onClick = { categoryIds = if (on) categoryIds - cat.id else categoryIds + cat.id },
                    )
                }
            }
            if (!isNew) {
                val c = rememberContainer()
                val scope = rememberCoroutineScope()
                var newName by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Thêm mục chi mới") },
                    placeholder = { Text("Ví dụ: Quà tặng, Sinh nhật…") },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val typed = newName
                                newName = ""
                                scope.launch { categoryIds = categoryIds + c.ledger.addCategory(typed, initial.id) }
                            },
                            enabled = newName.isNotBlank(),
                        ) { Icon(Icons.Default.Add, "Thêm mục") }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = appTextFieldColors(),
                )
            }
        }
    }

    if (bills.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Khoản định kỳ thuộc khoản này", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                bills.forEach { bill ->
                    val on = bill.id in billIds
                    StyledFilterChip(
                        selected = on,
                        label = bill.name + if (on) "" else elsewhere(bill.planGroupId),
                        onClick = { billIds = if (on) billIds - bill.id else billIds + bill.id },
                    )
                }
            }
        }
    }

    val money = amount.toLongOrNull() ?: 0
    val share = percent.toIntOrNull() ?: 0
    Button(
        onClick = {
            onSave(
                initial.copy(name = name.trim(), fixedAmount = if (fixed) money else null, percent = if (fixed) initial.percent else share),
                categoryIds, billIds,
            )
        },
        modifier = Modifier.fillMaxWidth().height(52.dp),
        enabled = name.isNotBlank() && (if (fixed) money > 0 else share <= 100),
        shape = RoundedCornerShape(16.dp),
    ) { Text("Lưu khoản", style = MaterialTheme.typography.titleMedium) }

    if (!isNew) {
        TextButton(
            onClick = { confirmDelete = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(AppIcons.Trash, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(6.dp))
            Text("Xóa khoản này", color = MaterialTheme.colorScheme.error)
        }
    }
}
