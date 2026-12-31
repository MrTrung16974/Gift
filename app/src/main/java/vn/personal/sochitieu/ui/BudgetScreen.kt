package vn.personal.sochitieu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetEntry
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.BudgetSnapshot
import vn.personal.sochitieu.domain.DailyShare
import vn.personal.sochitieu.domain.DailyShares
import vn.personal.sochitieu.domain.FixedCosts
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.Parts
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatVndCompact
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toLocalDate
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val PERIOD_DISPLAY_ORDER = listOf(BudgetPeriod.MONTH, BudgetPeriod.WEEK, BudgetPeriod.DAY)

private data class QuickBudgetSuggestion(
    val title: String,
    val subtitle: String,
    val categoryId: Long?,
    val categoryName: String? = null,
    val suggestedAmount: Long,
    val isBill: Boolean = false,
)

@Composable
fun BudgetScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)

    val budgets by observe { it.observeBudgets() }
    val txs by observeAllTransactions()
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }
    val groups by observe { it.observePlanGroups() }
    val cycle by c.settings.monthCycle.collectAsStateWithLifecycle()

    var periodFilter by rememberSaveable { mutableStateOf<BudgetPeriod?>(null) }
    var onlyAlerts by rememberSaveable { mutableStateOf(false) }
    var detailBudgetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<BudgetEntity?>(null) }
    var openTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingTxId by rememberSaveable { mutableStateOf<Long?>(null) }

    val fixed = remember(groups, categories, bills) { FixedCosts(groups, categories, bills) }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val billNames = remember(bills) { bills.associate { it.id to it.name } }
    val shares = remember(groups, categories, bills, cycle) { DailyShares(groups, categories, bills, zone, cycle) }
    // Hạn mức tự chia mà chưa có gì để chia thì đứng riêng, không tính là an toàn hay vượt.
    val (waiting, snapshots) = remember(budgets, txs, today, cycle, fixed, shares) {
        BudgetCalculator.snapshots(budgets, txs, today, zone, cycle, fixed, shares).partition { it.isWaiting }
    }

    val presentPeriods = remember(snapshots) {
        val set = snapshots.map { it.budget.period }.toSet()
        PERIOD_DISPLAY_ORDER.filter { it in set }
    }
    LaunchedEffect(presentPeriods) {
        if (periodFilter != null && periodFilter !in presentPeriods) periodFilter = null
    }

    val visibleSnapshots = remember(snapshots, periodFilter) {
        if (periodFilter == null) snapshots else snapshots.filter { it.budget.period == periodFilter }
    }

    // Ưu tiên hạn mức tổng (Tháng → Tuần → Ngày) làm thẻ tiêu điểm; nếu chỉ có đúng 1 hạn mức thì cũng đưa lên tiêu điểm.
    val focalSnapshot = remember(visibleSnapshots) {
        val overall = PERIOD_DISPLAY_ORDER.firstNotNullOfOrNull { p ->
            visibleSnapshots.firstOrNull { it.budget.categoryId == null && it.budget.period == p }
        }
        overall ?: visibleSnapshots.singleOrNull()
    }

    val secondarySnapshots = remember(visibleSnapshots, focalSnapshot) {
        val list = if (focalSnapshot != null) visibleSnapshots.filterNot { it.budget.id == focalSnapshot.budget.id } else visibleSnapshots
        list.sortedWith(
            compareByDescending<BudgetSnapshot> { it.level }
                .thenByDescending { it.isFastPace }
                .thenByDescending { it.percent }
                .thenByDescending { it.spent },
        )
    }

    val alertInSecondary = remember(secondarySnapshots) { secondarySnapshots.count { it.level != BudgetCalculator.NONE } }
    LaunchedEffect(alertInSecondary, secondarySnapshots.size) {
        if (onlyAlerts && (alertInSecondary == 0 || secondarySnapshots.size < 3)) onlyAlerts = false
    }

    val shownSecondary = remember(secondarySnapshots, onlyAlerts) {
        if (onlyAlerts) secondarySnapshots.filter { it.level != BudgetCalculator.NONE } else secondarySnapshots
    }
    val (otherOverall, categoryItems) = remember(shownSecondary) {
        shownSecondary.partition { it.budget.categoryId == null }
    }

    val safeTotal = remember(snapshots) { snapshots.count { it.level == BudgetCalculator.NONE } }
    val warnTotal = remember(snapshots) { snapshots.count { it.level == BudgetCalculator.WARNING } }
    val overTotal = remember(snapshots) { snapshots.count { it.level == BudgetCalculator.EXCEEDED } }

    // Gợi ý khởi tạo nhanh dựa trên chi tiêu thực tế tháng hiện tại (loại trừ chi phí cố định).
    val quickSuggestions = remember(budgets, categories, txs, today, cycle, fixed, hidden) {
        if (budgets.size > 1) emptyList() else buildQuickSuggestions(budgets, categories, txs, today, zone, cycle, fixed, hidden)
    }

    fun deleteBudget(b: BudgetEntity) {
        if (detailBudgetId == b.id) detailBudgetId = null
        if (editing?.id == b.id) editing = null
        scope.launch {
            c.alerts.cancel(b)
            c.dao.deleteAlertState(b.id)
            c.dao.delete(b)
            c.alerts.evaluate() // Hạn mức ngày tự chia có thể đang dựa vào hạn mức tháng vừa xóa.
        }
    }

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Tiêu đề gọn gàng + nút ẩn số tiền
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Hạn mức chi tiêu", style = MaterialTheme.typography.headlineSmall)
                    Hint("Chỉ tính tiền tiêu hàng tháng · báo đỏ từ 80%", maxLines = 1)
                }
                PrivacyToggleButton()
            }

            waiting.forEach { snap ->
                val name = snap.budget.categoryId?.let { categoryMap[it]?.name }
                NoticeBanner(
                    icon = AppIcons.Target,
                    tint = palette.warning,
                    container = palette.warningContainer,
                    title = "${name ?: "Tổng chi tiêu"} · ngày: chưa có tiền để chia",
                    detail = if (name == null) "Mức mỗi ngày sẽ tự tính khi tháng này có lương."
                    else "Đặt hạn mức tháng cho $name để chia phần còn lại, hoặc đổi sang số tiền cố định.",
                    action = {
                        FilledTonalButton(
                            onClick = { editing = snap.budget },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) { Text("Sửa hạn mức") }
                    },
                )
            }

            if (budgets.isEmpty()) {
                // 2A. Trạng thái trống + gợi ý tạo nhanh thông minh
                EmptyStateCard(
                    icon = AppIcons.Target,
                    title = "Chưa đặt hạn mức nào",
                    subtitle = "Đặt giới hạn chi tiêu theo ngày, tuần hoặc tháng để chủ động cân đối. Tiền nhà, hóa đơn, khoản định kỳ, đầu tư, tiết kiệm, cho nợ, trả nợ và chuyển nội bộ không bị tính vào hạn mức.",
                    actionLabel = "Tạo hạn mức đầu tiên",
                    onAction = { editing = BudgetEntity(period = BudgetPeriod.MONTH, limitAmount = 0) },
                )

                if (quickSuggestions.isNotEmpty()) {
                    QuickSuggestionsCard(
                        title = "Gợi ý khởi tạo nhanh",
                        subtitle = "Chạm để mở sẵn hạn mức, có thể chỉnh lại trước khi lưu",
                        suggestions = quickSuggestions,
                        hidden = hidden,
                        onSelect = { s ->
                            editing = BudgetEntity(
                                period = BudgetPeriod.MONTH,
                                categoryId = s.categoryId,
                                limitAmount = s.suggestedAmount,
                            )
                        },
                    )
                }
            } else if (snapshots.isNotEmpty()) {
                // 2B. Bộ lọc chu kỳ (chỉ hiện khi người dùng có từ 2 loại chu kỳ trở lên)
                if (presentPeriods.size > 1) {
                    PeriodFilterBar(
                        periods = presentPeriods,
                        selected = periodFilter,
                        counts = snapshots.groupingBy { it.budget.period }.eachCount(),
                        totalCount = snapshots.size,
                        onSelect = { periodFilter = it },
                    )
                }

                // 3. Thẻ Hero tiêu điểm hoặc tổng quan sức khỏe hạn mức
                if (focalSnapshot != null) {
                    FocalBudgetHero(
                        snapshot = focalSnapshot,
                        category = focalSnapshot.budget.categoryId?.let(categoryMap::get),
                        cycle = cycle,
                        totalBudgets = snapshots.size,
                        safeTotal = safeTotal,
                        warnTotal = warnTotal,
                        overTotal = overTotal,
                        hidden = hidden,
                        onOpenDetail = { detailBudgetId = focalSnapshot.budget.id },
                        onEdit = { editing = focalSnapshot.budget },
                    )
                } else {
                    AggregateHealthHero(
                        snapshots = visibleSnapshots,
                        periodFilter = periodFilter,
                        hidden = hidden,
                        onAddOverall = {
                            editing = BudgetEntity(period = periodFilter ?: BudgetPeriod.MONTH, categoryId = null, limitAmount = 0)
                        },
                    )
                }

                // 4. Khi chỉ có 1 hạn mức đang hiển thị (mới tạo 1 hạn mức, hoặc lọc theo chu kỳ chỉ có 1 mục):
                // hiện giao dịch gần đây của chính hạn mức đó để tránh lặp thẻ ngay dưới Hero.
                if (secondarySnapshots.isEmpty() && focalSnapshot != null) {
                    RecentBudgetEntriesCard(
                        snapshot = focalSnapshot,
                        categories = categoryMap,
                        billNames = billNames,
                        onOpenAll = { detailBudgetId = focalSnapshot.budget.id },
                        onOpenTx = { openTxId = it },
                    )

                    if (snapshots.size == 1 && quickSuggestions.isNotEmpty()) {
                        QuickSuggestionsCard(
                            title = "Kiểm soát thêm theo danh mục",
                            subtitle = "Đặt trần riêng cho những mục bạn hay chi trong tháng",
                            suggestions = quickSuggestions,
                            hidden = hidden,
                            onSelect = { s ->
                                editing = BudgetEntity(
                                    period = BudgetPeriod.MONTH,
                                    categoryId = s.categoryId,
                                    limitAmount = s.suggestedAmount,
                                )
                            },
                        )
                    }
                } else if (secondarySnapshots.isNotEmpty()) {
                    // 5. Bộ lọc nhanh "Cần chú ý" khi có nhiều hạn mức và có khoản đang báo đỏ
                    if (alertInSecondary in 1 until secondarySnapshots.size && secondarySnapshots.size >= 3) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StyledFilterChip(
                                selected = !onlyAlerts,
                                label = "Tất cả (${secondarySnapshots.size})",
                                onClick = { onlyAlerts = false },
                            )
                            StyledFilterChip(
                                selected = onlyAlerts,
                                label = "Cần chú ý ($alertInSecondary)",
                                onClick = { onlyAlerts = true },
                            )
                        }
                    }

                    // 6A. Hạn mức chung khác (ví dụ tổng chi tuần/ngày ngoài tổng chi tháng đang nằm ở Hero)
                    if (otherOverall.isNotEmpty()) {
                        BudgetSectionTitle(
                            title = "Hạn mức chung khác",
                            count = otherOverall.size,
                            trailingHint = "Chạm để xem giao dịch",
                        )
                        otherOverall.forEach { snap ->
                            BudgetCard(
                                snapshot = snap,
                                category = null,
                                cycle = cycle,
                                hidden = hidden,
                                onOpenDetail = { detailBudgetId = snap.budget.id },
                            )
                        }
                    }

                    // 6B. Hạn mức theo danh mục (sắp xếp theo mức độ ưu tiên: vượt mức → sắp hết → nhịp nhanh → % cao)
                    if (categoryItems.isNotEmpty()) {
                        BudgetSectionTitle(
                            title = if (onlyAlerts) "Danh mục cần chú ý" else "Theo danh mục",
                            count = categoryItems.size,
                            trailingHint = if (otherOverall.isEmpty()) "Chạm để xem giao dịch" else null,
                        )
                        categoryItems.forEach { snap ->
                            BudgetCard(
                                snapshot = snap,
                                category = snap.budget.categoryId?.let(categoryMap::get),
                                cycle = cycle,
                                hidden = hidden,
                                onOpenDetail = { detailBudgetId = snap.budget.id },
                            )
                        }
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { editing = BudgetEntity(period = periodFilter ?: BudgetPeriod.MONTH, limitAmount = 0) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text("Thêm hạn mức", fontWeight = FontWeight.SemiBold) },
        )
    }

    // Chồng sheet theo thứ tự: Sửa giao dịch → Chi tiết giao dịch → Sửa hạn mức → Chi tiết hạn mức.
    val detailSnapshot = remember(snapshots, detailBudgetId) { detailBudgetId?.let { id -> snapshots.find { it.budget.id == id } } }
    val openTx = remember(txs, openTxId) { openTxId?.let { id -> txs.find { it.id == id } } }
    val editingTx = remember(txs, editingTxId) { editingTxId?.let { id -> txs.find { it.id == id } } }
    when {
        editingTx != null -> TransactionEditorSheet(editingTx, categories) { editingTxId = null }
        openTx != null -> TransactionDetailSheet(
            tx = openTx,
            all = txs,
            categories = categories,
            bills = bills,
            onClose = { openTxId = null },
            onEdit = { editingTxId = openTx.id; openTxId = null },
        )
        editing != null -> BudgetEditorSheet(
            initial = editing!!,
            existingBudgets = budgets,
            categories = categories,
            txs = txs,
            today = today,
            zone = zone,
            cycle = cycle,
            fixed = fixed,
            shares = shares,
            onClose = { editing = null },
            onSwitchToExisting = { existing -> editing = existing },
            onDelete = ::deleteBudget,
            onSave = { saved ->
                editing = null
                scope.launch { c.dao.upsert(saved); c.alerts.evaluate() }
            },
        )
        detailSnapshot != null -> BudgetDetailSheet(
            snapshot = detailSnapshot,
            category = detailSnapshot.budget.categoryId?.let(categoryMap::get),
            categories = categoryMap,
            billNames = billNames,
            cycle = cycle,
            onEdit = { editing = detailSnapshot.budget },
            onDelete = { deleteBudget(detailSnapshot.budget) },
            onOpenTx = { openTxId = it },
            onClose = { detailBudgetId = null },
        )
    }
}

