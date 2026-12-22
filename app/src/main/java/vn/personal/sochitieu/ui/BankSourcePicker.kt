package vn.personal.sochitieu.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.BankSourceEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.foldVietnamese

/** Gắn từng ngân hàng với app đã cài, thay vì đoán package name. */
@Composable
fun BankSourcePicker() {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val sources by observe { it.observeSources() }
    var picking by remember { mutableStateOf<Bank?>(null) }

    Column {
        Bank.entries.filter { it != Bank.OTHER }.forEach { bank ->
            val chosen = sources.filter { it.bank == bank }
            SettingRow(bank.label, chosen.joinToString { it.appLabel }.ifEmpty { "Chưa chọn" }) {
                if (chosen.isEmpty()) OutlinedButton({ picking = bank }) { Text("Chọn app") }
                else TextButton({ scope.launch { chosen.forEach { c.dao.deleteSource(it.packageName) } } }) { Text("Bỏ chọn") }
            }
        }
        sources.filter { it.bank == Bank.OTHER }.forEach { s ->
            SettingRow(s.appLabel, "Ngân hàng hoặc ví khác") {
                TextButton({ scope.launch { c.dao.deleteSource(s.packageName) } }) { Text("Bỏ chọn") }
            }
        }
        TextButton({ picking = Bank.OTHER }) { Text("Thêm ngân hàng hoặc ví khác") }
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
                .filter { it.packageName != context.packageName }
                .distinctBy { it.packageName }.sortedBy { it.label.foldVietnamese() }
        }
    }
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text("Đóng") } },
        title = { Text(if (bank == Bank.OTHER) "Chọn app" else "App của ${bank.label}") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Tìm app") })
                val shown = apps.orEmpty().filter { it.packageName !in taken && query.foldVietnamese() in it.label.foldVietnamese() }
                if (apps != null && shown.isEmpty()) Hint("Không tìm thấy app nào.", Modifier.padding(top = 16.dp))
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown, key = { it.packageName }) { app ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(app) }.padding(vertical = 10.dp)) {
                            Text(app.label)
                            Hint(app.packageName)
                        }
                    }
                }
            }
        },
    )
}
