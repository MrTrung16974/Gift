package vn.personal.sochitieu.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.displayVnd

/** Dòng đầu trang báo cáo tháng: thu vào, trừ cố định, trừ đã dùng, còn lại bao nhiêu. */
@Composable
fun PlanHero(plan: MonthPlan, needsReview: Int) = HeroBannerCard {
    val faded = Color.White.copy(alpha = 0.85f)
    val hidden = LocalHideAmounts.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (plan.left >= 0) "Còn được dùng trong tháng" else if (plan.income == 0L) "Cần có trong tháng" else "Đang thiếu trong tháng", style = MaterialTheme.typography.bodyMedium, color = faded)
        AmountText(kotlin.math.abs(plan.left), style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
        if (plan.income == 0L) Text("Tháng này chưa có tiền lương.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFDE68A))
        HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
        HeroRow(
            "Tiền lương", plan.income, "+", Color(0xFF6EE7B7),
            if (plan.otherIncome > 0) "Chưa kể ${displayVnd(plan.otherIncome, hidden)} thưởng, thu khác" else null,
        )
        HeroRow("Phải đóng", plan.fixedCost, "−", Color.White, "Đã đóng ${displayVnd(plan.fixedPaid, hidden)}")
        HeroRow(
            "Đã chi và để dành", plan.flexibleUsed - plan.fromExtra, "−", Color.White,
            listOfNotNull(
                if (plan.fromExtra > 0) "Chưa kể ${displayVnd(plan.fromExtra, hidden)} để dành từ thưởng, thu khác" else null,
                if (plan.waiting > 0) "Đang chờ người khác trả lại ${displayVnd(plan.waiting, hidden)}" else null,
            ).joinToString("\n").ifEmpty { null },
        )
        if (plan.flexibleDue > 0) HeroRow(
            "Định kỳ sắp phải đóng", plan.flexibleDue, "−", Color.White,
            if (plan.flexibleSetAside > 0) "Gồm ${displayVnd(plan.flexibleSetAside, hidden)} để ra cho kỳ 6 tháng, 1 năm" else null,
        )
        if (needsReview > 0) {
            Text("Có $needsReview giao dịch chưa xác nhận, chưa tính vào đây.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
        }
    }
}

@Composable
private fun HeroRow(label: String, amount: Long, sign: String, color: Color, detail: String? = null) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            if (detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
        }
        AmountText(amount, prefix = if (amount > 0) sign else "", style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.Bold)
    }

