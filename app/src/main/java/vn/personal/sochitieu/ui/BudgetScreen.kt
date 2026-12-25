package vn.personal.sochitieu.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.toLocalDate
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

@Composable
fun BudgetScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val today = LocalDate.now(zone)

    val budgets by observe { it.observeBudgets() }
    val txs by observeAllTransactions()
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }
    val groups by observe { it.observePlanGroups() }

    var editing by remember { mutableStateOf<BudgetEntity?>(null) }
    var deleting by remember { mutableStateOf<BudgetEntity?>(null) }

    val cycle by c.settings.monthCycle.collectAsStateWithLifecycle()
    val fixed = remember(groups, categories, bills) { FixedCosts(groups, categories, bills) }
    val evaluated = remember(budgets, txs, now, cycle, fixed) {
        budgets.map { b ->
            val range = BudgetCalculator.range(b.period, now, zone, cycle)
            val spent = BudgetCalculator.spent(b, txs, range, fixed)
            val level = BudgetCalculator.level(spent, b.limitAmount)
            val endDate = (range.end - 1).toLocalDate(zone)
            val daysLeft = (ChronoUnit.DAYS.between(today, endDate) + 1).coerceAtLeast(1)
            Triple(b, spent, level) to (daysLeft to BudgetCalculator.leftOut(b, txs, range, fixed))
        }
    }

    val safeCount = evaluated.count { it.first.third == BudgetCalculator.NONE }
    val warnCount = evaluated.count { it.first.third == BudgetCalculator.WARNING }
    val overCount = evaluated.count { it.first.third == BudgetCalculator.EXCEEDED }

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Hạn mức chi tiêu", style = MaterialTheme.typography.headlineSmall)
                    Hint("Chỉ tính tiền chi tiêu, không tính chi phí cố định. Báo đỏ và gửi thông báo khi dùng đến 80% và 100%")
                }
                PrivacyToggleButton()
            }

            if (evaluated.isNotEmpty()) {
                val primary = evaluated.firstOrNull { it.first.first.categoryId == null && it.first.first.period == BudgetPeriod.MONTH }
                    ?: evaluated.first()
                val (pBudget, pSpent, pLevel) = primary.first
                val pPct = if (pBudget.limitAmount > 0) (pSpent * 100 / pBudget.limitAmount).toInt() else 0
                val pRatio by animateFloatAsState(
                    targetValue = if (pBudget.limitAmount > 0) (pSpent.toFloat() / pBudget.limitAmount).coerceIn(0f, 1f) else 0f,
                    animationSpec = tween(700, easing = FastOutSlowInEasing),
                    label = "hero_budget_ratio",
                )
                HeroBannerCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val title = categories.find { it.id == pBudget.categoryId }?.name ?: "Tổng chi"
                            Text("$title · ${pBudget.period.label}", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            StatusPill(
                                text = "$pPct%",
                                color = Color.White,
                                background = when (pLevel) {
                                    BudgetCalculator.EXCEEDED, BudgetCalculator.WARNING -> palette.alarmFill
                                    else -> Color.White.copy(alpha = 0.2f)
                                },
                            )
                        }
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AmountText(
                                amount = pSpent,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "/ ${displayVnd(pBudget.limitAmount, hidden)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.padding(bottom = 3.dp),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.2f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(pRatio)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        when (pLevel) {
                                            BudgetCalculator.EXCEEDED, BudgetCalculator.WARNING -> Color(0xFFFF5252)
                                            else -> Color.White
                                        },
                                    ),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("$safeCount an toàn", Color.White, background = Color.White.copy(alpha = 0.16f))
                            if (warnCount > 0) StatusPill("$warnCount sắp hết", Color.White, background = palette.alarmFill)
                            if (overCount > 0) StatusPill("$overCount vượt mức", Color.White, background = palette.alarmFill)
                        }
                    }
                }
            }

            if (evaluated.isEmpty()) {
                EmptyStateCard(
                    icon = AppIcons.Target,
                    title = "Chưa đặt hạn mức nào",
                    subtitle = "Đặt giới hạn theo ngày, tuần hoặc tháng để luôn kiểm soát chi tiêu nhẹ nhàng. Tiền nhà, hóa đơn, khoản định kỳ và chuyển khoản nội bộ không bị tính vào hạn mức.",
                    actionLabel = "Tạo hạn mức đầu tiên",
                    onAction = { editing = BudgetEntity(period = BudgetPeriod.MONTH, limitAmount = 0) },
                )

                // Gợi ý nhanh để tạo hạn mức chỉ trong 2 chạm
                Text("Gợi ý tạo nhanh", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val foodId = categories.find { it.name.contains("Ăn", ignoreCase = true) }?.id
                    val moveId = categories.find { it.name.contains("Di chuyển", ignoreCase = true) }?.id
                    listOf(
                        Triple("Tổng chi tháng · 10 tr", null, 10_000_000L),
                        Triple("Ăn uống tháng · 3 tr", foodId, 3_000_000L),
                        Triple("Di chuyển tháng · 1 tr", moveId, 1_000_000L),
                    ).forEach { (label, catId, amount) ->
                        Surface(
                            onClick = { editing = BudgetEntity(period = BudgetPeriod.MONTH, categoryId = catId, limitAmount = amount) },
                            shape = RoundedCornerShape(14.dp),
                            color = palette.cardSurface,
                            border = androidx.compose.foundation.BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Text(label, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                evaluated.forEach { (item, extra) ->
                    val (daysLeft, leftOut) = extra
                    val (b, spent, level) = item
                    val cat = categories.find { it.id == b.categoryId }
                    val title = cat?.name ?: "Tổng chi tiêu"
                    val visual = if (cat != null) categoryVisual(cat.name, palette, cat.isBill) else CategoryVisual(AppIcons.Target, MaterialTheme.colorScheme.primary)
                    val pct = if (b.limitAmount > 0) (spent * 100 / b.limitAmount).toInt() else 0
                    val progress by animateFloatAsState(
                        targetValue = if (b.limitAmount > 0) (spent.toFloat() / b.limitAmount).coerceIn(0f, 1f) else 0f,
                        animationSpec = tween(650, easing = FastOutSlowInEasing),
                        label = "budget_bar_${b.id}",
                    )
                    val barColor = when (level) {
                        BudgetCalculator.EXCEEDED, BudgetCalculator.WARNING -> palette.alarm
                        else -> MaterialTheme.colorScheme.primary
                    }
                    val badgeBg = when (level) {
                        BudgetCalculator.EXCEEDED, BudgetCalculator.WARNING -> palette.alarmFill
                        else -> MaterialTheme.colorScheme.primaryContainer
                    }

                    val isAlarm = level != BudgetCalculator.NONE
                    GlassCard(
                        containerColor = if (isAlarm) palette.criticalContainer.copy(alpha = if (palette.isDark) 0.55f else 0.78f) else palette.cardSurface,
                        borderColor = if (isAlarm) palette.alarm else palette.cardBorder,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconSquircle(visual.icon, if (isAlarm) palette.alarm else visual.color, size = 42.dp, iconSize = 20.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(title, style = MaterialTheme.typography.titleMedium)
                                    Hint("Theo ${b.period.label.lowercase()} · còn $daysLeft ngày")
                                }
                                StatusPill(
                                    text = when (level) {
                                        BudgetCalculator.EXCEEDED -> "VƯỢT · $pct%"
                                        BudgetCalculator.WARNING -> "SẮP HẾT · $pct%"
                                        else -> "$pct%"
                                    },
                                    color = if (isAlarm) Color.White else barColor,
                                    background = badgeBg,
                                )
                            }

                            // Thanh tiến độ chuyển sắc bo tròn mượt
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.track),
                            ) {
                                if (progress > 0f) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(progress)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.85f), barColor))),
                                    )
                                }
                            }

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                                    AmountText(spent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "/ ${displayVnd(b.limitAmount, hidden)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton({ editing = b }, Modifier.size(34.dp)) {
                                        Icon(AppIcons.EditPen, "Sửa hạn mức", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton({ deleting = b }, Modifier.size(34.dp)) {
                                        Icon(AppIcons.Trash, "Xóa hạn mức", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }

                            val remaining = b.limitAmount - spent
                            val paceText = when (level) {
                                BudgetCalculator.EXCEEDED -> "Đã vượt ${displayVnd(-remaining, hidden)} so với hạn mức"
                                BudgetCalculator.WARNING -> "Sắp chạm trần · còn ${displayVnd(remaining, hidden)}" +
                                    if (daysLeft > 1) " (~${displayVnd(remaining / daysLeft, hidden)}/ngày)" else ""
                                else -> "Còn lại ${displayVnd(remaining, hidden)}" +
                                    if (daysLeft > 1) " · Gợi ý ≤ ${displayVnd(remaining / daysLeft, hidden)}/ngày" else ""
                            }
                            Text(
                                paceText,
                                style = MaterialTheme.typography.bodySmall,
                                color = when (level) {
                                    BudgetCalculator.EXCEEDED, BudgetCalculator.WARNING -> palette.alarm
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = if (level != BudgetCalculator.NONE) FontWeight.Medium else FontWeight.Normal,
                            )
                            if (leftOut > 0) Hint("Không tính ${displayVnd(leftOut, hidden)} chi phí cố định")
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { editing = BudgetEntity(period = BudgetPeriod.MONTH, limitAmount = 0) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text("Thêm hạn mức", fontWeight = FontWeight.SemiBold) },
        )
    }

    editing?.let { b ->
        BudgetEditorSheet(b, categories, { editing = null }) { saved ->
            editing = null
            scope.launch { c.dao.upsert(saved); c.alerts.evaluate() }
        }
    }

    deleting?.let { b ->
        val name = categories.find { it.id == b.categoryId }?.name ?: "Tổng chi"
        ConfirmDeleteDialog(
            title = "Xóa hạn mức?",
            message = "Xóa hạn mức $name (${b.period.label.lowercase()})? Giao dịch đã ghi không bị ảnh hưởng.",
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                scope.launch { c.alerts.cancel(b); c.dao.deleteAlertState(b.id); c.dao.delete(b) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEditorSheet(
    initial: BudgetEntity,
    categories: List<CategoryEntity>,
    onClose: () -> Unit,
    onSave: (BudgetEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var budget by remember(initial) { mutableStateOf(initial) }
    var digits by remember(initial) { mutableStateOf(if (initial.limitAmount == 0L) "" else initial.limitAmount.toString()) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(if (initial.id == 0L) "Thêm hạn mức chi tiêu" else "Sửa hạn mức", style = MaterialTheme.typography.headlineSmall)

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Chu kỳ áp dụng", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Choices(BudgetPeriod.entries, budget.period, { "Theo ${it.label.lowercase()}" }) { budget = budget.copy(period = it) }
            }

            MoneyInputField(
                label = "Số tiền hạn mức",
                digits = digits,
                onDigitsChange = {
                    digits = it
                    budget = budget.copy(limitAmount = it.toLongOrNull() ?: 0)
                },
                presets = listOf("500k" to 500_000L, "1 tr" to 1_000_000L, "3 tr" to 3_000_000L, "5 tr" to 5_000_000L, "10 tr" to 10_000_000L),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Áp dụng cho", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Choices<CategoryEntity?>(
                    options = listOf(null) + categories,
                    selected = categories.find { it.id == budget.categoryId },
                    label = { it?.name ?: "Tổng chi tiêu" },
                ) { budget = budget.copy(categoryId = it?.id) }
            }

            Button(
                onClick = { onSave(budget) },
                enabled = budget.limitAmount > 0,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu hạn mức", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(16.dp))
        }
    }
}
