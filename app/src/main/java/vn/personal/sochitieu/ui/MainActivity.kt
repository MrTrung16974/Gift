package vn.personal.sochitieu.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import vn.personal.sochitieu.container
import vn.personal.sochitieu.service.BankNotificationListener

/** Trạng thái khóa giao diện, sống cùng tiến trình để xoay màn hình không làm mất. */
object AppLock {
    var locked by mutableStateOf(true)

    /** Đang mở camera hoặc trình chọn file do chính app gọi: không khóa, để nhận được kết quả. */
    var awaitingResult = false
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        updateSecureFlag()
        setContent {
            AppTheme {
                var onboarded by remember { mutableStateOf(container.settings.onboarded) }
                when {
                    // Đọc locked trước: hasPin không phải state, nếu đứng trước thì Compose sẽ không theo dõi locked.
                    AppLock.locked && container.settings.hasPin -> LockScreen(this) { AppLock.locked = false }
                    !onboarded -> OnboardingScreen { container.settings.onboarded = true; onboarded = true }
                    else -> MainScreen()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppLock.awaitingResult = false
        BankNotificationListener.ensureBound(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !AppLock.awaitingResult) AppLock.locked = true
    }

    /** Khi bật khóa, nội dung cũng không hiện ở màn hình đa nhiệm và không chụp màn hình được. */
    fun updateSecureFlag() {
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        if (container.settings.hasPin) window.addFlags(flag) else window.clearFlags(flag)
    }
}

@Composable
private fun MainScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        "Giao dịch" to Icons.AutoMirrored.Filled.List, "Hạn mức" to Icons.Default.ShoppingCart,
        "Hàng tháng" to Icons.Default.CheckCircle,
        "Báo cáo" to Icons.Default.DateRange, "Cài đặt" to Icons.Default.Settings,
    )
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (tab) {
            0 -> HistoryScreen(m)
            1 -> BudgetScreen(m)
            2 -> BillsScreen(m)
            3 -> ReportScreen(m)
            else -> SettingsScreen(m)
        }
    }
}
