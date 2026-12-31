package vn.personal.sochitieu.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.CategoryLearner
import vn.personal.sochitieu.service.Ledger

private const val FEW = 3
private const val QUICK = 4

/** Một lần xếp vừa xong, để hoàn tác. */
private data class Done(val text: String, val before: List<Ledger.Before>)

/** Mọi khoản chi chưa phân loại, gom theo người nhận hoặc nội dung; chọn mục một lần cho cả nhóm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorizeSheet(txs: List<TransactionEntity>, categories: List<CategoryEntity>, onClose: () -> Unit) {
    val c = rememberContainer()
    val rules by observe { it.observeRules() }
    val own by observe { it.observeOwnAccounts() }
    var done by remember { mutableStateOf<Done?>(null) }
    // Đọc cả sổ nên làm ở luồng nền; null là chưa tính xong.
    val groups by produceState<List<CategoryLearner.Group>?>(null, txs, rules, own) {
        value = withContext(Dispatchers.Default) { CategoryLearner.groups(txs, rules, own.map { it.value }) }
    }
    val common = remember(txs) {
        txs.mapNotNull { it.categoryId }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
    }
    val totalPending = remember(groups) { groups?.sumOf { it.txs.size } ?: 0 }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(AppIcons.Tag, MaterialTheme.colorScheme.primary, size = 42.dp, iconSize = 20.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Chưa phân loại", style = MaterialTheme.typography.headlineSmall)
                    Hint("Chọn mục một lần cho cả nhóm · app nhớ để lần sau tự xếp")
                }
            }

            if (groups != null && totalPending > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill("$totalPending khoản", MaterialTheme.colorScheme.primary)
                    StatusPill(
                        "${groups!!.size} nhóm",
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        background = MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                }
            }

            AnimatedVisibility(
                visible = done != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                done?.let { d ->
                    UndoBar(d) {
                        done = null
                        c.scope.launch { c.ledger.undoCategories(d.before) }
                    }
                }
            }

            LazyColumn(contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val list = groups
                if (list == null) {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                Hint("Đang gom các khoản giống nhau…")
                            }
                        }
                    }
                } else if (list.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateCard(
                            icon = AppIcons.Sparkles,
                            title = "Đã phân loại hết",
                            subtitle = "Mọi khoản chi đều đã gọn gàng. Khoản mới chưa rõ mục sẽ tự hiện ở đây.",
                        )
                    }
                }
                items(list.orEmpty(), key = { it.txs.last().id }) { group ->
                    GroupCard(
                        group = group,
                        categories = categories,
                        common = common,
                        modifier = Modifier.animateItem(),
                    ) { ids, category ->
                        c.scope.launch {
                            done = Done("Đã xếp ${ids.size} khoản vào ${category.name}", c.ledger.setCategories(ids, category.id))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupCard(
    group: CategoryLearner.Group,
    categories: List<CategoryEntity>,
    common: List<Long>,
    modifier: Modifier = Modifier,
    onPick: (List<Long>, CategoryEntity) -> Unit,
) = GlassCard(modifier = modifier) {
    val palette = LocalPalette.current
    var skipped by remember { mutableStateOf(emptySet<Long>()) }
    // Cùng người nhận mà nội dung khác nhau thì mở sẵn hết để không xếp nhầm khoản bị ẩn.
    var expanded by remember { mutableStateOf(group.mixed) }
    var allCategories by remember { mutableStateOf(false) }
    val chosen = group.txs.filter { it.id !in skipped }
    val many = group.txs.size > 1
    val first = group.txs.first()

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconSquircle(
            icon = if (many) AppIcons.Receipt else AppIcons.Tag,
            tint = if (group.mixed) palette.warning else MaterialTheme.colorScheme.primary,
            size = 38.dp,
            iconSize = 18.dp,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                group.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Hint(
                if (many) "${chosen.size}/${group.txs.size} khoản được chọn"
                else "${dateTimeText(first.occurredAt)} · ${first.bank.label}",
                maxLines = 1,
            )
        }
        AmountText(
            amount = chosen.sumOf { it.amount },
            style = MaterialTheme.typography.titleSmall,
            color = if (chosen.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
    }

    if (group.mixed) {
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = palette.warningContainer.copy(alpha = if (palette.isDark) 0.5f else 0.72f),
            border = BorderStroke(1.dp, palette.warning.copy(alpha = 0.3f)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.AlertTriangle, null, tint = palette.warning, modifier = Modifier.size(16.dp))
                Text(
                    "Cùng người nhận nhưng nội dung khác nhau — bỏ chọn khoản không thuộc mục này.",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }

    if (many) {
        Spacer(Modifier.height(10.dp))
        val shownTxs = if (expanded) group.txs else group.txs.take(FEW)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, palette.cardBorder),
        ) {
            Column(Modifier.fillMaxWidth()) {
                shownTxs.forEachIndexed { idx, tx ->
                    if (idx > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = palette.subtleDivider)
                    val checked = tx.id !in skipped
                    fun toggle() { skipped = if (tx.id in skipped) skipped - tx.id else skipped + tx.id }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { toggle() }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (checked) MaterialTheme.colorScheme.primary else Color.Transparent)
                                .border(
                                    width = 1.5.dp,
                                    color = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(6.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Icon(AppIcons.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                tx.content.ifBlank { "Không có nội dung" },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (checked) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${dateTimeText(tx.occurredAt)} · ${tx.bank.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        AmountText(
                            amount = tx.amount,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (group.txs.size > FEW) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(if (expanded) "Thu gọn" else "Xem thêm ${group.txs.size - FEW} khoản")
                }
            } else {
                Spacer(Modifier.width(1.dp))
            }
            val allSelected = skipped.isEmpty()
            TextButton(
                onClick = { skipped = if (allSelected) group.txs.map { it.id }.toSet() else emptySet() },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(if (allSelected) "Bỏ chọn hết" else "Chọn tất cả")
            }
        }
    }

    val byId = categories.associateBy { it.id }
    val quick = (group.suggestions + common + byId.keys).distinct().mapNotNull(byId::get)
    Spacer(Modifier.height(10.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when {
                chosen.isEmpty() -> "Chọn ít nhất 1 khoản để xếp"
                many -> "Xếp ${chosen.size} khoản vào:"
                else -> "Xếp vào mục:"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (chosen.isEmpty()) palette.warning else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
        )
        if (group.suggestions.isNotEmpty() && chosen.isNotEmpty()) {
            StatusPill("Gợi ý trước", MaterialTheme.colorScheme.primary, icon = AppIcons.Sparkles)
        }
    }
    FlowRow(
        Modifier.padding(top = 4.dp).alpha(if (chosen.isEmpty()) 0.45f else 1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        (if (allCategories) quick else quick.take(QUICK)).forEach { cat ->
            val visual = categoryVisual(cat.name, palette, cat.isBill)
            StyledFilterChip(
                selected = false,
                label = cat.name,
                leadingDotColor = visual.color,
                onClick = { if (chosen.isNotEmpty()) onPick(chosen.map { it.id }, cat) },
            )
        }
        if (!allCategories && quick.size > QUICK) {
            StyledFilterChip(selected = false, label = "Mục khác…", onClick = { allCategories = true })
        }
    }
}

/** Ngay sau khi chọn mục cho [tx]: đề nghị xếp luôn các khoản giống vậy. */
@Composable
fun SimilarOffer(tx: TransactionEntity, all: List<TransactionEntity>, categories: List<CategoryEntity>, picked: Long?) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    val own by observe { it.observeOwnAccounts() }
    var done by remember(tx.id, picked) { mutableStateOf<Done?>(null) }
    val similar by produceState(emptyList<TransactionEntity>(), tx, all, own, picked) {
        value = if (picked == null || picked != tx.categoryId) emptyList()
        else withContext(Dispatchers.Default) { CategoryLearner.similar(tx, all, own.map { it.value }) }
    }
    val name = categories.find { it.id == picked }?.name ?: return
    val finished = done
    if (finished != null) {
        Spacer(Modifier.height(10.dp))
        UndoBar(finished) { done = null; c.scope.launch { c.ledger.undoCategories(finished.before) } }
    } else if (similar.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.42f else 0.58f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSquircle(
                        icon = AppIcons.Sparkles,
                        tint = MaterialTheme.colorScheme.primary,
                        background = MaterialTheme.colorScheme.primary.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
                        size = 34.dp,
                        iconSize = 16.dp,
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            "Có ${similar.size} khoản tương tự",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            "Xếp nhanh cùng lúc vào mục $name",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.cardSurface.copy(alpha = if (palette.isDark) 0.85f else 0.92f),
                    border = BorderStroke(1.dp, palette.cardBorder),
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp)) {
                        similar.take(FEW).forEachIndexed { idx, s ->
                            if (idx > 0) HorizontalDivider(color = palette.subtleDivider)
                            val from = categories.find { it.id == s.categoryId }?.name ?: "Chưa phân loại"
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        "${dateTimeText(s.occurredAt)} · $from",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                AmountText(s.amount, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (similar.size > FEW) {
                            HorizontalDivider(color = palette.subtleDivider)
                            Hint("và ${similar.size - FEW} khoản nữa", Modifier.padding(vertical = 5.dp))
                        }
                    }
                }
                FilledTonalButton(
                    onClick = {
                        val ids = similar.map { it.id }
                        c.scope.launch { done = Done("Đã xếp ${ids.size} khoản vào $name", c.ledger.setCategories(ids, picked!!)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(AppIcons.Check, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Xếp cả ${similar.size} khoản vào $name", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun UndoBar(done: Done, onUndo: () -> Unit) {
    val palette = LocalPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.incomeContainer.copy(alpha = if (palette.isDark) 0.72f else 0.92f),
        border = BorderStroke(1.dp, palette.income.copy(alpha = 0.35f)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(AppIcons.Check, palette.income, size = 30.dp, iconSize = 15.dp)
            Text(
                done.text,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
            StatusPill(
                text = "Hoàn tác",
                color = palette.income,
                background = palette.cardSurface.copy(alpha = if (palette.isDark) 0.7f else 0.95f),
                icon = AppIcons.Undo,
                onClick = onUndo,
            )
        }
    }
}
