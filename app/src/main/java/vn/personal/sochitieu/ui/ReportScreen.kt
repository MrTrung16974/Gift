package vn.personal.sochitieu.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.Csv
import vn.personal.sochitieu.domain.DayTotal
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.ReportBuilder
import vn.personal.sochitieu.domain.dayRange
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatVndCompact
import vn.personal.sochitieu.domain.monthOf
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

private enum class ReportTab(val label: String) { MONTHLY("Tổng quan tháng"), DAILY("Chi tiết ngày") }

@Composable
fun ReportScreen(modifier: Modifier) {
    val c = rememberContainer()
    val context = LocalContext.current
    val palette = LocalPalette.current
    val hidden = LocalHideAmounts.current
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val currentMonthIdx = YearMonth.from(today).toIndex()

    val txs by observe { it.observeTransactions() }
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }

    var mode by rememberSaveable { mutableStateOf(ReportTab.MONTHLY) }
    var monthIdx by rememberSaveable { mutableIntStateOf(currentMonthIdx) }
    var epochDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }

    val selectedMonth = monthOf(monthIdx)
    val date = LocalDate.ofEpochDay(epochDay)

    val monthly = remember(txs, selectedMonth) { ReportBuilder.monthlyOverview(selectedMonth, txs, zone) }
    val monthTxs = remember(txs, selectedMonth) {
        val range = BudgetCalculator.range(BudgetPeriod.MONTH, selectedMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli(), zone)
        txs.filter { it.occurredAt in range }
    }
    val monthByCat = remember(monthTxs) { ReportBuilder.byCategory(monthTxs) }
    val split = remember(monthTxs) { MonthlyBills.split(monthTxs) }
    val unpaid = remember(txs, bills, monthIdx, today) {
        MonthlyBills.statuses(bills, monthIdx, txs, today).filter { it.isOpen }
    }

    val daily = remember(txs, categories, date) { ReportBuilder.daily(date, txs, categories, zone) }
    val week = remember(txs, date) { ReportBuilder.dayTotals(date.minusDays(6), 7, txs, zone) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) c.scope.launch(Dispatchers.IO) {
            val message = try {
                val csv = Csv.export(c.dao.transactions(), c.dao.categories(), c.dao.bills(), zone)
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(csv.toByteArray()) }
                "Đã xuất file CSV."
            } catch (_: Exception) {
                "Không xuất được file CSV."
            }
            withContext(Dispatchers.Main) { context.toast(message) }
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
                Text("Báo cáo tài chính", style = MaterialTheme.typography.headlineSmall)
                Hint("Phân tích dòng tiền và xu hướng chi tiêu")
            }
            PrivacyToggleButton()
        }

        // Bộ chuyển đổi Tháng / Ngày
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ReportTab.entries.forEach { tab ->
                val active = mode == tab
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) palette.cardSurface else Color.Transparent)
                        .clickable { mode = tab }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

        if (mode == ReportTab.MONTHLY) {
            // Điều hướng tháng
            GlassCard(contentPadding = 6.dp, shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ monthIdx-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tháng trước") }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text("Tháng ${monthText(monthIdx)}", style = MaterialTheme.typography.titleMedium)
                        if (monthIdx != currentMonthIdx) {
                            Spacer(Modifier.size(8.dp))
                            Surface(
                                onClick = { monthIdx = currentMonthIdx },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "Tháng này",
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    IconButton({ monthIdx++ }, enabled = monthIdx < currentMonthIdx) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau")
                    }
                }
            }

            // Thẻ Hero Dòng tiền tháng
            HeroBannerCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dòng tiền ròng tháng ${selectedMonth.monthValue}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                        monthly.savingsRate?.let { rate ->
                            StatusPill(
                                text = if (rate >= 0) "Tiết kiệm $rate%" else "Âm ${-rate}%",
                                color = Color.White,
                                background = Color.White.copy(alpha = 0.18f),
                            )
                        }
                    }
                    AmountText(
                        amount = monthly.net,
                        prefix = if (monthly.net > 0) "+" else "",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                    monthly.expenseDeltaPercent?.let { delta ->
                        Text(
                            when {
                                delta > 0 -> "Chi tiêu tăng $delta% so với tháng trước"
                                delta < 0 -> "Chi tiêu giảm ${-delta}% so với tháng trước · Rất tốt!"
                                else -> "Chi tiêu tương đương tháng trước"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.18f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Tổng thu", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            AmountText(monthly.income, prefix = "+", style = MaterialTheme.typography.titleMedium, color = Color(0xFF6EE7B7), fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Tổng chi", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            AmountText(monthly.expense, prefix = "-", style = MaterialTheme.typography.titleMedium, color = Color(0xFFFDA4AF), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (monthly.reviewCount > 0) {
                        Text(
                            "Có ${monthly.reviewCount} giao dịch chưa xác nhận, chưa tính vào tổng.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFDE68A),
                        )
                    }
                }
            }

            // Biểu đồ tròn Donut theo danh mục
            GlassCard {
                Text("Cơ cấu chi tiêu theo danh mục", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                if (monthByCat.isEmpty()) {
                    Hint("Chưa có khoản chi nào trong tháng ${selectedMonth.monthValue}/${selectedMonth.year}.", Modifier.padding(vertical = 16.dp))
                } else {
                    CategoryDonutSection(
                        items = monthByCat.map { (id, amt) ->
                            val cat = categories.find { it.id == id }
                            val name = cat?.name ?: "Chưa phân loại"
                            val visual = categoryVisual(name, palette, cat?.isBill == true)
                            DonutSlice(name, amt, visual)
                        },
                        hidden = hidden,
                    )
                }
            }

            // Tách khoản định kỳ và chi linh hoạt
            if (bills.isNotEmpty()) {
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
                        Text("Định kỳ và chi linh hoạt", style = MaterialTheme.typography.titleMedium)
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
                                Legend(MaterialTheme.colorScheme.primary, "Định kỳ ($fixedPct%)")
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

            // Xuất CSV
            GlassCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.DocumentText, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                    Column(Modifier.weight(1f)) {
                        Text("Xuất dữ liệu CSV", style = MaterialTheme.typography.titleSmall)
                        Hint("Mở trực tiếp bằng Excel / Google Sheets. Lưu ý file CSV không mã hóa.")
                    }
                    FilledTonalButton(
                        onClick = {
                            AppLock.awaitingResult = true
                            export.launch("so-chi-tieu-${LocalDate.now()}.csv")
                        },
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Xuất") }
                }
            }
        } else {
            // Chế độ Chi tiết ngày
            GlassCard(contentPadding = 6.dp, shape = RoundedCornerShape(18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ epochDay-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Ngày trước") }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(date.show(), style = MaterialTheme.typography.titleMedium)
                        if (date != today) {
                            Spacer(Modifier.size(8.dp))
                            Surface(
                                onClick = { epochDay = today.toEpochDay() },
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    "Hôm nay",
                                    Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    IconButton({ epochDay++ }, enabled = date < today) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Ngày sau")
                    }
                }
            }

            HeroBannerCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Tổng kết ${date.show().lowercase()}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Thu", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            AmountText(daily.income, prefix = "+", style = MaterialTheme.typography.headlineSmall, color = Color(0xFF6EE7B7), fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Chi", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                            AmountText(daily.expense, prefix = "-", style = MaterialTheme.typography.headlineSmall, color = Color(0xFFFDA4AF), fontWeight = FontWeight.Bold)
                        }
                    }
                    if (daily.needsReview > 0) {
                        Text("${daily.needsReview} giao dịch cần xem lại, chưa tính vào tổng.", style = MaterialTheme.typography.labelSmall, color = Color(0xFFFDE68A))
                    }
                }
            }

            // Biểu đồ cột 7 ngày
            GlassCard {
                Text("Xu hướng 7 ngày đến ${date.show().lowercase()}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                WeekChart(week, hidden)
            }

            // Hóa đơn trong ngày
            GlassCard {
                Text("Hóa đơn đã thanh toán", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (daily.bills.isEmpty()) {
                    Hint("Không có hóa đơn nào trong ngày này.")
                } else {
                    daily.bills.forEachIndexed { i, tx ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconSquircle(AppIcons.Bolt, palette.warning, size = 34.dp, iconSize = 16.dp)
                            Text(tx.content.ifBlank { "Hóa đơn" }, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            AmountText(tx.amount, prefix = "-", style = MaterialTheme.typography.titleSmall, color = palette.expense, fontWeight = FontWeight.SemiBold)
                        }
                        if (i < daily.bills.lastIndex) HorizontalDivider(color = palette.subtleDivider)
                    }
                }
            }

            // Chuyển khoản nội bộ trong ngày
            GlassCard {
                Text("Chuyển khoản nội bộ", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (daily.transfers.isEmpty()) {
                    Hint("Không có. Chuyển nội bộ không tính vào thu chi.")
                } else {
                    daily.transfers.forEachIndexed { i, p ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconSquircle(AppIcons.SwapHorizontal, palette.transfer, size = 34.dp, iconSize = 16.dp)
                            Column(Modifier.weight(1f)) {
                                Text("${p.out?.bank?.label ?: "?"} → ${p.into?.bank?.label ?: "?"}", fontWeight = FontWeight.Medium)
                                if (p.fee > 0) Hint("Phí ${displayVnd(p.fee, hidden)}, đã tính vào chi")
                            }
                            AmountText(p.amount, style = MaterialTheme.typography.titleSmall, color = palette.transfer, fontWeight = FontWeight.SemiBold)
                        }
                        if (i < daily.transfers.lastIndex) HorizontalDivider(color = palette.subtleDivider)
                    }
                }
            }
        }
    }
}

