package vn.personal.sochitieu.ui

import vn.personal.sochitieu.domain.QuickEntry
import vn.personal.sochitieu.domain.Payee
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.CategoryLearner
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.Deduplicator
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.PlanPlacement
import vn.personal.sochitieu.domain.buildsUp
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.Parts
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.Savings
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.typeLabel
import vn.personal.sochitieu.domain.dayRange
import vn.personal.sochitieu.domain.foldVietnamese
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.monthOf
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex
import vn.personal.sochitieu.domain.Refunds
import vn.personal.sochitieu.domain.Splits
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.domain.weekday
import vn.personal.sochitieu.service.BankNotificationListener
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Số danh mục hiện sẵn khi ghi tay; còn lại nằm sau "Mục khác…". */
private const val QUICK_CATEGORIES = 6

private enum class Filter(val label: String) {
    ALL("Tất cả"),
    EXPENSE("Chi"),
    INCOME("Thu"),
    TRANSFER("Nội bộ"),
    SAVING("Tiết kiệm"),
    WAITING("Chờ trả"),
    REVIEW("Xem lại"),
}

@Composable
fun HistoryScreen(modifier: Modifier, onOpenBills: () -> Unit = {}, onOpenReport: () -> Unit = {}) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val cycle by c.settings.monthCycle.collectAsStateWithLifecycle()
    val currentMonthIndex = cycle.monthOf(today).toIndex()

    val displayName by c.settings.displayName.collectAsStateWithLifecycle()
    val txs by observeAllTransactions()
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }
    val groups by observe { it.observePlanGroups() }
    val rejected by observe { it.observeRejected() }

    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    var selectedMonth by rememberSaveable(cycle) { mutableIntStateOf(currentMonthIndex) }
    var allMonths by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    val requested = OpenRequest.txId
    LaunchedEffect(requested, txs) {
        if (requested != null && txs.any { it.id == requested }) { openId = requested; OpenRequest.txId = null }
    }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val newEntry = OpenRequest.newEntry
    LaunchedEffect(newEntry) {
        if (newEntry) { openId = null; editingTx = null; adding = true; OpenRequest.newEntry = false }
    }
    var sorting by rememberSaveable { mutableStateOf(false) }

    // Nhấn giữ một khoản chi để chọn nhiều khoản rồi chia tiền một lần.
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var selection by remember { mutableStateOf(emptySet<Long>()) }
    var splitting by remember { mutableStateOf(false) }
    var holdTipDismissed by rememberSaveable { mutableStateOf(false) }
    val selected = remember(selection, txs) { txs.filter { it.id in selection && it.type == TxType.EXPENSE } }
    val selecting = selected.isNotEmpty()
    BackHandler(selecting) { selection = emptySet() }
    val select = { tx: TransactionEntity ->
        val next = Splits.select(selection, tx, txs)
        if (next != null) selection = next
        else context.toast(
            if (tx.type != TxType.EXPENSE) "Chỉ chia được khoản chi."
            else if (tx.splitGroup != null) "Khoản này đang chia chung với nhóm khác."
            else "Khoản này không chia chung được với các khoản đã chọn.",
        )
    }

    val byId = remember(txs) { txs.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val billMap = remember(bills) { bills.associateBy { it.id } }

    val suggested = remember(txs, rejected) { TransferMatcher.suggested(txs, rejected.toSet()) }
    val foldedNames = remember(categories, bills) {
        Triple(categories.associate { it.id to it.name.foldVietnamese() }, bills.associate { it.id to it.name.foldVietnamese() }, Bank.entries.associateWith { it.label.foldVietnamese() })
    }

    val totalReviewCount = remember(txs) { txs.count { it.needsReview } }
    val openCount = remember(txs) { txs.count(CategoryLearner::isOpen) }
    val waiting = remember(txs) { txs.sumOf(Splits::remaining) }
    val waitingCount = remember(txs) { txs.filter { Splits.remaining(it) > 0 }.distinctBy { it.splitGroup ?: it.id }.size }
    val shared = remember(txs) { txs.filter { it.splitGroup != null }.groupBy { it.splitGroup } }
    val attentionBills = remember(bills, txs, today, cycle) { MonthlyBills.needingAttention(bills, txs, today, cycle) }

    val todayExpense = remember(txs, today) {
        val r = dayRange(today, zone)
        txs.filter { it.occurredAt in r }.sumOf(BudgetCalculator::spentOf)
    }

    val viewedMonth = monthOf(selectedMonth)
    val monthlyOverview = remember(txs, bills, viewedMonth, cycle, today) { ReportBuilder.monthlyOverview(viewedMonth, txs, zone, cycle, bills, today) }
    // Cùng một số với trang Báo cáo; chỉ tháng này mới còn tiền để tiêu.
    val plan = remember(txs, groups, categories, bills, today, selectedMonth, allMonths, cycle) {
        if (allMonths || selectedMonth != currentMonthIndex || groups.isEmpty()) null
        else MonthPlan.build(cycle.monthOf(today), txs, groups, categories, bills, today, zone, cycle)
    }
    val allIncome = remember(txs) { txs.sumOf(ReportBuilder::incomeOf) }
    val allExpense = remember(txs) { txs.sumOf(BudgetCalculator::spentOf) }
    val allSetAside = remember(txs) { Savings.setAside(txs) }
    val allSurplus = remember(txs) { Splits.surplus(null, txs) }

    // Bỏ dấu sẵn cả sổ ở luồng nền ngay khi mở ô tìm, để gõ không bị khựng.
    val foldedContent by produceState(emptyMap<Long, String>(), txs, searchOpen) {
        value = if (searchOpen) withContext(Dispatchers.Default) { txs.associate { it.id to it.content.foldVietnamese() } } else emptyMap()
    }

    val shown = remember(txs, bills, filter, selectedMonth, allMonths, query, foldedNames, cycle) {
        val q = query.foldVietnamese()
        val qDigits = digitsOnly(query)
        val monthRange = if (allMonths) null else cycle.range(monthOf(selectedMonth), zone)
        val at = MonthlyBills.reportedAt(bills, zone, cycle)
        txs.filter { tx ->
            val inPeriod = monthRange == null || filter == Filter.REVIEW || filter == Filter.WAITING || at(tx) in monthRange
            if (!inPeriod) return@filter false
            val matchesFilter = when (filter) {
                Filter.ALL -> tx.type != TxType.TRANSFER || tx.direction == Direction.OUT
                Filter.INCOME -> tx.type == TxType.INCOME
                Filter.EXPENSE -> tx.type == TxType.EXPENSE
                Filter.TRANSFER -> tx.type == TxType.TRANSFER && tx.direction == Direction.OUT
                Filter.SAVING -> tx.type == TxType.SAVING
                Filter.WAITING -> Splits.remaining(tx) > 0
                Filter.REVIEW -> tx.needsReview
            }
            if (!matchesFilter) return@filter false
            if (q.isEmpty()) return@filter true
            val (catNames, billNames, bankNames) = foldedNames
            val haystack = listOfNotNull(foldedContent[tx.id] ?: tx.content.foldVietnamese(), bankNames[tx.bank], Parts.names(tx, catNames::get) ?: catNames[tx.categoryId], billNames[tx.billId]).joinToString(" ")
            q in haystack || (qDigits.isNotEmpty() && qDigits in tx.amount.toString())
        }.groupBy { it.occurredAt.toLocalDate(zone) }
    }

    val shownList = remember(shown) { shown.values.flatten() }
    // Các khoản đang hiển thị có thể gộp chung vào nhóm đang chọn (làm mờ khoản không hợp lệ để dễ nhìn).
    val selectableIds = remember(selection, selected, shownList, shared) {
        if (selected.isEmpty()) emptySet()
        else {
            val order = compareBy<TransactionEntity>({ it.occurredAt }, { it.id })
            val selOrdered = selected.sortedWith(order)
            val selOpener = selOrdered.find { it.splitGroup != null } ?: selOrdered.first()
            val selGroup = selOpener.splitGroup
            val allSelUnpaid = selected.all { it.reimbursed < it.amount }
            shownList.mapNotNullTo(hashSetOf()) { tx ->
                if (tx.id in selection) return@mapNotNullTo tx.id
                if (tx.type != TxType.EXPENSE || tx.transferState == TransferState.PENDING) return@mapNotNullTo null
                val ok = when {
                    tx.splitGroup != null -> {
                        if (selGroup != null) tx.splitGroup == selGroup
                        else {
                            val grpFirst = shared[tx.splitGroup]?.minWithOrNull(order) ?: tx
                            allSelUnpaid && selected.all { kotlin.math.abs(it.occurredAt - grpFirst.occurredAt) <= Refunds.LOOK_BACK }
                        }
                    }
                    tx.reimbursed >= tx.amount -> false
                    selGroup == null && order.compare(tx, selOpener) < 0 ->
                        allSelUnpaid && selected.all { kotlin.math.abs(it.occurredAt - tx.occurredAt) <= Refunds.LOOK_BACK }
                    else -> kotlin.math.abs(tx.occurredAt - selOpener.occurredAt) <= Refunds.LOOK_BACK
                }
                if (ok) tx.id else null
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Thanh chào cá nhân + nút tìm kiếm & ẩn số tiền 1 chạm
            item(key = "top_header") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                greetingForNow(displayName),
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(AppIcons.Sparkles, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        }
                        MonthSwitcherStrip(
                            selectedMonth = selectedMonth,
                            currentMonthIndex = currentMonthIndex,
                            allMonths = allMonths,
                            onPrev = { allMonths = false; selectedMonth-- },
                            onNext = { allMonths = false; selectedMonth++ },
                            onToggleAll = { allMonths = !allMonths },
                            onJumpToday = { allMonths = false; selectedMonth = currentMonthIndex },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (searchOpen || query.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                                )
                                .clickable {
                                    searchOpen = !searchOpen
                                    if (!searchOpen) query = ""
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (searchOpen) Icons.Default.Close else AppIcons.Search,
                                contentDescription = "Tìm giao dịch",
                                tint = if (searchOpen || query.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        PrivacyToggleButton()
                    }
                }
            }

            // 2. Thẻ Hero tổng quan Sapphire Glass
            item(key = "hero_dashboard") {
                val shownExpense = if (allMonths) allExpense else monthlyOverview.expense
                val shownIncome = if (allMonths) allIncome else monthlyOverview.income
                val shownSetAside = if (allMonths) allSetAside else monthlyOverview.setAside
                val shownSurplus = if (allMonths) allSurplus else monthlyOverview.surplus
                val shownNet = shownIncome - shownExpense - shownSetAside + shownSurplus
                HeroBannerCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    if (allMonths) "Tổng chi tiêu toàn thời gian" else "Chi tiêu tháng ${monthText(selectedMonth)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.88f),
                                )
                                if (!allMonths) {
                                    cycle.daysText(viewedMonth)?.let { rangeText ->
                                        Text(
                                            "Chu kỳ $rangeText",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.72f),
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Hôm nay", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                                    AmountText(
                                        amount = todayExpense,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AmountText(
                                amount = shownExpense,
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            if (!allMonths) {
                                val delta = monthlyOverview.expenseDeltaPercent
                                val before = if (viewedMonth == cycle.monthOf(today) && today < cycle.end(viewedMonth)) "cùng kỳ tháng trước" else "tháng trước"
                                val subtitle = when {
                                    delta == null -> "${monthlyOverview.txCount} giao dịch trong tháng"
                                    delta > 0 -> "Tăng $delta% so với $before · ${monthlyOverview.txCount} giao dịch"
                                    delta < 0 -> "Giảm ${-delta}% so với $before · ${monthlyOverview.txCount} giao dịch"
                                    else -> "Bằng $before · ${monthlyOverview.txCount} giao dịch"
                                }
                                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.82f))
                            }
                        }

                        if (plan != null) LeftThisMonth(plan, today, onOpenReport)

                        HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HeroStatTile(
                                label = "Thu vào",
                                amount = shownIncome,
                                prefix = if (shownIncome > 0) "+" else "",
                                icon = AppIcons.ArrowDownLeft,
                                accent = Color(0xFF6EE7B7),
                                modifier = Modifier.weight(1f),
                            )
                            HeroStatTile(
                                label = "Chênh lệch ròng",
                                amount = shownNet,
                                prefix = if (shownNet > 0) "+" else "",
                                icon = if (shownNet >= 0) AppIcons.Sparkles else AppIcons.ArrowUpRight,
                                accent = if (shownNet >= 0) Color(0xFFBAE6FD) else Color(0xFFFDA4AF),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (shownSurplus > 0 || shownSetAside > 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White.copy(alpha = 0.1f),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    if (shownSurplus > 0) {
                                        Text(
                                            "Chênh lệch gồm ${displayVnd(shownSurplus, LocalHideAmounts.current)} trả dư, hoàn tiền chưa gắn.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.84f),
                                        )
                                    }
                                    if (shownSetAside > 0) {
                                        Text(
                                            "Chênh lệch đã trừ ${displayVnd(shownSetAside, LocalHideAmounts.current)} gửi tiết kiệm.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.84f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Cảnh báo kết nối / Android 15 / Lối tắt thông minh
            item(key = "warnings_and_alerts") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConnectionWarning()
                    RedactionHelp()
                    if (totalReviewCount > 0 || openCount > 0 || attentionBills.isNotEmpty() || waiting > 0) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (totalReviewCount > 0) {
                                StatusPill(
                                    text = "$totalReviewCount giao dịch cần xem lại",
                                    color = palette.warning,
                                    background = palette.warningContainer,
                                    icon = AppIcons.AlertTriangle,
                                    onClick = { filter = Filter.REVIEW },
                                )
                            }
                            if (openCount > 0) {
                                StatusPill(
                                    text = "$openCount khoản chưa phân loại",
                                    color = MaterialTheme.colorScheme.primary,
                                    background = MaterialTheme.colorScheme.primaryContainer,
                                    icon = AppIcons.Tag,
                                    onClick = { sorting = true },
                                )
                            }
                            if (waiting > 0) {
                                StatusPill(
                                    text = "Chờ trả lại ${displayVnd(waiting, LocalHideAmounts.current)}",
                                    color = MaterialTheme.colorScheme.primary,
                                    background = MaterialTheme.colorScheme.primaryContainer,
                                    icon = AppIcons.Users,
                                    onClick = { filter = Filter.WAITING },
                                )
                            }
                            if (attentionBills.isNotEmpty()) {
                                StatusPill(
                                    text = "${attentionBills.size} khoản định kỳ cần chú ý",
                                    color = palette.critical,
                                    background = palette.criticalContainer,
                                    icon = AppIcons.CalendarCheck,
                                    onClick = onOpenBills,
                                )
                            }
                        }
                    }
                }
            }

            // 4. Thanh tìm kiếm trượt mượt
            item(key = "search_bar") {
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        leadingIcon = { Icon(AppIcons.Search, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton({ query = "" }) { Icon(Icons.Default.Close, "Xóa tìm kiếm", Modifier.size(18.dp)) }
                            }
                        },
                        placeholder = { Text("Tìm nội dung, ngân hàng, danh mục, số tiền…") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.cardSurface,
                            unfocusedContainerColor = palette.cardSurface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = palette.cardBorder,
                        ),
                    )
                }
            }

            // 5. Bộ lọc loại giao dịch
            item(key = "filter_chips") {
                Choices(
                    options = Filter.entries,
                    selected = filter,
                    label = {
                        when {
                            it == Filter.REVIEW && totalReviewCount > 0 -> "${it.label} ($totalReviewCount)"
                            it == Filter.WAITING && waitingCount > 0 -> "${it.label} ($waitingCount)"
                            else -> it.label
                        }
                    },
                ) { filter = it }
            }

            // Tóm tắt nhanh khi đang tìm kiếm hoặc lọc theo loại giao dịch
            val showFilterSummary = shownList.isNotEmpty() && (query.isNotBlank() || filter in listOf(Filter.EXPENSE, Filter.INCOME, Filter.TRANSFER, Filter.SAVING))
            if (showFilterSummary) {
                item(key = "filter_summary") {
                    val hidden = LocalHideAmounts.current
                    val sumExpense = remember(shownList) { shownList.sumOf(BudgetCalculator::spentOf) }
                    val sumIncome = remember(shownList) { shownList.sumOf(ReportBuilder::incomeOf) }
                    val sumTransfer = remember(shownList) { shownList.filter { it.type == TxType.TRANSFER }.sumOf { it.amount } }
                    val sumSaving = remember(shownList) { shownList.filter { it.type == TxType.SAVING }.sumOf { it.amount } }
                    val summaryParts = buildList {
                        if (filter == Filter.TRANSFER) add("Tổng chuyển ${displayVnd(sumTransfer, hidden)}")
                        else if (filter == Filter.SAVING) add("Tổng ${displayVnd(sumSaving, hidden)}")
                        else {
                            if (sumExpense > 0) add("Chi ${displayVnd(sumExpense, hidden)}")
                            if (sumIncome > 0) add("Thu ${displayVnd(sumIncome, hidden)}")
                        }
                    }.joinToString(" · ")

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    "${shownList.size} giao dịch phù hợp",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (summaryParts.isNotEmpty()) {
                                    Text(
                                        summaryParts,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            StatusPill(
                                text = "Xóa lọc",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = { query = ""; filter = Filter.ALL },
                            )
                        }
                    }
                }
            }

            if (filter == Filter.WAITING && waiting > 0) {
                item(key = "waiting_summary") {
                    NoticeBanner(
                        icon = AppIcons.Users,
                        tint = MaterialTheme.colorScheme.primary,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        title = "Đang chờ trả lại ${displayVnd(waiting, LocalHideAmounts.current)}",
                        detail = "$waitingCount khoản trả trước cho nhóm · chạm từng khoản để ghi nhận khi nhận tiền.",
                    )
                }
                item(key = "debts") { DebtsCard(txs, waiting) { openId = it } }
            }

            if (filter == Filter.REVIEW && totalReviewCount > 1) {
                item(key = "confirm_all") {
                    FilledTonalButton(
                        onClick = { scope.launch { c.ledger.confirmAll() } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("✓ Xác nhận tất cả $totalReviewCount giao dịch")
                    }
                }
            }

            // Gợi ý nhẹ lần đầu cho người chưa từng chia chung; có nút ẩn đi.
            if (!selecting && !holdTipDismissed && shared.isEmpty() && filter in listOf(Filter.ALL, Filter.EXPENSE, Filter.WAITING) && shownList.count { it.type == TxType.EXPENSE } > 1) {
                item(key = "hold_hint") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.28f else 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconSquircle(AppIcons.Users, MaterialTheme.colorScheme.primary, size = 30.dp, iconSize = 15.dp)
                            Text(
                                "Mẹo: Nhấn giữ một khoản chi để chọn nhiều khoản rồi chia tiền chung.",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            IconButton({ holdTipDismissed = true }, Modifier.size(30.dp)) {
                                Icon(Icons.Default.Close, "Ẩn mẹo", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // 6. Trạng thái trống hoặc danh sách theo ngày trong thẻ kính
            if (shown.isEmpty()) {
                item(key = "empty_state") {
                    EmptyStateCard(
                        icon = if (query.isNotBlank()) AppIcons.Search else AppIcons.Wallet,
                        title = when {
                            query.isNotBlank() -> "Không tìm thấy kết quả"
                            txs.isEmpty() -> "Sổ chi tiêu đang sẵn sàng"
                            else -> "Chưa có giao dịch trong mục này"
                        },
                        subtitle = when {
                            query.isNotBlank() -> "Thử tìm với từ khóa khác hoặc chuyển sang xem Tất cả các tháng."
                            txs.isEmpty() -> "Khi ngân hàng gửi thông báo biến động số dư, giao dịch sẽ tự động hiện ra ở đây. Bạn cũng có thể ghi tay bất cứ lúc nào."
                            !allMonths -> "Bạn có thể chuyển tháng ở phía trên hoặc nhấn + để thêm giao dịch mới."
                            else -> "Hãy chọn bộ lọc khác hoặc thêm giao dịch mới."
                        },
                        actionLabel = if (query.isNotBlank()) "Xóa bộ lọc" else "Ghi giao dịch đầu tiên",
                        onAction = {
                            if (query.isNotBlank()) {
                                query = ""
                            } else {
                                adding = true
                            }
                        },
                    )
                }
            } else {
                shown.forEach { (date, list) ->
                    item(key = "group_$date") {
                        val dayExpense = list.sumOf(BudgetCalculator::spentOf)
                        val dayIncome = list.sumOf(ReportBuilder::incomeOf)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val dayLabel = when (date) {
                                    today -> "Hôm nay"
                                    today.minusDays(1) -> "Hôm qua"
                                    else -> "${weekday(date)}, ${date.show()}"
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        dayLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        "· ${list.size} GD",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (dayIncome > 0) {
                                        AmountText(
                                            amount = dayIncome,
                                            prefix = "+",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.income,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    if (dayExpense > 0) {
                                        AmountText(
                                            amount = dayExpense,
                                            prefix = "-",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = palette.expense,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            GlassCard(contentPadding = 0.dp) {
                                list.forEachIndexed { idx, tx ->
                                    TransactionRow(
                                        tx = tx,
                                        other = tx.linkedTransactionId?.let(byId::get),
                                        category = tx.categoryId?.let(categoryMap::get),
                                        partNames = Parts.names(tx) { categoryMap[it]?.name },
                                        bill = if (MonthlyBills.isPayment(tx)) tx.billId?.let(billMap::get) else null,
                                        suggested = tx.id in suggested,
                                        shared = tx.splitGroup?.let(shared::get),
                                        // Trả cho cả nhóm thì không thuộc riêng mục nào.
                                        repaidCategory = tx.repaysId?.let(byId::get)?.takeIf { it.splitGroup == null && tx.repayParts.isEmpty() }?.categoryId?.let(categoryMap::get)?.name,
                                        picked = if (selecting) tx.id in selection else null,
                                        selectable = tx.id in selectableIds,
                                        onOpen = { if (selecting) select(tx) else openId = tx.id },
                                        onHold = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            select(tx)
                                        },
                                        onConfirm = { scope.launch { c.ledger.confirm(tx.id) } },
                                    )
                                    if (idx < list.lastIndex) {
                                        HorizontalDivider(
                                            Modifier.padding(start = 70.dp, end = 16.dp),
                                            thickness = 0.8.dp,
                                            color = palette.subtleDivider,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selecting,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(12.dp),
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = palette.cardSurfaceElevated,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                shadowElevation = 10.dp,
            ) {
                Row(
                    Modifier.padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { selection = emptySet() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Close, "Bỏ chọn", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            if (selected.size == 1) "Đã chọn 1 khoản · chạm thêm để gộp" else "Đã chọn ${selected.size} khoản",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        AmountText(
                            selected.sumOf { it.amount },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Button(
                        onClick = { splitting = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(AppIcons.Users, null, Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (selected.size > 1) "Chia chung" else "Chia tiền", maxLines = 1)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !selecting,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            ExtendedFloatingActionButton(
                onClick = { adding = true },
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Ghi giao dịch", fontWeight = FontWeight.SemiBold) },
            )
        }
    }

    if (splitting) Splits.opener(selection, txs)?.let { opener ->
        TogetherSheet(opener, Splits.groupOf(opener, txs), txs, { splitting = false }, selection) { others, draft, cash ->
            scope.launch { c.ledger.splitTogether(opener.id, others, draft, cash) }
            splitting = false
            selection = emptySet()
            openId = opener.id // Để đặt tên và nhắn mọi người ngay.
        }
    }

    openId?.let(byId::get)?.let { tx ->
        TransactionDetailSheet(
            tx = tx,
            all = txs,
            categories = categories,
            bills = bills,
            onClose = { openId = null },
            onEdit = {
                openId = null
                editingTx = tx
            },
        )
    }

    if (sorting) CategorizeSheet(txs, categories) { sorting = false }

    if (adding) {
        TransactionEditorSheet(
            initial = null,
            categories = categories,
            onClose = { adding = false },
        )
    }

    editingTx?.let { tx ->
        TransactionEditorSheet(
            initial = tx,
            categories = categories,
            onClose = { editingTx = null },
        )
    }
}

@Composable
private fun MonthSwitcherStrip(
    selectedMonth: Int,
    currentMonthIndex: Int,
    allMonths: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleAll: () -> Unit,
    onJumpToday: () -> Unit,
) {
    Row(
        Modifier.padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!allMonths) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onPrev, Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tháng trước", Modifier.size(18.dp))
                    }
                    Text(
                        "Th ${monthText(selectedMonth)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onNext, Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau", Modifier.size(18.dp))
                    }
                }
            }
            if (selectedMonth != currentMonthIndex) {
                StatusPill(
                    text = "Tháng này",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    background = MaterialTheme.colorScheme.primaryContainer,
                    onClick = onJumpToday,
                )
            }
        }
        Surface(
            onClick = onToggleAll,
            shape = RoundedCornerShape(999.dp),
            color = if (allMonths) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                if (allMonths) "Tất cả các tháng" else "Tất cả",
                Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium,
                color = if (allMonths) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (allMonths) FontWeight.SemiBold else FontWeight.Medium,
            )
        }
    }
}

/** Số tiền còn tiêu được trong tháng này; chạm để xem cách tính ở trang Báo cáo. */
@Composable
private fun LeftThisMonth(plan: MonthPlan, today: LocalDate, onOpen: () -> Unit) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val noSalary = plan.income == 0L
    val short = !noSalary && plan.left < 0
    val perDay = plan.perDay(today)
    val daysLeft = plan.daysLeft(today)
    val leftRatio by animateFloatAsState(
        targetValue = when {
            noSalary || plan.income <= 0L -> 0f
            short -> 1f
            else -> (plan.left.toFloat() / plan.income).coerceIn(0f, 1f)
        },
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "left_this_month_bar",
    )
    val detail = when {
        noSalary -> "Tháng này chưa có tiền lương · chạm để xem kế hoạch."
        short -> "Đã tính cả khoản cố định và định kỳ sắp phải đóng."
        plan.toSave > 0 && plan.left <= plan.toSave -> "Theo kế hoạch, phần này dành cho để dành, đầu tư."
        plan.toSave > 0 -> "Gồm ${displayVnd(plan.toSave, hidden)} để dành, đầu tư · còn $daysLeft ngày trong tháng."
        perDay > 0 -> "Gợi ý chi đều cho $daysLeft ngày còn lại đến hết tháng."
        else -> null
    }

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(18.dp),
        color = if (short) palette.alarmFill.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.14f),
        border = BorderStroke(
            width = 1.dp,
            color = if (short) Color(0xFFFF8A8A).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.22f),
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                short -> palette.alarmFill.copy(alpha = 0.75f)
                                noSalary -> Color(0xFFFDE68A).copy(alpha = 0.22f)
                                else -> Color(0xFF6EE7B7).copy(alpha = 0.22f)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (short) AppIcons.AlertTriangle else AppIcons.PieChart,
                        contentDescription = null,
                        tint = when {
                            short -> Color.White
                            noSalary -> Color(0xFFFDE68A)
                            else -> Color(0xFF6EE7B7)
                        },
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    if (short) "Đang thiếu trong tháng" else "Còn được tiêu trong tháng",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Medium,
                )
                if (short) {
                    StatusPill("Thiếu lương", Color.White, background = palette.alarmFill)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Kế hoạch", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Xem cách tính",
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            if (!noSalary) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AmountText(
                        amount = kotlin.math.abs(plan.left),
                        prefix = if (short) "−" else "",
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (short) Color(0xFFFCA5A5) else Color(0xFF6EE7B7),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (perDay > 0) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.18f),
                        ) {
                            Text(
                                "~${displayVnd(perDay, hidden)}/ngày",
                                Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Thanh tỷ lệ lương còn lại trong tháng
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.16f)),
                ) {
                    if (leftRatio > 0f) {
                        Box(
                            Modifier
                                .fillMaxWidth(leftRatio.coerceAtLeast(0.03f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (short) Color(0xFFFF5252) else Color(0xFF6EE7B7)),
                        )
                    }
                }
            }

            if (detail != null) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (noSalary) Color(0xFFFDE68A) else Color.White.copy(alpha = 0.82f),
                )
            }
        }
    }
}

@Composable
private fun HeroStatTile(
    label: String,
    amount: Long,
    prefix: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.13f),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(15.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                AmountText(
                    amount = amount,
                    prefix = prefix,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ConnectionWarning() {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val connected by BankNotificationListener.connected.collectAsStateWithLifecycle()
    // Sau khi mở app, hệ thống cần vài giây để nối lại service.
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(5_000); waited = true }
    if (connected || !waited) return

    GlassCard(
        containerColor = palette.criticalContainer.copy(alpha = if (palette.isDark) 0.5f else 0.8f),
        borderColor = palette.critical.copy(alpha = 0.4f),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconSquircle(AppIcons.Bell, palette.critical, size = 38.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Chưa đọc được thông báo ngân hàng", style = MaterialTheme.typography.titleSmall)
                Hint(
                    if (BankNotificationListener.hasAccess(context)) "Hệ thống vừa ngắt kết nối. Hãy tắt rồi bật lại quyền đọc thông báo."
                    else "Cấp quyền đọc thông báo để app tự ghi giao dịch mới.",
                )
            }
            TextButton({ context.open(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) {
                Text("Mở", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TransactionRow(
    tx: TransactionEntity,
    other: TransactionEntity?,
    category: CategoryEntity?,
    /** Tên các mục khi khoản này được chia ra. */
    partNames: String?,
    bill: MonthlyBillEntity?,
    suggested: Boolean,
    /** Các khoản được chia chung với khoản này, gồm cả nó. */
    shared: List<TransactionEntity>?,
    /** Mục của khoản chi mà khoản tiền vào này trả lại. */
    repaidCategory: String?,
    /** Đang chọn nhiều khoản: khoản này được chọn chưa; null là không ở chế độ chọn. */
    picked: Boolean?,
    /** Khoản này có hợp lệ để gộp vào nhóm đang chọn không. */
    selectable: Boolean,
    onOpen: () -> Unit,
    onHold: () -> Unit,
    onConfirm: () -> Unit,
) {
    val palette = LocalPalette.current
    val savingColor = palette.categoryColors[6]
    val (icon, tint) = when (tx.type) {
        TxType.INCOME -> AppIcons.ArrowDownLeft to palette.income
        TxType.TRANSFER -> AppIcons.SwapHorizontal to palette.transfer
        TxType.SAVING -> AppIcons.Savings to savingColor
        TxType.EXPENSE -> {
            val visual = categoryVisual(category?.name, palette, category?.isBill == true || bill != null)
            visual.icon to visual.color
        }
    }
    val amountColor = when (tx.type) {
        TxType.INCOME -> palette.income
        TxType.EXPENSE -> palette.expense
        TxType.TRANSFER -> palette.transfer
        TxType.SAVING -> savingColor
    }
    val prefix = when (tx.type) {
        TxType.INCOME -> "+"
        TxType.EXPENSE -> "-"
        TxType.TRANSFER, TxType.SAVING -> ""
    }
    val dimmed = picked == false && !selectable
    val rowBg by animateColorAsState(
        targetValue = if (picked == true) MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.34f else 0.45f) else Color.Transparent,
        animationSpec = tween(180),
        label = "tx_row_bg",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(onLongClickLabel = "Chọn để chia tiền", onLongClick = onHold, onClick = onOpen)
            .semantics { if (picked != null) selected = picked }
            .alpha(if (dimmed) 0.42f else 1f)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cùng cỡ với biểu tượng nên danh sách không xê dịch khi bắt đầu chọn.
        if (picked != null && (picked || selectable)) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                RoundedCheckBox(checked = picked, size = 24.dp)
            }
        } else {
            IconSquircle(icon = icon, tint = tint, size = 44.dp, iconSize = 20.dp)
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = if (tx.type == TxType.TRANSFER) routeText(tx, other) else tx.content.ifBlank { "Không có nội dung" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                timeText(tx.occurredAt),
                tx.bank.label.takeIf { tx.type != TxType.TRANSFER },
                tx.typeLabel().takeIf { tx.type == TxType.SAVING },
                partNames ?: category?.name,
            ).joinToString(" · ")
            Hint(meta, maxLines = 1)

            if (bill != null) {
                StatusPill(
                    text = "Định kỳ: ${bill.name} ${tx.billMonth?.let(::monthText).orEmpty()}",
                    color = MaterialTheme.colorScheme.primary,
                    background = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                )
            }
            val hidden = LocalHideAmounts.current
            if (shared != null) {
                val rem = shared.sumOf(Splits::remaining)
                StatusPill(
                    text = "Chia chung ${shared.size} khoản · " + if (rem > 0) "chờ ${displayVnd(rem, hidden)}" else "đã đủ",
                    color = if (rem > 0) palette.warning else palette.income,
                    background = if (rem > 0) palette.warningContainer else palette.incomeContainer,
                    icon = if (rem > 0) AppIcons.Users else AppIcons.Check,
                )
            } else if (Splits.remaining(tx) > 0) {
                val rem = Splits.remaining(tx)
                StatusPill(
                    text = "Chờ trả lại ${displayVnd(rem, hidden)}",
                    color = palette.warning,
                    background = palette.warningContainer,
                    icon = AppIcons.Users,
                )
            }
            val status = when {
                tx.transferState == TransferState.PENDING -> "Đang chờ khớp chuyển nội bộ…"
                tx.transferState == TransferState.AUTO -> if (tx.accountVerified) "Tự ghép · khớp số tài khoản" else "Tự ghép · chỉ khớp số tiền và giờ"
                suggested -> "Có thể là chuyển nội bộ · chạm để gộp"
                shared != null || Splits.remaining(tx) > 0 -> null
                tx.type == TxType.EXPENSE && tx.people == 0 && tx.reimbursed >= tx.amount -> "Đã hoàn lại hết, không tính vào chi"
                tx.reimbursed > 0 -> "Đã được trả lại ${displayVnd(tx.reimbursed, hidden)}"
                Splits.isRepayment(tx) -> if (tx.repaysId == null) "Tiền hoàn lại, đã cộng vào tiền còn lại · chạm để chọn khoản bị trừ"
                    else "${if (Refunds.isRefund(tx.content)) "Tiền hoàn lại" else "Được trả lại"} · đã cộng lại vào ${repaidCategory?.let { "tiền $it" } ?: "khoản chi"}"
                else -> null
            }
            if (status != null) {
                Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            AmountText(
                amount = tx.amount,
                prefix = prefix,
                style = MaterialTheme.typography.titleSmall,
                color = amountColor,
                fontWeight = FontWeight.Bold,
            )
            if (tx.type == TxType.EXPENSE && tx.reimbursed > 0) {
                Hint("Thực chi ${displayVnd((tx.amount - tx.reimbursed).coerceAtLeast(0), LocalHideAmounts.current)}")
            }
            if (tx.feeAmount > 0) {
                Hint("Phí ${displayVnd(tx.feeAmount, LocalHideAmounts.current)}")
            }
            if (tx.needsReview && picked == null) {
                StatusPill(
                    text = "Xác nhận",
                    color = palette.warning,
                    background = palette.warningContainer,
                    onClick = onConfirm,
                )
            }
        }
    }
}

fun routeText(tx: TransactionEntity, other: TransactionEntity?): String {
    val (from, to) = if (tx.direction == Direction.OUT) tx to other else other to tx
    return "${from?.bank?.label ?: "?"} → ${to?.bank?.label ?: "?"}"
}

private fun signedAmount(tx: TransactionEntity) = when (tx.type) {
    TxType.INCOME -> "+${formatVnd(tx.amount)}"
    TxType.EXPENSE -> "-${formatVnd(tx.amount)}"
    TxType.TRANSFER, TxType.SAVING -> formatVnd(tx.amount)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TransactionDetailSheet(
    tx: TransactionEntity,
    all: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    bills: List<MonthlyBillEntity>,
    onClose: () -> Unit,
    onEdit: () -> Unit,
) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var merging by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var picked by remember(tx.id) { mutableStateOf<Long?>(null) }
    val other = all.find { it.id == tx.linkedTransactionId }

    if (merging) {
        MergeDialog(tx, all, onClose = { merging = false }) { pick ->
            scope.launch {
                if (!c.ledger.linkManually(tx.id, pick.id)) context.toast("Không gộp được hai giao dịch này.")
                merging = false
            }
        }
    }
    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Xóa giao dịch?",
            message = "Giao dịch ${signedAmount(tx)} và ảnh hóa đơn kèm theo sẽ bị xóa vĩnh viễn.",
            onDismiss = { confirmDelete = false },
            onConfirm = { scope.launch { c.ledger.delete(tx.id); confirmDelete = false; onClose() } },
        )
    }

    val savingColor = palette.categoryColors[6]
    val amountColor = when (tx.type) {
        TxType.INCOME -> palette.income
        TxType.EXPENSE -> palette.expense
        TxType.TRANSFER -> palette.transfer
        TxType.SAVING -> savingColor
    }
    val prefix = when (tx.type) {
        TxType.INCOME -> "+"
        TxType.EXPENSE -> "-"
        TxType.TRANSFER, TxType.SAVING -> ""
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Đầu trang chi tiết
            GlassCard {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    StatusPill(
                        text = when (tx.type) {
                            TxType.INCOME -> "${if (Splits.isRepayment(tx)) tx.typeLabel() else "Khoản thu"} · ${tx.bank.label}"
                            TxType.EXPENSE -> "Khoản chi · ${tx.bank.label}"
                            TxType.TRANSFER -> "Chuyển nội bộ"
                            TxType.SAVING -> "${tx.typeLabel()} · ${tx.bank.label}"
                        },
                        color = amountColor,
                    )
                    AmountText(
                        amount = tx.amount,
                        prefix = prefix,
                        style = MaterialTheme.typography.displaySmall,
                        color = amountColor,
                        fontWeight = FontWeight.Bold,
                        respectPrivacy = false,
                    )
                    Text(
                        if (tx.type == TxType.TRANSFER) routeText(tx, other) else tx.content.ifBlank { "Không có nội dung" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                    Hint(dateTimeText(tx.occurredAt))
                    if (tx.type == TxType.EXPENSE && tx.splitGroup != null) {
                        val group = remember(tx, all) { Splits.groupOf(tx, all) }
                        if (group.size > 1) {
                            StatusPill(
                                text = "Chia chung ${group.size} khoản · tổng ${formatVnd(Splits.whole(group).amount)}",
                                color = MaterialTheme.colorScheme.primary,
                                icon = AppIcons.Users,
                            )
                        }
                    }
                    tx.balance?.let {
                        StatusPill(
                            text = "Số dư sau GD: ${formatVnd(it)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            background = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                }
            }

            // Hàng hành động nhanh
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (tx.needsReview) {
                    Button(
                        onClick = { scope.launch { c.ledger.confirm(tx.id) } },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("✓ Xác nhận") }
                }
                FilledTonalButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(AppIcons.EditPen, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sửa")
                }
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(AppIcons.Trash, "Xóa", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                }
            }

            if (tx.type == TxType.EXPENSE) {
                PartsCard(tx, categories)
                SplitCard(tx, all)
            }
            if (tx.type == TxType.INCOME) IncomeCard(tx, all)

            // Chuyển khoản nội bộ
            GlassCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.SwapHorizontal, palette.transfer, size = 38.dp, iconSize = 18.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Chuyển khoản nội bộ", style = MaterialTheme.typography.titleSmall)
                        if (tx.type != TxType.TRANSFER) {
                            Hint("Gộp với giao dịch ngược chiều để không tính trùng thu chi.")
                        }
                    }
                    if (tx.type == TxType.TRANSFER) {
                        StatusPill("Đã ghép", palette.transfer, background = palette.transferContainer)
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (tx.type == TxType.TRANSFER) {
                    Text(routeText(tx, other), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (other != null) Hint("${dateTimeText(other.occurredAt)} · ${other.content}", Modifier.padding(top = 2.dp))
                    if (tx.feeAmount > 0) Hint("Phí ${formatVnd(tx.feeAmount)} được tính vào chi tiêu", Modifier.padding(top = 2.dp))
                    if (other != null) {
                        val gap = kotlin.math.abs(tx.occurredAt - other.occurredAt) / 60_000
                        Hint(if (tx.feeAmount == 0L) "✓ Khớp số tiền" else "• Số tiền lệch bằng phần phí", Modifier.padding(top = 6.dp))
                        Hint(if (gap <= 5) "✓ Cùng thời điểm" else "• Cách nhau $gap phút")
                        Hint(if (tx.accountVerified) "✓ Khớp số tài khoản của bạn" else "• Không thấy số tài khoản của bạn trong thông báo")
                        listOf(tx, other).firstOrNull(Deduplicator::isInferred)?.let {
                            Hint("• ${it.bank.label} chưa báo giao dịch này, app suy ra từ bên kia")
                        }
                        if (tx.transferState == TransferState.AUTO && !tx.accountVerified) {
                            Spacer(Modifier.height(8.dp))
                            FilledTonalButton(
                                onClick = { scope.launch { c.ledger.confirmTransfer(tx.id) } },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text("✓ Đúng, tôi chuyển cho chính mình") }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { scope.launch { c.ledger.unlink(tx.id) } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Tách ra, đây không phải chuyển nội bộ") }
                } else {
                    OutlinedButton(
                        onClick = { merging = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Gộp với giao dịch khác") }
                    Spacer(Modifier.height(8.dp))
                    val incoming = tx.direction == Direction.IN
                    Hint(if (incoming) "Hoặc tôi tự chuyển từ:" else "Hoặc tôi tự chuyển sang:")
                    Choices<Bank?>(Bank.entries.filter { it != tx.bank && it != Bank.OTHER }, null, { it!!.label }, Modifier.padding(top = 6.dp)) {
                        scope.launch { c.ledger.markOwnTransfer(tx.id, it!!) }
                    }
                }
            }

            // Tiết kiệm
            if (tx.type != TxType.TRANSFER) {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconSquircle(
                            icon = AppIcons.Savings,
                            tint = if (tx.type == TxType.SAVING) savingColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            size = 38.dp,
                            iconSize = 18.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(if (tx.direction == Direction.OUT) "Gửi tiết kiệm" else "Rút tiết kiệm", style = MaterialTheme.typography.titleSmall)
                            Hint(if (tx.direction == Direction.OUT) "Ghi riêng, không tính vào chi và hạn mức." else "Ghi riêng, không tính vào thu.")
                        }
                        Switch(tx.type == TxType.SAVING, { scope.launch { c.ledger.setSaving(tx.id, it) } })
                    }
                    if (tx.type == TxType.SAVING) {
                        val groups by observe { it.observePlanGroups() }
                        val options = groups.filter { it.buildsUp }
                        if (options.size > 1) {
                            val current = PlanPlacement(groups, categories, bills).savingGroupOf(tx)
                            Spacer(Modifier.height(12.dp))
                            Text(if (tx.direction == Direction.OUT) "Để dành vào" else "Rút từ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Choices(options, options.find { it.id == current }, { it?.name.orEmpty() }, Modifier.padding(top = 6.dp)) { g ->
                                if (g != null) scope.launch { c.ledger.setSavingGroup(tx.id, g.id) }
                            }
                        }
                    }
                }
            }

            // Danh mục & Khoản định kỳ cho khoản chi
            if (tx.type == TxType.EXPENSE) {
                GlassCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val activeCat = categories.find { it.id == tx.categoryId }
                        val catVis = categoryVisual(activeCat?.name, palette, activeCat?.isBill == true)
                        IconSquircle(catVis.icon, catVis.color, size = 36.dp, iconSize = 17.dp)
                        Text(if (Parts.isSplit(tx)) "Danh mục của phần còn lại" else "Danh mục chi tiêu", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        (listOf(null) + categories).forEach { cat ->
                            StyledFilterChip(
                                selected = cat?.id == tx.categoryId,
                                label = cat?.name ?: "Chưa phân loại",
                                leadingDotColor = cat?.let { categoryVisual(it.name, palette, it.isBill).color },
                                onClick = { picked = cat?.id; scope.launch { c.ledger.setCategory(tx.id, cat?.id) } },
                            )
                        }
                    }
                    val meal = remember(tx, all) { Splits.groupOf(tx, all).size }
                    if (meal > 1) Hint("Bữa này gộp $meal khoản: chọn ở đây là áp dụng cho cả $meal.", Modifier.padding(top = 8.dp))
                    SimilarOffer(tx, all, categories, picked)
                    if (tx.payee.isNotEmpty()) Hint("Người nhận: ${tx.payee.replace("|", " · ")}", Modifier.padding(top = 8.dp))
                    if (tx.categorySource == CategorySource.KEYWORD && tx.billId == null) Hint("Tự xếp theo từ khóa.", Modifier.padding(top = 4.dp))
                    if (tx.categorySource == CategorySource.LEARNED) Hint("Tự xếp vì giống những lần bạn đã chọn.", Modifier.padding(top = 4.dp))
                    if (tx.categorySource == CategorySource.LEARNED || tx.categorySource == CategorySource.MANUAL) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    c.ledger.forgetHabit(tx.id)
                                    context.toast("Đã quên. Lần sau app sẽ hỏi lại.")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                        ) { Text("Đừng tự xếp theo khoản này nữa") }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = palette.subtleDivider)
                    Spacer(Modifier.height(12.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(AppIcons.CalendarCheck, MaterialTheme.colorScheme.primary, size = 36.dp, iconSize = 17.dp)
                        Text("Khoản định kỳ", style = MaterialTheme.typography.titleSmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (bills.isEmpty()) {
                        Hint("Thêm các khoản cố định (tiền nhà, điện, mạng…) ở mục Định kỳ để gắn giao dịch này.")
                    } else {
                        val bill = bills.find { it.id == tx.billId }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            (listOf(null) + bills).forEach { b ->
                                StyledFilterChip(
                                    selected = b?.id == bill?.id,
                                    label = b?.name ?: "Không phải",
                                    onClick = { scope.launch { c.ledger.setBill(tx.id, b) } },
                                )
                            }
                        }

                        val month = tx.billMonth
                        if (bill != null && month != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Đóng cho tháng ${monthText(month)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Row {
                                    TextButton({ scope.launch { c.ledger.setBill(tx.id, bill, month - bill.everyMonths) } }) { Text("‹ Trước") }
                                    TextButton({ scope.launch { c.ledger.setBill(tx.id, bill, month + bill.everyMonths) } }) { Text("Sau ›") }
                                }
                            }
                        }
                    }
                }
            }

            // Ảnh hóa đơn
            GlassCard {
                ReceiptSection(tx.id)
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MergeDialog(tx: TransactionEntity, all: List<TransactionEntity>, onClose: () -> Unit, onPick: (TransactionEntity) -> Unit) {
    val options = remember(tx, all) {
        all.filter {
            it.direction != tx.direction && it.linkedTransactionId == null && kotlin.math.abs(it.occurredAt - tx.occurredAt) <= 3 * 86_400_000L
        }.sortedBy { kotlin.math.abs(it.amount - tx.amount) }.take(30)
    }
    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        confirmButton = { TextButton(onClose) { Text("Hủy") } },
        title = { Text("Gộp ${signedAmount(tx)} với") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (options.isEmpty()) Hint("Không có giao dịch ngược chiều nào trong vòng 3 ngày.")
                options.forEach { item ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(item) }.padding(vertical = 10.dp)) {
                        Text("${signedAmount(item)} · ${item.bank.label}", fontWeight = FontWeight.SemiBold)
                        Hint("${dateTimeText(item.occurredAt)} · ${item.content}")
                    }
                    HorizontalDivider(color = LocalPalette.current.subtleDivider)
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TransactionEditorSheet(
    initial: TransactionEntity?,
    categories: List<CategoryEntity>,
    onClose: () -> Unit,
) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initial != null
    val isTransfer = initial?.type == TxType.TRANSFER
    val zone = ZoneId.systemDefault()

    var amount by rememberSaveable(initial?.id) { mutableStateOf(initial?.amount?.toString().orEmpty()) }
    var content by rememberSaveable(initial?.id) { mutableStateOf(initial?.content.orEmpty()) }
    var bank by rememberSaveable(initial?.id) { mutableStateOf(initial?.bank ?: Bank.OTHER) }
    var direction by rememberSaveable(initial?.id) { mutableStateOf(initial?.direction ?: Direction.OUT) }
    var categoryId by rememberSaveable(initial?.id) { mutableStateOf(initial?.categoryId) }
    var at by rememberSaveable(initial?.id) { mutableLongStateOf(initial?.occurredAt ?: System.currentTimeMillis()) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var allCategories by rememberSaveable { mutableStateOf(false) }

    val txs by observeAllTransactions()
    val rules by observe { it.observeRules() }
    val own by observe { it.observeOwnAccounts() }
    // Đoán bằng đúng cách Ledger sẽ dùng khi lưu, nên mục hiện ở đây là mục sẽ được ghi.
    val habits by produceState<CategoryLearner.Habits?>(null, txs, rules, own) {
        if (!isEdit) value = withContext(Dispatchers.Default) { CategoryLearner.Habits(txs, rules, own.map { it.value }) }
    }
    val guess by produceState<CategoryLearner.Guess?>(null, content, amount, at, habits) {
        val ready = habits
        if (ready == null || (content.isBlank() && amount.isEmpty())) { value = null; return@produceState }
        delay(150)
        value = withContext(Dispatchers.Default) {
            val text = content.trim()
            ready.guess(TransactionEntity(
                bank = bank, direction = Direction.OUT, type = TxType.EXPENSE, amount = amount.toLongOrNull() ?: 0, occurredAt = at, postedAt = at, content = text,
                payee = Payee.of(text, own.map { it.value }),
            ))
        }
    }
    val auto = if (isEdit) null else guess?.categoryId
    val recent = remember(txs, isEdit) { if (isEdit) emptyList() else QuickEntry.recent(txs, System.currentTimeMillis()) }

    // Mở form mới là gõ được số tiền ngay.
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (!isEdit && amount.isEmpty()) {
            delay(300) // Đợi bảng trượt lên xong, nếu không bàn phím không hiện.
            runCatching { amountFocus.requestFocus() }
            keyboard?.show()
        }
    }

    if (pickingDate) {
        val state = rememberDatePickerState(at.toLocalDate(zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        val date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        at = date.atTime(LocalTime.now()).atZone(zone).toInstant().toEpochMilli()
                    }
                    pickingDate = false
                }) { Text("Chọn") }
            },
            dismissButton = { TextButton({ pickingDate = false }) { Text("Hủy") } },
        ) { DatePicker(state) }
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
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(
                    icon = if (direction == Direction.OUT) AppIcons.ArrowUpRight else AppIcons.ArrowDownLeft,
                    tint = if (isTransfer) palette.transfer else if (direction == Direction.OUT) palette.expense else palette.income,
                    size = 42.dp,
                    iconSize = 20.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(if (isEdit) "Chỉnh sửa giao dịch" else "Ghi giao dịch mới", style = MaterialTheme.typography.headlineSmall)
                    Hint(if (isEdit) "Cập nhật thông tin và tự động đồng bộ báo cáo" else "Ghi nhanh tiền mặt hoặc giao dịch ngân hàng")
                }
            }

            if (!isTransfer) {
                // Bộ chọn Chi / Thu dạng viên nang nổi bật
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(Direction.OUT to "Khoản chi", Direction.IN to "Khoản thu").forEach { (dir, label) ->
                        val active = direction == dir
                        val activeBg = if (dir == Direction.OUT) palette.expense else palette.income
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) activeBg else Color.Transparent)
                                .clickable { direction = dir }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                MoneyInputField(
                    label = "Số tiền",
                    digits = amount,
                    onDigitsChange = { amount = it },
                    fieldModifier = Modifier.focusRequester(amountFocus),
                )
            } else {
                Hint("Giao dịch đang ghép chuyển khoản nội bộ: bạn có thể sửa nội dung và thời gian. Muốn sửa số tiền, hãy tách cặp trước.")
            }

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                label = { Text("Nội dung / Ghi chú") },
                placeholder = { Text("Ví dụ: Ăn trưa, Cafe, Đổ xăng…") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = palette.cardBorder,
                ),
            )

            AnimatedVisibility(
                visible = recent.isNotEmpty() && direction == Direction.OUT && content.isBlank() && amount.isEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val categoryMap = remember(categories) { categories.associateBy { it.id } }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Sparkles, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                        Text("Ghi lại khoản hay dùng", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        recent.forEach { old ->
                            val cat = old.categoryId?.let(categoryMap::get)
                            val dotColor = categoryVisual(cat?.name, palette, cat?.isBill == true).color
                            Surface(
                                onClick = {
                                    amount = old.amount.toString()
                                    content = old.content.trim()
                                    bank = old.bank
                                    // Mục do app tự xếp thì để app đoán lại, không coi như bạn vừa chọn.
                                    categoryId = old.categoryId.takeIf { old.categorySource == CategorySource.MANUAL }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.cardBorder),
                                modifier = Modifier.widthIn(max = 196.dp),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                        Text(
                                            old.content.trim(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        AmountText(
                                            amount = old.amount,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!isTransfer && direction == Direction.OUT) {
                val names = categories.associateBy { it.id }
                val order = remember(categories, txs, guess) { QuickEntry.order(categories.map { it.id }, guess?.suggestions.orEmpty(), txs) }
                val selected = categoryId ?: auto
                val visible = if (allCategories || order.size <= QUICK_CATEGORIES + 1) order else (order.take(QUICK_CATEGORIES) + listOfNotNull(selected)).distinct()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Danh mục", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!isEdit) {
                            when {
                                categoryId != null -> StatusPill("Đã chọn", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
                                auto != null -> StatusPill("Tự gợi ý", MaterialTheme.colorScheme.primary, icon = AppIcons.Sparkles)
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (isEdit) StyledFilterChip(selected = categoryId == null, label = "Chưa phân loại", onClick = { categoryId = null })
                        visible.mapNotNull(names::get).forEach { cat ->
                            val visual = categoryVisual(cat.name, palette, cat.isBill)
                            // Chạm lại mục đã chọn là bỏ chọn, quay về để app đoán.
                            StyledFilterChip(
                                selected = cat.id == selected,
                                label = cat.name,
                                leadingDotColor = visual.color,
                                onClick = { categoryId = if (!isEdit && cat.id == categoryId) null else cat.id },
                            )
                        }
                        if (visible.size < order.size) StyledFilterChip(selected = false, label = "Mục khác…", onClick = { allCategories = true })
                    }
                    if (!isEdit) Hint(
                        when {
                            categoryId != null -> "Bạn chọn mục này · chạm lại để về tự gợi ý."
                            auto != null && guess?.source == CategorySource.LEARNED -> "App tự chọn vì giống những lần trước. Chạm mục khác nếu chưa đúng."
                            auto != null -> "App tự chọn theo từ khóa. Chạm mục khác nếu chưa đúng."
                            else -> "Gõ nội dung để app tự chọn, hoặc chạm một mục."
                        },
                    )
                }
            }

            if (!isTransfer) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nguồn tiền", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Choices(Bank.entries, bank, { if (it == Bank.OTHER) "Tiền mặt / Khác" else it.label }) { bank = it }
                }
            }

            // Chọn nhanh ngày
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Ngày giao dịch", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val today = LocalDate.now(zone)
                val currentDate = at.toLocalDate(zone)
                val isCustomDate = currentDate != today && currentDate != today.minusDays(1)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    listOf(today to "Hôm nay", today.minusDays(1) to "Hôm qua").forEach { (d, label) ->
                        StyledFilterChip(
                            selected = currentDate == d,
                            label = label,
                            onClick = { at = d.atTime(LocalTime.now()).atZone(zone).toInstant().toEpochMilli() },
                        )
                    }
                    StyledFilterChip(
                        selected = isCustomDate,
                        label = if (isCustomDate) currentDate.show() else "Chọn ngày khác…",
                        onClick = { pickingDate = true },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

            HorizontalDivider(color = palette.subtleDivider)
            val parsedAmount = amount.toLongOrNull() ?: 0L
            Button(
                onClick = {
                    scope.launch {
                        if (initial == null) {
                            c.ledger.addManual(bank, direction, parsedAmount, at, content.trim(), categoryId.takeIf { direction == Direction.OUT })
                        } else {
                            c.ledger.updateTransaction(initial.id, bank, direction, if (isTransfer) initial.amount else parsedAmount, at, content.trim(), categoryId)
                        }
                        onClose()
                    }
                },
                enabled = isTransfer || parsedAmount > 0,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(if (isEdit) "Lưu thay đổi" else "Lưu giao dịch", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
