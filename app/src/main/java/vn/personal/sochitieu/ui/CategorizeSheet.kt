package vn.personal.sochitieu.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.CategoryLearner
import vn.personal.sochitieu.domain.displayVnd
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
    val common = remember(txs) { txs.mapNotNull { it.categoryId }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key } }

    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text("Chưa phân loại", style = MaterialTheme.typography.headlineSmall)
                Hint("Chọn mục một lần cho cả nhóm. App nhớ để lần sau tự xếp.")
            }
            done?.let { d -> UndoBar(d) { done = null; c.scope.launch { c.ledger.undoCategories(d.before) } } }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val list = groups
                if (list != null && list.isEmpty()) item {
                    EmptyStateCard(icon = AppIcons.Sparkles, title = "Đã phân loại hết", subtitle = "Khoản mới chưa rõ mục sẽ hiện ở đây.")
                }
                items(list.orEmpty(), key = { it.txs.last().id }) { group ->
                    GroupCard(group, categories, common) { ids, category ->
                        c.scope.launch { done = Done("Đã xếp ${ids.size} khoản vào ${category.name}", c.ledger.setCategories(ids, category.id)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupCard(group: CategoryLearner.Group, categories: List<CategoryEntity>, common: List<Long>, onPick: (List<Long>, CategoryEntity) -> Unit) = GlassCard {
    val hidden = LocalHideAmounts.current
    var skipped by remember { mutableStateOf(emptySet<Long>()) }
    // Cùng người nhận mà nội dung khác nhau thì mở sẵn hết để không xếp nhầm khoản bị ẩn.
    var expanded by remember { mutableStateOf(group.mixed) }
    var allCategories by remember { mutableStateOf(false) }
    val chosen = group.txs.filter { it.id !in skipped }
    val many = group.txs.size > 1

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(group.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Hint(if (many) "${chosen.size}/${group.txs.size} khoản được chọn" else dateTimeText(group.txs.first().occurredAt))
        }
        Text(displayVnd(chosen.sumOf { it.amount }, hidden), style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
    }
    if (group.mixed) Hint("Cùng người nhận nhưng nội dung khác nhau: bỏ chọn khoản không thuộc mục này.", Modifier.padding(top = 4.dp))
    if (many) {
        (if (expanded) group.txs else group.txs.take(FEW)).forEach { tx ->
            fun toggle() { skipped = if (tx.id in skipped) skipped - tx.id else skipped + tx.id }
            Row(Modifier.fillMaxWidth().clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(tx.id !in skipped, { toggle() })
                Column(Modifier.weight(1f)) {
                    Text(displayVnd(tx.amount, hidden), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Hint("${dateTimeText(tx.occurredAt)} · ${tx.content}", maxLines = 1)
                }
            }
        }
        if (!expanded && group.txs.size > FEW) TextButton({ expanded = true }) { Text("Xem thêm ${group.txs.size - FEW} khoản") }
    }
    val byId = categories.associateBy { it.id }
    val quick = (group.suggestions + common + byId.keys).distinct().mapNotNull(byId::get)
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        (if (allCategories) quick else quick.take(QUICK)).forEach { cat ->
            StyledFilterChip(selected = false, label = cat.name, onClick = { if (chosen.isNotEmpty()) onPick(chosen.map { it.id }, cat) })
        }
        if (!allCategories && quick.size > QUICK) StyledFilterChip(selected = false, label = "Mục khác…", onClick = { allCategories = true })
    }
}

/** Ngay sau khi chọn mục cho [tx]: đề nghị xếp luôn các khoản giống vậy. */
@Composable
fun SimilarOffer(tx: TransactionEntity, all: List<TransactionEntity>, categories: List<CategoryEntity>, picked: Long?) {
    val c = rememberContainer()
    val hidden = LocalHideAmounts.current
    val own by observe { it.observeOwnAccounts() }
    var done by remember(tx.id, picked) { mutableStateOf<Done?>(null) }
    val similar by produceState(emptyList<TransactionEntity>(), tx, all, own, picked) {
        value = if (picked == null || picked != tx.categoryId) emptyList()
        else withContext(Dispatchers.Default) { CategoryLearner.similar(tx, all, own.map { it.value }) }
    }
    val name = categories.find { it.id == picked }?.name ?: return
    val finished = done
    if (finished != null) UndoBar(finished) { done = null; c.scope.launch { c.ledger.undoCategories(finished.before) } }
    else if (similar.isNotEmpty()) Surface(
        Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("Có ${similar.size} khoản giống vậy", style = MaterialTheme.typography.titleSmall)
            similar.take(FEW).forEach { s ->
                val from = categories.find { it.id == s.categoryId }?.name ?: "Chưa phân loại"
                Hint("${displayVnd(s.amount, hidden)} · ${dateTimeText(s.occurredAt)} · $from", maxLines = 1)
            }
            if (similar.size > FEW) Hint("và ${similar.size - FEW} khoản nữa")
            TextButton({
                val ids = similar.map { it.id }
                c.scope.launch { done = Done("Đã xếp ${ids.size} khoản vào $name", c.ledger.setCategories(ids, picked!!)) }
            }) { Text("Xếp cả ${similar.size} khoản vào $name") }
        }
    }
}

@Composable
private fun UndoBar(done: Done, onUndo: () -> Unit) = Surface(
    Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp), color = LocalPalette.current.incomeContainer,
) {
    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("✓ ${done.text}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton(onUndo) { Text("Hoàn tác") }
    }
}
