package vn.personal.sochitieu.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.personal.sochitieu.service.BankNotificationListener
import vn.personal.sochitieu.service.Notifications

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val settings = rememberContainer().settings
    var nickname by remember { mutableStateOf(settings.displayName.value) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            HeroBannerCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(AppIcons.Wallet, null, tint = Color.White, modifier = Modifier.size(26.dp))
                        }
                        Column {
                            Text("Sổ Chi Tiêu", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                            Text("Ví tài chính cá nhân thông minh", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
                        }
                    }
                    Text(
                        "Tự động ghi thu chi từ thông báo ngân hàng, ghép chuyển khoản nội bộ và nhắc hạn mức — hoàn toàn offline trên máy của bạn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusPill("100% Offline", Color.White, background = Color.White.copy(alpha = 0.18f))
                        StatusPill("Mã hóa AES-256", Color.White, background = Color.White.copy(alpha = 0.18f))
                        StatusPill("Tự động ghi", Color.White, background = Color.White.copy(alpha = 0.18f))
                    }
                }
            }

            // Cá nhân hóa tên gọi ngay từ lần đầu mở app
            GlassCard {
                Text("Cá nhân hóa cho riêng bạn", style = MaterialTheme.typography.titleMedium)
                Hint("Đặt tên gọi để ứng dụng chào bạn mỗi ngày (có thể để trống hoặc đổi sau trong Cài đặt).", Modifier.padding(top = 2.dp, bottom = 10.dp))
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it; settings.setDisplayName(it) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Tên của bạn (tuỳ chọn)") },
                    placeholder = { Text("Ví dụ: Minh, Nam, Linh...") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = LocalPalette.current.cardBorder,
                    ),
                )
            }

            SectionTitle("Thiết lập quyền tự động", Modifier.padding(top = 4.dp))
            PermissionSteps()

            SectionTitle("Chọn ứng dụng ngân hàng", Modifier.padding(top = 4.dp))
            GlassCard {
                BankSourcePicker()
            }

            Button(
                onClick = {
                    settings.setDisplayName(nickname)
                    onDone()
                },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("Bắt đầu sử dụng", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun PermissionSteps() {
    val context = LocalContext.current
    // Người dùng cấp quyền ở màn hình hệ thống, nên kiểm tra lại mỗi khi quay về.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { refresh++; onPauseOrDispose { } }
    val listener = remember(refresh) { BankNotificationListener.hasAccess(context) }
    val canPost = remember(refresh) { Notifications.canPost(context) }
    val battery = remember(refresh) {
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }
    val askPost = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StepCard(1, "Đọc thông báo ngân hàng", listener, "Bắt buộc. Ứng dụng chỉ lưu thông báo từ các app ngân hàng bạn chọn.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ context.open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }, shape = RoundedCornerShape(12.dp)) {
                    Text("Mở cài đặt")
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    TextButton({ context.openAppInfo() }) { Text("Thông tin app") }
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                Hint("Nếu công tắc bị mờ hoặc báo “Chế độ cài đặt bị hạn chế”: vào Thông tin app → chạm ⋮ góc trên → chọn “Cho phép chế độ cài đặt bị hạn chế”, rồi thử lại.")
            }
        }

        StepCard(2, "Gửi thông báo nhắc nhở", canPost, "Nhận cảnh báo khi sắp vượt hạn mức, nhắc khoản đến hạn và báo cáo cuối ngày.") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { if (Build.VERSION.SDK_INT >= 33) askPost.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Cho phép") }
                TextButton({ context.openAppInfo() }) { Text("Thông tin app") }
            }
        }

        StepCard(3, "Tắt tối ưu pin chạy nền", battery, "Giúp hệ thống không tự ngắt dịch vụ đọc thông báo khi màn hình tắt.") {
            OutlinedButton(
                onClick = { context.open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) },
                shape = RoundedCornerShape(12.dp),
            ) { Text("Mở cài đặt pin") }
            Hint(batteryTip())
        }
    }
}

