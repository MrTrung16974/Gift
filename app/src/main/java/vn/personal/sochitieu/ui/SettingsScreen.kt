package vn.personal.sochitieu.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.BuildConfig
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.OwnAccountEntity
import vn.personal.sochitieu.domain.BackupException
import vn.personal.sochitieu.domain.SampleMasker
import vn.personal.sochitieu.work.Work
import java.time.LocalDate

private enum class Page(val title: String) {
    ROOT("Cài đặt"), SOURCES("Quyền và ngân hàng"), ACCOUNTS("Tài khoản của tôi"), RULES("Danh mục và từ khóa"), SAMPLES("Mẫu thông báo"), BACKUP("Sao lưu")
}

@Composable
fun SettingsScreen(modifier: Modifier) {
    var page by rememberSaveable { mutableStateOf(Page.ROOT) }
    BackHandler(page != Page.ROOT) { page = Page.ROOT }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (page != Page.ROOT) TextButton({ page = Page.ROOT }) { Text("‹ Cài đặt") }
        Text(page.title, style = MaterialTheme.typography.headlineSmall)
        when (page) {
            Page.ROOT -> Root { page = it }
            Page.SOURCES -> { RedactionHelp(); PermissionSteps(); SectionTitle("Ứng dụng ngân hàng"); BankSourcePicker() }
            Page.ACCOUNTS -> OwnAccounts()
            Page.RULES -> Rules()
            Page.SAMPLES -> Samples()
            Page.BACKUP -> BackupPage()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Root(open: (Page) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current as MainActivity
    val settings = rememberContainer().settings
    var pickTime by remember { mutableStateOf(false) }
    var settingPin by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(settings.hasPin) }
    var biometric by remember { mutableStateOf(settings.biometricEnabled) }
    var trust by remember { mutableStateOf(settings.trustGenericParser) }

    listOf(
        Page.SOURCES to "Quyền hệ thống và app ngân hàng được đọc",
        Page.ACCOUNTS to "Giúp nhận ra chuyển khoản giữa các tài khoản của bạn",
        Page.RULES to "Từ khóa để tự gắn nhãn khoản chi",
        Page.SAMPLES to "Xem thông báo đã lưu và chia sẻ bản đã che",
        Page.BACKUP to "Sao lưu và khôi phục file mã hóa",
    ).forEach { (p, detail) -> SettingRow(p.title, detail, onClick = { open(p) }) { Text("›") } }

    SectionTitle("Báo cáo")
    SettingRow("Giờ báo cáo hàng ngày", "Có thể trễ vài phút khi máy đang ngủ", onClick = { pickTime = true }) {
        Text("%02d:%02d".format(settings.reportHour, settings.reportMinute))
    }
    SettingRow("Tính ngay giao dịch chưa xác nhận", "Tin kết quả của bộ đọc chung mà không cần bạn xem lại. Chỉ áp dụng cho giao dịch mới.") {
        Switch(trust, { trust = it; settings.trustGenericParser = it })
    }

    SectionTitle("Khóa ứng dụng")
    SettingRow("Khóa bằng mã PIN", "Chặn người khác mở giao diện. Quên PIN thì phải cài lại app và khôi phục từ bản sao lưu.") {
        Switch(hasPin, { on ->
            if (on) settingPin = true else { settings.setPin(null); hasPin = false; biometric = false; activity.updateSecureFlag() }
        })
    }
    if (hasPin && canUseBiometric(activity)) {
        SettingRow("Mở khóa bằng vân tay") { Switch(biometric, { biometric = it; settings.biometricEnabled = it }) }
    }
    if (BuildConfig.DEBUG) {
        SectionTitle("Debug")
        TextButton({ Work.runReportNow(context) }) { Text("Chạy báo cáo ngay") }
    }

    if (pickTime) {
        val state = rememberTimePickerState(settings.reportHour, settings.reportMinute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton({
                    settings.reportHour = state.hour; settings.reportMinute = state.minute
                    Work.scheduleReport(context, settings, ExistingWorkPolicy.REPLACE)
                    pickTime = false
                }) { Text("Lưu") }
            },
            dismissButton = { TextButton({ pickTime = false }) { Text("Hủy") } },
            text = { TimePicker(state) },
        )
    }
    if (settingPin) {
        SecretDialog("Đặt mã PIN", "Từ 4 chữ số.", min = 4, digits = true, repeat = true, onClose = { settingPin = false }) {
            AppLock.locked = false; settings.setPin(it); hasPin = true; settingPin = false; activity.updateSecureFlag()
        }
    }
}

