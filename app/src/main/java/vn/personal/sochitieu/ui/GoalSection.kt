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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.GoalEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.domain.GoalProgress
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex

/** Mục tiêu tích lũy: đã có bao nhiêu, còn thiếu bao nhiêu, dự kiến tháng nào đủ. */
@Composable
fun GoalCard(goals: List<GoalProgress>, groups: List<PlanGroupEntity>) {
    // null: đóng; mục tiêu chưa có id: đang thêm mới.
    var editing by remember { mutableStateOf<GoalProgress?>(null) }
    fun add() {
        val name = if (goals.isEmpty()) "Quỹ dự phòng" else ""
        editing = GoalProgress(GoalEntity(name = name, target = 0), 0, 0, false, null)
    }
    editing?.let { GoalSheet(it, goals, groups) { editing = null } }
    GlassCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mục tiêu tích lũy", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(::add) { Text("Thêm") }
        }
        if (goals.isEmpty()) Hint("Đặt số tiền muốn có, ví dụ quỹ dự phòng bằng 3 tháng chi tiêu. App cộng dần tiền bạn để dành và cho biết khi nào đủ.")
        goals.forEach { GoalRow(it) { editing = it } }
    }
}

@Composable
private fun GoalRow(p: GoalProgress, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val color = if (p.isDone) palette.income else MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Sửa", onClick = onClick).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(p.goal.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            // Làm tròn xuống để chưa đủ thì không hiện 100%.
            Text(if (p.isDone) "Đã đủ" else "${(p.fraction * 100).toInt().coerceAtMost(99)}%", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = color)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)).background(palette.track)) {
            if (p.fraction > 0f) Box(Modifier.fillMaxWidth(p.fraction.coerceAtLeast(0.02f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(color))
        }
        val lines = listOfNotNull(
            "Đã có ${displayVnd(p.saved, hidden)} trên ${displayVnd(p.goal.target, hidden)}",
            when {
                p.isDone -> null
                p.finish != null -> "Dự kiến đủ vào tháng ${monthText(p.finish.toIndex())}, " +
                    "${if (p.paceIsActual) "theo mức gần đây" else "nếu theo kế hoạch"} ${displayVnd(p.pace, hidden)} mỗi tháng"
                p.pace > 0 -> "Với mức hiện tại thì còn rất lâu mới đủ"
                else -> "Còn thiếu ${displayVnd(p.left, hidden)}. Chưa đủ số liệu để dự kiến tháng nào xong"
            },
        )
        lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalSheet(initial: GoalProgress, goals: List<GoalProgress>, groups: List<PlanGroupEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val goal = initial.goal
    val isNew = goal.id == 0L
    var name by remember { mutableStateOf(goal.name) }
    var target by remember { mutableStateOf(if (isNew) "" else goal.target.toString()) }
    var saved by remember { mutableStateOf(if (isNew) "" else initial.saved.toString()) }
    var groupIds by remember {
        mutableStateOf(groups.filter { if (isNew) it.isSavings && it.goalId == null else it.goalId == goal.id }.map { it.id }.toSet())
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val names = goals.associate { it.goal.id to it.goal.name }

    if (confirmDelete) ConfirmDeleteDialog(
        title = "Xóa mục tiêu ${goal.name}?", message = "Giao dịch và cách chia tiền vẫn được giữ.",
        onDismiss = { confirmDelete = false },
        onConfirm = { confirmDelete = false; c.scope.launch { c.ledger.deleteGoal(goal.id) }; onClose() },
    )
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
            Text(if (isNew) "Thêm mục tiêu" else "Sửa mục tiêu", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Tên mục tiêu") }, singleLine = true, shape = RoundedCornerShape(16.dp))
            MoneyInputField("Số tiền cần đạt", target, { target = it }, presets = listOf("10 tr" to 10_000_000L, "50 tr" to 50_000_000L, "100 tr" to 100_000_000L))
            MoneyInputField("Hiện đang có", saved, { saved = it }, presets = emptyList())
            Hint("Gồm cả tiền đã để dành trước khi dùng app. Lấy bớt ra dùng thì sửa lại số này.")
            Text("Cộng tiền từ khoản nào", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                groups.filter { it.fixedAmount == null || it.id in groupIds }.forEach { g ->
                    val on = g.id in groupIds
                    val other = if (on || g.goalId == goal.id) null else names[g.goalId]
                    FilterChip(on, { groupIds = if (on) groupIds - g.id else groupIds + g.id }, { Text(g.name + other?.let { " (ở $it)" }.orEmpty()) })
                }
            }
            Hint("Từ lúc lưu, tiền vào các khoản này được tự cộng vào mục tiêu. Mỗi khoản chỉ cộng cho một mục tiêu.")
            val amount = target.toLongOrNull() ?: 0
            val have = saved.toLongOrNull() ?: 0
            Button(
                {
                    c.scope.launch { c.ledger.saveGoal(goal.copy(name = name.trim(), target = amount), have.takeIf { isNew || it != initial.saved }, groupIds) }
                    onClose()
                },
                Modifier.fillMaxWidth().height(52.dp), enabled = name.isNotBlank() && amount > 0, shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu mục tiêu", style = MaterialTheme.typography.titleMedium) }
            if (!isNew) TextButton({ confirmDelete = true }) { Text("Xóa mục tiêu", color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(16.dp))
        }
    }
}
