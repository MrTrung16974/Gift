package vn.personal.sochitieu.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.BudgetEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.domain.BudgetCalculator
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.formatVnd
import java.time.ZoneId

@Composable
fun BudgetScreen(modifier: Modifier) {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val budgets by observe { it.observeBudgets() }
    val txs by observe { it.observeTransactions() }
    val categories by observe { it.observeCategories() }
    var editing by remember { mutableStateOf<BudgetEntity?>(null) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Hạn mức chi tiêu", style = MaterialTheme.typography.headlineSmall)
        Hint("Cảnh báo khi chi đến 80% và 100%. Chuyển khoản nội bộ không được tính.", Modifier.padding(top = 4.dp))
        budgets.forEach { b ->
            val range = BudgetCalculator.range(b.period, System.currentTimeMillis(), ZoneId.systemDefault())
            val spent = BudgetCalculator.spent(b, txs, range)
            val level = BudgetCalculator.level(spent, b.limitAmount)
            val chart = LocalChart.current
            Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${categories.find { it.id == b.categoryId }?.name ?: "Tổng chi"} · ${b.period.label.lowercase()}", fontWeight = FontWeight.SemiBold)
                LinearProgressIndicator(
                    progress = { (spent.toFloat() / b.limitAmount).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    color = when (level) { BudgetCalculator.EXCEEDED -> chart.critical; BudgetCalculator.WARNING -> chart.warning; else -> chart.income },
                    trackColor = chart.track, drawStopIndicator = {},
                )
                Text("${formatVnd(spent)} / ${formatVnd(b.limitAmount)}")
                Hint(
                    when (level) {
                        BudgetCalculator.EXCEEDED -> "⚠ Đã vượt ${formatVnd(spent - b.limitAmount)}"
                        BudgetCalculator.WARNING -> "⚠ Sắp hết, còn ${formatVnd(b.limitAmount - spent)}"
                        else -> "Còn ${formatVnd(b.limitAmount - spent)}"
                    },
                )
                Row {
                    TextButton({ editing = b }) { Text("Sửa") }
                    TextButton({ scope.launch { c.alerts.cancel(b); c.dao.deleteAlertState(b.id); c.dao.delete(b) } }) { Text("Xóa") }
                }
            }
        }
        Button({ editing = BudgetEntity(period = BudgetPeriod.MONTH, limitAmount = 0) }, Modifier.padding(top = 24.dp)) { Text("Thêm hạn mức") }
    }
    editing?.let { b ->
        BudgetDialog(b, categories, { editing = null }) { saved ->
            editing = null
            scope.launch { c.dao.upsert(saved); c.alerts.evaluate() }
        }
    }
}

@Composable
private fun BudgetDialog(initial: BudgetEntity, categories: List<CategoryEntity>, onClose: () -> Unit, onSave: (BudgetEntity) -> Unit) {
    var budget by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (initial.id == 0L) "Thêm hạn mức" else "Sửa hạn mức") },
        confirmButton = { TextButton({ onSave(budget) }, enabled = budget.limitAmount > 0) { Text("Lưu") } },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Choices(BudgetPeriod.entries, budget.period, { it.label }) { budget = budget.copy(period = it) }
                OutlinedTextField(
                    if (budget.limitAmount == 0L) "" else budget.limitAmount.toString(),
                    { budget = budget.copy(limitAmount = digitsOnly(it).toLongOrNull() ?: 0) },
                    Modifier.fillMaxWidth(), singleLine = true, label = { Text("Hạn mức") },
                    supportingText = { if (budget.limitAmount > 0) Text(formatVnd(budget.limitAmount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Hint("Áp dụng cho")
                Choices<CategoryEntity?>(listOf(null) + categories, categories.find { it.id == budget.categoryId }, { it?.name ?: "Tổng chi" }) {
                    budget = budget.copy(categoryId = it?.id)
                }
            }
        },
    )
}
