package vn.personal.sochitieu.ui

import android.content.Intent
import android.appwidget.AppWidgetManager
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.work.ExistingWorkPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.BuildConfig
import vn.personal.sochitieu.data.AccentTheme
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.OwnAccountEntity
import vn.personal.sochitieu.data.ThemeMode
import vn.personal.sochitieu.domain.BackupException
import vn.personal.sochitieu.domain.BackupSchedule
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.SampleMasker
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.foldVietnamese
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.service.BankNotificationListener
import vn.personal.sochitieu.work.Work
import java.time.LocalDate
import java.time.ZoneId

private enum class Page(val title: String) {
    ROOT("Cài đặt"),
    SOURCES("Quyền và ngân hàng"),
    ACCOUNTS("Tài khoản của tôi"),
    RULES("Danh mục và từ khóa"),
    SAMPLES("Mẫu thông báo"),
    BALANCE("Đối chiếu số dư"),
    BACKUP("Sao lưu & khôi phục"),
}

@Composable
fun SettingsScreen(modifier: Modifier) {
    var page by rememberSaveable { mutableStateOf(Page.ROOT) }
    BackHandler(page != Page.ROOT) { page = Page.ROOT }

    AnimatedContent(targetState = page, modifier = modifier.fillMaxSize(), label = "settings_page") { current ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (current != Page.ROOT) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(onClickLabel = "Quay lại") { page = Page.ROOT },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Quay lại", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
                    }
                    Text(current.title, style = MaterialTheme.typography.headlineSmall)
                }
            } else {
                Column {
                    Text(current.title, style = MaterialTheme.typography.headlineSmall)
                    Hint("Tùy chỉnh trải nghiệm và bảo mật cho riêng bạn")
                }
            }

            when (current) {
                Page.ROOT -> Root { page = it }
                Page.SOURCES -> {
                    RedactionHelp()
                    PermissionSteps()
                    SectionTitle("Ứng dụng ngân hàng", Modifier.padding(top = 8.dp))
                    GlassCard { BankSourcePicker() }
                }
                Page.ACCOUNTS -> OwnAccounts()
                Page.RULES -> Rules()
                Page.SAMPLES -> Samples()
                Page.BALANCE -> BalancePage()
                Page.BACKUP -> BackupPage()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun Root(open: (Page) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current as? MainActivity
    val settings = rememberContainer().settings
    val palette = LocalPalette.current

    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val accentTheme by settings.accentTheme.collectAsStateWithLifecycle()
    val displayName by settings.displayName.collectAsStateWithLifecycle()
    val hideAmounts by settings.hideAmounts.collectAsStateWithLifecycle()
    val reportTime by settings.reportTime.collectAsStateWithLifecycle()
    val listenerConnected by BankNotificationListener.connected.collectAsStateWithLifecycle()
    val sources by observe { it.observeSources() }
    val ownAccounts by observe { it.observeOwnAccounts() }
    val categories by observe { it.observeCategories() }
    val balanceChecks by observe { it.observeBalanceChecks() }
    val zaloBanks by settings.zaloBanks.collectAsStateWithLifecycle()

    val cycle by settings.monthCycle.collectAsStateWithLifecycle()
    var editingStart by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    var editingName by remember { mutableStateOf(false) }
    var settingPin by remember { mutableStateOf(false) }
    var changingPin by remember { mutableStateOf(false) }
    var hasPin by remember { mutableStateOf(settings.hasPin) }
    var biometric by remember { mutableStateOf(settings.biometricEnabled) }
    var trust by remember { mutableStateOf(settings.trustGenericParser) }

    val canPinWidget = remember { AppWidgetManager.getInstance(context)?.isRequestPinAppWidgetSupported == true }
    val autoBackup by rememberContainer().autoBackup.state.collectAsStateWithLifecycle()

    val totalSources = sources.size + zaloBanks.size

    // 0. Dải trạng thái nhanh (Kết nối thông báo, Nguồn ngân hàng, Khóa PIN)
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StatusPill(
            text = if (listenerConnected) "● Đang đọc thông báo" else "● Chưa bật đọc NH",
            color = if (listenerConnected) palette.income else palette.warning,
            background = if (listenerConnected) palette.incomeContainer else palette.warningContainer,
            onClick = { open(Page.SOURCES) },
        )
        StatusPill(
            text = "$totalSources nguồn NH",
            color = MaterialTheme.colorScheme.primary,
            onClick = { open(Page.SOURCES) },
        )
        StatusPill(
            text = if (hasPin) "● Đã khóa PIN" else "Chưa đặt PIN",
            color = if (hasPin) palette.income else MaterialTheme.colorScheme.onSurfaceVariant,
            background = if (hasPin) palette.incomeContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            onClick = { if (!hasPin) settingPin = true else changingPin = true },
        )
    }

    // 1. Thẻ Cá nhân hóa (Giao diện, Tông màu, Tên gọi, Quyền riêng tư)
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconSquircle(AppIcons.Palette, MaterialTheme.colorScheme.primary, size = 38.dp, iconSize = 19.dp)
                Column {
                    Text("Cá nhân hóa giao diện", style = MaterialTheme.typography.titleMedium)
                    Hint("Tối ưu thẩm mỹ theo gu cá nhân của bạn")
                }
            }

            // Chọn chế độ Sáng / Tối / Hệ thống
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ThemeMode.entries.forEach { m ->
                    val active = themeMode == m
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) palette.cardSurface else Color.Transparent)
                            .clickable { settings.setThemeMode(m) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            m.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }

            // Chọn 5 tông màu lung linh, dàn đều cân đối toàn chiều ngang
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tông màu chủ đạo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AccentTheme.entries.forEach { accent ->
                        val (start, end) = accent.previewColors()
                        val selected = accentTheme == accent
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { settings.setAccentTheme(accent) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(start, end)))
                                    .then(
                                        if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onBackground, CircleShape)
                                        else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text(
                                accent.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = palette.subtleDivider)

            SettingRow(
                title = "Tên lời chào cá nhân",
                detail = displayName.ifBlank { "Chưa đặt · Chạm để thêm tên" },
                icon = AppIcons.UserCard,
                onClick = { editingName = true },
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            HorizontalDivider(color = palette.subtleDivider)

            SettingRow(
                title = "Ẩn số tiền (Chế độ riêng tư)",
                detail = "Thay mọi số tiền thành •••••• đ khi dùng ở nơi đông người",
                icon = if (hideAmounts) AppIcons.EyeOff else AppIcons.Eye,
            ) {
                Switch(hideAmounts, { settings.setHideAmounts(it) })
            }

            if (canPinWidget) {
                HorizontalDivider(color = palette.subtleDivider)
                SettingRow(
                    title = "Ô ngoài màn hình chính",
                    detail = "Xem hôm nay còn tiêu được bao nhiêu và ghi nhanh, không cần mở app",
                    icon = AppIcons.Wallet,
                    onClick = { AppWidgetManager.getInstance(context).requestPinAppWidget(TodayWidget.component(context), null, null) },
                ) {
                    StatusPill("Thêm", MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    // 2. Ngân hàng & Tự động hóa
    SectionTitle("Ngân hàng & Tự động hóa", Modifier.padding(top = 6.dp, bottom = 0.dp))
    GlassCard {
        val trackedBanks = balanceChecks.map { it.bank }.distinct().size
        val navItems = listOf(
            Triple(Page.SOURCES, "Quyền hệ thống và app ngân hàng được đọc" to (if (totalSources > 0) "$totalSources" else null), AppIcons.Bank),
            Triple(Page.ACCOUNTS, "Nhận diện chuyển khoản giữa các tài khoản của bạn" to (if (ownAccounts.isNotEmpty()) "${ownAccounts.size}" else null), AppIcons.SwapHorizontal),
            Triple(Page.BALANCE, "Tìm khoản bị sót khi ngân hàng không gửi thông báo" to (if (trackedBanks > 0) "$trackedBanks NH" else null), AppIcons.Scale),
            Triple(Page.RULES, "Quản lý danh mục và từ khóa tự gắn nhãn" to "${categories.size} mục", AppIcons.Tag),
            Triple(Page.SAMPLES, "Xem thông báo đã lưu và tạo bản đã che" to null, AppIcons.DocumentText),
        )
        navItems.forEachIndexed { idx, (p, info, icon) ->
            val (detail, badge) = info
            SettingRow(p.title, detail, icon = icon, onClick = { open(p) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (badge != null) {
                        StatusPill(badge, MaterialTheme.colorScheme.onSurfaceVariant, background = MaterialTheme.colorScheme.surfaceContainerHigh)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (idx < navItems.lastIndex) HorizontalDivider(color = palette.subtleDivider)
        }
    }

    // 3. Báo cáo & Bộ đọc
    SectionTitle("Báo cáo & Tự động tính", Modifier.padding(top = 6.dp, bottom = 0.dp))
    GlassCard {
        SettingRow(
            title = "Ngày bắt đầu tháng",
            detail = if (cycle.exceptions.isEmpty()) "Đặt theo ngày nhận lương; tháng nào lệch thì chỉnh riêng"
            else "Đặt theo ngày nhận lương · ${cycle.exceptions.size} tháng chỉnh riêng",
            icon = AppIcons.CalendarCheck,
            onClick = { editingStart = true },
        ) {
            StatusPill("Ngày ${cycle.startDay}", MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider(color = palette.subtleDivider)
        SettingRow(
            title = "Giờ báo cáo hàng ngày",
            detail = if (reportTime.first < 12) "Buổi sáng: tổng kết ngày hôm trước" else "Tổng kết thu chi trong ngày và khoản sắp đến hạn",
            icon = AppIcons.Bell,
            onClick = { pickTime = true },
        ) {
            StatusPill("%02d:%02d".format(reportTime.first, reportTime.second), MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider(color = palette.subtleDivider)
        SettingRow(
            title = "Tính ngay giao dịch chưa xác nhận",
            detail = "Tin bộ đọc chung mà không cần chờ xác nhận (áp dụng cho giao dịch mới)",
            icon = AppIcons.Sparkles,
        ) {
            Switch(trust, { trust = it; settings.trustGenericParser = it })
        }
    }

    // 4. Bảo mật & Dữ liệu
    SectionTitle("Bảo mật & Sao lưu", Modifier.padding(top = 6.dp, bottom = 0.dp))
    GlassCard {
        SettingRow(
            title = "Khóa ứng dụng bằng mã PIN",
            detail = "Hỏi mã khi mở app & ẩn nội dung ở đa nhiệm. Quên PIN cần cài lại và khôi phục từ bản sao lưu.",
            icon = AppIcons.ShieldLock,
        ) {
            Switch(hasPin, { on ->
                if (on) {
                    settingPin = true
                } else {
                    settings.setPin(null)
                    hasPin = false
                    biometric = false
                    activity?.updateRecentsPrivacy()
                }
            })
        }
        if (hasPin) {
            HorizontalDivider(color = palette.subtleDivider)
            SettingRow(
                title = "Đổi mã PIN",
                detail = "Cập nhật mã PIN mới để mở khóa ứng dụng",
                icon = AppIcons.EditPen,
                onClick = { changingPin = true },
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (hasPin && activity != null && canUseBiometric(activity)) {
            HorizontalDivider(color = palette.subtleDivider)
            SettingRow(
                title = "Mở khóa bằng vân tay / sinh trắc",
                icon = AppIcons.Fingerprint,
            ) {
                Switch(biometric, { biometric = it; settings.biometricEnabled = it })
            }
        }
        HorizontalDivider(color = palette.subtleDivider)
        SettingRow(
            title = Page.BACKUP.title,
            detail = when {
                autoBackup.folder == null -> "Chưa bật tự sao lưu · mất máy là mất sổ"
                autoBackup.error != null -> "Lần tự sao lưu gần nhất bị lỗi · chạm để sửa"
                autoBackup.lastAt > 0 -> "Tự sao lưu mỗi tuần · gần nhất ${backupDay(autoBackup.lastAt)}"
                else -> "Tự sao lưu mỗi tuần · đang bật"
            },
            icon = AppIcons.BackupCloud,
            iconTint = when {
                autoBackup.error != null -> palette.critical
                autoBackup.folder != null -> palette.income
                else -> MaterialTheme.colorScheme.primary
            },
            onClick = { open(Page.BACKUP) },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    autoBackup.error != null -> StatusPill("Lỗi", palette.critical, background = palette.criticalContainer)
                    autoBackup.folder != null -> StatusPill("Tự động", palette.income, background = palette.incomeContainer, icon = AppIcons.Check)
                    else -> StatusPill("Tắt", MaterialTheme.colorScheme.onSurfaceVariant, background = MaterialTheme.colorScheme.surfaceContainerHigh)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (BuildConfig.DEBUG) {
        GlassCard {
            SettingRow("Chạy báo cáo ngay (Debug)", "Gửi ngay thông báo báo cáo ngày hôm nay", icon = AppIcons.Bell) {
                FilledTonalButton({ Work.runReportNow(context) }, shape = RoundedCornerShape(12.dp)) { Text("Chạy") }
            }
        }
    }

    // Chân trang khẳng định quyền riêng tư offline
    Text(
        "Sổ Chi Tiêu v${BuildConfig.VERSION_NAME} · 100% Offline · Mã hóa SQLCipher",
        Modifier.fillMaxWidth().padding(top = 8.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    if (editingName) {
        var draft by remember { mutableStateOf(displayName) }
        AlertDialog(
            onDismissRequest = { editingName = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Tên lời chào cá nhân") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    label = { Text("Tên của bạn") },
                    placeholder = { Text("Để trống để dùng lời chào mặc định") },
                )
            },
            confirmButton = {
                Button({ settings.setDisplayName(draft); editingName = false }, shape = RoundedCornerShape(12.dp)) { Text("Lưu") }
            },
            dismissButton = { TextButton({ editingName = false }) { Text("Hủy") } },
        )
    }

    if (editingStart) MonthStartDialog(cycle.nearestStart(LocalDate.now())) { editingStart = false }

    if (pickTime) {
        val state = rememberTimePickerState(reportTime.first, reportTime.second, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            shape = RoundedCornerShape(24.dp),
            confirmButton = {
                Button(
                    onClick = {
                        settings.reportHour = state.hour
                        settings.reportMinute = state.minute
                        Work.scheduleReport(context, settings, ExistingWorkPolicy.REPLACE)
                        pickTime = false
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton({ pickTime = false }) { Text("Hủy") } },
            text = { TimePicker(state) },
        )
    }

    if (settingPin) {
        SecretDialog("Đặt mã PIN", "Nhập từ 4 đến 8 chữ số.", min = 4, digits = true, repeat = true, onClose = { settingPin = false }) {
            AppLock.locked = false
            settings.setPin(it)
            hasPin = true
            biometric = settings.biometricEnabled
            settingPin = false
            activity?.updateRecentsPrivacy()
            context.toast("Đã bật khóa ứng dụng.")
        }
    }

    if (changingPin) {
        SecretDialog("Đổi mã PIN mới", "Nhập mã PIN mới từ 4 đến 8 chữ số.", min = 4, digits = true, repeat = true, onClose = { changingPin = false }) {
            AppLock.locked = false
            settings.setPin(it)
            changingPin = false
            context.toast("Đã cập nhật mã PIN mới.")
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
        shape = RoundedCornerShape(24.dp),
        title = { Text(title) },
        confirmButton = {
            Button(
                onClick = { onDone(first) },
                enabled = first.length >= min && (!repeat || first == second),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Tiếp tục") }
        },
        dismissButton = { TextButton(onClose) { Text("Hủy") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Hint(hint)
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = if (digits) digitsOnly(it).take(8) else it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    label = { Text(if (digits) "Mã PIN" else "Mật khẩu") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = options,
                )
                if (repeat) {
                    OutlinedTextField(
                        value = second,
                        onValueChange = { second = if (digits) digitsOnly(it).take(8) else it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        label = { Text("Nhập lại") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = options,
                        isError = mismatch,
                        supportingText = { if (mismatch) Text("Hai lần nhập không giống nhau") },
                    )
                }
            }
        },
    )
}

@Composable
private fun AddField(label: String, buttonText: String = "Thêm", onAdd: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            modifier = Modifier.weight(1f),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            label = { Text(label) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = LocalPalette.current.cardBorder,
            ),
        )
        FilledTonalButton(
            onClick = { onAdd(value.trim()); value = "" },
            enabled = value.trim().length >= 2,
            shape = RoundedCornerShape(14.dp),
        ) { Text(buttonText) }
    }
}

@Composable
private fun OwnAccounts() {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val accounts by observe { it.observeOwnAccounts() }
    // Số tài khoản đang chờ chọn ngân hàng.
    var choosing by remember { mutableStateOf<OwnAccountEntity?>(null) }
    var deleting by remember { mutableStateOf<OwnAccountEntity?>(null) }

    fun save(account: OwnAccountEntity) = scope.launch {
        val found = c.ledger.saveOwnAccount(account)
        if (found > 0) context.toast("Đã nhận ra $found giao dịch cũ là chuyển nội bộ.")
    }

    GlassCard {
        Hint(
            "Thêm số tài khoản của bạn ở mọi ngân hàng. Khi một thông báo có số tài khoản của bạn ở ngân hàng khác, app tự ghi là " +
                "chuyển nội bộ, kể cả khi ngân hàng kia không gửi thông báo.",
        )
        Spacer(Modifier.height(6.dp))
        Hint("Họ tên thì chưa đủ chắc chắn, nên chỉ dùng để hoãn cảnh báo hạn mức 60 giây.")
        Spacer(Modifier.height(10.dp))
        AddField("Số tài khoản hoặc họ tên") { v ->
            val digits = TransferMatcher.accountDigits(v)
            if (digits != null) choosing = OwnAccountEntity(value = digits) else save(OwnAccountEntity(value = v))
        }
    }

    if (accounts.isEmpty()) {
        EmptyStateCard(
            icon = AppIcons.SwapHorizontal,
            title = "Chưa thêm tài khoản của bạn",
            subtitle = "Thêm số tài khoản Techcombank, MB, Timo… để app tự nhận ra tiền bạn chuyển cho chính mình.",
        )
    } else {
        GlassCard {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Danh sách đã lưu", style = MaterialTheme.typography.titleSmall)
                StatusPill("${accounts.size} mục", MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider(color = palette.subtleDivider)
            accounts.forEachIndexed { idx, a ->
                val isNumber = TransferMatcher.accountDigits(a.value) != null
                SettingRow(
                    a.value,
                    detail = when {
                        !isNumber -> "Họ tên"
                        a.bank == null -> "Chạm để gắn ngân hàng"
                        else -> a.bank.label
                    },
                    icon = if (isNumber) AppIcons.Bank else AppIcons.UserCard,
                    iconTint = if (isNumber && a.bank == null) palette.warning else MaterialTheme.colorScheme.primary,
                    onClick = if (isNumber) ({ choosing = a }) else null,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isNumber && a.bank == null) {
                            StatusPill("Chọn NH", palette.warning, background = palette.warningContainer)
                        }
                        IconButton({ deleting = a }) {
                            Icon(AppIcons.Trash, "Xóa", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (idx < accounts.lastIndex) HorizontalDivider(color = palette.subtleDivider)
            }
        }
    }

    deleting?.let { a ->
        ConfirmDeleteDialog(
            title = "Xóa tài khoản ${a.value}?",
            message = "Các giao dịch chuyển nội bộ mới sau này sẽ không còn tự nhận diện theo tài khoản này.",
            onDismiss = { deleting = null },
            onConfirm = {
                deleting = null
                scope.launch { c.dao.delete(a) }
            },
        )
    }

    choosing?.let { a ->
        AlertDialog(
            onDismissRequest = { choosing = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("${a.value} thuộc ngân hàng nào?") },
            text = {
                Column {
                    Bank.entries.forEachIndexed { idx, b ->
                        val selected = a.bank == b
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { choosing = null; save(a.copy(bank = b)) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconSquircle(
                                icon = if (b == Bank.OTHER) AppIcons.Wallet else AppIcons.Bank,
                                tint = if (selected) palette.income else MaterialTheme.colorScheme.primary,
                                size = 34.dp,
                                iconSize = 16.dp,
                            )
                            Text(
                                if (b == Bank.OTHER) "Ngân hàng khác" else b.label,
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (selected) {
                                Icon(Icons.Default.Check, null, tint = palette.income, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (idx < Bank.entries.lastIndex) HorizontalDivider(color = palette.subtleDivider)
                    }
                }
            },
            confirmButton = { TextButton({ choosing = null }) { Text("Đóng") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Rules() {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val categories by observe { it.observeCategories() }
    val rules by observe { it.observeRules() }
    var selected by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingCat by remember { mutableStateOf<CategoryEntity?>(null) }
    var deletingCat by remember { mutableStateOf<CategoryEntity?>(null) }

    val category = categories.find { it.id == selected } ?: categories.firstOrNull()
    val ruleCountByCat = remember(rules) { rules.groupingBy { it.categoryId }.eachCount() }

    GlassCard {
        Hint("Nội dung giao dịch chứa từ khóa nào sẽ tự động được gắn danh mục đó (không phân biệt dấu và hoa thường). Những lần bạn tự chọn mục được ưu tiên hơn: cùng người nhận hoặc nội dung, chọn giống nhau từ 2 lần là app tự xếp.")
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = {
                scope.launch {
                    val updated = c.ledger.recategorizeUncategorized()
                    context.toast(if (updated > 0) "Đã tự phân loại thêm $updated giao dịch." else "Không có giao dịch chưa phân loại nào app đoán được.")
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text("Tự phân loại giao dịch cũ còn trống mục")
        }
    }

    if (category != null) {
        // Chọn danh mục dạng lưới FlowRow thấy ngay tất cả danh mục và số từ khóa
        GlassCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Danh mục hiện có", style = MaterialTheme.typography.titleSmall)
                StatusPill("${categories.size} mục", MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                categories.forEach { cat ->
                    val cnt = ruleCountByCat[cat.id] ?: 0
                    StyledFilterChip(
                        selected = cat.id == category.id,
                        label = if (cnt > 0) "${cat.name} ($cnt)" else cat.name,
                        onClick = { selected = cat.id },
                    )
                }
            }
        }

        GlassCard {
            val visual = categoryVisual(category.name, palette, category.isBill)
            val catRules = remember(rules, category.id) { rules.filter { it.categoryId == category.id } }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSquircle(visual.icon, visual.color, size = 40.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text(category.name, style = MaterialTheme.typography.titleMedium)
                    Hint(if (category.isBill) "Hiện trong mục Hóa đơn · ${catRules.size} từ khóa" else "Danh mục chi tiêu · ${catRules.size} từ khóa")
                }
                IconButton({ editingCat = category }) { Icon(AppIcons.EditPen, "Sửa danh mục", Modifier.size(18.dp)) }
                if (categories.size > 1) {
                    IconButton({ deletingCat = category }) {
                        Icon(AppIcons.Trash, "Xóa danh mục", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            AddField("Thêm từ khóa cho ${category.name}") { v ->
                val folded = v.foldVietnamese()
                if (catRules.any { it.keyword.foldVietnamese() == folded }) {
                    context.toast("Từ khóa \"$v\" đã có trong ${category.name}.")
                } else {
                    scope.launch { c.dao.insert(CategoryRuleEntity(keyword = v, categoryId = category.id)) }
                }
            }

            if (catRules.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    catRules.forEach { r ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = visual.color.copy(alpha = if (palette.isDark) 0.18f else 0.1f),
                            border = BorderStroke(1.dp, visual.color.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                Modifier.padding(start = 11.dp, top = 6.dp, bottom = 6.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    r.keyword,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                        .clickable(onClickLabel = "Xóa từ khóa ${r.keyword}") {
                                            scope.launch { c.dao.delete(r) }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Xóa từ khóa",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Hint("Chưa có từ khóa nào cho danh mục này.", Modifier.padding(top = 10.dp))
            }
        }
    }

    GlassCard {
        Text("Tạo danh mục mới", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        AddField("Tên danh mục mới") { v ->
            val folded = v.foldVietnamese()
            val dup = categories.find { it.name.foldVietnamese() == folded }
            if (dup != null) {
                selected = dup.id
                context.toast("Danh mục \"${dup.name}\" đã tồn tại.")
            } else {
                scope.launch { selected = c.dao.insert(CategoryEntity(name = v)) }
            }
        }
    }

    editingCat?.let { cat ->
        var name by remember(cat) { mutableStateOf(cat.name) }
        var isBill by remember(cat) { mutableStateOf(cat.isBill) }
        AlertDialog(
            onDismissRequest = { editingCat = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Sửa danh mục") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        label = { Text("Tên danh mục") },
                    )
                    SettingRow("Đánh dấu là nhóm Hóa đơn", "Liệt kê vào mục hóa đơn trong báo cáo ngày") {
                        Switch(isBill, { isBill = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        editingCat = null
                        scope.launch { c.ledger.updateCategory(cat.copy(name = name, isBill = isBill)) }
                    },
                    enabled = name.trim().length >= 2,
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Lưu") }
            },
            dismissButton = { TextButton({ editingCat = null }) { Text("Hủy") } },
        )
    }

    deletingCat?.let { cat ->
        ConfirmDeleteDialog(
            title = "Xóa danh mục ${cat.name}?",
            message = "Các từ khóa và hạn mức gắn với danh mục này sẽ bị xóa; các giao dịch đã ghi vẫn giữ nguyên và chuyển về Chưa phân loại.",
            onDismiss = { deletingCat = null },
            onConfirm = {
                deletingCat = null
                scope.launch {
                    c.ledger.deleteCategory(cat.id)
                    if (selected == cat.id) selected = null
                }
            },
        )
    }
}

@Composable
private fun Samples() {
    val c = rememberContainer()
    val context = LocalContext.current
    val palette = LocalPalette.current
    val raws by observe { it.observeRaw() }
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyUnparsed by rememberSaveable { mutableStateOf(false) }
    val unparsedCount = remember(raws) { raws.count { !it.parsed } }
    val shownRaws = remember(raws, onlyUnparsed) { if (onlyUnparsed) raws.filter { !it.parsed } else raws }

    GlassCard {
        Hint("Thông báo từ app ngân hàng đã chọn được giữ tạm 14 ngày để hỗ trợ viết bộ đọc chính xác hơn cho từng ngân hàng.")
    }

    val current = draft
    if (current != null) {
        GlassCard {
            Text(
                "Hãy đọc kỹ trước khi chia sẻ. Việc che tự động có thể bỏ sót tên người khác hoặc thông tin riêng tư trong nội dung.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.warning,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = current,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        context.startActivity(
                            Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, current), "Chia sẻ mẫu đã che"),
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Chia sẻ") }
                TextButton({ draft = null }) { Text("Hủy") }
            }
        }
        return
    }

    if (raws.isEmpty()) {
        EmptyStateCard(
            icon = AppIcons.DocumentText,
            title = "Chưa có thông báo mẫu nào",
            subtitle = "Khi có thông báo từ app ngân hàng bạn đã chọn, chúng sẽ xuất hiện tại đây.",
        )
        return
    }

    Button(
        onClick = {
            c.scope.launch {
                val masker = SampleMasker(c.dao.ownAccounts().map { it.value })
                val text = raws.distinctBy { it.title to it.text }.take(60).joinToString("\n\n") { r ->
                    "### ${r.bank.name} | ${r.packageName} | ${if (r.parsed) "đọc được" else "chưa đọc được"}\nTITLE: ${masker.mask(r.title)}\nTEXT: ${masker.mask(r.text)}"
                }
                withContext(Dispatchers.Main) { draft = text }
            }
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(14.dp),
    ) { Text("Tạo bản đã che để chia sẻ") }

    if (unparsedCount > 0) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StyledFilterChip(selected = !onlyUnparsed, label = "Tất cả (${raws.size})", onClick = { onlyUnparsed = false })
            StyledFilterChip(selected = onlyUnparsed, label = "Chưa đọc ($unparsedCount)", onClick = { onlyUnparsed = true })
        }
    }

    shownRaws.take(100).forEach { r ->
        GlassCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Hint("${r.bank.label} · ${dateTimeText(r.postedAt)}")
                StatusPill(
                    text = if (r.parsed) "Đã đọc" else "Chưa đọc",
                    color = if (r.parsed) palette.income else palette.warning,
                )
            }
            if (r.title.isNotBlank()) Text(r.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall)
            Text(r.text, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun backupDay(at: Long): String = at.toLocalDate(ZoneId.systemDefault()).let { "%02d/%02d/%d".format(it.dayOfMonth, it.monthValue, it.year) }

/** Bật, đổi chỗ lưu, tắt việc tự sao lưu mỗi tuần. */
@Composable
private fun AutoBackupCard(busy: Boolean, run: (String, suspend () -> Unit) -> Unit) {
    val c = rememberContainer()
    val palette = LocalPalette.current
    val auto by c.autoBackup.state.collectAsStateWithLifecycle()
    var folder by remember { mutableStateOf<Uri?>(null) }
    var turningOff by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { folder = it }
    fun choose() {
        AppLock.awaitingResult = true
        pick.launch(DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents"))
    }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SettingRow(
                title = "Tự sao lưu mỗi tuần",
                detail = if (auto.folder == null) "Chọn thư mục và đặt mật khẩu một lần, app tự làm phần còn lại" else "Thư mục ${auto.folderName} · giữ ${BackupSchedule.KEEP} bản mới nhất",
                icon = AppIcons.ShieldLock,
                iconTint = when {
                    auto.error != null -> palette.critical
                    auto.folder != null -> palette.income
                    else -> MaterialTheme.colorScheme.primary
                },
            ) {
                Switch(auto.folder != null, { on -> if (on) choose() else turningOff = true }, enabled = !busy)
            }
            if (auto.folder != null) {
                val hasError = auto.error != null
                val ready = !hasError && auto.lastAt > 0
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        hasError -> palette.criticalContainer.copy(alpha = if (palette.isDark) 0.55f else 0.78f)
                        ready -> palette.incomeContainer.copy(alpha = if (palette.isDark) 0.36f else 0.55f)
                        else -> MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            hasError -> palette.critical.copy(alpha = 0.4f)
                            ready -> palette.income.copy(alpha = 0.3f)
                            else -> palette.cardBorder
                        },
                    ),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            hasError -> Icon(AppIcons.AlertTriangle, null, tint = palette.critical, modifier = Modifier.size(18.dp))
                            ready -> Icon(AppIcons.Check, null, tint = palette.income, modifier = Modifier.size(18.dp))
                            else -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                when {
                                    hasError -> auto.error!!
                                    ready -> "Bản gần nhất: ${backupDay(auto.lastAt)}"
                                    else -> "Đang tạo bản sao lưu đầu tiên…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (hasError) palette.critical else if (ready) palette.income else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (ready) {
                                Text(
                                    "Đã kiểm tra giải mã & mở lại được.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = ::choose,
                        modifier = Modifier.weight(1f).height(46.dp),
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Icon(AppIcons.DocumentText, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Đổi thư mục", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = { run("Đã tạo bản sao lưu.") { c.autoBackup.runNow()?.let { throw BackupException(it) } } },
                        modifier = Modifier.weight(1f).height(46.dp),
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    ) {
                        Icon(AppIcons.BackupCloud, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sao lưu ngay", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, palette.cardBorder),
            ) {
                Text(
                    "File nằm trong máy này. Thỉnh thoảng chép một bản lên Drive hoặc máy tính để mất điện thoại vẫn còn sổ.",
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    folder?.let { uri ->
        SecretDialog(
            "Mật khẩu cho bản tự sao lưu", "Từ 8 ký tự. Hãy ghi lại ở nơi khác: sang máy mới phải nhập đúng mật khẩu này mới khôi phục được.",
            min = 8, digits = false, repeat = true, onClose = { folder = null },
        ) { secret ->
            folder = null
            run("Đã bật tự sao lưu và tạo bản đầu tiên.") { c.autoBackup.enable(uri, secret)?.let { throw BackupException(it) } }
        }
    }
    if (turningOff) AlertDialog(
        onDismissRequest = { turningOff = false },
        shape = RoundedCornerShape(24.dp),
        title = { Text("Tắt tự sao lưu?") },
        text = { Hint("Các bản đã tạo vẫn được giữ nguyên trong thư mục.") },
        confirmButton = { Button({ turningOff = false; run("Đã tắt tự sao lưu.") { c.autoBackup.disable() } }, shape = RoundedCornerShape(12.dp)) { Text("Tắt") } },
        dismissButton = { TextButton({ turningOff = false }) { Text("Hủy") } },
    )
}

@Composable
private fun BackupPage() {
    val c = rememberContainer()
    val context = LocalContext.current
    val txs by observeAllTransactions()
    val budgets by observe { it.observeBudgets() }
    val bills by observe { it.observeBills() }
    val receipts by observe { it.observeReceipts() }
    var password by remember { mutableStateOf<String?>(null) }
    var askExport by remember { mutableStateOf(false) }
    var restoreFrom by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun run(done: String, block: suspend () -> Unit) {
        busy = true
        c.scope.launch {
            val message = try {
                block()
                done
            } catch (e: BackupException) {
                e.message!!
            } catch (_: Exception) {
                "Không thực hiện được. Dữ liệu hiện tại không bị thay đổi."
            }
            withContext(Dispatchers.Main) { busy = false; context.toast(message) }
        }
    }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val secret = password
        password = null
        if (uri != null && secret != null) run("Đã tạo bản sao lưu thành công.") { c.backup.export(uri, secret.toCharArray()) }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreFrom = it }

    LaunchedEffect(password) {
        if (password != null) {
            AppLock.awaitingResult = true
            create.launch("so-chi-tieu-${LocalDate.now()}.sctbackup")
        }
    }

    HeroBannerCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(AppIcons.ShieldLock, null, tint = Color.White, modifier = Modifier.size(24.dp))
                Text("Sao lưu mã hóa AES-256-GCM", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
            Text(
                "Gồm toàn bộ giao dịch, hạn mức, khoản định kỳ, danh mục, từ khóa và ảnh hóa đơn. Quên mật khẩu thì không có cách nào khôi phục.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.88f),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatusPill("${txs.size} giao dịch", Color.White, background = Color.White.copy(alpha = 0.16f))
                StatusPill("${budgets.size} hạn mức", Color.White, background = Color.White.copy(alpha = 0.16f))
                StatusPill("${bills.size} định kỳ", Color.White, background = Color.White.copy(alpha = 0.16f))
                if (receipts.isNotEmpty()) {
                    StatusPill("${receipts.size} hóa đơn", Color.White, background = Color.White.copy(alpha = 0.16f))
                }
            }
        }
    }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { askExport = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(AppIcons.BackupCloud, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (busy) "Đang xử lý…" else "Tạo bản sao lưu mới")
            }
            OutlinedButton(
                onClick = { AppLock.awaitingResult = true; pick.launch(arrayOf("*/*")) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Khôi phục từ file .sctbackup")
            }
        }
    }

    AutoBackupCard(busy, ::run)

    if (askExport) {
        SecretDialog("Mật khẩu sao lưu", "Đặt mật khẩu từ 8 ký tự trở lên.", min = 8, digits = false, repeat = true, onClose = { askExport = false }) {
            askExport = false
            password = it
        }
    }

    restoreFrom?.let { uri ->
        SecretDialog("Khôi phục dữ liệu", "Toàn bộ dữ liệu hiện có trong app sẽ được thay thế bằng bản sao lưu.", min = 1, digits = false, repeat = false, onClose = { restoreFrom = null }) {
            restoreFrom = null
            run("Đã khôi phục dữ liệu thành công.") { c.backup.restore(uri, it.toCharArray()); c.ledger.seedCategories(); c.ledger.syncBillMonths(); c.ledger.reclassifyOnce(); c.ledger.matchRefunds(); c.alerts.evaluate() }
        }
    }
}
