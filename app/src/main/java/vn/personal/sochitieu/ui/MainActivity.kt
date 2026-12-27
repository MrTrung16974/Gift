package vn.personal.sochitieu.ui

import vn.personal.sochitieu.R
import androidx.core.graphics.drawable.IconCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.content.pm.ShortcutInfoCompat
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.personal.sochitieu.container
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.service.BankNotificationListener
import java.time.LocalDate

/** Trạng thái khóa giao diện, sống cùng tiến trình để xoay màn hình không làm mất. */
object AppLock {
    var locked by mutableStateOf(true)

    /** Đang mở camera hoặc trình chọn file do chính app gọi: không khóa, để nhận được kết quả. */
    var awaitingResult = false
}

/** Giao dịch cần mở ra vì người dùng chạm vào thông báo; chờ đến khi mở khóa xong. */
object OpenRequest {
    var txId by mutableStateOf<Long?>(null)

    /** Nhấn giữ biểu tượng app → Ghi khoản chi. */
    var newEntry by mutableStateOf(false)
}

class MainActivity : FragmentActivity() {
    companion object {
        const val OPEN_TX = "open_tx"
        const val NEW_ENTRY = "new_entry"
    }

    private fun addShortcut() {
        val open = Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra(NEW_ENTRY, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val shortcut = ShortcutInfoCompat.Builder(this, NEW_ENTRY).setShortLabel("Ghi khoản chi")
            .setIcon(IconCompat.createWithResource(this, R.mipmap.ic_launcher)).setIntent(open).build()
        ShortcutManagerCompat.setDynamicShortcuts(this, listOf(shortcut))
    }

    private fun readRequest(intent: Intent?) {
        intent?.getLongExtra(OPEN_TX, 0)?.takeIf { it > 0 }?.let { OpenRequest.txId = it }
        // Mở lại từ màn hình đa nhiệm thì Android gửi lại yêu cầu cũ.
        if (intent?.getBooleanExtra(NEW_ENTRY, false) == true && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) OpenRequest.newEntry = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readRequest(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) readRequest(intent)
        updateSecureFlag()
        addShortcut()
        setContent {
            val settings = container.settings
            val themeMode by settings.themeMode.collectAsStateWithLifecycle()
            val accentTheme by settings.accentTheme.collectAsStateWithLifecycle()
            val hideAmounts by settings.hideAmounts.collectAsStateWithLifecycle()
            val dark = resolveDarkTheme(themeMode)

            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            AppTheme(themeMode = themeMode, accentTheme = accentTheme, hideAmounts = hideAmounts) {
                var onboarded by remember { mutableStateOf(settings.onboarded) }
                val stage = when {
                    // Đọc locked trước: hasPin không phải state, nếu đứng trước thì Compose sẽ không theo dõi locked.
                    AppLock.locked && settings.hasPin -> 0
                    !onboarded -> 1
                    else -> 2
                }
                Crossfade(targetState = stage, label = "app_stage") { current ->
                    when (current) {
                        0 -> LockScreen(this) { AppLock.locked = false }
                        1 -> OnboardingScreen { settings.onboarded = true; onboarded = true }
                        else -> MainScreen()
                    }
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
private fun LoadingLedger() {
    val palette = LocalPalette.current
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); slow = true }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        if (slow) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.linearGradient(palette.heroGradient)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.Wallet, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Text("Sổ Chi Tiêu", style = MaterialTheme.typography.titleLarge)
                Hint("Đang mở dữ liệu của bạn…")
                Spacer(Modifier.height(4.dp))
                CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.5.dp)
            }
        }
    }
}

@Composable
private fun MainScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(OpenRequest.txId, OpenRequest.newEntry) { if (OpenRequest.txId != null || OpenRequest.newEntry) tab = 0 }
    val loaded by rememberContainer().transactions.collectAsStateWithLifecycle()
    val txs = loaded ?: return LoadingLedger() // Không hiện 0 đ trong lúc sổ lớn đang được đọc.
    val bills by observe { it.observeBills() }
    val reviewCount = remember(txs) { txs.count { it.needsReview } }
    val cycle by rememberContainer().settings.monthCycle.collectAsStateWithLifecycle()
    val attentionBills = remember(bills, txs, cycle) {
        MonthlyBills.needingAttention(bills, txs, LocalDate.now(), cycle).size
    }

    val tabs = listOf(
        Triple("Sổ chi", AppIcons.Wallet, reviewCount),
        Triple("Hạn mức", AppIcons.Target, 0),
        Triple("Định kỳ", AppIcons.CalendarCheck, attentionBills),
        Triple("Báo cáo", AppIcons.ChartBar, 0),
        Triple("Cài đặt", AppIcons.Sliders, 0),
    )

    val palette = LocalPalette.current
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.8.dp, color = palette.cardBorder)
                NavigationBar(
                    containerColor = palette.cardSurface,
                    tonalElevation = 0.dp,
                ) {
                    tabs.forEachIndexed { i, (label, icon, badgeCount) ->
                        val selected = tab == i
                        NavigationBarItem(
                            selected = selected,
                            onClick = { tab = i },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (badgeCount > 0) {
                                            Badge(
                                                containerColor = if (i == 2) palette.critical else MaterialTheme.colorScheme.primary,
                                                contentColor = Color.White,
                                            ) {
                                                Text(if (badgeCount > 9) "9+" else badgeCount.toString())
                                            }
                                        }
                                    },
                                ) {
                                    Icon(icon, label, modifier = Modifier.size(22.dp))
                                }
                            },
                            label = {
                                Text(
                                    label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (palette.isDark) 0.7f else 0.9f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        when (tab) {
            0 -> HistoryScreen(m, onOpenBills = { tab = 2 }, onOpenReport = { tab = 3 })
            1 -> BudgetScreen(m)
            2 -> BillsScreen(m)
            3 -> ReportScreen(m)
            else -> SettingsScreen(m)
        }
    }
}
