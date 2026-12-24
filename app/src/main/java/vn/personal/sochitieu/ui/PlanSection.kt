package vn.personal.sochitieu.ui

import androidx.compose.foundation.background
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
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.PlanLine
import vn.personal.sochitieu.domain.displayVnd

/** Dòng đầu trang báo cáo tháng: thu vào, trừ cố định, trừ đã dùng, còn lại bao nhiêu. */
@Composable
fun PlanHero(plan: MonthPlan, needsReview: Int) = HeroBannerCard {
    val faded = Color.White.copy(alpha = 0.85f)
    val hidden = LocalHideAmounts.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (plan.left >= 0) "Còn được dùng trong tháng" else "Đang thiếu trong tháng", style = MaterialTheme.typography.bodyMedium, color = faded)
        AmountText(kotlin.math.abs(plan.left), style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
        if (plan.income == 0L) Text("Tháng này chưa có khoản thu nào.", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFDE68A))
        HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
        HeroRow("Thu vào", plan.income, "+", Color(0xFF6EE7B7))
        HeroRow("Chi phí cố định", plan.fixedCost, "−", Color.White, "Đã đóng ${displayVnd(plan.fixedPaid, hidden)}")
        HeroRow("Đã chi và để dành", plan.flexibleUsed, "−", Color.White)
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

private fun percentText(value: Double?): String = when {
    value == null -> "–"
    value > 0 && value < 0.005 -> "<1%"
    else -> "${Math.round(value * 100)}%"
}

/** Chia tiền thu vào từng khoản: được chia bao nhiêu, đã dùng bao nhiêu, còn bao nhiêu. */
@Composable
fun PlanCard(plan: MonthPlan, onEdit: () -> Unit) = GlassCard {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Chia tiền tháng này", style = MaterialTheme.typography.titleMedium)
            Hint("Trừ khoản cố định trước, phần còn lại chia theo tỷ lệ. Phần trăm tính trên tiền thu vào.")
        }
        TextButton(onEdit) { Text("Sửa") }
    }
    if (plan.pool < 0) {
        Text(
            "Thu vào còn thiếu ${displayVnd(-plan.pool, hidden)} mới đủ chi phí cố định, nên chưa chia cho các khoản khác.",
            Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = palette.warning, fontWeight = FontWeight.Medium,
        )
    }
    val (shown, idle) = plan.lines.partition { it.isFixed || it.group.percent > 0 || it.used > 0 || it.due > 0 }
    shown.forEach { PlanRow(it, plan) }
    if (plan.otherBills > 0) {
        SimpleRow("Định kỳ khác (cố định)", percentText(plan.percentOfIncome(plan.otherBills)), plan.otherBills, listOfNotNull(
            "Đã đóng ${displayVnd(plan.otherBillsPaid, hidden)}",
            if (plan.otherSetAside > 0) "để ra ${displayVnd(plan.otherSetAside, hidden)}" else null,
            "bấm Sửa để xếp vào khoản",
        ).joinToString(" · "))
    }
    if (plan.unassigned > 0) {
        SimpleRow("Chưa xếp vào khoản nào", percentText(plan.percentOfIncome(plan.unassigned)), plan.unassigned, "Chọn mục cho giao dịch ở phần bên dưới để vào đúng khoản", palette.warning)
    }
    if (idle.isNotEmpty()) Hint("Để 0%: ${idle.joinToString(", ") { it.group.name }}", Modifier.padding(top = 6.dp))
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = palette.subtleDivider)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Số dư còn lại", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        AmountText(
            plan.left, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = if (plan.left < 0) palette.critical else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun PlanRow(line: PlanLine, plan: MonthPlan) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    // Để dành nhiều hơn dự định là chuyện tốt, không báo vượt.
    val over = line.remaining < 0 && !line.group.isSavings
    val taken = line.used + line.due
    val fraction = if (line.planned > 0) (taken.toFloat() / line.planned).coerceIn(0f, 1f) else if (taken > 0) 1f else 0f
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(line.group.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    listOfNotNull("Cố định".takeIf { line.isFixed }, percentText(plan.percentOfIncome(line.planned))).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AmountText(line.planned, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(palette.track)) {
            if (fraction > 0f) {
                Box(
                    Modifier.fillMaxWidth(fraction.coerceAtLeast(0.02f)).fillMaxHeight().clip(RoundedCornerShape(999.dp))
                        .background(if (over) palette.critical else MaterialTheme.colorScheme.primary),
                )
            }
        }
        Text(
            listOfNotNull(
                "${if (line.group.isSavings) "Đã để dành" else "Đã dùng"} ${displayVnd(line.used, hidden)}",
                if (line.due > line.setAside) "sắp đóng ${displayVnd(line.due - line.setAside, hidden)}" else null,
                if (line.setAside > 0) "để ra ${displayVnd(line.setAside, hidden)} cho kỳ sau" else null,
                when {
                    line.remaining > 0 -> "còn ${displayVnd(line.remaining, hidden)}"
                    line.remaining < 0 -> "${if (over) "vượt" else "hơn dự định"} ${displayVnd(-line.remaining, hidden)}"
                    else -> null
                },
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = if (over) palette.critical else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SimpleRow(name: String, percent: String, amount: Long, detail: String, color: Color = Color.Unspecified) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = color)
            Hint("$percent · $detail")
        }
        AmountText(amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