@Composable
private fun BudgetSectionTitle(title: String, count: Int, trailingHint: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            StatusPill(
                text = count.toString(),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (trailingHint != null) {
            Text(
                trailingHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PeriodFilterBar(
    periods: List<BudgetPeriod>,
    selected: BudgetPeriod?,
    counts: Map<BudgetPeriod, Int>,
    totalCount: Int,
    onSelect: (BudgetPeriod?) -> Unit,
) {
    val palette = LocalPalette.current
    val options: List<BudgetPeriod?> = listOf(null) + periods
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
    ) {
        options.forEach { option ->
            val active = selected == option
            val label = if (option == null) "Tất cả ($totalCount)" else "${option.label} (${counts[option] ?: 0})"
            Box(
                Modifier
                    .weight(if (option == null) 1.25f else 1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (active) palette.cardSurface else Color.Transparent)
                    .selectable(active, role = Role.Tab) { onSelect(option) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Thẻ Hero tiêu điểm hiển thị vòng tròn tiến độ, số còn được tiêu, nhịp chi và 3 chỉ số chính. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocalBudgetHero(
    snapshot: BudgetSnapshot,
    category: CategoryEntity?,
    cycle: MonthCycle,
    totalBudgets: Int,
    safeTotal: Int,
    warnTotal: Int,
    overTotal: Int,
    hidden: Boolean,
    onOpenDetail: () -> Unit,
    onEdit: () -> Unit,
) {
    val palette = LocalPalette.current
    val isAlarm = snapshot.level != BudgetCalculator.NONE
    val title = category?.name ?: "Tổng chi tiêu"
    val ratio by animateFloatAsState(
        targetValue = snapshot.spentRatio,
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "hero_budget_ring",
    )

    HeroBannerCard(
        modifier = Modifier
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClickLabel = "Xem chi tiết hạn mức", onClick = onOpenDetail),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // Tiêu đề kỳ + nút sửa nhanh
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "$title · ${periodHeading(snapshot, cycle)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        periodWindowLabel(snapshot),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable(onClickLabel = "Sửa hạn mức", onClick = onEdit),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.EditPen, "Sửa hạn mức", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            // Vòng tiến độ + Số tiền còn được tiêu / đã vượt
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BudgetRingGauge(
                    ratio = ratio,
                    percent = snapshot.percent,
                    level = snapshot.level,
                    modifier = Modifier.size(88.dp),
                )

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when {
                            snapshot.remaining < 0 -> "Đã vượt hạn mức"
                            snapshot.nothingToShare -> "Tháng này không có tiền để chia"
                            snapshot.remaining == 0L -> "Đã chạm hạn mức"
                            else -> "Còn được tiêu"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.84f),
                    )
                    AmountText(
                        amount = abs(snapshot.remaining),
                        prefix = if (snapshot.remaining < 0) "−" else "",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (snapshot.remaining < 0) Color(0xFFFCA5A5) else Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    when {
                        snapshot.level == BudgetCalculator.EXCEEDED -> StatusPill(
                            text = "Vượt mức · cần hãm lại",
                            color = Color.White,
                            background = palette.alarmFill,
                        )
                        snapshot.level == BudgetCalculator.WARNING -> StatusPill(
                            text = "Sắp chạm trần 100%",
                            color = Color.White,
                            background = palette.alarmFill,
                        )
                        snapshot.nothingToShare -> StatusPill(
                            text = "Nên dừng chi thêm",
                            color = Color(0xFFFEF3C7),
                            background = Color(0xFFD97706).copy(alpha = 0.42f),
                        )
                        snapshot.isFastPace -> StatusPill(
                            text = "Chi nhanh hơn lịch",
                            color = Color(0xFFFEF3C7),
                            background = Color(0xFFD97706).copy(alpha = 0.42f),
                        )
                        else -> StatusPill(
                            text = if (snapshot.daysLeft > 1) "Đúng nhịp · còn ${snapshot.daysLeft} ngày" else "Trong mức an toàn",
                            color = Color(0xFFD1FAE5),
                            background = Color.White.copy(alpha = 0.16f),
                        )
                    }
                }
            }

            // Bảng kính mờ 3 chỉ số chính
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White.copy(alpha = 0.11f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        HeroMetricCell(
                            label = "Đã chi",
                            amount = snapshot.spent,
                            color = if (isAlarm) Color(0xFFFCA5A5) else Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.15f)))
                        HeroMetricCell(
                            label = "Hạn mức",
                            amount = snapshot.budget.limitAmount,
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.15f)))
                        if (snapshot.remaining > 0 && snapshot.daysLeft > 1) {
                            HeroMetricCell(
                                label = "Gợi ý/ngày",
                                amount = snapshot.dailyAllowance,
                                color = Color(0xFF6EE7B7),
                                modifier = Modifier.weight(1f),
                            )
                        } else if (snapshot.totalDays > 1) {
                            HeroMetricCell(
                                label = "TB/ngày",
                                amount = snapshot.dailyAverage,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Giao dịch", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.74f))
                                Text("${snapshot.entries.size} khoản", style = MaterialTheme.typography.titleSmall, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    snapshot.share?.let { share ->
                        Text(
                            shareText(share, hidden),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    if (snapshot.leftOut > 0) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.13f))
                        Text(
                            "Không tính ${displayVnd(snapshot.leftOut, hidden)} ${leftOutLabel(snapshot)} trong kỳ",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                }
            }

            // Thanh tóm tắt trạng thái chung & gợi ý chạm xem chi tiết
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (totalBudgets > 1) {
                    FlowRow(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (overTotal > 0) StatusPill("$overTotal vượt", Color.White, background = palette.alarmFill)
                        if (warnTotal > 0) StatusPill("$warnTotal sắp hết", Color.White, background = palette.alarmFill)
                        if (safeTotal > 0) StatusPill("$safeTotal an toàn", Color.White, background = Color.White.copy(alpha = 0.16f))
                    }
                } else {
                    Text(
                        if (snapshot.entries.isEmpty()) "Chưa có khoản chi nào" else "${snapshot.entries.size} giao dịch trong kỳ",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.84f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Chi tiết", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.SemiBold)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun HeroMetricCell(label: String, amount: Long, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.74f), maxLines = 1)
        AmountText(amount = amount, style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.Bold)
    }
}

/** Vòng tròn tiến độ có vạch đánh dấu mốc cảnh báo 80%. */
@Composable
private fun BudgetRingGauge(
    ratio: Float,
    percent: Int,
    level: Int,
    modifier: Modifier = Modifier,
) {
    val arcColor = if (level != BudgetCalculator.NONE) Color(0xFFFF5A5A) else Color.White
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val diameter = size.minDimension - inset * 2f
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

            drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, false, topLeft, arcSize, style = stroke)
            if (ratio > 0f) {
                drawArc(arcColor, -90f, (360f * ratio).coerceAtLeast(8f), false, topLeft, arcSize, style = stroke)
            }

            // Vạch đánh dấu mốc báo đỏ 80% trên vòng tròn
            val angleRad = Math.toRadians((-90.0 + 360.0 * 0.80))
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rInner = diameter / 2f - strokePx * 0.58f
            val rOuter = diameter / 2f + strokePx * 0.58f
            drawLine(
                color = Color.White.copy(alpha = 0.75f),
                start = Offset(cx + (rInner * cos(angleRad)).toFloat(), cy + (rInner * sin(angleRad)).toFloat()),
                end = Offset(cx + (rOuter * cos(angleRad)).toFloat(), cy + (rOuter * sin(angleRad)).toFloat()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(64.dp),
        ) {
            FitText(
                text = formatPercent(percent),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                minFontSizeSp = 10f,
            )
            Text(
                when (level) {
                    BudgetCalculator.EXCEEDED -> "vượt"
                    BudgetCalculator.WARNING -> "sắp hết"
                    else -> "đã dùng"
                },
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
            )
        }
    }
}

/** Thẻ Hero tổng quan khi người dùng đặt nhiều hạn mức danh mục nhưng chưa có hạn mức tổng chi. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AggregateHealthHero(
    snapshots: List<BudgetSnapshot>,
    periodFilter: BudgetPeriod?,
    hidden: Boolean,
    onAddOverall: () -> Unit,
) {
    val palette = LocalPalette.current
    val total = snapshots.size
    val safe = snapshots.count { it.level == BudgetCalculator.NONE }
    val warn = snapshots.count { it.level == BudgetCalculator.WARNING }
    val over = snapshots.count { it.level == BudgetCalculator.EXCEEDED }
    val samePeriod = snapshots.map { it.budget.period }.distinct().size == 1
    val safeRatio by animateFloatAsState(
        targetValue = if (total == 0) 1f else safe.toFloat() / total,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "aggregate_safe_ring",
    )

    HeroBannerCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 7.5.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(Color.White.copy(alpha = 0.22f), 0f, 360f, false, style = stroke)
                        drawArc(
                            color = if (over + warn > 0 && safe == 0) Color(0xFFFF5A5A) else Color.White,
                            startAngle = -90f,
                            sweepAngle = 360f * safeRatio,
                            useCenter = false,
                            style = stroke,
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$safe/$total", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                        Text("an toàn", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        periodFilter?.let { "Tổng quan hạn mức ${it.label.lowercase()}" } ?: "Tổng quan sức khỏe hạn mức",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f),
                    )
                    Text(
                        when {
                            over > 0 -> "$over mục đã vượt mức"
                            warn > 0 -> "$warn mục sắp chạm trần"
                            else -> "Mọi mục đều trong kiểm soát"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    if (samePeriod) {
                        val sumSpent = snapshots.sumOf { it.spent }
                        val sumLimit = snapshots.sumOf { it.budget.limitAmount }
                        Text(
                            "Tổng ${displayVnd(sumSpent, hidden)} / ${displayVnd(sumLimit, hidden)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (over > 0) StatusPill("$over vượt", Color.White, background = palette.alarmFill)
                    if (warn > 0) StatusPill("$warn sắp hết", Color.White, background = palette.alarmFill)
                    if (safe > 0) StatusPill("$safe an toàn", Color.White, background = Color.White.copy(alpha = 0.16f))
                }
                StatusPill(
                    text = "+ Hạn mức tổng chi",
                    color = Color.White,
                    background = Color.White.copy(alpha = 0.22f),
                    onClick = onAddOverall,
                )
            }
        }
    }
}

/** Thẻ từng hạn mức: tiến độ trực quan có mốc 80% + nhịp thời gian, 3 cột số liệu cân đối, chạm để xem chi tiết. */
@Composable
private fun BudgetCard(
    snapshot: BudgetSnapshot,
    category: CategoryEntity?,
    cycle: MonthCycle,
    hidden: Boolean,
    onOpenDetail: () -> Unit,
) {
    val palette = LocalPalette.current
    val title = category?.name ?: "Tổng chi tiêu"
    val visual = if (category != null) categoryVisual(category.name, palette, category.isBill)
    else CategoryVisual(AppIcons.Target, MaterialTheme.colorScheme.primary)
    val isAlarm = snapshot.level != BudgetCalculator.NONE
    val barColor = if (isAlarm) palette.alarm else visual.color
    val progress by animateFloatAsState(
        targetValue = snapshot.spentRatio,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "budget_bar_${snapshot.budget.id}",
    )

    GlassCard(
        containerColor = if (isAlarm) palette.alarmSurface else palette.cardSurface,
        borderColor = if (isAlarm) palette.alarmBorder else palette.cardBorder,
        onClick = onOpenDetail,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            // 1. Biểu tượng + tên + chu kỳ + trạng thái %
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(visual.icon, if (isAlarm) palette.alarm else visual.color, size = 40.dp, iconSize = 19.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val txCountText = if (snapshot.entries.isNotEmpty()) " · ${snapshot.entries.size} GD" else ""
                    Text(
                        "${periodShortSubtitle(snapshot, cycle)}$txCountText",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isAlarm) palette.alarm.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusPill(
                        text = when {
                            snapshot.level == BudgetCalculator.EXCEEDED -> "VƯỢT ${formatPercent(snapshot.percent)}"
                            snapshot.level == BudgetCalculator.WARNING -> "SẮP HẾT ${formatPercent(snapshot.percent)}"
                            snapshot.isFastPace -> "${formatPercent(snapshot.percent)} · Nhanh"
                            else -> formatPercent(snapshot.percent)
                        },
                        color = when {
                            isAlarm -> Color.White
                            snapshot.isFastPace -> palette.warning
                            else -> barColor
                        },
                        background = when {
                            isAlarm -> palette.alarmFill
                            snapshot.isFastPace -> palette.warningContainer
                            else -> barColor.copy(alpha = if (palette.isDark) 0.2f else 0.13f)
                        },
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // 2. Thanh tiến độ có mốc báo đỏ 80% và vạch nhịp thời gian hiện tại
            BudgetProgressBar(
                progress = progress,
                timeRatio = if (snapshot.totalDays > 1 && snapshot.elapsedDays < snapshot.totalDays) snapshot.timeRatio else null,
                barColor = barColor,
                isAlarm = isAlarm,
            )

            // 3. Hàng 3 chỉ số chuẩn tabular-nums (tự thu nhỏ khi số dài)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Đã chi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(snapshot.spent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Hạn mức", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(
                        snapshot.budget.limitAmount,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (snapshot.remaining < 0) "Đã vượt" else "Còn lại",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AmountText(
                        amount = abs(snapshot.remaining),
                        style = MaterialTheme.typography.titleSmall,
                        color = when {
                            isAlarm -> palette.alarm
                            snapshot.remaining > 0 -> palette.income
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // 4. Dải gợi ý nhịp chi tiêu & chi phí cố định đã bỏ qua
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isAlarm) palette.cardSurface else MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val paceText = when {
                        snapshot.level == BudgetCalculator.EXCEEDED ->
                            "Đã vượt ${displayVnd(-snapshot.remaining, hidden)} so với hạn mức"
                        snapshot.level == BudgetCalculator.WARNING ->
                            if (snapshot.daysLeft > 1) "Sắp chạm trần · gợi ý ≤ ${displayVnd(snapshot.dailyAllowance, hidden)}/ngày"
                            else "Sắp chạm trần · chỉ còn ${displayVnd(snapshot.remaining, hidden)} hôm nay"
                        snapshot.nothingToShare ->
                            "Tháng này không có tiền để chia"
                        snapshot.isFastPace ->
                            "Chi nhanh hơn lịch · dự kiến ~${displayVnd(snapshot.projectedSpent, hidden)} cuối kỳ"
                        snapshot.daysLeft > 1 ->
                            "Gợi ý chi ≤ ${displayVnd(snapshot.dailyAllowance, hidden)}/ngày trong ${snapshot.daysLeft} ngày còn lại"
                        else ->
                            "Trong mức an toàn · còn ${displayVnd(snapshot.remaining, hidden)} hôm nay"
                    }
                    Text(
                        paceText,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = when {
                            isAlarm -> palette.alarm
                            snapshot.isFastPace -> palette.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (isAlarm || snapshot.isFastPace) FontWeight.SemiBold else FontWeight.Normal,
                    )
                    snapshot.share?.let { share ->
                        Text(
                            shareText(share, hidden),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        )
                    }
                    if (snapshot.leftOut > 0) {
                        Text(
                            "Không tính ${displayVnd(snapshot.leftOut, hidden)} ${leftOutLabel(snapshot)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        )
                    }
                }
            }
        }
    }
}

/** Thanh tiến độ bo tròn có vạch đánh dấu mốc cảnh báo 80% và mốc thời gian đã qua của kỳ. */
@Composable
private fun BudgetProgressBar(
    progress: Float,
    timeRatio: Float?,
    barColor: Color,
    isAlarm: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val trackColor = palette.track
    val timeTickColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (palette.isDark) 0.72f else 0.45f)
    val warnMarkColor = if (isAlarm) Color.White.copy(alpha = 0.85f) else palette.alarm.copy(alpha = 0.5f)

    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val barHeight = 9.dp.toPx()
        val top = (size.height - barHeight) / 2f
        val radius = CornerRadius(barHeight / 2f, barHeight / 2f)

        // Nền thanh
        drawRoundRect(color = trackColor, topLeft = Offset(0f, top), size = Size(size.width, barHeight), cornerRadius = radius)

        // Phần đã chi
        if (progress > 0f) {
            val fillWidth = (size.width * progress).coerceAtLeast(barHeight)
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.8f), barColor), startX = 0f, endX = fillWidth),
                topLeft = Offset(0f, top),
                size = Size(fillWidth.coerceAtMost(size.width), barHeight),
                cornerRadius = radius,
            )
        }

        // Vạch mốc cảnh báo 80%
        val warnX = size.width * 0.80f
        drawLine(
            color = warnMarkColor,
            start = Offset(warnX, top + 1.dp.toPx()),
            end = Offset(warnX, top + barHeight - 1.dp.toPx()),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Vạch nhịp thời gian (hôm nay đang ở đâu trong tuần/tháng)
        if (timeRatio != null && timeRatio in 0.03f..0.97f) {
            val tickX = size.width * timeRatio
            drawLine(
                color = timeTickColor,
                start = Offset(tickX, 1.dp.toPx()),
                end = Offset(tickX, size.height - 1.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

/** Xem nhanh 3 giao dịch gần nhất khi chỉ có 1 hạn mức đang hiển thị (tránh lặp thẻ dưới Hero). */
@Composable
private fun RecentBudgetEntriesCard(
    snapshot: BudgetSnapshot,
    categories: Map<Long, CategoryEntity>,
    billNames: Map<Long, String>,
    onOpenAll: () -> Unit,
    onOpenTx: (Long) -> Unit,
) {
    val palette = LocalPalette.current
    GlassCard {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Giao dịch trong hạn mức", style = MaterialTheme.typography.titleMedium)
                Hint(if (snapshot.entries.isEmpty()) "Chưa phát sinh khoản chi nào" else "${snapshot.entries.size} giao dịch đã tính vào kỳ này")
            }
            if (snapshot.entries.isNotEmpty()) {
                TextButton(onClick = onOpenAll, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("Xem tất cả", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (snapshot.entries.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            snapshot.entries.take(3).forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                BudgetEntryCompactRow(entry, categories, billNames) { onOpenTx(entry.tx.id) }
            }
        }
    }
}

@Composable
private fun BudgetEntryCompactRow(
    entry: BudgetEntry,
    categories: Map<Long, CategoryEntity>,
    billNames: Map<Long, String>,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val tx = entry.tx
    val cat = tx.categoryId?.let(categories::get)
    val (icon, tint) = if (tx.type == TxType.TRANSFER) AppIcons.SwapHorizontal to palette.transfer
    else categoryVisual(cat?.name, palette, cat?.isBill == true).let { it.icon to it.color }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(icon, tint, size = 34.dp, iconSize = 16.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                tx.content.ifBlank { cat?.name ?: "Không có nội dung" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val tag = when {
                tx.type == TxType.TRANSFER -> "Phí chuyển khoản"
                tx.billId != null && tx.billId in billNames -> "Định kỳ: ${billNames[tx.billId]}"
                else -> cat?.name ?: "Chưa phân loại"
            }
            Text(
                "${dateTimeText(tx.occurredAt)} · $tag",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AmountText(entry.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** Khối gợi ý tạo nhanh thông minh dựa trên chi tiêu thực tế của người dùng. */
@Composable
private fun QuickSuggestionsCard(
    title: String,
    subtitle: String,
    suggestions: List<QuickBudgetSuggestion>,
    hidden: Boolean,
    onSelect: (QuickBudgetSuggestion) -> Unit,
) {
    val palette = LocalPalette.current
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Hint(subtitle)
            Spacer(Modifier.height(4.dp))
            suggestions.forEachIndexed { idx, s ->
                if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                val visual = if (s.categoryId == null) CategoryVisual(AppIcons.Target, MaterialTheme.colorScheme.primary)
                else categoryVisual(s.categoryName ?: s.title, palette, s.isBill)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(s) }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(visual.icon, visual.color, size = 38.dp, iconSize = 18.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(s.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(s.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusPill(
                        text = "+ ${if (hidden) "••••" else formatVndCompact(s.suggestedAmount)}",
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** Sheet chi tiết hạn mức: phân tích tốc độ chi, so sánh kỳ trước, toàn bộ giao dịch đã tính và các khoản cố định đã bỏ qua. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetDetailSheet(
    snapshot: BudgetSnapshot,
    category: CategoryEntity?,
    categories: Map<Long, CategoryEntity>,
    billNames: Map<Long, String>,
    cycle: MonthCycle,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenTx: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val title = category?.name ?: "Tổng chi tiêu"
    val visual = if (category != null) categoryVisual(category.name, palette, category.isBill)
    else CategoryVisual(AppIcons.Target, MaterialTheme.colorScheme.primary)
    val isAlarm = snapshot.level != BudgetCalculator.NONE
    val barColor = if (isAlarm) palette.alarm else visual.color
    val progress by animateFloatAsState(
        targetValue = snapshot.spentRatio,
        animationSpec = tween(650, easing = FastOutSlowInEasing),
        label = "detail_budget_bar",
    )
    var showExcluded by remember(snapshot.budget.id) { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Xóa hạn mức?",
            message = "Xóa hạn mức $title (${snapshot.budget.period.label.lowercase()})? Giao dịch đã ghi không bị ảnh hưởng.",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "detail_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(visual.icon, if (isAlarm) palette.alarm else visual.color, size = 44.dp, iconSize = 21.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint("${periodHeading(snapshot, cycle)} · ${periodWindowLabel(snapshot)}")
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

                    // Thẻ phân tích chi tiết
                    GlassCard(
                        containerColor = if (isAlarm) palette.alarmSurface else palette.cardSurface,
                        borderColor = if (isAlarm) palette.alarmBorder else palette.cardBorder,
                        contentPadding = 14.dp,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Tiến độ kỳ này",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                StatusPill(
                                    text = when {
                                        snapshot.level == BudgetCalculator.EXCEEDED -> "VƯỢT ${formatPercent(snapshot.percent)}"
                                        snapshot.level == BudgetCalculator.WARNING -> "SẮP HẾT ${formatPercent(snapshot.percent)}"
                                        snapshot.isFastPace -> "${formatPercent(snapshot.percent)} · Nhịp nhanh"
                                        else -> "${formatPercent(snapshot.percent)} · An toàn"
                                    },
                                    color = when {
                                        isAlarm -> Color.White
                                        snapshot.isFastPace -> palette.warning
                                        else -> barColor
                                    },
                                    background = when {
                                        isAlarm -> palette.alarmFill
                                        snapshot.isFastPace -> palette.warningContainer
                                        else -> barColor.copy(alpha = if (palette.isDark) 0.2f else 0.13f)
                                    },
                                )
                            }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Đã chi", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    AmountText(snapshot.spent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Hạn mức", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    AmountText(snapshot.budget.limitAmount, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
                                }
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(if (snapshot.remaining < 0) "Đã vượt" else "Còn lại", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    AmountText(
                                        abs(snapshot.remaining),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isAlarm) palette.alarm else if (snapshot.remaining > 0) palette.income else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }

                            BudgetProgressBar(
                                progress = progress,
                                timeRatio = if (snapshot.totalDays > 1 && snapshot.elapsedDays < snapshot.totalDays) snapshot.timeRatio else null,
                                barColor = barColor,
                                isAlarm = isAlarm,
                            )

                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Mốc báo 80%: ${displayVnd(snapshot.alertThreshold, hidden)}",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (snapshot.totalDays > 1) {
                                    Text(
                                        "Ngày ${snapshot.elapsedDays}/${snapshot.totalDays} (${(snapshot.timeRatio * 100).toInt()}%)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }

                            snapshot.share?.let { share ->
                                Text(
                                    shareText(share, hidden),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            HorizontalDivider(color = palette.subtleDivider)

                            // Lưới chỉ số thông minh: TB/ngày, Dự kiến, Gợi ý còn lại, Kỳ trước
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (snapshot.totalDays > 1) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        InsightTile(
                                            label = "Trung bình/ngày",
                                            value = displayVnd(snapshot.dailyAverage, hidden),
                                            modifier = Modifier.weight(1f),
                                        )
                                        InsightTile(
                                            label = "Dự kiến cuối kỳ",
                                            value = displayVnd(snapshot.projectedSpent, hidden),
                                            valueColor = if (snapshot.projectedSpent > snapshot.budget.limitAmount) palette.alarm else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (snapshot.daysLeft > 1) {
                                        InsightTile(
                                            label = "Gợi ý mỗi ngày còn lại",
                                            value = if (snapshot.remaining > 0) "≤ ${displayVnd(snapshot.dailyAllowance, hidden)}" else displayVnd(0L, hidden),
                                            valueColor = if (snapshot.remaining > 0) palette.income else palette.alarm,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    val prevDelta = if (snapshot.previousSpentToDate > 0 && snapshot.spent > 0) {
                                        ((snapshot.spent - snapshot.previousSpentToDate) * 100 / snapshot.previousSpentToDate).toInt()
                                    } else null
                                    val prevValue = if (snapshot.previousSpentToDate > 0) displayVnd(snapshot.previousSpentToDate, hidden) else "Chưa phát sinh"
                                    InsightTile(
                                        label = previousPeriodLabel(snapshot.budget.period) +
                                            if (snapshot.elapsedDays < snapshot.totalDays) ", đến ${MonthCycle.dayMonth(snapshot.previousUntil)}" else "",
                                        value = prevValue,
                                        badge = prevDelta?.let { d -> if (d > 0) "+$d%" else "$d%" },
                                        badgeColor = prevDelta?.let { d -> if (d <= 0) palette.income else palette.expense },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // Tiêu đề danh sách giao dịch
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Giao dịch đã tính", style = MaterialTheme.typography.titleMedium)
                            StatusPill(snapshot.entries.size.toString(), MaterialTheme.colorScheme.primary)
                        }
                        AmountText(snapshot.spent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }

                    if (snapshot.entries.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Hint(
                                "Chưa có giao dịch chi tiêu nào tính vào hạn mức này trong kỳ.",
                                Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                    }
                }
            }

            items(snapshot.entries, key = { "${it.tx.id}_${it.tx.categoryId}" }) { entry ->
                BudgetTransactionCard(
                    entry = entry,
                    categories = categories,
                    billNames = billNames,
                    hidden = hidden,
                    excluded = false,
                    onClick = { onOpenTx(entry.tx.id) },
                )
            }

            // Phần giao dịch chi phí cố định đã được bỏ qua (thu gọn mặc định, chạm để kiểm tra)
            if (snapshot.excludedEntries.isNotEmpty()) {
                item(key = "excluded_toggle") {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showExcluded = !showExcluded }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconSquircle(AppIcons.Scale, MaterialTheme.colorScheme.primary, size = 34.dp, iconSize = 16.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "Đã bỏ qua ${leftOutLabel(snapshot)} (${snapshot.excludedEntries.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    "Không tính ${displayVnd(snapshot.leftOut, hidden)} vào hạn mức này",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(
                                text = if (showExcluded) "Thu gọn" else "Xem",
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (showExcluded) {
                    items(snapshot.excludedEntries, key = { "ex_${it.tx.id}_${it.tx.categoryId}" }) { entry ->
                        BudgetTransactionCard(
                            entry = entry,
                            categories = categories,
                            billNames = billNames,
                            hidden = hidden,
                            excluded = true,
                            onClick = { onOpenTx(entry.tx.id) },
                        )
                    }
                }
            }

            item(key = "detail_delete") {
                Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Icon(AppIcons.Trash, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text("Xóa hạn mức này", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    badge: String? = null,
    badgeColor: Color? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FitText(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    color = valueColor,
                    fontWeight = FontWeight.Bold,
                    minFontSizeSp = 9.5f,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (badge != null && badgeColor != null) {
                    StatusPill(badge, badgeColor)
                }
            }
        }
    }
}

@Composable
private fun BudgetTransactionCard(
    entry: BudgetEntry,
    categories: Map<Long, CategoryEntity>,
    billNames: Map<Long, String>,
    hidden: Boolean,
    excluded: Boolean,
    onClick: () -> Unit,
) {
    val palette = LocalPalette.current
    val tx = entry.tx
    val cat = tx.categoryId?.let(categories::get)
    val isTransferFee = tx.type == TxType.TRANSFER
    val isBillTx = tx.billId != null && tx.billId in billNames
    val (icon, tint) = when {
        isTransferFee -> AppIcons.SwapHorizontal to palette.transfer
        isBillTx -> AppIcons.CalendarCheck to palette.categoryColors[5]
        else -> categoryVisual(cat?.name, palette, cat?.isBill == true).let { it.icon to it.color }
    }
    val reason = when {
        isTransferFee -> "Phí chuyển khoản"
        isBillTx -> "Định kỳ: ${billNames[tx.billId]} ${tx.billMonth?.let(::monthText).orEmpty()}".trim()
        excluded && cat != null -> "${cat.name} · không tính"
        cat != null -> cat.name
        else -> "Chưa chọn mục"
    }

    GlassCard(
        shape = RoundedCornerShape(18.dp),
        contentPadding = 12.dp,
        containerColor = if (excluded) MaterialTheme.colorScheme.surfaceContainerLow else palette.cardSurface,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(icon, tint, size = 36.dp, iconSize = 17.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    tx.content.ifBlank { "Không có nội dung" },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${dateTimeText(tx.occurredAt)} · ${tx.bank.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = reason,
                    color = tint,
                    background = tint.copy(alpha = if (palette.isDark) 0.18f else 0.11f),
                )
                if (entry.amount != tx.amount && !isTransferFee) {
                    Text(
                        "Chỉ tính phần của bạn trong ${displayVnd(tx.amount, hidden)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                AmountText(
                    amount = entry.amount,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (excluded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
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

/** Sheet tạo / sửa hạn mức: chọn chu kỳ dạng phân đoạn, chọn danh mục dạng lưới chip, gợi ý theo lịch sử chi tiêu và cảnh báo trùng lặp. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BudgetEditorSheet(
    initial: BudgetEntity,
    existingBudgets: List<BudgetEntity>,
    categories: List<CategoryEntity>,
    txs: List<TransactionEntity>,
    today: LocalDate,
    zone: ZoneId,
    cycle: MonthCycle,
    fixed: FixedCosts,
    shares: DailyShares,
    onClose: () -> Unit,
    onSwitchToExisting: (BudgetEntity) -> Unit,
    onDelete: (BudgetEntity) -> Unit,
    onSave: (BudgetEntity) -> Unit,
) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isNew = initial.id == 0L
    var budget by remember(initial) { mutableStateOf(initial) }
    var digits by remember(initial) { mutableStateOf(if (initial.limitAmount == 0L) "" else initial.limitAmount.toString()) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Kiểm tra trùng hạn mức (cùng chu kỳ và cùng danh mục với một hạn mức khác đang có).
    val duplicate = remember(budget.period, budget.categoryId, existingBudgets, initial.id) {
        existingBudgets.firstOrNull {
            it.id != initial.id && it.period == budget.period && it.categoryId == budget.categoryId
        }
    }

    // Chia đều tiền của tháng chỉ có nghĩa với hạn mức ngày.
    val auto = budget.autoDaily && budget.period == BudgetPeriod.DAY
    val share = remember(auto, budget.categoryId, existingBudgets, txs, today, shares) {
        if (auto) shares.of(budget, existingBudgets.filter { it.id != initial.id }, txs, today) else null
    }

    // Tham chiếu chi tiêu thực tế của mục & chu kỳ đang chọn để người dùng đặt con số sát thực tế.
    val preview = remember(budget.period, budget.categoryId, txs, today, cycle, fixed) {
        val probe = budget.copy(limitAmount = 1L)
        val range = BudgetCalculator.range(budget.period, today, zone, cycle)
        val prevRange = BudgetCalculator.previousRange(budget.period, today, zone, cycle)
        val startDate = range.start.toLocalDate(zone)
        val endDate = (range.end - 1).toLocalDate(zone)
        val totalDays = (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt().coerceAtLeast(1)
        val currentSpent = BudgetCalculator.spent(probe, txs, range, fixed)
        val prevSpent = BudgetCalculator.spent(probe, txs, prevRange, fixed)
        EditorReference(startDate, endDate, totalDays, currentSpent, prevSpent)
    }

    val presets = remember(budget.period) {
        when (budget.period) {
            BudgetPeriod.DAY -> listOf("100k" to 100_000L, "200k" to 200_000L, "300k" to 300_000L, "500k" to 500_000L, "1 tr" to 1_000_000L)
            BudgetPeriod.WEEK -> listOf("500k" to 500_000L, "1 tr" to 1_000_000L, "1,5 tr" to 1_500_000L, "2 tr" to 2_000_000L, "3 tr" to 3_000_000L)
            BudgetPeriod.MONTH -> listOf("1 tr" to 1_000_000L, "3 tr" to 3_000_000L, "5 tr" to 5_000_000L, "10 tr" to 10_000_000L, "15 tr" to 15_000_000L)
        }
    }

    val existingForPeriod = remember(existingBudgets, budget.period, initial.id) {
        existingBudgets.filter { it.period == budget.period && it.id != initial.id }.map { it.categoryId }.toSet()
    }

    if (confirmDelete) {
        val name = categories.find { it.id == initial.categoryId }?.name ?: "Tổng chi tiêu"
        ConfirmDeleteDialog(
            title = "Xóa hạn mức?",
            message = "Xóa hạn mức $name (${initial.period.label.lowercase()})? Giao dịch đã ghi không bị ảnh hưởng.",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete(initial) },
        )
    }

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Tiêu đề Sheet đồng bộ với GoalSheet & MonthStartDialog
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(AppIcons.Target, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (isNew) "Thêm hạn mức chi tiêu" else "Sửa hạn mức", style = MaterialTheme.typography.headlineSmall)
                    Hint("Báo đỏ và gửi thông báo khi dùng đến 80% và 100%")
                }
            }

            // 1. Chu kỳ áp dụng dạng phân đoạn 3 nút rõ ràng
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Chu kỳ áp dụng", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                ) {
                    PERIOD_DISPLAY_ORDER.forEach { p ->
                        val active = budget.period == p
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.cardSurface else Color.Transparent)
                                .selectable(active, role = Role.Tab) { budget = budget.copy(period = p) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Theo ${p.label.lowercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
                val rangeNote = when (budget.period) {
                    BudgetPeriod.DAY -> "Kỳ hiện tại: hôm nay (${MonthCycle.dayMonth(preview.startDate)})"
                    BudgetPeriod.WEEK -> "Kỳ hiện tại: ${MonthCycle.dayMonth(preview.startDate)} – ${MonthCycle.dayMonth(preview.endDate)} (7 ngày)"
                    BudgetPeriod.MONTH -> "Kỳ hiện tại: ${MonthCycle.dayMonth(preview.startDate)} – ${MonthCycle.dayMonth(preview.endDate)} (${preview.totalDays} ngày)"
                }
                Text(rangeNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // 2. Chọn phạm vi áp dụng dạng FlowRow gọn đẹp
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Áp dụng cho", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val options: List<CategoryEntity?> = listOf(null) + categories
                    options.forEach { cat ->
                        val isSelected = budget.categoryId == cat?.id
                        val hasExisting = cat?.id in existingForPeriod
                        val baseLabel = cat?.name ?: "Tổng chi tiêu"
                        StyledFilterChip(
                            selected = isSelected,
                            label = if (hasExisting) "$baseLabel •" else baseLabel,
                            onClick = { budget = budget.copy(categoryId = cat?.id) },
                        )
                    }
                }
                if (budget.categoryId == null) {
                    Hint("Chỉ gồm tiền tiêu hàng tháng như ăn uống, đi lại, tiêu dùng. Không tính đầu tư, tiết kiệm, quỹ, cho nợ, trả nợ và chi phí cố định.")
                }
                if (fixed.isFixedCategory(budget.categoryId)) {
                    Hint("Hạn mức đặt riêng cho danh mục cố định vẫn sẽ tính đủ các khoản thuộc mục này.")
                }
            }

            // Cảnh báo khi chọn trùng hạn mức đã tồn tại
            AnimatedVisibility(
                visible = duplicate != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                duplicate?.let { existing ->
                    val name = categories.find { it.id == existing.categoryId }?.name ?: "Tổng chi tiêu"
                    val current = if (existing.autoDaily) "Hạn mức đó đang chia đều tiền của tháng theo ngày" else "Mức hiện tại là ${displayVnd(existing.limitAmount, hidden)}"
                    NoticeBanner(
                        icon = AppIcons.AlertTriangle,
                        tint = palette.warning,
                        container = palette.warningContainer,
                        title = "Đã có hạn mức $name (${existing.period.label.lowercase()})",
                        detail = if (isNew) {
                            "$current. Lưu sẽ cập nhật trực tiếp lên hạn mức đó để tránh trùng."
                        } else {
                            "$current. Hãy chuyển sang sửa hạn mức đó thay vì tạo bản trùng."
                        },
                        action = {
                            FilledTonalButton(
                                onClick = { onSwitchToExisting(existing) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text("Mở hạn mức đó") }
                        },
                    )
                }
            }

            // 3. Tham chiếu chi tiêu thực tế của kỳ này & kỳ trước
            if (preview.currentSpent > 0 || preview.prevSpent > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(AppIcons.ChartBar, MaterialTheme.colorScheme.primary, size = 34.dp, iconSize = 16.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Kỳ này đã chi: ${displayVnd(preview.currentSpent, hidden)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (preview.prevSpent > 0) {
                                Text(
                                    "${previousPeriodLabel(budget.period)}: ${displayVnd(preview.prevSpent, hidden)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (preview.prevSpent > 0 && !auto) {
                            val suggested = roundBudgetSuggestion(preview.prevSpent)
                            StatusPill(
                                text = "Dùng ${if (hidden) "mức trước" else formatVndCompact(suggested)}",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    digits = suggested.toString()
                                    budget = budget.copy(limitAmount = suggested)
                                },
                            )
                        }
                    }
                }
            }

            // 4. Hạn mức ngày: số tiền cố định, hoặc tự chia đều tiền được chia cho cả tháng
            if (budget.period == BudgetPeriod.DAY) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Cách đặt mức", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(4.dp),
                    ) {
                        listOf(false to "Số tiền cố định", true to "Chia đều cả tháng").forEach { (value, label) ->
                            val active = auto == value
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) palette.cardSurface else Color.Transparent)
                                    .selectable(active, role = Role.Tab) { budget = budget.copy(autoDaily = value) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            if (auto) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.36f else 0.56f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (share != null) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconSquircle(
                                    icon = AppIcons.Sparkles,
                                    tint = MaterialTheme.colorScheme.primary,
                                    background = MaterialTheme.colorScheme.primary.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                                    size = 38.dp,
                                    iconSize = 18.dp,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text("Mức chi mỗi ngày", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    AmountText(share.amount, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold)
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f))
                            Text(
                                shareText(share, hidden),
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                "Ngày nào cũng cùng một mức, không đổi theo số đã tiêu. Mức chỉ đổi khi tiền lương, cách chia hoặc hạn mức tháng đổi.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        } else {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconSquircle(
                                    icon = AppIcons.Target,
                                    tint = MaterialTheme.colorScheme.primary,
                                    size = 36.dp,
                                    iconSize = 17.dp,
                                )
                                Text(
                                    if (budget.categoryId == null) "Tháng này chưa có lương nên chưa có tiền để chia. Cứ lưu, mức mỗi ngày sẽ tự tính khi có lương."
                                    else "Mục này chưa có hạn mức tháng nên chưa có số tiền để chia. Hãy đặt hạn mức tháng cho mục này trước.",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                }
            } else {
                MoneyInputField(
                    label = "Số tiền hạn mức",
                    digits = digits,
                    onDigitsChange = {
                        digits = it
                        budget = budget.copy(limitAmount = it.toLongOrNull() ?: 0)
                    },
                    presets = presets,
                )
            }

            // 5. Khung xem trước mốc cảnh báo 80% và mức tiêu bình quân/ngày
            if (!auto && budget.limitAmount > 0) {
                val warnAt = (budget.limitAmount * 80L) / 100L
                val previewLevel = BudgetCalculator.level(preview.currentSpent, budget.limitAmount)
                val previewPct = (preview.currentSpent * 100 / budget.limitAmount).coerceIn(0L, 9999L).toInt()
                val previewAlarm = previewLevel != BudgetCalculator.NONE
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (previewAlarm) palette.alarmSurface
                    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.36f else 0.56f),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Báo đỏ khi chạm ${displayVnd(warnAt, hidden)} (80%)",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = if (previewAlarm) palette.alarm else MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (preview.totalDays > 1) {
                                Text(
                                    "Bình quân ~${displayVnd(budget.limitAmount / preview.totalDays, hidden)}/ngày",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (previewAlarm) palette.alarm.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                                )
                            }
                        }
                        if (preview.currentSpent > 0) {
                            StatusPill(
                                text = "Hiện tại ${formatPercent(previewPct)}",
                                color = if (previewAlarm) Color.White else MaterialTheme.colorScheme.primary,
                                background = if (previewAlarm) palette.alarmFill else MaterialTheme.colorScheme.primary.copy(alpha = if (palette.isDark) 0.22f else 0.14f),
                            )
                        }
                    }
                }
            }

            // 6. Nút lưu & nút xóa an toàn
            val targetToSave = (if (isNew && duplicate != null) duplicate.copy(limitAmount = budget.limitAmount) else budget).copy(autoDaily = auto)
            val hasLimit = if (auto) share != null || budget.categoryId == null else budget.limitAmount > 0
            Button(
                onClick = { onSave(targetToSave) },
                enabled = hasLimit && (isNew || duplicate == null),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    if (isNew && duplicate != null) "Cập nhật hạn mức hiện có" else "Lưu hạn mức",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (!isNew) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Icon(AppIcons.Trash, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Xóa hạn mức", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

private data class EditorReference(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val totalDays: Int,
    val currentSpent: Long,
    val prevSpent: Long,
)

/** Hạn mức tổng chi bỏ cả tiền để dành và nợ; hạn mức danh mục chỉ bỏ khoản định kỳ. */
private fun leftOutLabel(snapshot: BudgetSnapshot): String =
    if (snapshot.budget.categoryId == null) "chi cố định, để dành, nợ" else "chi phí cố định"

private fun shareText(share: DailyShare, hidden: Boolean): String =
    "${if (share.fromPlan) "Lương chia cho chi tiêu" else "Hạn mức tháng"} ${displayVnd(share.pot, hidden)}, chia đều ${share.days} ngày"

private fun formatPercent(percent: Int): String = if (percent > 999) "999%+" else "$percent%"

private fun periodHeading(snapshot: BudgetSnapshot, cycle: MonthCycle): String = when (snapshot.budget.period) {
    BudgetPeriod.DAY -> "Hôm nay"
    BudgetPeriod.WEEK -> "Tuần này"
    BudgetPeriod.MONTH -> "Tháng ${cycle.monthOf(snapshot.endDate).monthValue}"
}

private fun periodWindowLabel(snapshot: BudgetSnapshot): String = when (snapshot.budget.period) {
    BudgetPeriod.DAY -> MonthCycle.dayMonth(snapshot.startDate)
    BudgetPeriod.WEEK, BudgetPeriod.MONTH ->
        "${MonthCycle.dayMonth(snapshot.startDate)} – ${MonthCycle.dayMonth(snapshot.endDate)} · Còn ${snapshot.daysLeft} ngày"
}

private fun periodShortSubtitle(snapshot: BudgetSnapshot, cycle: MonthCycle): String = when (snapshot.budget.period) {
    BudgetPeriod.DAY -> "Hôm nay · ${MonthCycle.dayMonth(snapshot.startDate)}"
    BudgetPeriod.WEEK -> "Tuần này · còn ${snapshot.daysLeft} ngày"
    BudgetPeriod.MONTH -> "Tháng ${cycle.monthOf(snapshot.endDate).monthValue} · còn ${snapshot.daysLeft} ngày"
}

private fun previousPeriodLabel(period: BudgetPeriod): String = when (period) {
    BudgetPeriod.DAY -> "Hôm qua"
    BudgetPeriod.WEEK -> "Tuần trước"
    BudgetPeriod.MONTH -> "Tháng trước"
}

/** Làm tròn số tiền gợi ý thành con số tròn đẹp (bội số 100k hoặc 500k) để người dùng dễ đọc. */
private fun roundBudgetSuggestion(amount: Long): Long = when {
    amount <= 0 -> 1_000_000L
    amount < 1_000_000L -> ((amount + 99_999L) / 100_000L) * 100_000L
    amount < 5_000_000L -> ((amount + 499_999L) / 500_000L) * 500_000L
    else -> ((amount + 999_999L) / 1_000_000L) * 1_000_000L
}

/** Tạo danh sách gợi ý hạn mức sát với chi tiêu thực tế của người dùng, không gợi ý danh mục không tồn tại. */
private fun buildQuickSuggestions(
    budgets: List<BudgetEntity>,
    categories: List<CategoryEntity>,
    txs: List<TransactionEntity>,
    today: LocalDate,
    zone: ZoneId,
    cycle: MonthCycle,
    fixed: FixedCosts,
    hidden: Boolean,
): List<QuickBudgetSuggestion> {
    val existingMonthCats = budgets.filter { it.period == BudgetPeriod.MONTH }.map { it.categoryId }.toSet()
    val monthRange = BudgetCalculator.range(BudgetPeriod.MONTH, today, zone, cycle)
    val variableTxs = Parts.expand(txs.filter { it.occurredAt in monthRange }).filter { !fixed.isFixed(it) && !fixed.isNotSpending(it.categoryId) && BudgetCalculator.spentOf(it) > 0 }
    val totalMonthSpend = variableTxs.sumOf(BudgetCalculator::spentOf)

    val result = mutableListOf<QuickBudgetSuggestion>()

    // 1. Gợi ý Tổng chi tháng nếu chưa có
    if (null !in existingMonthCats) {
        val suggested = if (totalMonthSpend >= 1_000_000L) roundBudgetSuggestion((totalMonthSpend * 115L) / 100L) else 10_000_000L
        val sub = if (totalMonthSpend > 0) "Tháng này đã chi ${displayVnd(totalMonthSpend, hidden)}"
        else "Kiểm soát toàn bộ chi tiêu hàng tháng"
        result.add(QuickBudgetSuggestion("Tổng chi tiêu · Tháng", sub, null, null, suggested))
    }

    // 2. Gợi ý các danh mục đang chi tiêu nhiều nhất trong tháng này
    val spendByCat = variableTxs
        .filter { it.categoryId != null }
        .groupBy { it.categoryId!! }
        .mapValues { (_, list) -> list.sumOf(BudgetCalculator::spentOf) }

    val topCategories = categories
        .filter { it.id !in existingMonthCats && !fixed.isFixedCategory(it.id) && !fixed.isNotSpending(it.id) }
        .sortedByDescending { spendByCat[it.id] ?: 0L }

    topCategories.filter { (spendByCat[it.id] ?: 0L) > 0 }.take(3).forEach { cat ->
        val spent = spendByCat[cat.id] ?: 0L
        val suggested = roundBudgetSuggestion((spent * 115L) / 100L).coerceAtLeast(500_000L)
        result.add(
            QuickBudgetSuggestion(
                title = "${cat.name} · Tháng",
                subtitle = "Tháng này đã chi ${displayVnd(spent, hidden)}",
                categoryId = cat.id,
                categoryName = cat.name,
                suggestedAmount = suggested,
                isBill = cat.isBill,
            ),
        )
    }

    // 3. Nếu chưa có đủ dữ liệu giao dịch trong tháng, bổ sung mẫu quen thuộc từ đúng danh mục đang có
    if (result.size < 3) {
        val defaults = listOf(
            "Ăn" to 3_000_000L,
            "Di chuyển" to 1_000_000L,
            "Mua sắm" to 2_000_000L,
        )
        defaults.forEach { (keyword, amount) ->
            if (result.size >= 3) return@forEach
            val cat = categories.firstOrNull {
                it.name.contains(keyword, ignoreCase = true) &&
                    it.id !in existingMonthCats &&
                    result.none { s -> s.categoryId == it.id }
            }
            if (cat != null) {
                result.add(
                    QuickBudgetSuggestion(
                        title = "${cat.name} · Tháng",
                        subtitle = "Gợi ý phổ biến hàng tháng",
                        categoryId = cat.id,
                        categoryName = cat.name,
                        suggestedAmount = amount,
                        isBill = cat.isBill,
                    ),
                )
            }
        }
    }

    return result.take(4)
}
