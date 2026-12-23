package vn.personal.sochitieu.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.toIndex
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun ReportScreen(modifier: Modifier) {
    val c = rememberContainer()
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val txs by observe { it.observeTransactions() }
    val categories by observe { it.observeCategories() }
    val bills by observe { it.observeBills() }
    var epochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val date = LocalDate.ofEpochDay(epochDay)
    val report = remember(txs, categories, date) { ReportBuilder.daily(date, txs, categories, zone) }
    val week = remember(txs, date) { ReportBuilder.dayTotals(date.minusDays(6), 7, txs, zone) }
    val monthTxs = remember(txs, date) {
        val range = BudgetCalculator.range(BudgetPeriod.MONTH, dayRange(date, zone).start, zone)
        txs.filter { it.occurredAt in range }
    }
    val month = remember(monthTxs) { ReportBuilder.byCategory(monthTxs) }
    val split = remember(monthTxs) { MonthlyBills.split(monthTxs) }
    val unpaid = remember(txs, bills, date) {
        MonthlyBills.statuses(bills, YearMonth.from(date).toIndex(), txs, LocalDate.now()).filter { it.isOpen }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) c.scope.launch(Dispatchers.IO) {
            val message = try {
                val csv = Csv.export(c.dao.transactions(), c.dao.categories(), c.dao.bills(), zone)
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(csv.toByteArray()) }
                "Đã xuất file CSV."
            } catch (_: Exception) { "Không xuất được file CSV." }
            withContext(Dispatchers.Main) { context.toast(message) }
        }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ epochDay-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Ngày trước") }
            Text(date.show(), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            IconButton({ epochDay++ }, enabled = date < LocalDate.now()) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Ngày sau") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Stat("Thu", report.income, Modifier.weight(1f))
            Stat("Chi", report.expense, Modifier.weight(1f))
        }
        if (report.needsReview > 0) Hint("${report.needsReview} giao dịch cần xem lại, chưa tính vào tổng.", Modifier.padding(top = 8.dp))

        SectionTitle("Hóa đơn đã thanh toán")
        if (report.bills.isEmpty()) Hint("Không có hóa đơn nào.")
        report.bills.forEach { AmountRow(it.content, it.amount) }

        SectionTitle("Chuyển khoản nội bộ")
        if (report.transfers.isEmpty()) Hint("Không có. Các khoản này không tính vào thu chi.")
        report.transfers.forEach { p ->
            AmountRow("${p.out?.bank?.label ?: "?"} → ${p.into?.bank?.label ?: "?"}", p.amount)
            if (p.fee > 0) Hint("Phí ${formatVnd(p.fee)}, tính vào chi")
        }

        SectionTitle("7 ngày đến ${date.show().lowercase()}")
        WeekChart(week)

        if (bills.isNotEmpty()) {
            SectionTitle("Phải đóng và chi khác, tháng ${date.monthValue}/${date.year}")
            val top = maxOf(split.fixed, split.other, 1)
            BarRow("Khoản hàng tháng", split.fixed, top)
            BarRow("Chi khác", split.other, top)
            if (unpaid.isNotEmpty()) {
                Hint("Còn ${unpaid.size} khoản chưa đóng, khoảng ${formatVnd(unpaid.sumOf { it.bill.expectedAmount })}.", Modifier.padding(top = 4.dp))
            }
        }

        SectionTitle("Chi theo danh mục, tháng ${date.monthValue}/${date.year}")
        if (month.isEmpty()) Hint("Chưa có khoản chi nào trong tháng này.")
        val max = month.maxOfOrNull { it.second } ?: 1
        month.forEach { (id, amount) ->
            BarRow(categories.find { it.id == id }?.name ?: "Chưa phân loại", amount, max)
        }
        OutlinedButton({
            AppLock.awaitingResult = true
            export.launch("so-chi-tieu-${LocalDate.now()}.csv")
        }, Modifier.padding(top = 24.dp)) { Text("Xuất tất cả giao dịch ra CSV") }
        Hint("File CSV không được mã hóa.", Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Stat(label: String, amount: Long, modifier: Modifier) = Column(modifier) {
    Hint(label)
    Text(formatVnd(amount), style = MaterialTheme.typography.headlineSmall)
}

@Composable
private fun AmountRow(label: String, amount: Long) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(12.dp)) {
    Text(label, Modifier.weight(1f))
    Text(formatVnd(amount))
}

@Composable
private fun BarRow(label: String, amount: Long, max: Long) = Column(Modifier.padding(vertical = 6.dp)) {
    AmountRow(label, amount)
    if (amount > 0) {
        Box(
            Modifier.fillMaxWidth((amount.toFloat() / max).coerceAtLeast(0.01f)).height(8.dp)
                .background(LocalChart.current.expense, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
        )
    }
}

@Composable
private fun Legend(color: Color, label: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).background(color, RoundedCornerShape(2.dp)))
    Hint(label)
}

/** Cột thu và chi cạnh nhau theo ngày; chạm vào ngày để đọc số, hoặc xem dạng bảng. */
@Composable
private fun WeekChart(days: List<DayTotal>) {
    val colors = LocalChart.current
    val highlight = MaterialTheme.colorScheme.surfaceContainer
    var selected by remember(days) { mutableStateOf(days.lastIndex) }
    var table by rememberSaveable { mutableStateOf(false) }
    val max = days.maxOf { maxOf(it.income, it.expense) }

    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Legend(colors.income, "Thu"); Legend(colors.expense, "Chi")
        TextButton({ table = !table }) { Text(if (table) "Xem biểu đồ" else "Xem bảng") }
    }
    if (table) {
        days.forEach {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(shortDate(it.date), Modifier.weight(1f))
                Text(formatVnd(it.income), Modifier.weight(2f), textAlign = TextAlign.End)
                Text(formatVnd(it.expense), Modifier.weight(2f), textAlign = TextAlign.End)
            }
        }
        return
    }
    days[selected].let { Text("${shortDate(it.date)}: thu ${formatVnd(it.income)}, chi ${formatVnd(it.expense)}") }
    if (max == 0L) {
        Hint("Chưa có thu chi trong 7 ngày này.")
        return
    }
    Canvas(
        Modifier.fillMaxWidth().height(160.dp).padding(top = 8.dp)
            .semantics { contentDescription = "Biểu đồ thu chi 7 ngày. Chọn Xem bảng để đọc số liệu." }
            .pointerInput(days) { detectTapGestures { selected = (it.x / size.width * days.size).toInt().coerceIn(days.indices) } },
    ) {
        val slot = size.width / days.size
        val bar = minOf(14.dp.toPx(), slot / 3)
        val gap = 2.dp.toPx()
        drawRect(highlight, Offset(selected * slot, 0f), Size(slot, size.height))
        days.forEachIndexed { i, d ->
            val center = i * slot + slot / 2
            listOf(Triple(d.income, colors.income, center - bar - gap / 2), Triple(d.expense, colors.expense, center + gap / 2)).forEach { (v, color, x) ->
                if (v > 0) {
                    val h = (size.height * v / max).coerceAtLeast(2.dp.toPx())
                    val r = CornerRadius(minOf(4.dp.toPx(), h))
                    drawPath(Path().apply { addRoundRect(RoundRect(x, size.height - h, x + bar, size.height, r, r)) }, color)
                }
            }
        }
        drawLine(colors.track, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
    }
    Row(Modifier.fillMaxWidth()) {
        days.forEach { Text(shortDate(it.date), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) }
    }
}

private fun shortDate(d: LocalDate) = "${d.dayOfMonth}/${d.monthValue}"