/** Mỗi khoản một con số chính: khoản cố định là số phải đóng, khoản còn lại là số còn được tiêu. */
@Composable
fun PlanCard(plan: MonthPlan, onPickIncome: () -> Unit, onEdit: () -> Unit) = GlassCard {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    fun money(amount: Long) = displayVnd(amount, hidden)
    val (fixed, flexible) = plan.lines.partition { it.isFixed }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Chia lương tháng này", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onEdit) { Text("Sửa") }
    }
    if (plan.income + plan.otherIncome > 0) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (plan.income > 0) "Đem chia ${money(plan.income)} tiền lương" else "Chưa thấy tiền lương tháng này", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                if (plan.otherIncome > 0) Hint("Để riêng ${money(plan.otherIncome)} thưởng và thu khác")
            }
            TextButton(onPickIncome) { Text("Chọn") }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = palette.subtleDivider)
    }
    if (fixed.isNotEmpty() || plan.otherBills > 0) {
        SectionTitle("1. Phải đóng", "Giữ riêng ${money(plan.fixedCost)}, không tiêu vào")
        fixed.forEach { line ->
            val cost = maxOf(line.planned, line.used + line.due)
            PlanRow(
                line.group.name, money(cost), line.used, cost,
                "Đã đóng ${money(line.used)}" + if (cost > line.planned) ", vượt ${money(cost - line.planned)} so với dự định" else "",
                warn = cost > line.planned,
            )
        }
        if (plan.otherBills > 0) PlanRow(
            "Khoản định kỳ khác", money(plan.otherBills), plan.otherBillsPaid, plan.otherBills, "Đã đóng ${money(plan.otherBillsPaid)}",
            note = if (plan.otherSetAside > 0) "Có ${money(plan.otherSetAside)} để dành cho kỳ 6 tháng, 1 năm" else null,
        )
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = palette.subtleDivider)
    }
    // Chưa có tiền để chia thì chỉ hiện khoản đã phát sinh, tránh một loạt dòng 0 đ.
    val canSplit = plan.pool > 0
    SectionTitle(
        "2. Chi tiêu và để dành",
        when {
            canSplit -> "Có ${money(plan.pool)} sau khi trừ phần phải đóng"
            plan.income == 0L -> if (plan.otherIncome > 0) "Chưa có tiền lương nên chưa chia. Bấm Chọn ở trên nếu khoản thu nào là lương."
                else "Chưa có tiền lương nên chưa chia. Có lương, app sẽ tự chia."
            plan.pool == 0L -> "Tiền lương vừa đủ phần phải đóng nên không còn để chia."
            else -> "Tiền lương còn thiếu ${money(-plan.pool)} mới đủ phần phải đóng nên chưa chia."
        },
    )
    flexible.filter { it.planned > 0 || it.used > 0 || it.due > 0 }.forEach { line ->
        val savings = line.group.isSavings
        val spent = "${if (savings) "Đã để dành" else "Đã dùng"} ${money(line.used)}"
        val over = line.planned > 0 && line.remaining < 0 && !savings
        PlanRow(
            line.group.name,
            when {
                line.planned == 0L -> money(line.used + line.due)
                over -> "vượt ${money(-line.remaining)}"
                savings && line.remaining <= 0 -> "Đã đủ"
                savings -> "cần thêm ${money(line.remaining)}"
                else -> "còn ${money(line.remaining)}"
            },
            line.used + line.due, line.planned,
            if (line.planned > 0) "$spent trên ${money(line.planned)}" else "$spent, khoản này không được chia tiền",
            note = listOfNotNull(
                if (line.due > 0) "Đang giữ ${money(line.due)} cho khoản định kỳ" else null,
                if (savings && plan.fromExtra > 0) "Trong đó ${money(plan.fromExtra)} lấy từ thưởng, thu khác" else null,
            ).joinToString("\n").ifEmpty { null },
            warn = over || line.level != BudgetCalculator.NONE,
            alarm = when {
                line.level == BudgetCalculator.NONE -> null
                line.remaining < 0 -> "ĐÃ VƯỢT"
                line.remaining == 0L -> "ĐÃ HẾT"
                else -> "SẮP HẾT"
            },
        )
    }
    if (plan.unassigned > 0) PlanRow(
        "Chưa xếp vào khoản nào", money(plan.unassigned), 0, 0, "Chọn mục cho giao dịch ở phần bên dưới để vào đúng khoản", warn = true,
    )
}

@Composable
private fun SectionTitle(title: String, detail: String) = Column(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    Hint(detail)
}

