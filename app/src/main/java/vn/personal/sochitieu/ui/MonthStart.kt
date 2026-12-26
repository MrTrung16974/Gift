package vn.personal.sochitieu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.domain.MonthCycle
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.monthText
import vn.personal.sochitieu.domain.toIndex
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Ngày bắt đầu thường lệ của mọi tháng, và ngày bắt đầu riêng của từng tháng khi lương về sớm hay trễ; mở ra ở [initial]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthStartDialog(initial: YearMonth, onClose: () -> Unit) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    val saved = remember { c.settings.monthCycle.value }
    var dayText by remember { mutableStateOf(saved.startDay.toString()) }
    var month by remember { mutableStateOf(initial) }
    var draft by remember { mutableStateOf(saved) }

    val day = dayText.toIntOrNull()?.takeIf { it in 1..31 }
    val startDate = draft.start(month)
    val endDate = draft.end(month)
    val cycleDays = ChronoUnit.DAYS.between(startDate, endDate) + 1
    val shift = ChronoUnit.DAYS.between(draft.usualStart(month), startDate)
    fun setStartDay(value: Int) {
        dayText = value.toString()
        // Đổi ngày thường lệ là chia lại mọi tháng, nên các chỉnh riêng theo ngày cũ không còn đúng.
        draft = if (value == saved.startDay) saved else MonthCycle(value)
    }
    fun move(days: Long) { draft = draft.withStart(month, startDate.plusDays(days)) }
    val name = "Tháng ${monthText(month.toIndex())}"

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
                IconSquircle(AppIcons.CalendarCheck, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f)) {
                    Text("Ngày bắt đầu tháng", style = MaterialTheme.typography.headlineSmall)
                    Hint("Khớp chu kỳ chi tiêu với ngày nhận lương")
                }
            }

            // 1. Ngày bắt đầu mặc định cho mọi tháng
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ngày bắt đầu thường lệ", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = dayText,
                        onValueChange = { text ->
                            val clean = text.filter(Char::isDigit).take(2)
                            dayText = clean
                            clean.toIntOrNull()?.takeIf { it in 1..31 }?.let {
                                draft = if (it == saved.startDay) saved else MonthCycle(it)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = day == null,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("Ngày trong tháng (1 – 31)") },
                        supportingText = {
                            Text(if (day == null) "Nhập ngày từ 1 đến 31" else "Áp dụng cho mọi tháng, kể cả tháng cũ.")
                        },
                        colors = appTextFieldColors(),
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(1, 5, 10, 15, 25, 28).forEach { preset ->
                            val active = day == preset
                            Surface(
                                onClick = { setStartDay(preset) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Text(
                                    "Ngày $preset",
                                    Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }

            // 2. Chỉnh riêng một tháng khi lương về sớm hoặc trễ
            GlassCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Chỉnh riêng một tháng", style = MaterialTheme.typography.titleSmall)
                            Hint("Dùng khi tháng đó nhận lương sớm hoặc trễ")
                        }
                        if (shift != 0L) {
                            StatusPill(
                                text = if (shift < 0) "Sớm ${-shift} ngày" else "Trễ $shift ngày",
                                color = palette.warning,
                                background = palette.warningContainer,
                            )
                        }
                    }

                    // Chọn tháng cần chỉnh
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton({ month = month.minusMonths(1) }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tháng trước")
                            }
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            IconButton({ month = month.plusMonths(1) }) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau")
                            }
                        }
                    }

                    // Nút lùi / tiến ngày bắt đầu của tháng đang chọn
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = { move(-1) },
                            enabled = day != null && shift > -MonthCycle.MAX_SHIFT,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        ) { Text("−1 ngày", fontWeight = FontWeight.SemiBold) }

                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Bắt đầu từ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                MonthCycle.dayMonth(startDate),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                                color = if (shift != 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }

                        FilledTonalButton(
                            onClick = { move(1) },
                            enabled = day != null && shift < MonthCycle.MAX_SHIFT,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        ) { Text("+1 ngày", fontWeight = FontWeight.SemiBold) }
                    }

                    if (shift != 0L) {
                        TextButton(
                            onClick = { draft = draft.withStart(month, draft.usualStart(month)) },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        ) {
                            Text("Về ngày mặc định (${MonthCycle.dayMonth(draft.usualStart(month))})")
                        }
                    }

                    // Khung xem trước khoảng ngày của chu kỳ
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.35f else 0.55f),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "$name: ${MonthCycle.dayMonth(startDate)} – ${MonthCycle.dayMonth(endDate)}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold,
                                )
                                StatusPill("$cycleDays ngày", MaterialTheme.colorScheme.primary)
                            }
                            Text(
                                "Tháng trước kết thúc vào ngày ${MonthCycle.dayMonth(draft.end(month.minusMonths(1)))}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    c.settings.setMonthCycle(draft)
                    c.scope.launch { c.ledger.syncBillMonths(); c.alerts.evaluate() }
                    onClose()
                },
                enabled = day != null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu ngày bắt đầu", style = MaterialTheme.typography.titleMedium) }

            Spacer(Modifier.height(14.dp))
        }
    }
}