@Composable
private fun SecretDialog(title: String, hint: String, min: Int, digits: Boolean, repeat: Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val options = KeyboardOptions(keyboardType = if (digits) KeyboardType.NumberPassword else KeyboardType.Password)
    val mismatch = repeat && second.isNotEmpty() && first != second
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        confirmButton = { TextButton({ onDone(first) }, enabled = first.length >= min && (!repeat || first == second)) { Text("Tiếp tục") } },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint(hint)
                OutlinedTextField(
                    first, { first = if (digits) digitsOnly(it) else it }, label = { Text(if (digits) "Mã PIN" else "Mật khẩu") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = options,
                )
                if (repeat) OutlinedTextField(
                    second, { second = if (digits) digitsOnly(it) else it }, label = { Text("Nhập lại") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = options,
                    isError = mismatch, supportingText = { if (mismatch) Text("Hai lần nhập không giống nhau") },
                )
            }
        },
    )
}

@Composable
private fun AddField(label: String, onAdd: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    Column(Modifier.padding(top = 12.dp)) {
        OutlinedTextField(value, { value = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) })
        TextButton({ onAdd(value.trim()); value = "" }, enabled = value.trim().length >= 2) { Text("Thêm") }
    }
}

@Composable
private fun OwnAccounts() {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val accounts by observe { it.observeOwnAccounts() }
    Hint(
        "Nhập số tài khoản hoặc tên của bạn. Khi khoản trừ tiền có nhắc đến chúng, cảnh báo hạn mức được hoãn 60 giây để chờ thông báo cộng tiền.",
        Modifier.padding(top = 8.dp),
    )
    AddField("Số tài khoản hoặc họ tên") { v -> scope.launch { c.dao.insert(OwnAccountEntity(value = v)) } }
    accounts.forEach { a -> SettingRow(a.value) { TextButton({ scope.launch { c.dao.delete(a) } }) { Text("Xóa") } } }
}

@Composable
private fun Rules() {
    val c = rememberContainer()
    val scope = rememberCoroutineScope()
    val categories by observe { it.observeCategories() }
    val rules by observe { it.observeRules() }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    val category = categories.find { it.id == selected } ?: categories.firstOrNull()

    Hint("Nội dung giao dịch có từ khóa nào thì được gắn danh mục đó. Không phân biệt dấu và hoa thường; chỉ áp dụng cho giao dịch mới.", Modifier.padding(vertical = 8.dp))
    if (category != null) {
        Choices(categories, category, { it.name }) { selected = it.id }
        if (category.isBill) Hint("Khoản thuộc danh mục này hiện ở mục hóa đơn trong báo cáo.")
        AddField("Từ khóa cho ${category.name}") { v -> scope.launch { c.dao.insert(CategoryRuleEntity(keyword = v, categoryId = category.id)) } }
        rules.filter { it.categoryId == category.id }.forEach { r ->
            SettingRow(r.keyword) { TextButton({ scope.launch { c.dao.delete(r) } }) { Text("Xóa") } }
        }
    }
    SectionTitle("Danh mục mới")
    AddField("Tên danh mục") { v -> scope.launch { selected = c.dao.insert(CategoryEntity(name = v)) } }
}