private data class DonutSlice(val name: String, val amount: Long, val visual: CategoryVisual)

@Composable
private fun CategoryDonutSection(items: List<DonutSlice>, hidden: Boolean) {
    val palette = LocalPalette.current
    val total = items.sumOf { it.amount }.coerceAtLeast(1)
    var selectedIdx by remember(items) { mutableIntStateOf(-1) }
    val sweepProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "donut_sweep",
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Biểu đồ Donut ở giữa
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(186.dp)) {
                val baseStroke = 24.dp.toPx()
                val activeStroke = 30.dp.toPx()
                var startAngle = -90f
                val gap = if (items.size > 1) 2.5f else 0f
                items.forEachIndexed { idx, slice ->
                    val rawSweep = (slice.amount.toFloat() / total) * 360f * sweepProgress
                    val sweep = (rawSweep - gap).coerceAtLeast(1f)
                    val isSelected = idx == selectedIdx
                    drawArc(
                        color = slice.visual.color.copy(alpha = if (selectedIdx == -1 || isSelected) 1f else 0.32f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = Stroke(width = if (isSelected) activeStroke else baseStroke, cap = StrokeCap.Butt),
                    )
                    startAngle += rawSweep
                }
            }

            val focused = items.getOrNull(selectedIdx)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 36.dp)) {
                Text(
                    focused?.name ?: "Tổng chi tháng",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (hidden) "••••" else formatVndCompact(focused?.amount ?: total),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = focused?.visual?.color ?: MaterialTheme.colorScheme.onSurface,
                )
                if (focused != null) {
                    val pct = (focused.amount * 100 / total).toInt()
                    Text("$pct%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Danh sách chi tiết tương tác từng danh mục
        val max = items.maxOfOrNull { it.amount } ?: 1L
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEachIndexed { idx, slice ->
                val pct = (slice.amount * 100 / total).toInt()
                val isSelected = idx == selectedIdx
                val barFraction by animateFloatAsState(
                    targetValue = (slice.amount.toFloat() / max).coerceAtLeast(0.03f),
                    animationSpec = tween(600),
                    label = "cat_bar_$idx",
                )
                Surface(
                    onClick = { selectedIdx = if (selectedIdx == idx) -1 else idx },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) slice.visual.color.copy(alpha = 0.10f) else Color.Transparent,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconSquircle(slice.visual.icon, slice.visual.color, size = 34.dp, iconSize = 16.dp)
                            Text(slice.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            StatusPill("$pct%", slice.visual.color)
                            AmountText(slice.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)).background(palette.track)) {
                            Box(
                                Modifier
                                    .fillMaxWidth(barFraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(slice.visual.color),
                            )
                        }
                    }
                }
            }
        }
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

