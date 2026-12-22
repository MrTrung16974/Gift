package vn.personal.sochitieu.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.personal.sochitieu.service.BankNotificationListener
import vn.personal.sochitieu.service.Notifications

@Composable
fun OnboardingScreen(onDone: () -> Unit) = Surface(Modifier.fillMaxSize()) {
    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Sổ Chi Tiêu", style = MaterialTheme.typography.headlineMedium)
        Hint("Ghi thu chi tự động từ thông báo ngân hàng. Ứng dụng không có quyền truy cập mạng, nên dữ liệu chỉ nằm trên máy này.", Modifier.padding(top = 8.dp))
        PermissionSteps()
        SectionTitle("Chọn ứng dụng ngân hàng")
        BankSourcePicker()
        Button(onDone, Modifier.fillMaxWidth().padding(top = 24.dp)) { Text("Bắt đầu") }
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

    Step("1. Đọc thông báo", listener, "Bắt buộc. Ứng dụng chỉ lưu thông báo từ các app ngân hàng bạn chọn.") {
        Button({ context.open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }) { Text("Mở cài đặt") }
        if (Build.VERSION.SDK_INT >= 33) {
            Hint("Nếu công tắc bị mờ hoặc báo “Chế độ cài đặt bị hạn chế”: mở thông tin ứng dụng, chạm ⋮ ở góc trên, chọn “Cho phép chế độ cài đặt bị hạn chế”, rồi thử lại.")
            TextButton({ context.openAppInfo() }) { Text("Mở thông tin ứng dụng") }
        }
    }
    Step("2. Gửi thông báo", canPost, "Để nhận cảnh báo hạn mức và báo cáo cuối ngày.") {
        Button({
            if (Build.VERSION.SDK_INT >= 33) askPost.launch(Manifest.permission.POST_NOTIFICATIONS)
        }) { Text("Cho phép") }
        TextButton({ context.openAppInfo() }) { Text("Mở thông tin ứng dụng") }
    }
    Step("3. Tắt tối ưu pin", battery, "Để hệ thống không dừng việc đọc thông báo khi app chạy nền.") {
        OutlinedButton({ context.open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS) }) { Text("Mở cài đặt pin") }
        Hint(batteryTip())
    }
}

/** Hiện khi Android 15+ đã che nội dung thông báo ngân hàng. */
@Composable
fun RedactionHelp() {
    val context = LocalContext.current
    val settings = rememberContainer().settings
    val at by settings.redactedAt.collectAsStateWithLifecycle()
    if (at == 0L) return
    Card(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Android đang che thông báo ngân hàng", style = MaterialTheme.typography.titleMedium)
            Hint("Lần gần nhất: ${dateTimeText(at)}. Giao dịch bị che không được ghi, bạn cần thêm tay bằng nút +.")
            Text("Cách 1: chỉ mở cho ứng dụng này (nên dùng). Nối máy tính có adb và chạy lệnh dưới đây, rồi tắt và bật lại quyền đọc thông báo.")
            SelectionContainer { Text("adb shell cmd appops set ${context.packageName} RECEIVE_SENSITIVE_NOTIFICATIONS allow", fontFamily = FontFamily.Monospace) }
            Text("Cách 2: không cần máy tính. Trong cài đặt Thông báo của hệ thống, tắt “Thông báo nâng cao”. Khi đó mọi app có quyền đọc thông báo đều đọc được cả mã OTP, nên hãy kiểm tra danh sách app có quyền này trước.")
            Row {
                TextButton({ context.open("android.settings.NOTIFICATION_SETTINGS") }) { Text("Mở cài đặt") }
                TextButton({ settings.setRedactedAt(0) }) { Text("Đã xử lý") }
            }
        }
    }
}

@Composable
private fun Step(title: String, done: Boolean, detail: String, actions: @Composable () -> Unit) {
    Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (done) "$title: đã xong ✓" else title, style = MaterialTheme.typography.titleMedium)
        Hint(detail)
        if (!done) actions()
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
