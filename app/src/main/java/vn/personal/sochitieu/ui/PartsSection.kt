package vn.personal.sochitieu.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
    val parts = remember(tx) { Parts.of(tx) }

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
        if (split && tx.billId == null) {
            StatusPill("${parts.size} mục", MaterialTheme.colorScheme.primary)
        }
    }
    if (tx.billId != null) return@GlassCard

    Spacer(Modifier.height(10.dp))
    if (split) {
        val segments = parts.map { part ->
            val category = categories.find { it.id == part.categoryId }
            val visual = categoryVisual(category?.name, palette, category?.isBill == true)
            Triple(part, category, visual)
        }
        PartsRatioBar(segments.map { it.first.amount to it.third.color }, tx.amount)
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                segments.forEachIndexed { i, (part, category, visual) ->
                    if (i > 0) HorizontalDivider(color = palette.subtleDivider)
                    val pct = if (tx.amount > 0) (part.amount * 100 / tx.amount).toInt() else 0
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSquircle(visual.icon, visual.color, size = 32.dp, iconSize = 15.dp)
                        Column(Modifier.weight(1f)) {
                            Text(
                                category?.name ?: "Chưa phân loại",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "$pct%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AmountText(part.amount, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, respectPrivacy = false)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ editing = true }, Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                Icon(AppIcons.EditPen, null, Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sửa cách chia", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = { c.scope.launch { c.ledger.setParts(tx.id, tx.categoryId, emptyList()) } },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Thôi chia", maxLines = 1) }
        }
    } else {
        OutlinedButton({ editing = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Default.Add, null, Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Chia khoản này")
        }
    }
}

@Composable
private fun PartsRatioBar(segments: List<Pair<Long, Color>>, total: Long) {
    val palette = LocalPalette.current
    val valid = segments.filter { it.first > 0 }
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.track),
    ) {
        if (total > 0 && valid.isNotEmpty()) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                valid.forEach { (amount, color) ->
                    val weight = (amount.toFloat() / total).coerceAtLeast(0.03f)
                    Box(Modifier.weight(weight).fillMaxHeight().background(color))
                }
            }
        }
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
    val isInvalidRest = rest <= 0
    val picked = drafts.map { it.categoryId } + main
    val problem = when {
        isInvalidRest -> "Tổng các mục phải nhỏ hơn ${formatVnd(tx.amount)}, vì phần còn lại thuộc mục đầu tiên."
        drafts.any { it.amount == 0L } -> "Nhập số tiền cho từng mục."
        drafts.any { it.categoryId == null } -> "Chọn mục cho từng phần."
        picked.distinct().size < picked.size -> "Mỗi mục chỉ chọn một lần."
        else -> null
    }
    val smartPresets = remember(tx.amount) {
        val base = listOf("50k" to 50_000L, "100k" to 100_000L, "200k" to 200_000L, "500k" to 500_000L, "1 tr" to 1_000_000L)
            .filter { it.second < tx.amount }
        val half = (tx.amount / 2L).takeIf { it >= 1_000L && base.none { p -> p.second == it } }
        if (half != null) listOf("Một nửa" to half) + base else base
    }
    val mainCat = categories.find { it.id == main }
    val mainVisual = categoryVisual(mainCat?.name, palette, mainCat?.isBill == true)
    val previewSegments = buildList {
        if (rest > 0) add(rest to mainVisual.color)
        drafts.forEach { d ->
            if (d.amount > 0) {
                val cat = categories.find { it.id == d.categoryId }
                add(d.amount to categoryVisual(cat?.name, palette, cat?.isBill == true).color)
            }
        }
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
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(AppIcons.PieChart, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Chia ${formatVnd(tx.amount)}", style = MaterialTheme.typography.headlineSmall)
                        Hint("Nhập số tiền các mục tách ra · app tự tính phần còn lại")
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isInvalidRest) palette.criticalContainer.copy(alpha = if (palette.isDark) 0.55f else 0.78f)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, if (isInvalidRest) palette.critical else palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Phần còn lại",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isInvalidRest) palette.critical else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                CategoryPicker(categories, main) { main = it }
                            }
                            AmountText(
                                amount = rest.coerceAtLeast(0),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (rest > 0) MaterialTheme.colorScheme.onSurface else palette.critical,
                                fontWeight = FontWeight.Bold,
                                respectPrivacy = false,
                            )
                        }
                        if (!isInvalidRest) {
                            PartsRatioBar(previewSegments, tx.amount)
                        }
                        if (problem != null) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (isInvalidRest) {
                                    Icon(AppIcons.AlertTriangle, null, tint = palette.critical, modifier = Modifier.size(15.dp))
                                }
                                Text(
                                    problem,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isInvalidRest) palette.critical else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (isInvalidRest) FontWeight.Medium else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }

                drafts.forEachIndexed { i, draft ->
                    fun update(next: PartDraft) { drafts = drafts.mapIndexed { j, old -> if (j == i) next else old } }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = palette.cardSurface,
                        border = BorderStroke(1.dp, palette.cardBorder),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.weight(1f)) {
                                    CategoryPicker(categories, draft.categoryId) { update(draft.copy(categoryId = it)) }
                                }
                                if (drafts.size > 1) {
                                    IconButton({ drafts = drafts.filterIndexed { j, _ -> j != i } }, Modifier.size(34.dp)) {
                                        Icon(AppIcons.Trash, "Bỏ mục này", Modifier.size(17.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                            MoneyInputField(
                                label = "Số tiền tách ra",
                                digits = draft.digits,
                                onDigitsChange = { update(draft.copy(digits = it)) },
                                presets = smartPresets,
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = { drafts = drafts + PartDraft() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Thêm mục")
                }
                Spacer(Modifier.height(4.dp))
            }

            HorizontalDivider(color = palette.subtleDivider)
            Button(
                onClick = { onSave(main, drafts.map { Part(it.categoryId, it.amount) }) },
                enabled = problem == null,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) { Text("Lưu cách chia", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun CategoryPicker(categories: List<CategoryEntity>, selected: Long?, onSelect: (Long) -> Unit) {
    val palette = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val category = categories.find { it.id == selected }
    val visual = category?.let { categoryVisual(it.name, palette, it.isBill) }
    Box {
        FilledTonalButton(
            onClick = { open = true },
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (visual != null) {
                Icon(visual.icon, null, tint = visual.color, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text("${category?.name ?: "Chọn mục"} ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(open, { open = false }) {
            categories.forEach { cat ->
                val itemVisual = categoryVisual(cat.name, palette, cat.isBill)
                DropdownMenuItem(
                    leadingIcon = { IconSquircle(itemVisual.icon, itemVisual.color, size = 28.dp, iconSize = 14.dp) },
                    text = {
                        Text(
                            cat.name,
                            fontWeight = if (cat.id == selected) FontWeight.Bold else FontWeight.Normal,
                        )
                    },
                    onClick = { open = false; onSelect(cat.id) },
                )
            }
        }
    }
}
