package vn.personal.sochitieu.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.GoalEntity
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.domain.GoalProgress
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex

/** Mục tiêu tích lũy: đã có bao nhiêu, còn thiếu bao nhiêu, dự kiến tháng nào đủ. */
@Composable
fun GoalCard(goals: List<GoalProgress>, groups: List<PlanGroupEntity>) {
    val palette = LocalPalette.current
    // null: đóng; mục tiêu chưa có id: đang thêm mới.
    var editing by remember { mutableStateOf<GoalProgress?>(null) }
    fun openNew(presetName: String = if (goals.isEmpty()) "Quỹ dự phòng" else "", presetTarget: Long = 0L) {
        editing = GoalProgress(GoalEntity(name = presetName, target = presetTarget), 0, 0, false, null)
    }
    editing?.let { GoalSheet(it, goals, groups) { editing = null } }

    GlassCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(AppIcons.Flag, palette.income, size = 40.dp, iconSize = 19.dp)
            Column(Modifier.weight(1f)) {
                Text("Mục tiêu tích lũy", style = MaterialTheme.typography.titleMedium)
                Hint(
                    if (goals.isEmpty()) "Đặt cột mốc và theo dõi tiến độ từng tháng"
                    else "${goals.count { it.isDone }}/${goals.size} mục tiêu đã đạt",
                )
            }
            FilledTonalButton(
                onClick = { openNew() },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Thêm", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (goals.isEmpty()) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Hint("Đặt số tiền muốn có, ví dụ quỹ dự phòng bằng 3 tháng chi tiêu. App cộng dần tiền bạn để dành và ước tính tháng đạt mục tiêu.")
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "Quỹ dự phòng" to 30_000_000L,
                            "Du lịch" to 15_000_000L,
                            "Mua xe / Đồ lớn" to 50_000_000L,
                        ).forEach { (presetName, presetTarget) ->
                            Surface(
                                onClick = { openNew(presetName, presetTarget) },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.cardBorder),
                            ) {
                                Text(
                                    "+ $presetName",
                                    Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(6.dp))
            goals.forEachIndexed { idx, p ->
                if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                GoalRow(p, idx) { editing = p }
            }
        }
    }
}