/** Vì sao "Đã chi và để dành" không bằng tổng chi theo mục: cộng trừ từng phần cho ra đúng tổng chi. */
@Composable
fun PlanVersusSpending(plan: MonthPlan, expense: Long) {
    val palette = LocalPalette.current
    val saved = plan.savedPart(expense)
    if (plan.fixedPaid == 0L && saved == 0L && plan.paidFromBefore == 0L) return
    var expanded by remember { mutableStateOf(false) }

    Spacer(Modifier.height(14.dp))
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClickLabel = if (expanded) "Thu gọn" else "Xem đối chiếu") { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.Scale, MaterialTheme.colorScheme.primary, size = 32.dp, iconSize = 15.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text("Khớp với phần Chia lương", style = MaterialTheme.typography.titleSmall)
                    Hint(if (expanded) "Chi tiết cộng trừ ra đúng tổng chi theo mục" else "Chạm để xem vì sao khác số Đã chi & để dành")
                }
                StatusPill(
                    text = if (expanded) "Thu gọn" else "Chi tiết",
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    HorizontalDivider(color = palette.subtleDivider)
                    Spacer(Modifier.height(2.dp))
                    CompareRow("Đã chi và để dành", plan.flexibleUsed - plan.fromExtra)
                    if (plan.fromExtra > 0) CompareRow("Lấy từ thưởng, thu khác", plan.fromExtra, "+", MaterialTheme.colorScheme.onSurfaceVariant)
                    if (plan.fixedPaid > 0) CompareRow("Phải đóng, đã đóng", plan.fixedPaid, "+", palette.expense)
                    if (saved != 0L) CompareRow("Để dành, không phải chi", saved, "−", palette.income)
                    if (plan.paidFromBefore > 0) CompareRow("Đóng bằng tiền để ra từ trước", plan.paidFromBefore, "+", palette.transfer)
                    HorizontalDivider(Modifier.padding(vertical = 2.dp), color = palette.subtleDivider)
                    CompareRow("Tổng chi theo mục", expense, "=", MaterialTheme.colorScheme.onSurface, bold = true)
                }
            }
        }
    }
}

@Composable
private fun CompareRow(label: String, amount: Long, sign: String = "", amountColor: Color = Color.Unspecified, bold: Boolean = false) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Text(
        label,
        Modifier.weight(1f),
        style = MaterialTheme.typography.bodySmall,
        color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = weight,
    )
    AmountText(
        amount = amount,
        prefix = if (sign.isEmpty()) "" else "$sign ",
        style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
        color = amountColor,
        fontWeight = if (bold || amountColor != Color.Unspecified) FontWeight.SemiBold else weight,
    )
}