/** Hiện khi Android 15+ đã che nội dung thông báo ngân hàng. */
@Composable
fun RedactionHelp() {
    val context = LocalContext.current
    val settings = rememberContainer().settings
    val palette = LocalPalette.current
    val at by settings.redactedAt.collectAsStateWithLifecycle()
    if (at == 0L) return

    val adbCommand = "adb shell cmd appops set ${context.packageName} RECEIVE_SENSITIVE_NOTIFICATIONS allow"
    GlassCard(
        modifier = Modifier.padding(bottom = 12.dp),
        containerColor = palette.warningContainer.copy(alpha = if (palette.isDark) 0.5f else 0.7f),
        borderColor = palette.warning.copy(alpha = 0.45f),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconSquircle(AppIcons.ShieldLock, palette.warning, size = 36.dp, iconSize = 18.dp)
                Column(Modifier.weight(1f)) {
                    Text("Android đang che thông báo ngân hàng", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Hint("Lần gần nhất: ${dateTimeText(at)}")
                }
            }
            Text(
                "Giao dịch bị che sẽ chưa được ghi tự động (bạn có thể thêm tay bằng nút +). Cách mở lại:",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "• Cách 1 (nên dùng): nối máy tính có adb chạy lệnh dưới đây, rồi tắt/bật lại quyền đọc thông báo:",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            ) {
                SelectionContainer {
                    Text(
                        adbCommand,
                        Modifier.padding(10.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text(
                "• Cách 2 (không cần máy tính): vào Cài đặt Thông báo của máy và tắt “Thông báo nâng cao” (lưu ý mọi app đọc thông báo khác cũng sẽ đọc được OTP).",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm.setPrimaryClip(ClipData.newPlainText("adb", adbCommand))
                        context.toast("Đã sao chép lệnh adb.")
                    },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Chép lệnh") }
                TextButton({ context.open("android.settings.NOTIFICATION_SETTINGS") }) { Text("Mở cài đặt") }
                TextButton({ settings.setRedactedAt(0) }) { Text("Đã xử lý") }
            }
        }
    }
}

@Composable
private fun StepCard(number: Int, title: String, done: Boolean, detail: String, actions: @Composable () -> Unit) {
    val palette = LocalPalette.current
    GlassCard(
        borderColor = if (done) palette.income.copy(alpha = 0.45f) else palette.cardBorder,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (done) palette.incomeContainer else MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (done) "✓" else number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (done) palette.income else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                if (done) StatusPill("Đã xong", palette.income, background = palette.incomeContainer)
            }
            Hint(detail)
            if (!done) actions()
        }
    }
}

private fun batteryTip(): String = when (Build.MANUFACTURER.lowercase()) {
    "xiaomi", "redmi", "poco" -> "Xiaomi/Redmi/POCO: bật thêm “Tự khởi chạy”, đặt Tiết kiệm pin thành “Không hạn chế”, và khóa app ở màn hình đa nhiệm."
    "oppo", "realme", "oneplus" -> "OPPO/realme/OnePlus: trong Sử dụng pin của app, bật “Cho phép hoạt động trong nền” và “Cho phép tự khởi chạy”."
    "vivo", "iqoo" -> "vivo: bật “Tự khởi chạy” và cho phép “Tiêu thụ pin nền cao”."
    "samsung" -> "Samsung: đặt pin của app thành “Không hạn chế” và thêm app vào danh sách “Ứng dụng không bao giờ tự động nghỉ”."
    else -> "Một số hãng có thêm mục “Tự khởi chạy” hoặc “Chạy nền”; hãy bật cho ứng dụng này."
}

fun Context.open(action: String) = try {
    startActivity(Intent(action))
} catch (_: android.content.ActivityNotFoundException) {
    toast("Máy này không có màn hình cài đặt tương ứng.")
}

@SuppressLint("InlinedApi")
fun Context.openAppInfo() =
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
