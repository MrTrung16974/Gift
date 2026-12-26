package vn.personal.sochitieu.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.BankSourceEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.ChatSender
import vn.personal.sochitieu.domain.foldVietnamese

/** Gắn từng ngân hàng với app đã cài, thay vì đoán package name. */
@Composable
fun BankSourcePicker() {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val sources by observe { it.observeSources() }
    var picking by remember { mutableStateOf<Bank?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val mainBanks = Bank.entries.filter { it != Bank.OTHER }
        mainBanks.forEachIndexed { idx, bank ->
            val chosen = sources.filter { it.bank == bank }
            SettingRow(
                title = bank.label,
                detail = chosen.joinToString { it.appLabel }.ifEmpty { "Chưa liên kết app" },
                icon = AppIcons.Bank,
                iconTint = if (chosen.isNotEmpty()) palette.income else MaterialTheme.colorScheme.primary,
            ) {
                if (chosen.isEmpty()) {
                    FilledTonalButton({ picking = bank }, shape = RoundedCornerShape(12.dp)) { Text("Chọn app") }
                } else {
                    TextButton({ scope.launch { chosen.forEach { c.dao.deleteSource(it.packageName) } } }) {
                        Text("Bỏ chọn", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (idx < mainBanks.lastIndex || sources.any { it.bank == Bank.OTHER }) {
                HorizontalDivider(color = palette.subtleDivider)
            }
        }
        val others = sources.filter { it.bank == Bank.OTHER }
        others.forEachIndexed { idx, s ->
            SettingRow(
                title = s.appLabel,
                detail = "Ngân hàng hoặc ví khác",
                icon = AppIcons.Wallet,
                iconTint = palette.income,
            ) {
                TextButton({ scope.launch { c.dao.deleteSource(s.packageName) } }) {
                    Text("Bỏ chọn", color = MaterialTheme.colorScheme.error)
                }
            }
            if (idx < others.lastIndex) HorizontalDivider(color = palette.subtleDivider)
        }
        OutlinedButton(
            onClick = { picking = Bank.OTHER },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text("+ Thêm ngân hàng hoặc ví khác")
        }

        val zalo by c.settings.zaloBanks.collectAsStateWithLifecycle()
        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = palette.subtleDivider)
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(AppIcons.Bell, palette.transfer, size = 38.dp, iconSize = 18.dp)
            Column(Modifier.weight(1f)) {
                Text("Biến động số dư qua Zalo", style = MaterialTheme.typography.titleMedium)
                Hint("Chỉ đọc tin từ chính ngân hàng, bỏ qua mọi tin nhắn khác.")
            }
        }
        Spacer(Modifier.height(4.dp))
        Hint("Zalo cần bật thông báo có hiện nội dung tin nhắn.", Modifier.padding(bottom = 6.dp))
        mainBanks.forEachIndexed { idx, bank ->
            val enabled = bank in zalo
            SettingRow(
                title = "${bank.label} qua Zalo",
                detail = if (enabled) "Đang lắng nghe tin biến động từ ${bank.label}" else "Đang tắt",
                icon = AppIcons.Bank,
                iconTint = if (enabled) palette.income else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Switch(enabled, { c.settings.setZaloBank(bank, it) })
            }
            if (idx < mainBanks.lastIndex) HorizontalDivider(color = palette.subtleDivider)
        }
    }

    picking?.let { bank ->
        AppPicker(bank, taken = sources.map { it.packageName }.toSet(), onDismiss = { picking = null }) { app ->
            scope.launch { c.dao.upsert(BankSourceEntity(app.packageName, bank, app.label)) }
            picking = null
        }
    }
}

private data class InstalledApp(val packageName: String, val label: String)

@Composable
private fun AppPicker(bank: Bank, taken: Set<String>, onDismiss: () -> Unit, onPick: (InstalledApp) -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
                .filter { it.packageName != context.packageName && it.packageName != ChatSender.ZALO }
                .distinctBy { it.packageName }.sortedBy { it.label.foldVietnamese() }
        }
    }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        confirmButton = { TextButton(onDismiss) { Text("Đóng") } },
        title = { Text(if (bank == Bank.OTHER) "Chọn ứng dụng" else "Chọn app ${bank.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    query, { query = it },
                    Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = { Icon(AppIcons.Search, null, Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton({ query = "" }) { Icon(Icons.Default.Close, "Xóa tìm kiếm", Modifier.size(18.dp)) }
                        }
                    },
                    label = { Text("Tìm tên ứng dụng") },
                    colors = appTextFieldColors(),
                )
                val shown = apps.orEmpty().filter { it.packageName !in taken && query.foldVietnamese() in it.label.foldVietnamese() }
                if (apps == null) {
                    Hint("Đang tải danh sách ứng dụng…", Modifier.padding(vertical = 12.dp))
                } else if (shown.isEmpty()) {
                    Hint("Không tìm thấy ứng dụng nào phù hợp.", Modifier.padding(vertical = 12.dp))
                }
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown, key = { it.packageName }) { app ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(app) }
                                .padding(vertical = 10.dp),
                        ) {
                            Text(app.label, style = MaterialTheme.typography.bodyLarge)
                            Hint(app.packageName, maxLines = 1)
                        }
                        HorizontalDivider(color = LocalPalette.current.subtleDivider)
                    }
                }
            }
        },
    )
}
