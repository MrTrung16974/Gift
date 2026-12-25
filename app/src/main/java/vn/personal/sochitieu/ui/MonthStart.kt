package vn.personal.sochitieu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
@Composable
fun MonthStartDialog(initial: YearMonth, onClose: () -> Unit) {
    val c = rememberContainer()
    val saved = remember { c.settings.monthCycle.value }
    var dayText by remember { mutableStateOf(saved.startDay.toString()) }
    var month by remember { mutableStateOf(initial) }
    var draft by remember { mutableStateOf(saved) }

    val day = dayText.toIntOrNull()?.takeIf { it in 1..31 }
    val shift = ChronoUnit.DAYS.between(draft.usualStart(month), draft.start(month))
    fun move(days: Long) { draft = draft.withStart(month, draft.start(month).plusDays(days)) }
    val name = "Tháng ${monthText(month.toIndex())}"

    AlertDialog(
        onDismissRequest = onClose,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Ngày bắt đầu tháng") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { text ->
                        dayText = text.filter(Char::isDigit).take(2)
                        // Đổi ngày thường lệ là chia lại mọi tháng, nên các chỉnh riêng theo ngày cũ không còn đúng.
                        dayText.toIntOrNull()?.takeIf { it in 1..31 }?.let { draft = if (it == saved.startDay) saved else MonthCycle(it) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = day == null,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("Thường bắt đầu từ ngày") },
                    supportingText = { Text(if (day == null) "Nhập ngày từ 1 đến 31" else "Áp dụng cho mọi tháng, kể cả tháng cũ") },
                )
                HorizontalDivider(color = LocalPalette.current.subtleDivider)
                Text("Chỉnh riêng một tháng", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Tháng trước") }
                    Text("$name bắt đầu từ", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    IconButton({ month = month.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Tháng sau") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton({ move(-1) }, enabled = day != null && shift > -MonthCycle.MAX_SHIFT) { Text("−1") }
                    Text(
                        MonthCycle.dayMonth(draft.start(month)),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    FilledTonalButton({ move(1) }, enabled = day != null && shift < MonthCycle.MAX_SHIFT) { Text("+1") }
                }
                Hint(
                    "$name: ${MonthCycle.dayMonth(draft.start(month))} – ${MonthCycle.dayMonth(draft.end(month))}. " +
                        "Tháng trước kết thúc ngày ${MonthCycle.dayMonth(draft.end(month.minusMonths(1)))}.",
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    c.settings.setMonthCycle(draft)
                    c.scope.launch { c.alerts.evaluate() }
                    onClose()
                },
                enabled = day != null,
                shape = RoundedCornerShape(12.dp),
            ) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
    )
}

/** Vì sao "Đã chi và để dành" không bằng tổng chi theo mục: cộng trừ từng phần cho ra đúng tổng chi. */
@Composable
fun PlanVersusSpending(plan: MonthPlan, expense: Long) {
    val saved = plan.savedPart(expense)
    if (plan.fixedPaid == 0L && saved == 0L && plan.paidFromBefore == 0L) return
    Spacer(Modifier.height(12.dp))
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Khớp với phần Chia lương", style = MaterialTheme.typography.titleSmall)
            CompareRow("Đã chi và để dành", plan.flexibleUsed - plan.fromExtra)
            if (plan.fromExtra > 0) CompareRow("Để dành từ thưởng, thu khác", plan.fromExtra, "+")
            CompareRow("Phải đóng, đã đóng", plan.fixedPaid, "+")
            if (saved != 0L) CompareRow("Để dành, không phải chi", saved, "−")
            if (plan.paidFromBefore > 0) CompareRow("Đóng bằng tiền để ra từ trước", plan.paidFromBefore, "+")
            HorizontalDivider(color = LocalPalette.current.subtleDivider)
            CompareRow("Tổng chi theo mục", expense, "=", bold = true)
        }
    }
}

@Composable
private fun CompareRow(label: String, amount: Long, sign: String = "", bold: Boolean = false) = Row(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
    AmountText(amount, prefix = if (sign.isEmpty()) "" else "$sign ", style = MaterialTheme.typography.bodyMedium, fontWeight = weight)
}