/** Cột thu và chi cạnh nhau theo ngày; chạm vào cột để đọc số, hoặc chuyển sang bảng. */
@Composable
private fun WeekChart(days: List<DayTotal>, hidden: Boolean) {
    val palette = LocalPalette.current
    val highlight = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.35f else 0.55f)
    var selected by remember(days) { mutableIntStateOf(days.lastIndex) }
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
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                Text("Ngày", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Thu", Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.income)
                Text("Chi", Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium, color = palette.expense)
            }
            HorizontalDivider(color = palette.subtleDivider)
            days.forEach { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(shortDate(d.date), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(displayVnd(d.income, hidden), Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                    Text(displayVnd(d.expense, hidden), Modifier.weight(2f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        return
    }

    val picked = days[selected]
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Ngày ${shortDate(picked.date)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Thu ${displayVnd(picked.income, hidden)}", style = MaterialTheme.typography.labelMedium, color = palette.income, fontWeight = FontWeight.SemiBold)
                Text("Chi ${displayVnd(picked.expense, hidden)}", style = MaterialTheme.typography.labelMedium, color = palette.expense, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (max == 0L) {
        Hint("Chưa có thu chi nào trong 7 ngày này.", Modifier.padding(vertical = 16.dp))
        return
    }

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(168.dp)
            .padding(top = 12.dp)
            .semantics { contentDescription = "Biểu đồ thu chi 7 ngày. Chọn Xem bảng để đọc số liệu." }
            .pointerInput(days) {
                detectTapGestures { selected = (it.x / size.width * days.size).toInt().coerceIn(days.indices) }
            },
    ) {
        val slot = size.width / days.size
        val bar = minOf(13.dp.toPx(), slot / 3.2f)
        val gap = 3.dp.toPx()

        // Đường lưới ngang mờ tinh tế
        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
            val y = size.height * frac
            drawLine(palette.subtleDivider, Offset(0f, y), Offset(size.width, y), 0.8.dp.toPx())
        }

        // Vùng sáng nổi bật cột đang chọn
        drawRoundRect(
            color = highlight,
            topLeft = Offset(selected * slot + 2.dp.toPx(), 0f),
            size = Size(slot - 4.dp.toPx(), size.height),
            cornerRadius = CornerRadius(12.dp.toPx()),
        )

        days.forEachIndexed { i, d ->
            val center = i * slot + slot / 2
            listOf(
                Triple(d.income, palette.income, center - bar - gap / 2),
                Triple(d.expense, palette.expense, center + gap / 2),
            ).forEach { (v, color, x) ->
                if (v > 0) {
                    val h = (size.height * v / max).coerceAtLeast(4.dp.toPx())
                    val r = CornerRadius(minOf(6.dp.toPx(), h))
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
    Row(Modifier.fillMaxWidth()) {
        days.forEachIndexed { i, d ->
            Text(
                shortDate(d.date),
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = if (i == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

private fun shortDate(d: LocalDate) = "${d.dayOfMonth}/${d.monthValue}"