/** [total] bằng 0 thì không vẽ thanh. */
@Composable
private fun PlanRow(name: String, value: String, done: Long, total: Long, detail: String, note: String? = null, warn: Boolean = false, alarm: String? = null) {
    val palette = LocalPalette.current
    val red = if (alarm != null) palette.alarm else palette.critical
    val frame = if (alarm == null) Modifier.padding(vertical = 8.dp)
    else Modifier.padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(palette.criticalContainer).border(1.5.dp, red, RoundedCornerShape(14.dp)).padding(12.dp)
    Column(Modifier.fillMaxWidth().then(frame), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (alarm != null) StatusPill(alarm, Color.White, background = palette.alarmFill)
            Text(
                value, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold,
                color = if (warn) red else Color.Unspecified,
            )
        }
        if (total > 0) Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(palette.track)) {
            val fraction = (done.toFloat() / total).coerceIn(0f, 1f)
            if (fraction > 0f) Box(
                Modifier.fillMaxWidth(fraction.coerceAtLeast(0.02f)).fillMaxHeight().clip(RoundedCornerShape(999.dp))
                    .background(if (warn) red else MaterialTheme.colorScheme.primary),
            )
        }
        listOfNotNull(detail, note).forEach {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Danh sách các khoản; chạm vào một khoản để sửa số tiền, tỷ lệ và những gì thuộc về nó. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanEditorSheet(groups: List<PlanGroupEntity>, categories: List<CategoryEntity>, bills: List<MonthlyBillEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    var editing by remember { mutableStateOf<PlanGroupEntity?>(null) }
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
            val current = editing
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
                Text("Cách chia tiền", style = MaterialTheme.typography.headlineSmall)
                Hint("Khoản cố định được trừ trước. Các tỷ lệ còn lại (tổng $total%) tự quy về 100% của phần còn lại, nên thu nhiều hay ít vẫn chia vừa hết.")
                GlassCard {
                    groups.forEachIndexed { i, g ->
                        val members = categories.filter { it.planGroupId == g.id }.map { it.name } + bills.filter { it.planGroupId == g.id }.map { it.name }
                        Row(
                            Modifier.fillMaxWidth().clickable(onClickLabel = "Sửa") { editing = g }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(g.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Hint(
                                    (listOfNotNull("Tiền gửi tiết kiệm".takeIf { g.isSavings }) + members.distinct()).joinToString(", ").ifEmpty { "Chưa có mục nào" },
                                    maxLines = 2,
                                )
                            }
                            if (g.fixedAmount != null) AmountText(g.fixedAmount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            else Text("${g.percent}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        if (i < groups.lastIndex) HorizontalDivider(color = LocalPalette.current.subtleDivider)
                    }
                }
                TextButton({ editing = PlanGroupEntity(name = "") }) { Text("Thêm khoản") }
            }
            Spacer(Modifier.height(16.dp))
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

    Text(if (isNew) "Thêm khoản" else "Sửa khoản", style = MaterialTheme.typography.headlineSmall)
    OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Tên khoản") }, singleLine = true, shape = RoundedCornerShape(16.dp))
    Choices(listOf(false, true), fixed, { if (it) "Số tiền cố định" else "Theo tỷ lệ" }) { fixed = it }
    if (fixed) {
        MoneyInputField("Số tiền mỗi tháng", amount, { amount = it }, presets = listOf("1 tr" to 1_000_000L, "5 tr" to 5_000_000L, "10 tr" to 10_000_000L))
    } else {
        OutlinedTextField(
            percent, { percent = digitsOnly(it).take(3) }, Modifier.fillMaxWidth(), label = { Text("Tỷ lệ") }, suffix = { Text("%") }, singleLine = true,
            shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    if (categories.isNotEmpty()) {
        Text("Mục chi thuộc khoản này", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { cat ->
                val on = cat.id in categoryIds
                FilterChip(on, { categoryIds = if (on) categoryIds - cat.id else categoryIds + cat.id }, { Text(cat.name + if (on) "" else elsewhere(cat.planGroupId)) })
            }
        }
    }
    if (bills.isNotEmpty()) {
        Text("Khoản định kỳ thuộc khoản này", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            bills.forEach { bill ->
                val on = bill.id in billIds
                FilterChip(on, { billIds = if (on) billIds - bill.id else billIds + bill.id }, { Text(bill.name + if (on) "" else elsewhere(bill.planGroupId)) })
            }
        }
    }
    val money = amount.toLongOrNull() ?: 0
    val share = percent.toIntOrNull() ?: 0
    Button(
        {
            onSave(
                initial.copy(name = name.trim(), fixedAmount = if (fixed) money else null, percent = if (fixed) initial.percent else share),
                categoryIds, billIds,
            )
        },
        Modifier.fillMaxWidth().height(52.dp), enabled = name.isNotBlank() && (if (fixed) money > 0 else share <= 100), shape = RoundedCornerShape(16.dp),
    ) { Text("Lưu khoản", style = MaterialTheme.typography.titleMedium) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onBack) { Text("Quay lại") }
        if (!isNew) TextButton({ confirmDelete = true }) { Text("Xóa khoản", color = MaterialTheme.colorScheme.error) }
    }
}