@Composable
private fun GoalRow(p: GoalProgress, index: Int, onClick: () -> Unit) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val accent = if (p.isDone) palette.income else palette.categoryColors[index % palette.categoryColors.size]
    val progress by animateFloatAsState(
        targetValue = p.fraction.coerceIn(0f, 1f),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "goal_progress_${p.goal.id}",
    )
    // Làm tròn xuống để chưa đủ thì không hiện 100%.
    val pct = (p.fraction * 100).toInt().coerceAtMost(99)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = "Sửa", onClick = onClick)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(
                icon = if (p.isDone) AppIcons.Sparkles else AppIcons.Flag,
                tint = accent,
                size = 36.dp,
                iconSize = 17.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    p.goal.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Đã có ${displayVnd(p.saved, hidden)} / ${displayVnd(p.goal.target, hidden)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(
                text = if (p.isDone) "✓ Đã đủ" else "$pct%",
                color = accent,
                background = if (p.isDone) palette.incomeContainer else accent.copy(alpha = if (palette.isDark) 0.2f else 0.13f),
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.track),
        ) {
            if (progress > 0f) {
                Box(
                    Modifier
                        .fillMaxWidth(progress.coerceAtLeast(0.025f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.78f), accent))),
                )
            }
        }

        val forecast = when {
            p.isDone -> "Chúc mừng! Bạn đã chạm mốc mục tiêu này."
            p.finish != null -> "Dự kiến đạt tháng ${monthText(p.finish.toIndex())} · ${if (p.paceIsActual) "mức gần đây" else "theo kế hoạch"} ${displayVnd(p.pace, hidden)}/tháng"
            p.pace > 0 -> "Còn thiếu ${displayVnd(p.left, hidden)} · Với mức hiện tại còn rất lâu mới đủ"
            else -> "Còn thiếu ${displayVnd(p.left, hidden)} · Chưa đủ dữ liệu để ước tính ngày xong"
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                forecast,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = if (p.isDone) palette.income else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (p.isDone) FontWeight.Medium else FontWeight.Normal,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalSheet(initial: GoalProgress, goals: List<GoalProgress>, groups: List<PlanGroupEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    val goal = initial.goal
    val isNew = goal.id == 0L
    var name by remember { mutableStateOf(goal.name) }
    var target by remember { mutableStateOf(if (goal.target == 0L) "" else goal.target.toString()) }
    var saved by remember { mutableStateOf(if (isNew) "" else initial.saved.toString()) }
    var groupIds by remember {
        mutableStateOf(groups.filter { if (isNew) it.isSavings && it.goalId == null else it.goalId == goal.id }.map { it.id }.toSet())
    }
    var confirmDelete by remember { mutableStateOf(false) }
    val names = goals.associate { it.goal.id to it.goal.name }

    if (confirmDelete) ConfirmDeleteDialog(
        title = "Xóa mục tiêu ${goal.name}?",
        message = "Giao dịch và cách chia tiền vẫn được giữ.",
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
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(AppIcons.Flag, palette.income, size = 42.dp, iconSize = 20.dp)
                Column {
                    Text(if (isNew) "Thêm mục tiêu tích lũy" else "Sửa mục tiêu", style = MaterialTheme.typography.headlineSmall)
                    Hint("Tự động cộng tiền để dành mỗi tháng")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Tên mục tiêu") },
                placeholder = { Text("Ví dụ: Quỹ dự phòng, Du lịch, Mua xe…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = appTextFieldColors(),
            )

            MoneyInputField(
                label = "Số tiền cần đạt",
                digits = target,
                onDigitsChange = { target = it },
                presets = listOf("10 tr" to 10_000_000L, "30 tr" to 30_000_000L, "50 tr" to 50_000_000L, "100 tr" to 100_000_000L),
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MoneyInputField("Hiện đang có", saved, { saved = it }, presets = emptyList())
                Hint("Gồm cả tiền đã để dành trước khi dùng app. Lấy bớt ra dùng thì sửa lại số này.")
            }

            val amount = target.toLongOrNull() ?: 0
            val have = saved.toLongOrNull() ?: 0
            if (amount > 0) {
                val previewPct = ((have.toDouble() / amount) * 100).toInt().coerceIn(0, 100)
                val remain = (amount - have).coerceAtLeast(0)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (remain == 0L) palette.incomeContainer.copy(alpha = if (palette.isDark) 0.5f else 0.75f)
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.4f else 0.6f),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (remain == 0L) "Đã đạt mục tiêu!" else "Còn thiếu ${formatVnd(remain)}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (remain == 0L) palette.income else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        StatusPill(
                            text = "$previewPct%",
                            color = if (remain == 0L) palette.income else MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            val eligibleGroups = groups.filter { it.fixedAmount == null || it.id in groupIds }
            if (eligibleGroups.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cộng tiền từ khoản nào", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        eligibleGroups.forEach { g ->
                            val on = g.id in groupIds
                            val other = if (on || g.goalId == goal.id) null else names[g.goalId]
                            StyledFilterChip(
                                selected = on,
                                label = g.name + other?.let { " (ở $it)" }.orEmpty(),
                                onClick = { groupIds = if (on) groupIds - g.id else groupIds + g.id },
                            )
                        }
                    }
                    Hint("Từ lúc lưu, tiền vào các khoản này được tự cộng vào mục tiêu. Mỗi khoản chỉ cộng cho một mục tiêu.")
                }
            }

            Button(
                onClick = {
                    c.scope.launch {
                        c.ledger.saveGoal(
                            goal.copy(name = name.trim(), target = amount),
                            have.takeIf { isNew || it != initial.saved },
                            groupIds,
                        )
                    }
                    onClose()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                enabled = name.isNotBlank() && amount > 0,
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("Lưu mục tiêu", style = MaterialTheme.typography.titleMedium)
            }

            if (!isNew) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Icon(AppIcons.Trash, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Xóa mục tiêu", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
