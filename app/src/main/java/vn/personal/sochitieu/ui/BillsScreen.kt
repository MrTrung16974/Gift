package vn.personal.sochitieu.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BillState
import vn.personal.sochitieu.domain.BillStatus
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.monthOf
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate

@Composable
fun BillsScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val bills by observe { it.observeBills() }
    val txs by observeAllTransactions()
    val categories by observe { it.observeCategories() }

    val today = LocalDate.now()
    val cycle by c.settings.monthCycle.collectAsStateWithLifecycle()
    val current = cycle.monthOf(today).toIndex()
    var month by rememberSaveable(cycle) { mutableIntStateOf(current) }
    var editing by remember { mutableStateOf<MonthlyBillEntity?>(null) }
    var paying by remember { mutableStateOf<BillStatus?>(null) }

    val list = remember(bills, txs, month, today, cycle) { MonthlyBills.statuses(bills, month, txs, today, cycle = cycle) }
    val open = list.filter { it.isOpen }
    // Khoản theo kỳ dài chưa đến tháng đóng: vẫn hiện, nhưng không nằm trong số phải đóng tháng này.
    val payable = list.filter { it.state != BillState.SETTING_ASIDE }
    val setAsideTotal = list.sumOf { it.setAside }
    val paidCount = list.count { it.state == BillState.PAID }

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
                    Text("Khoản định kỳ", style = MaterialTheme.typography.headlineSmall)
                    Hint("Tự nhận diện qua từ khóa và nhắc khi gần hạn")
                }
                PrivacyToggleButton()
            }

            // Thanh chuyển tháng gọn gàng trong thẻ kính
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
                            cycle.daysText(monthOf(month))?.let { Hint(it) }
                        }
                        if (month != current) {
                            Spacer(Modifier.size(8.dp))
                            Surface(
                                onClick = { month = current },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "Hiện tại",
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    IconButton({ month++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau") }
                }
            }

            if (list.isNotEmpty()) {
                val ratio by animateFloatAsState(
                    targetValue = if (payable.isEmpty()) 1f else paidCount.toFloat() / payable.size,
                    animationSpec = tween(700, easing = FastOutSlowInEasing),
                    label = "bills_ring",
                )
                val remainTotal = open.sumOf { it.bill.expectedAmount }
                val paidTotal = list.sumOf { it.paid }

                HeroBannerCard {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Vòng tròn tiến độ hoàn thành
                        Box(Modifier.size(82.dp), contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize()) {
                                val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(Color.White.copy(alpha = 0.22f), 0f, 360f, false, style = stroke)
                                drawArc(Color.White, -90f, 360f * ratio, false, style = stroke)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (payable.isEmpty()) {
                                    Icon(AppIcons.Savings, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                    Text("Để dành", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
                                } else {
                                    Text("$paidCount/${payable.size}", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                                    Text("đã đóng", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.82f))
                                }
                            }
                        }

                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                if (payable.isEmpty() && setAsideTotal > 0) "Để dành tháng này" else "Còn phải đóng",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                            AmountText(
                                amount = if (payable.isEmpty() && setAsideTotal > 0) setAsideTotal else remainTotal,
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    if (payable.isEmpty()) "Tháng này chưa đến kỳ đóng"
                                    else if (open.isEmpty()) "✓ Hoàn thành tất cả tháng này"
                                    else "Đã đóng: ${displayVnd(paidTotal, hidden)}",
                                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                            if (payable.isNotEmpty() && setAsideTotal > 0) {
                                Text(
                                    "Để dành kỳ dài: ${displayVnd(setAsideTotal, hidden)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                )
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
                    Text("Mẫu phổ biến", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val billCatId = categories.find { it.isBill }?.id
                        listOf(
                            Triple("Tiền nhà", 5_000_000L, "tien nha, thue phong"),
                            Triple("Tiền điện", 600_000L, "evn, tien dien"),
                            Triple("Internet", 250_000L, "fpt, vnpt, viettel, internet"),
                            Triple("Gửi xe", 150_000L, "gui xe, bai xe"),
                        ).forEach { (name, amt, kw) ->
                            Surface(
                                onClick = {
                                    editing = MonthlyBillEntity(
                                        name = name, expectedAmount = amt, dueDay = 5, keywords = kw,
                                        categoryId = billCatId, startMonth = current,
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = palette.cardSurface,
                                border = BorderStroke(1.dp, palette.cardBorder),
                            ) {
                                Text("+ $name", Modifier.padding(horizontal = 12.dp, vertical = 10.dp), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            } else {
                list.forEach { s ->
                    BillStatusCard(
                        status = s,
                        today = today,
                        hidden = hidden,
                        onPay = { paying = s },
                        onEdit = { editing = s.bill },
                    )
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { editing = MonthlyBillEntity(name = "", expectedAmount = 0, dueDay = 0, startMonth = current) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            shape = RoundedCornerShape(18.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            icon = { Icon(Icons.Default.Add, null) },
            text = { Text("Thêm khoản", fontWeight = FontWeight.SemiBold) },
        )
    }

    editing?.let { b ->
        BillEditorSheet(
            initial = b,
            viewedMonth = month,
            categories = categories,
            onClose = { editing = null },
            onDelete = { editing = null; scope.launch { c.ledger.deleteBill(b) } },
            onSave = { editing = null; scope.launch { c.ledger.saveBill(it) } },
        )
    }

    paying?.let { s ->
        PayBillSheet(s, { paying = null }) { amount, bank ->
            paying = null
            scope.launch { c.ledger.payBillManually(s.bill, s.month, amount, bank) }
        }
    }
}

@Composable
private fun BillStatusCard(
    status: BillStatus,
    today: LocalDate,
    hidden: Boolean,
    onPay: () -> Unit,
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
            MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer,
            if (status.due < today) "Kỳ này chưa đóng" else dueText.replaceFirstChar { it.uppercase() },
        )
        BillState.SETTING_ASIDE -> Triple(
            palette.transfer, palette.transferContainer,
            if (status.setAside > 0) "Để dành · đóng tháng ${monthText(status.month)}" else "✓ Đã đóng kỳ ${monthText(status.month)}",
        )
    }
    val ym = monthOf(status.month)

    GlassCard(
        borderColor = when (status.state) {
            BillState.OVERDUE -> palette.critical.copy(alpha = 0.45f)
            BillState.DUE_SOON -> palette.warning.copy(alpha = 0.45f)
            else -> palette.cardBorder
        },
        onClick = onEdit,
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
                            style = MaterialTheme.typography.titleMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            // Đã đóng thì ghi tháng được đóng; chưa thì ghi đúng ngày đến hạn trên lịch.
                            "Th${if (status.state == BillState.PAID) ym.monthValue else status.due.monthValue}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent.copy(alpha = 0.85f),
                        )
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(status.bill.name, style = MaterialTheme.typography.titleMedium)
                    StatusPill(statusLabel, accent, background = badgeBg)
                    if (status.setAside > 0 && status.bill.expectedAmount > 0) {
                        val savedFrac by animateFloatAsState(
                            targetValue = (status.saved.toFloat() / status.bill.expectedAmount).coerceIn(0f, 1f),
                            animationSpec = tween(600, easing = FastOutSlowInEasing),
                            label = "bill_saved_${status.bill.id}",
                        )
                        Hint("Đã để ra ${displayVnd(status.saved, hidden)} / ${displayVnd(status.bill.expectedAmount, hidden)}")
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp)
                                .height(6.dp)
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
                        Hint("Dự kiến ${displayVnd(status.bill.expectedAmount, hidden)}")
                    }
                    if (status.state == BillState.SETTING_ASIDE) Hint("tháng này")
                }
            }

            if (status.isOpen) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onPay,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("✓ Ghi đã đóng") }
                    OutlinedButton(onClick = onEdit, shape = RoundedCornerShape(12.dp)) {
                        Text("Sửa")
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
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Ghi đã đóng · ${status.bill.name}", style = MaterialTheme.typography.headlineSmall)
            Hint("Tháng ${monthText(status.month)}. Dùng khi bạn trả tiền mặt hoặc ngân hàng không báo biến động. Nếu giao dịch đã có ở Sổ chi, hãy mở giao dịch đó để gắn nhằm tránh tính hai lần.")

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillEditorSheet(
    initial: MonthlyBillEntity,
    viewedMonth: Int,
    categories: List<CategoryEntity>,
    onClose: () -> Unit,
    onDelete: () -> Unit,
    onSave: (MonthlyBillEntity) -> Unit,
) {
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (isNew) "Thêm khoản định kỳ" else "Sửa khoản định kỳ", style = MaterialTheme.typography.headlineSmall)

            OutlinedTextField(
                value = bill.name,
                onValueChange = { bill = bill.copy(name = it) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Tên khoản (ví dụ: Tiền nhà)") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = LocalPalette.current.cardBorder,
                ),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Đóng theo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Choices(listOf(1, 6, 12), bill.everyMonths, { if (it == 1) "Hàng tháng" else if (it == 12) "1 năm" else "$it tháng" }) {
                    bill = bill.copy(everyMonths = it, dueMonth = if (it == 1) null else bill.dueMonth ?: maxOf(viewedMonth, bill.startMonth))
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
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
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
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = LocalPalette.current.cardBorder,
                ),
            )

            OutlinedTextField(
                value = bill.keywords,
                onValueChange = { bill = bill.copy(keywords = it) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                label = { Text("Từ khóa tự động nhận diện") },
                supportingText = { Text("Cách nhau bằng dấu phẩy, ví dụ: tien nha, thue phong. Để trống nếu muốn tự gắn tay.") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = LocalPalette.current.cardBorder,
                ),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Danh mục", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Choices<CategoryEntity?>(
                    options = listOf(null) + categories,
                    selected = categories.find { it.id == bill.categoryId },
                    label = { it?.name ?: "Tự động" },
                ) { bill = bill.copy(categoryId = it?.id) }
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
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val end = bill.endMonth
                    if (end == null) {
                        TextButton({ bill = bill.copy(endMonth = maxOf(viewedMonth, bill.startMonth)) }) {
                            Text("Ngừng sau tháng ${monthText(viewedMonth)}")
                        }
                    } else {
                        TextButton({ bill = bill.copy(endMonth = null) }) {
                            Text("Tiếp tục đóng (hiện ngừng ${monthText(end)})")
                        }
                    }
                    TextButton({ confirmDelete = true }) {
                        Text("Xóa", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Button(
                onClick = { onSave(bill.copy(name = bill.name.trim(), keywords = bill.keywords.trim())) },
                enabled = bill.name.isNotBlank() && bill.expectedAmount > 0 && bill.dueDay in 1..31,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu khoản định kỳ", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(16.dp))
        }
    }
}
