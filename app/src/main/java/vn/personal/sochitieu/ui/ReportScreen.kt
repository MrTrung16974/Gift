package vn.personal.sochitieu.ui

import vn.personal.sochitieu.domain.weekday
import vn.personal.sochitieu.domain.FixedCosts
import java.time.YearMonth
import androidx.compose.material3.AlertDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BankFlow
import vn.personal.sochitieu.domain.Bucket
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.Csv
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.Goals
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.PeriodKind
import vn.personal.sochitieu.domain.PeriodReport
import vn.personal.sochitieu.domain.ReportPeriod
import vn.personal.sochitieu.domain.ReportWorkbook
import vn.personal.sochitieu.domain.SpendItem
import vn.personal.sochitieu.domain.Xlsx
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatVndCompact
import vn.personal.sochitieu.domain.toIndex
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.domain.typeLabel
import java.io.OutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.atan2
import kotlin.math.hypot

private const val PAGE = 20

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(modifier: Modifier) {
    val c = rememberContainer()
    val context = LocalContext.current
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    val txs by observeAllTransactions()
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }
    val groups by observe { it.observePlanGroups() }
    val goals by observe { it.observeGoals() }

    val cycle by c.settings.monthCycle.collectAsStateWithLifecycle()
    var editingStart by remember { mutableStateOf(false) }

    var kind by rememberSaveable { mutableStateOf(PeriodKind.MONTH) }
    /** null = hôm nay, để app mở qua đêm vẫn sang ngày mới. */
    var anchorDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var customFrom by rememberSaveable { mutableLongStateOf(cycle.start(cycle.monthOf(today)).toEpochDay()) }
    var customTo by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var picking by remember { mutableStateOf(false) }
    var bank by rememberSaveable { mutableStateOf<Bank?>(null) }
    var editingPlan by remember { mutableStateOf(false) }
    var pickingIncome by remember { mutableStateOf(false) }
    var openPlanKey by rememberSaveable { mutableStateOf<Long?>(null) }
    var openTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingTxId by rememberSaveable { mutableStateOf<Long?>(null) }

    val anchor = anchorDay?.let(LocalDate::ofEpochDay) ?: today
    val period = if (kind == PeriodKind.CUSTOM) {
        ReportPeriod(kind, LocalDate.ofEpochDay(customFrom), LocalDate.ofEpochDay(customTo), cycle)
    } else {
        ReportPeriod.of(kind, anchor, cycle)
    }
    val isCurrent = today in period
    /** Về kỳ hiện tại thì đứng ở hôm nay, để đổi sang Ngày hay Tuần vẫn là hôm nay. */
    fun standAt(day: LocalDate) { anchorDay = day.toEpochDay().takeIf { day < today } }
    fun goTo(target: ReportPeriod) = standAt(if (today in target) today else target.from)
    fun move(step: Long) {
        when (kind) {
            PeriodKind.CUSTOM -> period.shifted(step).let { customFrom = it.from.toEpochDay(); customTo = it.to.toEpochDay() }
            PeriodKind.WEEK -> standAt(anchor.plusWeeks(step))
            else -> goTo(period.shifted(step))
        }
    }

    val report = remember(txs, categories, bills, groups, period, today, bank) { PeriodReport.build(period, txs, categories, bills, today, zone, bank, groups) }
    // Kế hoạch chỉ có nghĩa với trọn một tháng và mọi ngân hàng.
    val plan = remember(txs, groups, categories, bills, period, today, bank) {
        if (kind == PeriodKind.MONTH && bank == null && groups.isNotEmpty()) {
            MonthPlan.build(period.month, txs, groups, categories, bills, today, zone, cycle)
        } else {
            null
        }
    }
    // Mục tiêu tính đến hiện tại nên chỉ hiện ở tháng này.
    val goalProgress = remember(goals, txs, groups, categories, bills, today, cycle) {
        if (goals.isEmpty()) emptyList() else Goals(txs, groups, categories, bills, zone, cycle).let { g -> goals.map { g.progress(it, today) } }
    }
    val split = remember(report) { FixedCosts(groups, categories, bills).split(report.txs) }
    val unpaid = remember(txs, bills, period, today) {
        if (kind == PeriodKind.MONTH && bank == null) MonthlyBills.statuses(bills, period.month.toIndex(), txs, today, zone, cycle).filter { it.isOpen } else emptyList()
    }

    /** Ghi file người dùng vừa chọn chỗ lưu; [body] chạy ở luồng nền. */
    fun save(uri: Uri?, body: suspend (OutputStream) -> Unit) {
        if (uri != null) c.scope.launch(Dispatchers.IO) {
            val message = try {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { body(it) }
                "Đã xuất file."
            } catch (_: Exception) {
                "Không xuất được file."
            }
            withContext(Dispatchers.Main) { context.toast(message) }
        }
    }
    val exportExcel = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(XLSX_MIME)) { uri ->
        save(uri) { Xlsx.write(it, ReportWorkbook.sheets(report, zone, plan)) }
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        save(uri) { it.write(Csv.export(report.txs, categories, bills, zone).toByteArray()) }
    }
    val exportAll = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        save(uri) { it.write(Csv.export(c.dao.transactions(), c.dao.categories(), c.dao.bills(), zone).toByteArray()) }
    }

    if (editingPlan) PlanEditorSheet(groups, categories, bills) { editingPlan = false }
    if (pickingIncome) PlanIncomeSheet(txs, period.range(zone)) { pickingIncome = false }
    // Đóng giao dịch thì quay lại danh sách của khoản đang xem.
    val openTx = remember(txs, openTxId) { openTxId?.let { id -> txs.find { it.id == id } } }
    val editingTx = remember(txs, editingTxId) { editingTxId?.let { id -> txs.find { it.id == id } } }
    val planKey = openPlanKey
    when {
        editingTx != null -> TransactionEditorSheet(editingTx, categories) { editingTxId = null }
        openTx != null -> TransactionDetailSheet(openTx, txs, categories, bills, onClose = { openTxId = null }, onEdit = { editingTxId = openTx.id; openTxId = null })
        plan != null && planKey != null -> PlanEntriesSheet(plan, planKey, categories, bills, onOpenTx = { openTxId = it }) { openPlanKey = null }
    }
    if (editingStart) MonthStartDialog(period.month) { editingStart = false }
    if (picking && kind == PeriodKind.YEAR) {
        val current = cycle.monthOf(today).year
        val first = txs.minOfOrNull { it.occurredAt }?.let { cycle.monthOf(it.toLocalDate(zone)).year } ?: current
        YearPicker((minOf(first, period.month.year)..current).reversed().toList(), period.month.year, { picking = false }) { year ->
            goTo(ReportPeriod.of(kind, cycle.start(YearMonth.of(year, 1)), cycle))
            picking = false
        }
    } else if (picking) {
        PeriodPicker(period, today, cycle, onDismiss = { picking = false }) { from, to ->
            if (kind == PeriodKind.CUSTOM) { customFrom = from.toEpochDay(); customTo = to.toEpochDay() } else standAt(from)
            picking = false
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Tiêu đề + Ẩn số tiền
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Báo cáo chi tiêu", style = MaterialTheme.typography.headlineSmall)
                Hint(bank?.let { "Chỉ tiền ra vào ${it.label}" } ?: "Tính chung mọi ngân hàng")
            }
            PrivacyToggleButton()
        }

        // Chọn loại kỳ
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
        ) {
            PeriodKind.entries.forEach { option ->
                val active = kind == option
                Box(
                    Modifier
                        .weight(if (option == PeriodKind.CUSTOM) 1.4f else 1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) palette.cardSurface else Color.Transparent)
                        .selectable(active, role = Role.Tab) { kind = option; if (option == PeriodKind.CUSTOM) picking = true }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option.label,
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

        val banks = Bank.entries.filter { b -> b != Bank.OTHER || txs.any { it.bank == Bank.OTHER } }
        Choices(listOf<Bank?>(null) + banks, bank, { it?.label ?: "Tất cả" }) { bank = it }

        // Kỳ đang xem: lùi, tiến, hoặc chạm để chọn ngày
        val shortTitle = when (kind) {
            PeriodKind.MONTH -> "Tháng ${period.month.monthValue}/${period.month.year}"
            PeriodKind.YEAR -> "Năm ${period.month.year}"
            PeriodKind.DAY -> "${weekday(period.from)}, ${MonthCycle.dayMonth(period.from)}/${period.from.year}"
            PeriodKind.WEEK, PeriodKind.CUSTOM -> period.label.removePrefix("Tuần ")
        }
        val periodHint = when {
            kind == PeriodKind.CUSTOM -> "${period.days} ngày · Chạm để đổi"
            kind == PeriodKind.YEAR && (period.from.dayOfYear != 1 || period.to != period.from.withDayOfYear(period.from.lengthOfYear())) ->
                "${MonthCycle.dayMonth(period.from)}/${period.from.year} – ${MonthCycle.dayMonth(period.to)}/${period.to.year} · Chạm để đổi"
            kind == PeriodKind.YEAR -> "Chạm để chọn năm"
            else -> "Chạm để chọn ngày"
        }
        GlassCard(contentPadding = 6.dp, shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ move(-1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Kỳ trước") }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = "Chọn ngày") { picking = true }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            shortTitle,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isCurrent && kind != PeriodKind.CUSTOM) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "Hiện tại",
                                    Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        } else if (kind != PeriodKind.CUSTOM) {
                            StatusPill("Về hiện tại", MaterialTheme.colorScheme.primary, onClick = { anchorDay = null })
                        }
                    }
                    Text(
                        periodHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton({ move(1) }, enabled = period.to < today) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Kỳ sau") }
            }
            if (kind == PeriodKind.MONTH) {
                HorizontalDivider(Modifier.padding(horizontal = 8.dp), color = palette.subtleDivider)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = "Đổi ngày bắt đầu tháng") { editingStart = true }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.CalendarCheck, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                    Text(
                        "${MonthCycle.dayMonth(period.from)} – ${MonthCycle.dayMonth(period.to)} · ${period.days} ngày",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StatusPill("Đổi ngày", MaterialTheme.colorScheme.primary)
                }
            }
        }

        if (plan != null) {
            PlanHero(plan, report.needsReview, today.takeIf { isCurrent })
            PlanCard(plan, onPickIncome = { pickingIncome = true }, onOpen = { openPlanKey = it }) { editingPlan = true }
            if (isCurrent) GoalCard(goalProgress, groups)
        } else {
            HeroBannerCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Tổng chi",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        report.expenseDeltaPercent?.takeIf { kind != PeriodKind.DAY }?.let { delta ->
                            val badge = when {
                                delta > 0 -> "↑ $delta%"
                                delta < 0 -> "↓ ${-delta}%"
                                else -> "= kỳ trước"
                            }
                            StatusPill(
                                text = badge,
                                color = if (delta > 0) Color(0xFFFEE2E2) else Color(0xFFD1FAE5),
                                background = Color.White.copy(alpha = 0.18f),
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AmountText(report.expense, style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
                        changeFromBefore(report, hidden)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.84f))
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.13f),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF6EE7B7).copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(AppIcons.ArrowDownLeft, null, tint = Color(0xFF6EE7B7), modifier = Modifier.size(15.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Tổng thu", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                                    AmountText(
                                        amount = report.income,
                                        prefix = if (report.income > 0) "+" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color(0xFF6EE7B7),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }

                        val netAccent = if (report.net >= 0) Color(0xFFBAE6FD) else Color(0xFFFDA4AF)
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.13f),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape).background(netAccent.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        if (report.net >= 0) AppIcons.Sparkles else AppIcons.ArrowUpRight,
                                        null,
                                        tint = netAccent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("Chênh lệch", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                                    AmountText(
                                        amount = report.net,
                                        prefix = if (report.net > 0) "+" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    if (report.surplus > 0) {
                        Text(
                            "Chênh lệch gồm ${displayVnd(report.surplus, hidden)} trả dư, hoàn tiền chưa gắn.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    if (report.setAside > 0) {
                        Text(
                            "Chênh lệch đã trừ ${displayVnd(report.setAside, hidden)} gửi tiết kiệm.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f),
                        )
                    }
                    if (report.needsReview > 0) {
                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFD97706).copy(alpha = 0.38f)) {
                            Text(
                                "Có ${report.needsReview} giao dịch chưa xác nhận, chưa tính vào tổng.",
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFEF3C7),
                            )
                        }
                    }
                }
            }
        }

        // Chi vào mục nào
        GlassCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.PieChart, palette.expense, size = 38.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text("Chi vào mục nào", style = MaterialTheme.typography.titleMedium)
                    if (report.items.isNotEmpty()) {
                        Hint(
                            listOfNotNull(
                                changeFromBefore(report, hidden).takeIf { plan != null },
                                if (report.planItems.isEmpty()) "Chạm lát biểu đồ hoặc từng mục để xem chi tiết"
                                else "Cùng các nhóm với Chia lương · chạm để mở chi tiết",
                            ).joinToString(". "),
                        )
                    }
                }
                if (report.items.isNotEmpty()) {
                    StatusPill("${report.shownItems.size} mục", palette.expense)
                }
            }
            if (report.billsCountedElsewhere > 0) {
                Hint("Chưa gồm ${displayVnd(report.billsCountedElsewhere, hidden)} khoản định kỳ trả trong kỳ này nhưng đóng cho tháng khác, đã tính ở tháng đó.", Modifier.padding(top = 6.dp))
            }
            if (report.billsPaidElsewhere > 0) {
                Hint("Gồm ${displayVnd(report.billsPaidElsewhere, hidden)} khoản định kỳ đóng cho tháng này nhưng trả sớm hoặc trễ, ngoài kỳ này.", Modifier.padding(top = 6.dp))
            }
            if (report.items.isEmpty()) {
                Hint("Chưa có khoản chi nào trong kỳ này.", Modifier.padding(top = 12.dp, bottom = 6.dp))
            } else {
                Spacer(Modifier.height(14.dp))
                SpendSection(report, categories, hidden, onOpen = { openTxId = it }) { tx, categoryId -> c.scope.launch { c.ledger.fillCategory(tx, categoryId) } }
                report.savingItems.forEach { (name, amount) -> SavingsAside(name, amount) }
                if (plan != null) PlanVersusSpending(plan, report.expense)
            }
        }

        // Từng ngân hàng
        if (report.banks.isNotEmpty()) {
            GlassCard {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.Bank, MaterialTheme.colorScheme.primary, size = 38.dp, iconSize = 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text(if (bank == null) "Theo ngân hàng" else "Tiền ra vào ${bank?.label}", style = MaterialTheme.typography.titleMedium)
                        if (bank == null) Hint("Chạm vào một ngân hàng để xem riêng")
                    }
                }
                report.banks.forEachIndexed { i, flow ->
                    if (i > 0) HorizontalDivider(color = palette.subtleDivider)
                    BankFlowRow(
                        flow = flow,
                        tappable = bank == null,
                        modifier = Modifier.clickable(enabled = bank == null, onClickLabel = "Xem riêng") { bank = flow.bank },
                    )
                }
            }
        }

        // Tiết kiệm: tiền của mình, đứng riêng khỏi thu chi
        if (report.savings.isNotEmpty()) {
            val savingColor = palette.categoryColors[6]
            GlassCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.Savings, savingColor, size = 38.dp, iconSize = 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Tiết kiệm", style = MaterialTheme.typography.titleMedium)
                        Hint("Không tính vào thu, chi và hạn mức; tiền gửi được trừ khỏi chênh lệch.")
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.incomeContainer.copy(alpha = if (palette.isDark) 0.45f else 0.72f),
                        border = BorderStroke(1.dp, palette.income.copy(alpha = 0.22f)),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Đã gửi", style = MaterialTheme.typography.labelMedium, color = palette.income)
                            AmountText(report.savingsIn, style = MaterialTheme.typography.titleMedium, color = palette.income, fontWeight = FontWeight.Bold)
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.transferContainer.copy(alpha = if (palette.isDark) 0.45f else 0.72f),
                        border = BorderStroke(1.dp, palette.transfer.copy(alpha = 0.22f)),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Đã rút", style = MaterialTheme.typography.labelMedium, color = palette.transfer)
                            AmountText(report.savingsOut, style = MaterialTheme.typography.titleMedium, color = palette.transfer, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                report.savings.take(PAGE).forEach { tx ->
                    val isDeposit = tx.direction == Direction.OUT
                    HorizontalDivider(color = palette.subtleDivider)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = "Xem giao dịch") { openTxId = tx.id }
                            .padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(
                            icon = if (isDeposit) AppIcons.Savings else AppIcons.ArrowDownLeft,
                            tint = if (isDeposit) savingColor else palette.transfer,
                            size = 34.dp,
                            iconSize = 16.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(tx.typeLabel(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text("${dateTimeText(tx.occurredAt)} · ${tx.bank.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            AmountText(
                                tx.amount,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isDeposit) savingColor else palette.transfer,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                if (report.savings.size > PAGE) Hint("Và ${report.savings.size - PAGE} khoản khác, có đủ trong file Excel.")
            }
        }

        // Thu chi theo thời gian
        GlassCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.ChartBar, MaterialTheme.colorScheme.primary, size = 38.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (kind == PeriodKind.DAY) (if (isCurrent) "7 ngày gần nhất" else "7 ngày đến ${MonthCycle.dayMonth(period.to)}")
                        else "Diễn biến trong kỳ",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Hint("Chạm vào từng cột để xem chi tiết thu chi")
                }
            }
            Spacer(Modifier.height(6.dp))
            FlowChart(report.buckets, hidden, initial = report.buckets.lastIndex.takeIf { kind == PeriodKind.DAY })
        }

        // Tách khoản định kỳ và chi linh hoạt
        if ((bills.isNotEmpty() || split.fixed > 0) && plan == null) {
            val totalSplit = (split.fixed + split.other).coerceAtLeast(1)
            val fixedPct = (split.fixed * 100 / totalSplit).toInt()
            val otherPct = if (split.fixed + split.other == 0L) 0 else 100 - fixedPct
            val fixedRatio by animateFloatAsState(
                targetValue = if (split.fixed + split.other == 0L) 0f else split.fixed.toFloat() / totalSplit,
                animationSpec = tween(650),
                label = "split_ratio",
            )
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(AppIcons.Scale, MaterialTheme.colorScheme.primary, size = 38.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Text("Cố định và chi linh hoạt", style = MaterialTheme.typography.titleMedium)
                            Hint("Tỷ trọng khoản phải đóng so với chi tiêu thường ngày")
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(12.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.track),
                    ) {
                        if (split.fixed + split.other > 0L) {
                            Row(Modifier.fillMaxSize()) {
                                if (fixedRatio > 0f) {
                                    Box(Modifier.weight(fixedRatio.coerceAtLeast(0.02f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                                }
                                val otherWeight = (1f - fixedRatio)
                                if (otherWeight > 0f) {
                                    Box(Modifier.weight(otherWeight.coerceAtLeast(0.02f)).fillMaxHeight().background(palette.expense))
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Legend(MaterialTheme.colorScheme.primary, "Cố định ($fixedPct%)")
                            AmountText(split.fixed, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Legend(palette.expense, "Chi khác ($otherPct%)")
                            AmountText(split.other, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (unpaid.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.warningContainer.copy(alpha = if (palette.isDark) 0.45f else 0.7f),
                        ) {
                            Text(
                                "Còn ${unpaid.size} khoản định kỳ chưa đóng, dự kiến ${displayVnd(unpaid.sumOf { it.bill.expectedAmount }, hidden)}.",
                                Modifier.fillMaxWidth().padding(10.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.warning,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Chuyển khoản nội bộ
        val shownTransfers = remember(report) { report.transfers.takeLast(PAGE).reversed() }
        GlassCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.SwapHorizontal, palette.transfer, size = 38.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text("Chuyển khoản nội bộ", style = MaterialTheme.typography.titleMedium)
                    Hint(if (report.transfers.isEmpty()) "Chuyển giữa các tài khoản của bạn không tính vào thu chi" else "Chạm vào từng lần chuyển để xem chi tiết")
                }
                if (report.transfers.isNotEmpty()) {
                    StatusPill("${report.transfers.size} lần", palette.transfer)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (report.transfers.isEmpty()) {
                Hint("Không có giao dịch chuyển nội bộ trong kỳ này.")
            } else {
                if (report.transfers.size > shownTransfers.size) {
                    Hint("${report.transfers.size} lần, tổng ${displayVnd(report.transfers.sumOf { it.amount }, hidden)}. Gần nhất:", Modifier.padding(bottom = 4.dp))
                }
                shownTransfers.forEachIndexed { i, p ->
                    val targetTx = p.out ?: p.into
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = targetTx != null, onClickLabel = "Xem giao dịch") { targetTx?.let { openTxId = it.id } }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(AppIcons.SwapHorizontal, palette.transfer, size = 34.dp, iconSize = 16.dp)
                        Column(Modifier.weight(1f)) {
                            Text("${p.out?.bank?.label ?: "?"} → ${p.into?.bank?.label ?: "?"}", fontWeight = FontWeight.Medium)
                            val sub = listOfNotNull(
                                targetTx?.let { dateTimeText(it.occurredAt) },
                                if (p.fee > 0) "Phí ${displayVnd(p.fee, hidden)}" else null,
                            ).joinToString(" · ")
                            if (sub.isNotEmpty()) Hint(sub)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            AmountText(p.amount, style = MaterialTheme.typography.titleSmall, color = palette.transfer, fontWeight = FontWeight.SemiBold)
                            if (targetTx != null) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    if (i < shownTransfers.lastIndex) HorizontalDivider(color = palette.subtleDivider)
                }
            }
        }

        // Xuất file
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconSquircle(AppIcons.DocumentText, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                    Column(Modifier.weight(1f)) {
                        val exportLabel = when (kind) {
                            PeriodKind.MONTH -> "tháng ${period.month.monthValue}/${period.month.year}" + (bank?.let { " · ${it.label}" } ?: "")
                            PeriodKind.YEAR -> "năm ${period.month.year}" + (bank?.let { " · ${it.label}" } ?: "")
                            else -> report.title.replaceFirstChar { it.lowercase() }
                        }
                        Text("Xuất báo cáo $exportLabel", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Hint("Excel gồm ${if (plan != null) "cách chia tiền, " else ""}chi theo mục, theo thời gian và từng giao dịch. File xuất ra không mã hóa.")
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        { AppLock.awaitingResult = true; exportExcel.launch("${report.fileName}.xlsx") },
                        Modifier.weight(1f), enabled = report.txs.isNotEmpty(), shape = RoundedCornerShape(12.dp),
                    ) { Text("Excel") }
                    FilledTonalButton(
                        { AppLock.awaitingResult = true; exportCsv.launch("${report.fileName}.csv") },
                        Modifier.weight(1f), enabled = report.txs.isNotEmpty(), shape = RoundedCornerShape(12.dp),
                    ) { Text("CSV") }
                }
                if (report.txs.isEmpty()) Hint("Kỳ này chưa có giao dịch để xuất.")
                OutlinedButton(
                    onClick = { AppLock.awaitingResult = true; exportAll.launch("so-chi-tieu-$today.csv") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Xuất toàn bộ sổ (CSV)") }
            }
        }
    }
}

private fun changeFromBefore(report: PeriodReport, hidden: Boolean): String? = report.expenseDeltaPercent?.let { delta ->
    // Ghi rõ khoảng ngày đem so, vì kỳ chưa hết chỉ so với cùng số ngày của kỳ trước.
    val before = report.previous.label
    when {
        // Chi từng ngày chênh nhau rất nhiều nên phần trăm không nói lên gì.
        report.period.kind == PeriodKind.DAY -> "Ngày trước đó ($before) chi ${displayVnd(report.previousExpense, hidden)}"
        delta > 0 -> "Tăng $delta% so với $before (${displayVnd(report.previousExpense, hidden)})"
        delta < 0 -> "Giảm ${-delta}% so với $before (${displayVnd(report.previousExpense, hidden)})"
        else -> "Tương đương $before"
    }
}

@Composable
private fun BankFlowRow(flow: BankFlow, tappable: Boolean, modifier: Modifier) {
    val palette = LocalPalette.current
    val netColor = when {
        flow.net > 0 -> palette.income
        flow.net < 0 -> palette.expense
        else -> MaterialTheme.colorScheme.onSurface
    }
    val items = listOf(
        Triple("Thu", flow.income, "+"),
        Triple("Chi", flow.expense, "−"),
        Triple("Nhận nội bộ", flow.transferIn, "+"),
        Triple("Chuyển đi", flow.transferOut, "−"),
        Triple("Gửi tiết kiệm", flow.savingsIn, "−"),
        Triple("Rút tiết kiệm", flow.savingsOut, "+"),
        Triple("Được trả lại", flow.repaid, "+"),
    ).filter { it.second > 0 }

    Column(modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(
                icon = if (flow.bank == Bank.OTHER) AppIcons.Wallet else AppIcons.Bank,
                tint = MaterialTheme.colorScheme.primary,
                size = 34.dp,
                iconSize = 16.dp,
            )
            Text(flow.bank.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            AmountText(
                amount = flow.net,
                prefix = if (flow.net > 0) "+" else "",
                style = MaterialTheme.typography.titleSmall,
                color = netColor,
                fontWeight = FontWeight.Bold,
            )
            if (tappable) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (items.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items.forEach { (label, amount, sign) ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Hint(label, Modifier.weight(1f))
                            AmountText(
                                amount,
                                prefix = sign,
                                style = MaterialTheme.typography.bodyMedium,
                                color = when (label) {
                                    "Thu", "Được trả lại" -> palette.income
                                    "Chi" -> palette.expense
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

private fun LocalDate.pickerMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.pickerDate() = toLocalDate(ZoneOffset.UTC)

@Composable
private fun YearPicker(years: List<Int>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Chọn năm") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            years.forEach { year ->
                val active = year == selected
                Text(
                    "Năm $year",
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .selectable(active, role = Role.RadioButton) { onPick(year) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    },
    confirmButton = { TextButton(onDismiss) { Text("Hủy") } },
)

/** Chọn một ngày bất kỳ trong tuần, tháng, năm muốn xem; hoặc từ ngày đến ngày. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(period: ReportPeriod, today: LocalDate, cycle: MonthCycle, onDismiss: () -> Unit, onPick: (LocalDate, LocalDate) -> Unit) {
    val upToToday = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.pickerDate() <= today
            override fun isSelectableYear(year: Int) = year <= today.year
        }
    }
    val cancel = @Composable { TextButton(onDismiss) { Text("Hủy") } }
    if (period.kind == PeriodKind.CUSTOM) {
        val state = rememberDateRangePickerState(period.from.pickerMillis(), minOf(period.to, today).pickerMillis(), selectableDates = upToToday)
        val from = state.selectedStartDateMillis?.pickerDate()
        val to = state.selectedEndDateMillis?.pickerDate() ?: from
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton({ onPick(from!!, to!!) }, enabled = from != null) { Text("Xem") } },
            dismissButton = cancel,
        ) {
            DateRangePicker(
                state, Modifier.weight(1f),
                title = { Text("Từ ngày đến ngày", Modifier.padding(start = 24.dp, top = 16.dp)) },
                headline = {
                    Text(
                        if (from == null) "Chọn ngày đầu" else ReportPeriod(PeriodKind.CUSTOM, from, to!!).label,
                        Modifier.padding(start = 24.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge,
                    )
                },
                showModeToggle = false,
            )
        }
    } else {
        val state = rememberDatePickerState(maxOf(period.from, minOf(period.to, today)).pickerMillis(), selectableDates = upToToday)
        val date = state.selectedDateMillis?.pickerDate()
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton({ onPick(date!!, date) }, enabled = date != null) { Text("Xem") } },
            dismissButton = cancel,
        ) {
            DatePicker(
                state,
                title = { Text(date?.let { ReportPeriod.of(period.kind, it, cycle).label } ?: "Chọn ngày", Modifier.padding(start = 24.dp, top = 16.dp)) },
            )
        }
    }
}

@Composable
private fun SpendSection(report: PeriodReport, categories: List<CategoryEntity>, hidden: Boolean, onOpen: (Long) -> Unit, onCategory: (Long, Long) -> Unit) {
    val palette = LocalPalette.current
    val items = report.shownItems
    val visuals = items.map { categoryVisual(it.name, palette, it.isBill) }
    val total = items.sumOf { it.amount }.coerceAtLeast(1)
    var openKey by remember(report.period) { mutableStateOf<String?>(null) }
    val selectedIdx = items.indexOfFirst { it.key == openKey }
    val sweepProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "donut_sweep",
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Biểu đồ Donut ở giữa (chạm trực tiếp vào lát biểu đồ để chọn mục, chạm tâm để bỏ chọn)
        Box(Modifier.fillMaxWidth().height(216.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier
                    .size(206.dp)
                    .pointerInput(items, total) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                            val innerRadius = minOf(size.width, size.height) * 0.28f
                            if (dist < innerRadius) {
                                openKey = null
                                return@detectTapGestures
                            }
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                            if (angle < 0f) angle += 360f
                            var acc = 0f
                            val hit = items.firstOrNull { slice ->
                                val sweep = (slice.amount.toFloat() / total) * 360f
                                val inside = angle in acc..(acc + sweep)
                                acc += sweep
                                inside
                            }
                            if (hit != null) openKey = if (openKey == hit.key) null else hit.key
                        }
                    },
            ) {
                val baseStroke = 23.dp.toPx()
                val activeStroke = 29.dp.toPx()
                val inset = activeStroke / 2f + 2.dp.toPx()
                val diameter = size.minDimension - inset * 2f
                val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                val arcSize = Size(diameter, diameter)
                var startAngle = -90f
                val gap = if (items.size > 1) 2.5f else 0f
                items.forEachIndexed { idx, slice ->
                    val rawSweep = (slice.amount.toFloat() / total) * 360f * sweepProgress
                    val sweep = (rawSweep - gap).coerceAtLeast(1f)
                    val isSelected = idx == selectedIdx
                    drawArc(
                        color = visuals[idx].color.copy(alpha = if (selectedIdx == -1 || isSelected) 1f else 0.30f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = if (isSelected) activeStroke else baseStroke, cap = StrokeCap.Butt),
                    )
                    startAngle += rawSweep
                }
            }

            val focused = items.getOrNull(selectedIdx)
            val focusedColor = visuals.getOrNull(selectedIdx)?.color
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.width(120.dp),
            ) {
                Text(
                    focused?.name ?: "Tổng chi",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FitText(
                    text = if (hidden) "••••" else formatVndCompact(focused?.amount ?: total),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    minFontSizeSp = 12f,
                )
                if (focused != null) {
                    val pct = (focused.amount * 100 / total).toInt()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (focusedColor != null) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(focusedColor))
                        }
                        Text(
                            if (pct == 0) "<1% tổng chi" else "$pct% tổng chi",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = focusedColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                } else {
                    Text(
                        "${items.size} mục",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        // Từng mục: số tiền, tỷ lệ, so với kỳ trước; chạm để mở các khoản bên trong
        val max = items.maxOf { it.amount }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items.forEachIndexed { idx, item ->
                val visual = visuals[idx]
                val open = idx == selectedIdx
                val pct = item.amount * 100 / total
                val barFraction by animateFloatAsState((item.amount.toFloat() / max).coerceAtLeast(0.03f), tween(600), label = "cat_bar_$idx")
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (open) visual.color.copy(alpha = 0.10f) else Color.Transparent,
                ) {
                    Column {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable(onClickLabel = if (open) "Thu gọn" else "Xem từng khoản") { openKey = if (open) null else item.key }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                IconSquircle(visual.icon, visual.color, size = 34.dp, iconSize = 16.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull("${item.txs.size} khoản", changeText(item).takeIf { report.comparable && report.period.kind != PeriodKind.DAY }).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    AmountText(item.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (pct == 0L) "dưới 1%" else "$pct%",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                val chevronAngle by animateFloatAsState(if (open) 90f else 0f, tween(220), label = "cat_chev_$idx")
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp).rotate(chevronAngle),
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(palette.track)) {
                                Box(Modifier.fillMaxWidth(barFraction).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(visual.color))
                            }
                        }
                        AnimatedVisibility(
                            visible = open,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically(),
                        ) {
                            if (item.parts.isEmpty()) SpendDetails(item, categories, onOpen, onCategory)
                            else Column(Modifier.padding(top = 2.dp)) {
                                item.parts.forEach { part ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = visual.color.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                part.name,
                                                Modifier.weight(1f),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = visual.color,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            AmountText(part.amount, style = MaterialTheme.typography.labelLarge, color = visual.color, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    SpendDetails(part, categories, onOpen, onCategory)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Tiết kiệm có trong Chia lương nhưng không phải chi: hiện riêng để hai danh sách so được từng dòng. */
@Composable
private fun SavingsAside(name: String, amount: Long) {
    val palette = LocalPalette.current
    HorizontalDivider(Modifier.padding(vertical = 6.dp), color = palette.subtleDivider)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(AppIcons.Savings, palette.income, size = 34.dp, iconSize = 16.dp)
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Hint("Để dành, không tính vào chi")
        }
        AmountText(amount, style = MaterialTheme.typography.titleSmall, color = palette.income, fontWeight = FontWeight.Bold)
    }
}

private fun changeText(item: SpendItem): String? = PeriodReport.percentChange(item.amount, item.previous)?.let {
    when {
        it > 0 -> "tăng $it%"
        it < 0 -> "giảm ${-it}%"
        else -> "như kỳ trước"
    }
}

/** Các khoản trong một mục. Khoản chưa phân loại có thể chọn mục ngay tại đây. */
@Composable
private fun SpendDetails(item: SpendItem, categories: List<CategoryEntity>, onOpen: (Long) -> Unit, onCategory: (Long, Long) -> Unit) {
    val palette = LocalPalette.current
    var limit by remember(item.key) { mutableIntStateOf(PAGE) }
    Column(Modifier.padding(start = 12.dp, end = 6.dp, bottom = 8.dp)) {
        item.txs.take(limit).forEach { tx ->
            HorizontalDivider(color = palette.subtleDivider)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClickLabel = "Xem giao dịch") { onOpen(tx.id) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(tx.content.ifBlank { "Không có nội dung" }, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${dateTimeText(tx.occurredAt)} · ${tx.bank.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (item.isUncategorized && categories.isNotEmpty()) {
                        var choosing by remember(tx.id) { mutableStateOf(false) }
                        Box(Modifier.padding(top = 4.dp)) {
                            StatusPill(
                                text = "+ Chọn mục",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = { choosing = true },
                            )
                            DropdownMenu(choosing, { choosing = false }) {
                                categories.forEach { cat ->
                                    DropdownMenuItem({ Text(cat.name) }, { choosing = false; onCategory(tx.id, cat.id) })
                                }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    AmountText(BudgetCalculator.spentOf(tx), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        if (item.txs.size > limit) TextButton({ limit += 50 }) { Text("Xem thêm ${item.txs.size - limit} khoản") }
    }
}

@Composable
private fun Legend(color: Color, label: String) = Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Cột thu và chi cạnh nhau theo ngày, tháng hoặc năm; chạm vào cột để đọc số, hoặc chuyển sang bảng. */
@Composable
private fun FlowChart(days: List<Bucket>, hidden: Boolean, initial: Int?) {
    val palette = LocalPalette.current
    val highlight = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.35f else 0.55f)
    // Mở ra ở cột chi nhiều nhất, để thấy ngay lúc nào tốn nhất.
    var selected by remember(days) { mutableIntStateOf(initial ?: days.indices.maxWith(compareBy({ days[it].expense }, { days[it].income }, { it }))) }
    var table by rememberSaveable { mutableStateOf(false) }
    val max = days.maxOf { maxOf(it.income, it.expense) }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Legend(palette.income, "Thu")
            Legend(palette.expense, "Chi")
        }
        TextButton({ table = !table }) { Text(if (table) "Xem biểu đồ" else "Xem bảng") }
    }

    if (table) {
        val sumIncome = remember(days) { days.sumOf { it.income } }
        val sumExpense = remember(days) { days.sumOf { it.expense } }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                Text("Thời gian", Modifier.weight(1.4f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Thu", Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.income, fontWeight = FontWeight.SemiBold)
                Text("Chi", Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.expense, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider(color = palette.subtleDivider)
            days.forEach { d ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(d.title, Modifier.weight(1.4f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    FitText(
                        displayVnd(d.income, hidden),
                        Modifier.weight(2f),
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (d.income > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        minFontSizeSp = 9f,
                    )
                    FitText(
                        displayVnd(d.expense, hidden),
                        Modifier.weight(2f),
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (d.expense > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        minFontSizeSp = 9f,
                    )
                }
            }
            HorizontalDivider(color = palette.subtleDivider)
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Tổng cộng", Modifier.weight(1.4f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FitText(
                    displayVnd(sumIncome, hidden),
                    Modifier.weight(2f),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.income,
                    fontWeight = FontWeight.Bold,
                    minFontSizeSp = 9f,
                )
                FitText(
                    displayVnd(sumExpense, hidden),
                    Modifier.weight(2f),
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.expense,
                    fontWeight = FontWeight.Bold,
                    minFontSizeSp = 9f,
                )
            }
        }
        return
    }

    val picked = days[selected]
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, palette.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(picked.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Thu vào", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(picked.income, style = MaterialTheme.typography.titleSmall, color = palette.income, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Chi tiêu", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(picked.expense, style = MaterialTheme.typography.titleSmall, color = palette.expense, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (max == 0L) {
        Hint("Chưa có thu chi nào trong thời gian này.", Modifier.padding(vertical = 16.dp))
        return
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(168.dp)
            .padding(top = 12.dp)
            .semantics { contentDescription = "Biểu đồ thu chi. Chọn Xem bảng để đọc số liệu." }
            .pointerInput(days) {
                detectTapGestures { selected = (it.x / size.width * days.size).toInt().coerceIn(days.indices) }
            },
    ) {
        val slot = size.width / days.size
        val bar = minOf(13.dp.toPx(), slot / 3.2f)
        val gap = minOf(3.dp.toPx(), slot / 10)

        // Đường lưới ngang mờ tinh tế
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = size.height * frac
            drawLine(palette.subtleDivider, Offset(0f, y), Offset(size.width, y), 0.8.dp.toPx())
        }

        // Vùng sáng nổi bật cột đang chọn
        drawRoundRect(
            color = highlight,
            topLeft = Offset(selected * slot + slot * 0.04f, 0f),
            size = Size(slot * 0.92f, size.height),
            cornerRadius = CornerRadius(minOf(12.dp.toPx(), slot / 3)),
        )

        days.forEachIndexed { i, d ->
            val center = i * slot + slot / 2
            listOf(
                Triple(d.income, palette.income, center - bar - gap / 2),
                Triple(d.expense, palette.expense, center + gap / 2),
            ).forEach { (v, color, x) ->
                if (v > 0) {
                    val h = (size.height * v / max).coerceAtLeast(4.dp.toPx())
                    val r = CornerRadius(minOf(6.dp.toPx(), h, bar / 2))
                    val path = Path().apply {
                        addRoundRect(RoundRect(x, size.height - h, x + bar, size.height, r, r))
                    }
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            colors = listOf(color, color.copy(alpha = 0.72f)),
                            startY = size.height - h,
                            endY = size.height,
                        ),
                    )
                }
            }
        }
        drawLine(palette.track, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }

    Spacer(Modifier.height(6.dp))
    // Nhiều cột thì chỉ ghi nhãn cách quãng để chữ không đè nhau.
    val every = if (days.size <= 10) 1 else (days.size + 6) / 7
    Row(Modifier.fillMaxWidth()) {
        days.chunked(every).forEachIndexed { i, group ->
            val active = every == 1 && i == selected
            Text(
                group.first().label,
                Modifier.weight(group.size.toFloat()),
                textAlign = if (every == 1) TextAlign.Center else TextAlign.Start,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
