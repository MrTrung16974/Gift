package vn.personal.sochitieu.ui

import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Ưu tiên loại mạnh (vân tay); khuôn mặt trên nhiều máy chỉ là loại yếu, chỉ dùng khi không có vân tay. */
private fun biometricType(activity: FragmentActivity): Int? = if (Build.VERSION.SDK_INT < 28) null else {
    listOf(BIOMETRIC_STRONG, BIOMETRIC_WEAK).firstOrNull {
        BiometricManager.from(activity).canAuthenticate(it) == BiometricManager.BIOMETRIC_SUCCESS
    }
}

fun canUseBiometric(activity: FragmentActivity) = biometricType(activity) != null

fun askBiometric(activity: FragmentActivity, onSuccess: () -> Unit) {
    val type = biometricType(activity) ?: return
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
    }
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle("Mở khóa Sổ Chi Tiêu").setNegativeButtonText("Dùng mã PIN")
            .setAllowedAuthenticators(type).build(),
    )
}

@Composable
fun LockScreen(activity: FragmentActivity, onUnlock: () -> Unit) {
    val settings = rememberContainer().settings
    val displayName by settings.displayName.collectAsStateWithLifecycle()
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var waitMs by remember { mutableLongStateOf(settings.pinWaitMs()) }
    val shake = remember { Animatable(0f) }

    val knownLength = settings.pinLength.takeIf { it >= 4 }
    val biometric = settings.biometricEnabled && canUseBiometric(activity)

    // Gọi trước khi activity resume thì hệ thống bỏ qua. Mỗi lần vào app chỉ tự hỏi một lần, để chọn "Dùng mã PIN" không bị hỏi lại.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var asked = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (!asked && AppLock.locked && settings.biometricEnabled) {
                    asked = true
                    askBiometric(activity, onUnlock)
                }
                Lifecycle.Event.ON_STOP -> asked = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(waitMs) {
        if (waitMs > 0) {
            delay(1_000)
            waitMs = settings.pinWaitMs()
            if (waitMs == 0L) error = null
        }
    }

    fun submit(code: String) {
        if (checking || waitMs > 0 || code.length < 4) return
        checking = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { settings.checkPin(code) }
            checking = false
            if (ok) {
                onUnlock()
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                waitMs = settings.pinWaitMs()
                error = if (waitMs > 0) null else "Mã PIN không đúng, vui lòng thử lại."
                pin = ""
                for (delta in listOf(18f, -18f, 12f, -12f, 6f, -6f, 0f)) {
                    shake.animateTo(delta, tween(38))
                }
            }
        }
    }

    fun appendDigit(d: Char) {
        if (checking || waitMs > 0) return
        val maxLen = knownLength ?: 12
        if (pin.length >= maxLen) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        error = null
        val next = pin + d
        pin = next
        if (knownLength != null && next.length == knownLength) {
            submit(next)
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Quầng ánh sáng nhẹ tạo chiều sâu sang trọng.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.heroGlowPrimary.copy(alpha = if (palette.isDark) 0.16f else 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.14f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.5f, size.height * 0.14f),
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Spacer(Modifier.height(12.dp))

            // Phần tiêu đề + biểu tượng ví phát sáng
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .size(68.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(palette.heroGradient)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(AppIcons.ShieldLock, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (displayName.isBlank()) "Sổ Chi Tiêu" else "Chào mừng, $displayName",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Hint("Nhập mã PIN để mở khóa dữ liệu cá nhân")

                Spacer(Modifier.height(10.dp))

                // Hàng chấm PIN động
                val dotCount = knownLength ?: maxOf(4, pin.length)
                Row(
                    Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(dotCount) { index ->
                        val filled = index < pin.length
                        val scale by animateFloatAsState(
                            targetValue = if (filled) 1.2f else 1f,
                            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                            label = "dot_scale",
                        )
                        val dotColor by animateColorAsState(
                            targetValue = when {
                                error != null || waitMs > 0 -> palette.critical
                                filled -> MaterialTheme.colorScheme.primary
                                else -> palette.cardBorder
                            },
                            label = "dot_color",
                        )
                        Box(
                            Modifier
                                .size(14.dp)
                                .scale(scale)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }

                Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
                    when {
                        waitMs > 0 -> StatusPill(
                            text = "Sai nhiều lần · Thử lại sau ${waitMs / 1000 + 1} giây",
                            color = palette.critical,
                            background = palette.criticalContainer,
                        )
                        error != null -> Text(error!!, style = MaterialTheme.typography.bodySmall, color = palette.critical)
                        checking -> Hint("Đang xác thực…")
                    }
                }

                // Tương thích PIN cũ không lưu độ dài: hiện nút xác nhận khi đủ 4 số.
                if (knownLength == null && pin.length >= 4 && waitMs == 0L) {
                    Button(
                        onClick = { submit(pin) },
                        enabled = !checking,
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Mở khóa") }
                }
            }

            // Bàn phím số kiểu ngân hàng hiện đại
            Column(
                Modifier.widthIn(max = 310.dp).fillMaxWidth().padding(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { digit ->
                            PinKey(digit.toString(), enabled = !checking && waitMs == 0L) { appendDigit(digit) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    if (biometric) {
                        Surface(
                            onClick = { askBiometric(activity, onUnlock) },
                            modifier = Modifier.size(68.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(AppIcons.Fingerprint, "Dùng vân tay", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                            }
                        }
                    } else {
                        Spacer(Modifier.size(68.dp))
                    }

                    PinKey("0", enabled = !checking && waitMs == 0L) { appendDigit('0') }

                    Box(
                        Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable(enabled = pin.isNotEmpty() && !checking) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pin = pin.dropLast(1)
                                error = null
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Backspace,
                            "Xóa một số",
                            tint = if (pin.isNotEmpty()) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKey(label: String, enabled: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(68.dp),
        shape = CircleShape,
        color = palette.cardSurface,
        border = BorderStroke(1.dp, palette.cardBorder),
        shadowElevation = if (palette.isDark) 0.dp else 1.5.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
