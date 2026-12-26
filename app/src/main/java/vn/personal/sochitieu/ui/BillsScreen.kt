package vn.personal.sochitieu.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BillState
import vn.personal.sochitieu.domain.BillStatus
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.formatVndCompact
import vn.personal.sochitieu.domain.monthOf
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex
import vn.personal.sochitieu.domain.toLocalDate
import java.time.LocalDate
import java.time.ZoneId

private enum class BillFilter(val label: String) {
    ALL("Tất cả"),
    OPEN("Chưa đóng"),
    SET_ASIDE("Để dành"),
    PAID("Đã đóng"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillsScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val bills by observe { it.observeBills() }
    val txs by observeAllTransactions()
    val categories by observe { it.observeCategories() }

    val zone = remember { ZoneId.systemDefault() }
    val today = LocalDate.now(zone)
    val cycle by c.settings.monthCycle.collectAsStateWithLifecycle()
    val current = cycle.monthOf(today).toIndex()
    var month by rememberSaveable(cycle) { mutableIntStateOf(current) }
    var filter by rememberSaveable { mutableStateOf(BillFilter.ALL) }
    var editing by remember { mutableStateOf<MonthlyBillEntity?>(null) }
    var paying by remember { mutableStateOf<BillStatus?>(null) }
    var detailBillId by rememberSaveable { mutableStateOf<Long?>(null) }
    var openTxId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingTxId by rememberSaveable { mutableStateOf<Long?>(null) }

    val list = remember(bills, txs, month, today, cycle) {
        MonthlyBills.statuses(bills, month, txs, today, zone, cycle)
    }

    // Phân nhóm rõ ràng theo mức độ ưu tiên: Quá hạn → Sắp hạn → Chờ xác nhận → Chưa đóng; Để dành kỳ dài; Đã đóng.
    val actionNeeded = remember(list) {
        list.filter { it.isOpen || it.state == BillState.REVIEW }
            .sortedWith(
                compareBy<BillStatus> {
                    when (it.state) {
                        BillState.OVERDUE -> 0
                        BillState.DUE_SOON -> 1
                        BillState.REVIEW -> 2
                        else -> 3
                    }
                }.thenBy { it.due },
            )
    }
    val settingAside = remember(list) { list.filter { it.state == BillState.SETTING_ASIDE }.sortedBy { it.due } }
    val paidList = remember(list) { list.filter { it.state == BillState.PAID }.sortedBy { it.due } }

    val open = remember(list) { list.filter { it.isOpen } }
    val payable = remember(list) { list.filter { it.state != BillState.SETTING_ASIDE } }
    val overdueCount = remember(list) { list.count { it.state == BillState.OVERDUE } }
    val dueSoonCount = remember(list) { list.count { it.state == BillState.DUE_SOON } }
    val setAsideTotal = remember(list) { list.sumOf { it.setAside } }
    val paidCount = paidList.size
    val remainTotal = remember(open) { open.sumOf { it.bill.expectedAmount } }
    val paidTotal = remember(list) { list.sumOf { it.paid } }
    val expectedMonthTotal = remember(payable) { payable.sumOf { it.bill.expectedAmount } }

    val availableFilters = remember(actionNeeded, settingAside, paidList) {
        buildList {
            add(BillFilter.ALL)
            if (actionNeeded.isNotEmpty()) add(BillFilter.OPEN)
            if (settingAside.isNotEmpty()) add(BillFilter.SET_ASIDE)
            if (paidList.isNotEmpty()) add(BillFilter.PAID)
        }
    }
    LaunchedEffect(availableFilters) {
        if (filter !in availableFilters) filter = BillFilter.ALL
    }

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 1. Tiêu đề + nút ẩn số tiền
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Khoản định kỳ", style = MaterialTheme.typography.headlineSmall)
                    Hint("Tự nhận diện qua từ khóa · nhắc trước 3 ngày", maxLines = 1)
                }
                PrivacyToggleButton()
            }

            // 2. Thanh chuyển tháng gọn gàng trong thẻ kính
            GlassCard(contentPadding = 6.dp, shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ month-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tháng trước") }
                    Row(
                        Modifier.weight(1f),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Tháng ${monthText(month)}", style = MaterialTheme.typography.titleMedium)
                            cycle.daysText(monthOf(month))?.let {
                                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (month != current) {
                            Spacer(Modifier.size(8.dp))
                            StatusPill(
                                text = "Hiện tại",
                                color = MaterialTheme.colorScheme.primary,
                                onClick = { month = current },
                            )
                        }
                    }
                    IconButton({ month++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau") }
                }
            }

            // 3. Thẻ Hero tổng quan với vòng tròn tiến độ & bảng kính mờ 3 chỉ số
            if (list.isNotEmpty()) {
                val ratio by animateFloatAsState(
                    targetValue = if (payable.isEmpty()) 1f else paidCount.toFloat() / payable.size,
                    animationSpec = tween(700, easing = FastOutSlowInEasing),
                    label = "bills_ring",
                )

                HeroBannerCard {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(82.dp), contentAlignment = Alignment.Center) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                    drawArc(Color.White.copy(alpha = 0.22f), 0f, 360f, false, style = stroke)
                                    drawArc(
                                        color = if (overdueCount > 0 && paidCount == 0) Color(0xFFFF5A5A) else Color.White,
                                        startAngle = -90f,
                                        sweepAngle = 360f * ratio,
                                        useCenter = false,
                                        style = stroke,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    if (payable.isEmpty()) {
                                        Icon(AppIcons.Savings, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                        Text("Để dành", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                                    } else {
                                        Text(
                                            "$paidCount/${payable.size}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text("đã đóng", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                                    }
                                }
                            }

                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    when {
                                        payable.isEmpty() && setAsideTotal > 0 -> "Để dành tháng này"
                                        open.isEmpty() && payable.isNotEmpty() -> "Đã hoàn thành tháng này"
                                        else -> "Còn phải đóng"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                )
                                AmountText(
                                    amount = when {
                                        payable.isEmpty() && setAsideTotal > 0 -> setAsideTotal
                                        open.isEmpty() && payable.isNotEmpty() -> paidTotal
                                        else -> remainTotal
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (overdueCount > 0) {
                                        StatusPill("$overdueCount quá hạn", Color.White, background = palette.alarmFill)
                                    }
                                    if (dueSoonCount > 0) {
                                        StatusPill("$dueSoonCount sắp hạn", Color(0xFFFEF3C7), background = Color(0xFFD97706).copy(alpha = 0.45f))
                                    }
                                    if (overdueCount == 0 && dueSoonCount == 0) {
                                        StatusPill(
                                            text = when {
                                                payable.isEmpty() -> "Chưa đến kỳ đóng"
                                                open.isEmpty() -> "✓ Đã đóng đủ"
                                                else -> "${open.size} khoản sắp tới"
                                            },
                                            color = if (open.isEmpty() && payable.isNotEmpty()) Color(0xFFD1FAE5) else Color.White,
                                            background = Color.White.copy(alpha = 0.16f),
                                        )
                                    }
                                }
                            }
                        }

                        // Bảng kính mờ 3 chỉ số chính
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BillHeroMetric(
                                    label = "Đã đóng",
                                    amount = paidTotal,
                                    color = Color(0xFF6EE7B7),
                                    modifier = Modifier.weight(1f),
                                )
                                Box(Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.15f)))
                                BillHeroMetric(
                                    label = "Dự kiến tháng",
                                    amount = expectedMonthTotal,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f),
                                )
                                if (setAsideTotal > 0) {
                                    Box(Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.15f)))
                                    BillHeroMetric(
                                        label = "Để dành kỳ dài",
                                        amount = setAsideTotal,
                                        color = Color(0xFFBAE6FD),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (list.isEmpty()) {
                EmptyStateCard(
                    icon = AppIcons.CalendarCheck,
                    title = if (bills.isEmpty()) "Chưa có khoản định kỳ nào" else "Không có khoản nào trong tháng này",
                    subtitle = if (bills.isEmpty()) {
                        "Thêm tiền nhà, điện, nước, internet, gửi xe hoặc trả góp. App sẽ tự khớp giao dịch ngân hàng qua từ khóa và nhắc trước 3 ngày."
                    } else {
                        "Bạn có thể chuyển sang tháng khác hoặc thêm khoản mới."
                    },
                    actionLabel = "Thêm khoản đầu tiên",
                    onAction = { editing = MonthlyBillEntity(name = "", expectedAmount = 0, dueDay = 5, startMonth = current) },
                )

                if (bills.isEmpty()) {
                    val billCatId = categories.find { it.isBill }?.id
                    val templates = listOf(
                        Triple("Tiền nhà", 5_000_000L, "tien nha, thue phong"),
                        Triple("Tiền điện", 600_000L, "evn, tien dien"),
                        Triple("Internet", 250_000L, "fpt, vnpt, viettel, internet"),
                        Triple("Gửi xe", 150_000L, "gui xe, bai xe"),
                    )
                    GlassCard {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Mẫu phổ biến", style = MaterialTheme.typography.titleMedium)
                            Hint("Chạm để tạo nhanh, có thể chỉnh lại số tiền và ngày hạn")
                            Spacer(Modifier.height(4.dp))
                            templates.forEachIndexed { idx, (name, amt, kw) ->
                                if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                                val visual = categoryVisual(name, palette, isBill = true)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            editing = MonthlyBillEntity(
                                                name = name,
                                                expectedAmount = amt,
                                                dueDay = 5,
                                                keywords = kw,
                                                categoryId = billCatId,
                                                startMonth = current,
                                            )
                                        }
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconSquircle(visual.icon, visual.color, size = 38.dp, iconSize = 18.dp)
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        Text("Từ khóa: $kw", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    StatusPill(
                                        text = "+ ${if (hidden) "••••" else formatVndCompact(amt)}",
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Bộ lọc nhanh khi có nhiều trạng thái
                if (list.size >= 4 && availableFilters.size > 2) {
                    Choices(
                        options = availableFilters,
                        selected = filter,
                        label = { f ->
                            val count = when (f) {
                                BillFilter.ALL -> list.size
                                BillFilter.OPEN -> actionNeeded.size
                                BillFilter.SET_ASIDE -> settingAside.size
                                BillFilter.PAID -> paidList.size
                            }
                            "${f.label} ($count)"
                        },
                    ) { filter = it }
                }

                // Nhóm 1: Cần đóng / chờ xác nhận
                if ((filter == BillFilter.ALL || filter == BillFilter.OPEN) && actionNeeded.isNotEmpty()) {
                    BillSectionHeader("Cần đóng tháng này", actionNeeded.size, remainTotal, palette.expense)
                    actionNeeded.forEach { s ->
                        BillStatusCard(
                            status = s,
                            today = today,
                            zone = zone,
                            hidden = hidden,
                            onPay = { paying = s },
                            onOpen = { detailBillId = s.bill.id },
                            onEdit = { editing = s.bill },
                        )
                    }
                }

                // Nhóm 2: Để dành kỳ dài (6 tháng / 1 năm)
                if ((filter == BillFilter.ALL || filter == BillFilter.SET_ASIDE) && settingAside.isNotEmpty()) {
                    BillSectionHeader("Để dành kỳ dài", settingAside.size, setAsideTotal, palette.transfer)
                    settingAside.forEach { s ->
                        BillStatusCard(
                            status = s,
                            today = today,
                            zone = zone,
                            hidden = hidden,
                            onPay = { paying = s },
                            onOpen = { detailBillId = s.bill.id },
                            onEdit = { editing = s.bill },
                        )
                    }
                }

                // Nhóm 3: Đã đóng tháng này
                if ((filter == BillFilter.ALL || filter == BillFilter.PAID) && paidList.isNotEmpty()) {
                    BillSectionHeader("Đã đóng", paidList.size, paidTotal, palette.income)
                    paidList.forEach { s ->
                        BillStatusCard(
                            status = s,
                            today = today,
                            zone = zone,
                            hidden = hidden,
                            onPay = { paying = s },
                            onOpen = { detailBillId = s.bill.id },
                            onEdit = { editing = s.bill },
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { editing = MonthlyBillEntity(name = "", expectedAmount = 0, dueDay = 5, startMonth = current) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text("Thêm khoản", fontWeight = FontWeight.SemiBold) },
        )
    }

    // Chồng sheet nhất quán: Sửa GD → Chi tiết GD → Sửa khoản định kỳ → Ghi đã đóng → Chi tiết khoản định kỳ
    val detailStatus = remember(list, detailBillId) { detailBillId?.let { id -> list.find { it.bill.id == id } } }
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
        editing != null -> {
            val b = editing!!
            BillEditorSheet(
                initial = b,
                viewedMonth = month,
                categories = categories,
                onClose = { editing = null },
                onDelete = {
                    editing = null
                    if (detailBillId == b.id) detailBillId = null
                    scope.launch { c.ledger.deleteBill(b) }
                },
                onSave = {
                    editing = null
                    scope.launch { c.ledger.saveBill(it) }
                },
            )
        }
        paying != null -> {
            val s = paying!!
            PayBillSheet(s, { paying = null }) { amount, bank ->
                paying = null
                scope.launch { c.ledger.payBillManually(s.bill, s.month, amount, bank) }
            }
        }
        detailStatus != null -> BillDetailSheet(
            status = detailStatus,
            today = today,
            categories = categories,
            onEdit = { editing = detailStatus.bill },
            onPay = { paying = detailStatus },
            onOpenTx = { openTxId = it },
            onClose = { detailBillId = null },
        )
    }
}

@Composable
private fun BillHeroMetric(label: String, amount: Long, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.74f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        AmountText(amount = amount, style = MaterialTheme.typography.titleSmall, color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BillSectionHeader(title: String, count: Int, total: Long, totalColor: Color) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            StatusPill(count.toString(), MaterialTheme.colorScheme.primary)
        }
        if (total > 0) {
            AmountText(total, style = MaterialTheme.typography.titleSmall, color = totalColor, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BillStatusCard(
    status: BillStatus,
    today: LocalDate,
    zone: ZoneId,
    hidden: Boolean,
    onPay: () -> Unit,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
) {
    val palette = LocalPalette.current
    val dueText = MonthlyBills.dueText(status.due, today)
    val (accent, badgeBg, statusLabel) = when (status.state) {
        BillState.PAID -> Triple(palette.income, palette.incomeContainer, "✓ Đã đóng")
        BillState.REVIEW -> Triple(palette.transfer, palette.transferContainer, "Cần xác nhận ở Sổ chi")
        BillState.OVERDUE -> Triple(palette.critical, palette.criticalContainer, "Quá hạn · $dueText")
        BillState.DUE_SOON -> Triple(palette.warning, palette.warningContainer, "Sắp hạn · $dueText")
        BillState.UPCOMING -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            if (status.due < today) "Kỳ này chưa đóng" else dueText.replaceFirstChar { it.uppercase() },
        )
        BillState.SETTING_ASIDE -> Triple(
            palette.transfer,
            palette.transferContainer,
            if (status.setAside > 0) "Đóng tháng ${monthText(status.month)}" else "✓ Đã đóng kỳ ${monthText(status.month)}",
        )
    }
    val ym = monthOf(status.month)
    val lastPayment = status.payments.firstOrNull()

    GlassCard(
        borderColor = when (status.state) {
            BillState.OVERDUE -> palette.critical.copy(alpha = 0.55f)
            BillState.DUE_SOON -> palette.warning.copy(alpha = 0.5f)
            else -> palette.cardBorder
        },
        containerColor = if (status.state == BillState.OVERDUE) {
            palette.criticalContainer.copy(alpha = if (palette.isDark) 0.4f else 0.55f)
        } else {
            palette.cardSurface
        },
        onClick = onOpen,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Ô lịch ngày đến hạn
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (status.state == BillState.PAID) "✓" else "%02d".format(status.due.dayOfMonth),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Th${if (status.state == BillState.PAID) ym.monthValue else status.due.monthValue}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent.copy(alpha = 0.85f),
                        )
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            status.bill.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (MonthlyBills.isPeriodic(status.bill)) {
                            Text(
                                if (status.bill.everyMonths == 12) "1 năm" else "${status.bill.everyMonths} th",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    StatusPill(statusLabel, accent, background = badgeBg)
                    if (status.state == BillState.PAID && lastPayment != null) {
                        val paidDate = MonthCycle.dayMonth(lastPayment.occurredAt.toLocalDate(zone))
                        Text(
                            "Đóng $paidDate · ${lastPayment.bank.label}" + if (status.payments.size > 1) " (${status.payments.size} lần)" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(horizontalAlignment = Alignment.End) {
                        AmountText(
                            amount = when (status.state) {
                                BillState.PAID -> status.paid
                                BillState.SETTING_ASIDE -> status.setAside
                                else -> status.bill.expectedAmount
                            },
                            prefix = if (status.state == BillState.PAID) "" else "~",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (status.state == BillState.PAID) palette.income else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                        )
                        if (status.state == BillState.PAID && status.paid != status.bill.expectedAmount) {
                            Text(
                                "Dự kiến ${displayVnd(status.bill.expectedAmount, hidden)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (status.state == BillState.SETTING_ASIDE) {
                            Text("để ra tháng này", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (status.setAside > 0 && status.bill.expectedAmount > 0) {
                val savedFrac by animateFloatAsState(
                    targetValue = (status.saved.toFloat() / status.bill.expectedAmount).coerceIn(0f, 1f),
                    animationSpec = tween(600, easing = FastOutSlowInEasing),
                    label = "bill_saved_${status.bill.id}",
                )
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "Đã để ra ${displayVnd(status.saved, hidden)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Mục tiêu ${displayVnd(status.bill.expectedAmount, hidden)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.track),
                    ) {
                        if (savedFrac > 0f) {
                            Box(
                                Modifier
                                    .fillMaxWidth(savedFrac.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.78f), accent))),
                            )
                        }
                    }
                }
            }

            if (status.isOpen) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onPay,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("✓ Ghi đã đóng", fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(12.dp)) {
                        Icon(AppIcons.EditPen, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Sửa")
                    }
                }
            }
        }
    }
}

/** Sheet chi tiết khoản định kỳ: xem cấu hình, tiến độ và các giao dịch đã đóng cho tháng đang xem. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillDetailSheet(
    status: BillStatus,
    today: LocalDate,
    categories: List<CategoryEntity>,
    onEdit: () -> Unit,
    onPay: () -> Unit,
    onOpenTx: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val cat = categories.find { it.id == status.bill.categoryId }
    val visual = categoryVisual(cat?.name ?: status.bill.name, palette, isBill = true)
    val cadenceLabel = when (status.bill.everyMonths) {
        1 -> "Hàng tháng"
        12 -> "Đóng mỗi năm"
        else -> "Mỗi ${status.bill.everyMonths} tháng"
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "bill_detail_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(visual.icon, visual.color, size = 44.dp, iconSize = 21.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(status.bill.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Hint("$cadenceLabel · hạn ngày ${status.due.dayOfMonth}/${status.due.monthValue}")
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

                    // Thẻ tóm tắt thông tin khoản định kỳ
                    GlassCard(contentPadding = 14.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Dự kiến", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    AmountText(status.bill.expectedAmount, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        if (status.state == BillState.SETTING_ASIDE) "Để ra tháng này" else "Thực đóng",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    AmountText(
                                        amount = if (status.state == BillState.SETTING_ASIDE) status.setAside else status.paid,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (status.state == BillState.PAID) palette.income else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }

                            HorizontalDivider(color = palette.subtleDivider)

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Trạng thái", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    when (status.state) {
                                        BillState.PAID -> "Đã đóng tháng ${monthText(status.month)}"
                                        BillState.REVIEW -> "Đang chờ xác nhận ở Sổ chi"
                                        BillState.SETTING_ASIDE -> "Đang để dành cho tháng ${monthText(status.month)}"
                                        else -> MonthlyBills.dueText(status.due, today).replaceFirstChar { it.uppercase() }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (cat != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Danh mục", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(cat.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                }
                            }
                            if (status.bill.keywords.isNotBlank()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text("Từ khóa", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        status.bill.keywords,
                                        Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    if (status.isOpen) {
                        Button(
                            onClick = onPay,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) { Text("✓ Ghi đã đóng khoản này", style = MaterialTheme.typography.titleSmall) }
                    }

                    // Danh sách giao dịch đã khớp
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Giao dịch đã đóng", style = MaterialTheme.typography.titleMedium)
                            StatusPill(status.payments.size.toString(), MaterialTheme.colorScheme.primary)
                        }
                        if (status.paid > 0) {
                            AmountText(status.paid, style = MaterialTheme.typography.titleSmall, color = palette.income, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (status.payments.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, palette.cardBorder),
                        ) {
                            Hint(
                                if (status.state == BillState.SETTING_ASIDE) "Chưa đến tháng đóng (${monthText(status.month)}). Khi đóng, giao dịch sẽ tự khớp vào đây."
                                else "Chưa có giao dịch nào gắn cho tháng ${monthText(status.month)}.",
                                Modifier.fillMaxWidth().padding(16.dp),
                            )
                        }
                    }
                }
            }

            items(status.payments, key = { it.id }) { tx ->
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
                        IconSquircle(AppIcons.CalendarCheck, palette.income, size = 36.dp, iconSize = 17.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                tx.content.ifBlank { status.bill.name },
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
                            if (tx.needsReview) {
                                StatusPill("Chờ xác nhận", palette.warning, background = palette.warningContainer)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AmountText(BudgetCalculator.spentOf(tx).takeIf { it > 0 } ?: tx.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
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
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayBillSheet(status: BillStatus, onClose: () -> Unit, onPay: (Long, Bank) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var digits by remember(status) { mutableStateOf(status.bill.expectedAmount.toString()) }
    var bank by remember(status) { mutableStateOf(Bank.OTHER) }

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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(AppIcons.CalendarCheck, LocalPalette.current.income, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f)) {
                    Text("Ghi đã đóng · ${status.bill.name}", style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint("Tháng ${monthText(status.month)}")
                }
            }

            Hint("Dùng khi bạn trả tiền mặt hoặc ngân hàng không báo biến động. Nếu giao dịch đã có ở Sổ chi, hãy mở giao dịch đó để gắn nhằm tránh tính hai lần.")

            MoneyInputField(
                label = "Số tiền thực đóng",
                digits = digits,
                onDigitsChange = { digits = it },
                presets = listOf("Đúng dự kiến" to status.bill.expectedAmount),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Nguồn tiền", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Choices(Bank.entries, bank, { if (it == Bank.OTHER) "Tiền mặt / Khác" else it.label }) { bank = it }
            }

            val parsed = digits.toLongOrNull() ?: 0L
            Button(
                onClick = { onPay(parsed, bank) },
                enabled = parsed > 0,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Xác nhận đã đóng", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BillEditorSheet(
    initial: MonthlyBillEntity,
    viewedMonth: Int,
    categories: List<CategoryEntity>,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onSave: (MonthlyBillEntity) -> Unit,
) {
    val palette = LocalPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isNew = initial.id == 0L
    var bill by remember(initial) { mutableStateOf(initial) }
    var amountDigits by remember(initial) { mutableStateOf(if (initial.expectedAmount == 0L) "" else initial.expectedAmount.toString()) }
    val periodic = MonthlyBills.isPeriodic(bill)
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) {
        ConfirmDeleteDialog(
            title = "Xóa ${initial.name}?",
            message = "Các giao dịch đã đóng vẫn được giữ lại nhưng không còn gắn với khoản định kỳ này. Nếu bạn chỉ hết nghĩa vụ đóng, hãy chọn Ngừng để giữ lịch sử.",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; onDelete() },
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
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(AppIcons.CalendarCheck, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (isNew) "Thêm khoản định kỳ" else "Sửa khoản định kỳ", style = MaterialTheme.typography.headlineSmall)
                    Hint("Tự nhận diện qua từ khóa và nhắc trước hạn 3 ngày")
                }
            }

            OutlinedTextField(
                value = bill.name,
                onValueChange = { bill = bill.copy(name = it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Tên khoản (ví dụ: Tiền nhà)") },
                colors = appTextFieldColors(),
            )

            // Chọn chu kỳ đóng dạng thanh phân đoạn 3 nút rõ ràng
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Chu kỳ đóng", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(4.dp),
                ) {
                    listOf(1 to "Hàng tháng", 6 to "6 tháng", 12 to "1 năm").forEach { (months, label) ->
                        val active = bill.everyMonths == months
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) palette.cardSurface else Color.Transparent)
                                .selectable(active, role = Role.Tab) {
                                    bill = bill.copy(
                                        everyMonths = months,
                                        dueMonth = if (months == 1) null else bill.dueMonth ?: maxOf(viewedMonth, bill.startMonth),
                                    )
                                }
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

            MoneyInputField(
                label = if (periodic) "Số tiền mỗi lần đóng" else "Số tiền dự kiến",
                digits = amountDigits,
                onDigitsChange = {
                    amountDigits = it
                    bill = bill.copy(expectedAmount = it.toLongOrNull() ?: 0)
                },
                presets = listOf("200k" to 200_000L, "500k" to 500_000L, "1 tr" to 1_000_000L, "3 tr" to 3_000_000L, "5 tr" to 5_000_000L),
            )

            if (periodic) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lần đóng tới", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val from = maxOf(viewedMonth, bill.startMonth)
                    Choices(
                        options = (from until from + bill.everyMonths).toList(),
                        selected = MonthlyBills.nextDue(bill.copy(endMonth = null), from),
                        label = { "Tháng ${monthText(it!!)}" },
                    ) { bill = bill.copy(dueMonth = it) }
                    if (bill.expectedAmount > 0) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.4f else 0.55f),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconSquircle(AppIcons.Savings, MaterialTheme.colorScheme.primary, size = 34.dp, iconSize = 16.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "Mỗi tháng để ra ${formatVnd(MonthlyBills.monthlyShare(bill))}",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "Bắt đầu giữa kỳ thì tháng đóng sẽ bù phần còn thiếu.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = if (bill.dueDay == 0) "" else bill.dueDay.toString(),
                onValueChange = { bill = bill.copy(dueDay = digitsOnly(it).take(2).toIntOrNull() ?: 0) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text(if (periodic) "Ngày đến hạn trong tháng đóng (1 – 31)" else "Ngày đến hạn mỗi tháng (1 – 31)") },
                isError = bill.dueDay > 31,
                supportingText = { Text("Tháng ngắn hơn sẽ tự lấy ngày cuối tháng.") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = appTextFieldColors(),
            )

            OutlinedTextField(
                value = bill.keywords,
                onValueChange = { bill = bill.copy(keywords = it) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                label = { Text("Từ khóa tự động nhận diện") },
                supportingText = { Text("Cách nhau bằng dấu phẩy, ví dụ: tien nha, thue phong. Để trống nếu muốn tự gắn tay.") },
                colors = appTextFieldColors(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Danh mục", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    (listOf(null) + categories).forEach { cat ->
                        StyledFilterChip(
                            selected = bill.categoryId == cat?.id,
                            label = cat?.name ?: "Tự động",
                            onClick = { bill = bill.copy(categoryId = cat?.id) },
                        )
                    }
                }
            }

            if (isNew) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Bắt đầu theo dõi từ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Choices(
                        options = listOf(initial.startMonth, initial.startMonth + 1),
                        selected = bill.startMonth,
                        label = { "Tháng ${monthText(it)}" },
                    ) { bill = bill.copy(startMonth = it) }
                }
            } else {
                val end = bill.endMonth
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                if (end == null) "Đang theo dõi hàng kỳ" else "Ngừng sau tháng ${monthText(end)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                if (end == null) "Ngừng theo dõi nếu không còn nghĩa vụ đóng" else "Lịch sử các tháng trước vẫn giữ nguyên",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = {
                                bill = if (end == null) bill.copy(endMonth = maxOf(viewedMonth, bill.startMonth))
                                else bill.copy(endMonth = null)
                            },
                        ) {
                            Text(if (end == null) "Ngừng" else "Tiếp tục")
                        }
                    }
                }
            }

            Button(
                onClick = { onSave(bill.copy(name = bill.name.trim(), keywords = bill.keywords.trim())) },
                enabled = bill.name.isNotBlank() && bill.expectedAmount > 0 && bill.dueDay in 1..31,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu khoản định kỳ", style = MaterialTheme.typography.titleMedium) }

            if (!isNew) {
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Icon(AppIcons.Trash, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text("Xóa khoản định kỳ", color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