@Composable
private fun Samples() {
    val c = rememberContainer()
    val context = LocalContext.current
    val raws by observe { it.observeRaw() }
    var draft by rememberSaveable { mutableStateOf<String?>(null) }

    Hint("Thông báo từ app ngân hàng đã chọn, tự xóa sau 14 ngày. Bản đã che dùng để viết bộ đọc chính xác cho từng ngân hàng.", Modifier.padding(vertical = 8.dp))
    val current = draft
    if (current != null) {
        Text("Hãy đọc kỹ trước khi chia sẻ. Việc che tự động có thể bỏ sót tên người khác hoặc thông tin trong nội dung.")
        OutlinedTextField(current, { draft = it }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, current), "Chia sẻ mẫu đã che"))
            }) { Text("Chia sẻ") }
            TextButton({ draft = null }) { Text("Hủy") }
        }
        return
    }
    if (raws.isEmpty()) { Hint("Chưa có thông báo nào."); return }
    Button({
        c.scope.launch {
            val masker = SampleMasker(c.dao.ownAccounts().map { it.value })
            val text = raws.distinctBy { it.title to it.text }.take(60).joinToString("\n\n") { r ->
                "### ${r.bank.name} | ${r.packageName} | ${if (r.parsed) "đọc được" else "chưa đọc được"}\nTITLE: ${masker.mask(r.title)}\nTEXT: ${masker.mask(r.text)}"
            }
            withContext(Dispatchers.Main) { draft = text }
        }
    }) { Text("Tạo bản đã che") }
    raws.take(100).forEach { r ->
        Column(Modifier.padding(vertical = 10.dp)) {
            Hint("${r.bank.label} · ${dateTimeText(r.postedAt)} · ${if (r.parsed) "đọc được" else "chưa đọc được"}")
            if (r.title.isNotBlank()) Text(r.title, style = MaterialTheme.typography.titleSmall)
            Text(r.text)
        }
    }
}

@Composable
private fun BackupPage() {
    val c = rememberContainer()
    val context = LocalContext.current
    var password by remember { mutableStateOf<String?>(null) }
    var askExport by remember { mutableStateOf(false) }
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun run(done: String, block: suspend () -> Unit) {
        busy = true
        c.scope.launch {
            val message = try { block(); done } catch (e: BackupException) { e.message!! } catch (_: Exception) { "Không thực hiện được. Dữ liệu hiện tại không bị thay đổi." }
            withContext(Dispatchers.Main) { busy = false; context.toast(message) }
        }
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val secret = password
        password = null
        if (uri != null && secret != null) run("Đã sao lưu.") { c.backup.export(uri, secret.toCharArray()) }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFrom = it }
    LaunchedEffect(password) {
        if (password != null) { AppLock.awaitingResult = true; create.launch("so-chi-tieu-${LocalDate.now()}.sctbackup") }
    }

    Hint("File gồm giao dịch, hạn mức, khoản hàng tháng, danh mục và ảnh hóa đơn, được mã hóa bằng mật khẩu bạn đặt. Quên mật khẩu thì không thể khôi phục.", Modifier.padding(vertical = 8.dp))
    Button({ askExport = true }, enabled = !busy) { Text("Tạo bản sao lưu") }
    TextButton({ AppLock.awaitingResult = true; pick.launch(arrayOf("*/*")) }, enabled = !busy) { Text("Khôi phục từ file") }
    if (busy) Hint("Đang xử lý…")

    if (askExport) SecretDialog("Mật khẩu sao lưu", "Từ 8 ký tự.", min = 8, digits = false, repeat = true, onClose = { askExport = false }) {
        askExport = false; password = it
    }
    restoreFrom?.let { uri ->
        SecretDialog("Khôi phục dữ liệu", "Toàn bộ dữ liệu hiện có trong app sẽ bị thay thế bằng bản sao lưu.", min = 1, digits = false, repeat = false, onClose = { restoreFrom = null }) {
            restoreFrom = null
            run("Đã khôi phục dữ liệu.") { c.backup.restore(uri, it.toCharArray()); c.alerts.evaluate() }
        }
    }
}
