package vn.personal.sochitieu.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.Part
import vn.personal.sochitieu.domain.Parts
import vn.personal.sochitieu.domain.formatVnd

/** Trong chi tiết khoản chi: một lần chuyển gồm nhiều khoản thuộc các mục khác nhau. */
@Composable
fun PartsCard(tx: TransactionEntity, categories: List<CategoryEntity>) = GlassCard {
    val c = rememberContainer()
    val palette = LocalPalette.current
    var editing by remember { mutableStateOf(false) }
    val split = Parts.isSplit(tx)

    if (editing) PartsSheet(tx, categories, { editing = false }) { main, extra ->
        c.scope.launch { c.ledger.setParts(tx.id, main, extra) }
        editing = false
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(AppIcons.PieChart, MaterialTheme.colorScheme.primary, size = 38.dp, iconSize = 18.dp)
        Column(Modifier.weight(1f)) {
            Text("Chia ra nhiều mục", style = MaterialTheme.typography.titleSmall)
            Hint(
                if (tx.billId != null) "Khoản định kỳ được tính trọn vào hóa đơn. Muốn chia thì chọn \"Không phải\" ở Khoản định kỳ."
                else "Một lần chuyển gồm nhiều khoản, ví dụ 500k tiền cưới và 200k tiền ăn.",
            )
        }
    }
    if (tx.billId != null) return@GlassCard

    Spacer(Modifier.height(10.dp))
    if (split) {
        Parts.of(tx).forEachIndexed { i, part ->
            if (i > 0) HorizontalDivider(color = palette.subtleDivider)
            val category = categories.find { it.id == part.categoryId }
            val visual = categoryVisual(category?.name, palette, category?.isBill == true)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(visual.icon, visual.color, size = 32.dp, iconSize = 15.dp)
                Text(category?.name ?: "Chưa phân loại", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                AmountText(part.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ editing = true }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Sửa cách chia", maxLines = 1) }
            OutlinedButton(
                onClick = { c.scope.launch { c.ledger.setParts(tx.id, tx.categoryId, emptyList()) } },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Thôi chia", maxLines = 1) }
        }
    } else {
        OutlinedButton({ editing = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Chia khoản này") }
    }
}

private data class PartDraft(val categoryId: Long? = null, val digits: String = "") {
    val amount get() = digits.toLongOrNull() ?: 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PartsSheet(tx: TransactionEntity, categories: List<CategoryEntity>, onClose: () -> Unit, onSave: (Long?, List<Part>) -> Unit) {
    val palette = LocalPalette.current
    var main by remember { mutableStateOf(tx.categoryId) }
    var drafts by remember {
        mutableStateOf(
            if (Parts.isSplit(tx)) Parts.of(tx).filter { it.categoryId != tx.categoryId }.map { PartDraft(it.categoryId, it.amount.toString()) }
            else listOf(PartDraft()),
        )
    }
    val rest = tx.amount - drafts.sumOf { it.amount }
    val picked = drafts.map { it.categoryId } + main
    val problem = when {
        rest <= 0 -> "Tổng các mục phải nhỏ hơn ${formatVnd(tx.amount)}, vì phần còn lại thuộc mục đầu tiên."
        drafts.any { it.amount == 0L } -> "Nhập số tiền cho từng mục."
        drafts.any { it.categoryId == null } -> "Chọn mục cho từng phần."
        picked.distinct().size < picked.size -> "Mỗi mục chỉ chọn một lần."
        else -> null
    }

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text("Chia ${formatVnd(tx.amount)}", style = MaterialTheme.typography.headlineSmall)
                Hint("Nhập số tiền các mục tách ra, app tự tính phần còn lại.")
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Hint("Phần còn lại")
                        CategoryPicker(categories, main) { main = it }
                    }
                    AmountText(
                        rest.coerceAtLeast(0),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (rest > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold,
                        respectPrivacy = false,
                    )
                }
            }

            drafts.forEachIndexed { i, draft ->
                fun update(next: PartDraft) { drafts = drafts.mapIndexed { j, old -> if (j == i) next else old } }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.cardSurface,
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { CategoryPicker(categories, draft.categoryId) { update(draft.copy(categoryId = it)) } }
                            if (drafts.size > 1) {
                                IconButton({ drafts = drafts.filterIndexed { j, _ -> j != i } }, Modifier.size(34.dp)) {
                                    Icon(AppIcons.Trash, "Bỏ mục này", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        MoneyInputField("Số tiền", draft.digits, { update(draft.copy(digits = it)) })
                    }
                }
            }

            TextButton({ drafts = drafts + PartDraft() }) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Thêm mục")
            }
            if (problem != null) Hint(problem)
            Button(
                onClick = { onSave(main, drafts.map { Part(it.categoryId, it.amount) }) },
                enabled = problem == null,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu cách chia", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CategoryPicker(categories: List<CategoryEntity>, selected: Long?, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val category = categories.find { it.id == selected }
    Box {
        FilledTonalButton({ open = true }, shape = RoundedCornerShape(12.dp)) {
            Text("${category?.name ?: "Chọn mục"} ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(open, { open = false }) {
            categories.forEach { cat -> DropdownMenuItem({ Text(cat.name) }, { open = false; onSelect(cat.id) }) }
        }
    }
}
