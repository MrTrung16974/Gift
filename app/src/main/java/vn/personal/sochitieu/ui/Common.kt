package vn.personal.sochitieu.ui

import vn.personal.sochitieu.data.TransactionEntity
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.text.TextAutoSize
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import vn.personal.sochitieu.AppContainer
import vn.personal.sochitieu.container
import vn.personal.sochitieu.data.AppDao
import vn.personal.sochitieu.domain.displayVnd
import vn.personal.sochitieu.domain.formatDigitsGrouped
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun rememberContainer(): AppContainer = LocalContext.current.container

@Composable
fun <T> observe(query: (AppDao) -> Flow<List<T>>): State<List<T>> {
    val c = rememberContainer()
    return remember { query(c.dao) }.collectAsStateWithLifecycle(emptyList())
}

/** Cả sổ, dùng chung giữa các màn hình; rỗng khi chưa nạp xong. */
@Composable
fun observeAllTransactions(): State<List<TransactionEntity>> {
    val all = rememberContainer().transactions.collectAsStateWithLifecycle()
    return remember(all) { derivedStateOf { all.value.orEmpty() } }
}

private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

fun LocalDate.show(): String = when (this) {
    LocalDate.now() -> "Hôm nay"
    LocalDate.now().minusDays(1) -> "Hôm qua"
    else -> DATE.format(this)
}

fun timeText(millis: Long): String = TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

fun dateTimeText(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).let { "${TIME.format(it)} · ${DATE.format(it)}" }

fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

/** Lời chào ấm áp theo khung giờ trong ngày. */
fun greetingForNow(name: String, hour: Int = LocalTime.now().hour): String {
    val base = when (hour) {
        in 5..10 -> "Chào buổi sáng"
        in 11..13 -> "Chào buổi trưa"
        in 14..17 -> "Chào buổi chiều"
        else -> "Chào buổi tối"
    }
    return if (name.isBlank()) base else "$base, $name"
}

/** Chỉ giữ chữ số, tối đa 15 chữ số để không tràn Long. */
fun digitsOnly(s: String) = s.filter { it in '0'..'9' }.take(15)

/** Hiển thị số tiền có dấu chấm phân cách hàng nghìn ngay khi đang gõ. */
class ThousandSeparatorTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val formatted = formatDigitsGrouped(digits)
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val safe = offset.coerceIn(0, digits.length)
                if (digits.isEmpty() || safe == 0) return 0
                val totalDots = (digits.length - 1) / 3
                val remaining = digits.length - safe
                val dotsAfter = if (remaining == 0) 0 else (remaining - 1) / 3
                return (safe + (totalDots - dotsAfter)).coerceIn(0, formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safe = offset.coerceIn(0, formatted.length)
                return formatted.take(safe).count { it.isDigit() }.coerceIn(0, digits.length)
            }
        }
        return TransformedText(AnnotatedString(formatted), mapping)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier.padding(top = 20.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.onBackground,
)

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(top = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        trailing?.invoke()
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text,
    modifier,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** Hiển thị số tiền chuẩn tabular-nums và tự động ẩn khi bật chế độ riêng tư. */
@Composable
fun AmountText(
    amount: Long,
    modifier: Modifier = Modifier,
    prefix: String = "",
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1,
    respectPrivacy: Boolean = true,
) {
    val hidden = respectPrivacy && LocalHideAmounts.current
    val text = displayVnd(amount, hidden, prefix)
    Text(
        text = text,
        // Số dài thì thu nhỏ cho vừa chỗ: cắt bớt chữ số là hiện sai số tiền.
        autoSize = if (maxLines == 1 && text.length > 6 && style.fontSize.isSp) {
            TextAutoSize.StepBased(
                minFontSize = minOf(7f, style.fontSize.value).sp,
                maxFontSize = style.fontSize,
                stepSize = 0.5.sp,
            )
        } else null,
        modifier = modifier,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Chữ một dòng tự thu nhỏ khi không gian hẹp để không bị tràn hoặc cắt mất số liệu. */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    minFontSizeSp: Float = 8f,
    tabular: Boolean = true,
) {
    val finalStyle = if (tabular) style.copy(fontFeatureSettings = "tnum") else style
    Text(
        text = text,
        autoSize = if (style.fontSize.isSp) {
            TextAutoSize.StepBased(
                minFontSize = minOf(minFontSizeSp, style.fontSize.value).sp,
                maxFontSize = style.fontSize,
                stepSize = 0.5.sp,
            )
        } else null,
        modifier = modifier,
        style = finalStyle,
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Thẻ kính nổi tinh tế với viền thanh mảnh đồng bộ cả chế độ Sáng và Tối. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    containerColor: Color = LocalPalette.current.cardSurface,
    borderColor: Color = LocalPalette.current.cardBorder,
    contentPadding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shadow = if (LocalPalette.current.isDark) 0.dp else 1.5.dp
    // Nền trong suốt thì bóng đổ lộ qua thành mảng bẩn, nên trộn sẵn thành màu đặc.
    val solidColor = containerColor.compositeOver(LocalPalette.current.cardSurface)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = solidColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadow,
        ) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = solidColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = shadow,
        ) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** Thẻ Hero chuyển sắc lung linh với hiệu ứng ánh sáng kính mờ (Sapphire Glass). */
@Composable
fun HeroBannerCard(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalPalette.current
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(palette.heroGradient))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.06f))),
                shape = shape,
            ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            // Quầng sáng lam ngọc phía trên bên phải tạo chiều sâu lung linh.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.heroGlowPrimary.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.90f, size.height * 0.10f),
                    radius = size.width * 0.62f,
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.90f, size.height * 0.10f),
            )
            // Quầng sáng phụ mềm ở góc dưới bên trái.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.heroGlowSecondary.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.10f, size.height * 0.95f),
                    radius = size.width * 0.52f,
                ),
                radius = size.width * 0.52f,
                center = Offset(size.width * 0.10f, size.height * 0.95f),
            )
            // Viền kính mờ tinh tế dọc mép trên.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    startY = 0f,
                    endY = size.height * 0.35f,
                ),
            )
        }
        Box(Modifier.fillMaxWidth().padding(20.dp), content = content)
    }
}

/** Nút ẩn/hiện số tiền 1 chạm đặt ở đầu màn hình. */
@Composable
fun PrivacyToggleButton(
    modifier: Modifier = Modifier,
    onHero: Boolean = false,
) {
    val settings = rememberContainer().settings
    val hidden = LocalHideAmounts.current
    val bg = if (onHero) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (onHero) Color.White else MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable { settings.toggleHideAmounts() },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(targetState = hidden, label = "privacy_icon") { isHidden ->
            Icon(
                imageVector = if (isHidden) AppIcons.EyeOff else AppIcons.Eye,
                contentDescription = if (isHidden) "Hiện số tiền" else "Ẩn số tiền",
                tint = fg,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/** Biểu tượng tròn vuông (squircle) dịu mắt cho danh mục hoặc cài đặt. */
@Composable
fun IconSquircle(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    background: Color = tint.copy(alpha = if (LocalPalette.current.isDark) 0.18f else 0.12f),
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(14.dp)).background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** Nhãn trạng thái dạng viên nang gọn đẹp. */
@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    background: Color = color.copy(alpha = if (LocalPalette.current.isDark) 0.20f else 0.13f),
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier
            .clip(shape)
            .background(background)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = color, modifier = Modifier.size(13.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SettingRow(
    title: String,
    detail: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconSquircle(icon = icon, tint = iconTint, size = 38.dp, iconSize = 19.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (detail != null) Hint(detail)
        }
        trailing()
    }
}

/** Chip chọn chuẩn hóa đồng bộ với hệ Sapphire Glass (dùng cho Choices và FlowRow). */
@Composable
fun StyledFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        leadingIcon = if (leadingDotColor != null) {
            {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.onPrimary else leadingDotColor),
                )
            }
        } else null,
        label = {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
            containerColor = LocalPalette.current.cardSurface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = LocalPalette.current.cardBorder,
            selectedBorderColor = Color.Transparent,
        ),
    )
}

/** Màu viền chuẩn cho các ô nhập liệu trong toàn ứng dụng. */
@Composable
fun appTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = LocalPalette.current.cardBorder,
)

/** Thẻ thông báo/cảnh báo nhỏ có biểu tượng và màu ngữ nghĩa rõ ràng. */
@Composable
fun NoticeBanner(
    icon: ImageVector,
    tint: Color,
    container: Color,
    title: String,
    detail: String? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = LocalPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = container.copy(alpha = if (palette.isDark) 0.55f else 0.78f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconSquircle(icon = icon, tint = tint, size = 34.dp, iconSize = 17.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    if (detail != null) {
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            action?.invoke()
        }
    }
}

@Composable
fun <T> Choices(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            StyledFilterChip(
                selected = option == selected,
                label = label(option),
                onClick = { onSelect(option) },
            )
        }
    }
}

/** Ô nhập tiền chuẩn hóa có phân cách dấu chấm khi gõ + nút chọn nhanh mệnh giá. */
@Composable
fun MoneyInputField(
    label: String,
    digits: String,
    onDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    presets: List<Pair<String, Long>> = listOf("50k" to 50_000L, "100k" to 100_000L, "200k" to 200_000L, "500k" to 500_000L, "1 tr" to 1_000_000L),
    showZeroZeroZero: Boolean = true,
    fieldModifier: Modifier = Modifier,
) {
    val transformation = remember { ThousandSeparatorTransformation() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = digits,
            onValueChange = { onDigitsChange(digitsOnly(it)) },
            modifier = fieldModifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            label = { Text(label) },
            suffix = { Text("đ", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (digits.isNotEmpty()) {
                    IconButton({ onDigitsChange("") }) {
                        Icon(Icons.Default.Close, "Xóa số tiền", modifier = Modifier.size(18.dp))
                    }
                }
            },
            textStyle = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = LocalPalette.current.cardBorder,
            ),
        )
        val showZeroBtn = showZeroZeroZero && digits.isNotEmpty() && digits.length <= 12
        if (showZeroBtn || presets.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showZeroBtn) {
                    Surface(
                        onClick = { onDigitsChange(digitsOnly(digits + "000")) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            ".000",
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                presets.forEach { (tag, value) ->
                    Surface(
                        onClick = { onDigitsChange(value.toString()) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            tag,
                            Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Khung trạng thái trống thân thiện với vòng sáng nhẹ và nút hành động. */
@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val primary = MaterialTheme.colorScheme.primary
    GlassCard(modifier, contentPadding = 24.dp) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(72.dp).clip(CircleShape).background(primary.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = primary, modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(onAction, shape = RoundedCornerShape(14.dp)) {
                    Text(actionLabel)
                }
            }
        }
    }
}

/** Hộp thoại xác nhận xóa thống nhất trong toàn ứng dụng. */
@Composable
fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "Xóa",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White,
                ),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onDismiss) { Text("Hủy") }
        },
    )
}
