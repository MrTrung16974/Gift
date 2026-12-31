package vn.personal.sochitieu.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.personal.sochitieu.data.AccentTheme
import vn.personal.sochitieu.data.ThemeMode

/** Màu biểu đồ và trạng thái; giữ tương thích với các màn hình dùng trực tiếp. */
data class ChartColors(
    val income: Color,
    val expense: Color,
    val warning: Color,
    val critical: Color,
    val track: Color,
)

/** Bảng màu mở rộng cho thẻ kính, gradient, trạng thái tài chính và biểu đồ. */
data class AppPalette(
    val isDark: Boolean,
    val accent: AccentTheme,
    val heroGradient: List<Color>,
    val heroGlowPrimary: Color,
    val heroGlowSecondary: Color,
    val cardSurface: Color,
    val cardSurfaceElevated: Color,
    val cardBorder: Color,
    val subtleDivider: Color,
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val critical: Color,
    val criticalContainer: Color,
    val track: Color,
    val categoryColors: List<Color>,
) {
    /** Đỏ đậm cho khoản sắp hết hoặc đã hết tiền; [alarmFill] là nền cho chữ trắng. */
    val alarm get() = if (isDark) Color(0xFFFF7B81) else alarmFill
    val alarmFill get() = Color(0xFFD12B38)

    /** Nền đỏ rất nhạt cho thẻ cảnh báo; màu đặc để bóng thẻ không lộ qua. */
    val alarmSurface get() = if (isDark) Color(0xFF2B181C) else Color(0xFFFFF4F4)
    val alarmBorder get() = alarm.copy(alpha = if (isDark) 0.45f else 0.35f)
}

private val JewelLight = listOf(
    Color(0xFF0EA5E9), // Sky
    Color(0xFFF97316), // Coral Orange
    Color(0xFF8B5CF6), // Violet
    Color(0xFF10B981), // Emerald
    Color(0xFFF43F5E), // Rose
    Color(0xFFF59E0B), // Amber
    Color(0xFF14B8A6), // Teal
    Color(0xFF6366F1), // Indigo
)

private val JewelDark = listOf(
    Color(0xFF38BDF8), // Sky
    Color(0xFFFB923C), // Coral Orange
    Color(0xFFA78BFA), // Violet
    Color(0xFF34D399), // Emerald
    Color(0xFFFB7185), // Rose
    Color(0xFFFBBF24), // Amber
    Color(0xFF2DD4BF), // Teal
    Color(0xFF818CF8), // Indigo
)

/** Màu đại diện cho mỗi tông cá nhân hóa khi chọn trong Cài đặt. */
fun AccentTheme.previewColors(): Pair<Color, Color> = when (this) {
    AccentTheme.SAPPHIRE -> Color(0xFF1356C5) to Color(0xFF0EA5E9)
    AccentTheme.EMERALD -> Color(0xFF047857) to Color(0xFF14B8A6)
    AccentTheme.AMETHYST -> Color(0xFF6D28D9) to Color(0xFFA855F7)
    AccentTheme.AMBER -> Color(0xFFB45309) to Color(0xFFF59E0B)
    AccentTheme.ROSE -> Color(0xFFBE123C) to Color(0xFFFB7185)
}

private fun lightSchemeFor(accent: AccentTheme): ColorScheme = when (accent) {
    AccentTheme.SAPPHIRE -> lightColorScheme(
        primary = Color(0xFF1356C5),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD9E8FF),
        onPrimaryContainer = Color(0xFF092A66),
        secondary = Color(0xFF0284C7),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDDF3FE),
        onSecondaryContainer = Color(0xFF074267),
        tertiary = Color(0xFF0EA5E9),
        background = Color(0xFFF3F7FD),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFF3F7FD),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE3ECF9),
        onSurfaceVariant = Color(0xFF475569),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF8FBFF),
        surfaceContainer = Color(0xFFEDF3FC),
        surfaceContainerHigh = Color(0xFFE4EEFA),
        surfaceContainerHighest = Color(0xFFDAE7F8),
        outline = Color(0xFFCBD8EB),
        outlineVariant = Color(0xFFDCE7F7),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
    )

    AccentTheme.EMERALD -> lightColorScheme(
        primary = Color(0xFF057A55),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFD1FAE5),
        onPrimaryContainer = Color(0xFF064E3B),
        secondary = Color(0xFF0D9488),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFCCFBF1),
        onSecondaryContainer = Color(0xFF115E59),
        background = Color(0xFFF2FAF7),
        onBackground = Color(0xFF0F172A),
        surface = Color(0xFFF2FAF7),
        onSurface = Color(0xFF0F172A),
        surfaceVariant = Color(0xFFE0F2EC),
        onSurfaceVariant = Color(0xFF475569),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF7FCFA),
        surfaceContainer = Color(0xFFEBF7F2),
        surfaceContainerHigh = Color(0xFFDFEFE9),
        surfaceContainerHighest = Color(0xFFD4EAE2),
        outline = Color(0xFFC2DFD4),
        outlineVariant = Color(0xFFD7ECE4),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
    )

    AccentTheme.AMETHYST -> lightColorScheme(
        primary = Color(0xFF6D28D9),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFEDE9FE),
        onPrimaryContainer = Color(0xFF3B0764),
        secondary = Color(0xFF9333EA),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFF3E8FF),
        onSecondaryContainer = Color(0xFF581C87),
        background = Color(0xFFF8F5FF),
        onBackground = Color(0xFF141126),
        surface = Color(0xFFF8F5FF),
        onSurface = Color(0xFF141126),
        surfaceVariant = Color(0xFFECE5FA),
        onSurfaceVariant = Color(0xFF524B6B),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAF8FF),
        surfaceContainer = Color(0xFFF1ECFD),
        surfaceContainerHigh = Color(0xFFE9E0FB),
        surfaceContainerHighest = Color(0xFFDFD4F8),
        outline = Color(0xFFD2C7EC),
        outlineVariant = Color(0xFFE4DBF7),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
    )

    AccentTheme.AMBER -> lightColorScheme(
        primary = Color(0xFFB45309),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFEF3C7),
        onPrimaryContainer = Color(0xFF78350F),
        secondary = Color(0xFFD97706),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFFEDD5),
        onSecondaryContainer = Color(0xFF7C2D12),
        background = Color(0xFFFDF9F3),
        onBackground = Color(0xFF1C1917),
        surface = Color(0xFFFDF9F3),
        onSurface = Color(0xFF1C1917),
        surfaceVariant = Color(0xFFF5ECE0),
        onSurfaceVariant = Color(0xFF57534E),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFFFCF7),
        surfaceContainer = Color(0xFFF9F2E8),
        surfaceContainerHigh = Color(0xFFF2E8DA),
        surfaceContainerHighest = Color(0xFFEBE0CF),
        outline = Color(0xFFE0D2BE),
        outlineVariant = Color(0xFFEDE2D3),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
    )

    AccentTheme.ROSE -> lightColorScheme(
        primary = Color(0xFFBE123C),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE4E6),
        onPrimaryContainer = Color(0xFF881337),
        secondary = Color(0xFFE11D48),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFFCE7F3),
        onSecondaryContainer = Color(0xFF831843),
        background = Color(0xFFFFF6F8),
        onBackground = Color(0xFF1F1218),
        surface = Color(0xFFFFF6F8),
        onSurface = Color(0xFF1F1218),
        surfaceVariant = Color(0xFFF8E6EB),
        onSurfaceVariant = Color(0xFF644B54),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFFF9FA),
        surfaceContainer = Color(0xFFFCEEF2),
        surfaceContainerHigh = Color(0xFFF7E2E8),
        surfaceContainerHighest = Color(0xFFF2D6DE),
        outline = Color(0xFFE7C5D0),
        outlineVariant = Color(0xFFF3DAE2),
        error = Color(0xFFDC2626),
        errorContainer = Color(0xFFFEE2E2),
        onErrorContainer = Color(0xFF7F1D1D),
    )
}

private fun darkSchemeFor(accent: AccentTheme): ColorScheme = when (accent) {
    AccentTheme.SAPPHIRE -> darkColorScheme(
        primary = Color(0xFF60A5FA),
        onPrimary = Color(0xFF06204A),
        primaryContainer = Color(0xFF16356A),
        onPrimaryContainer = Color(0xFFD8E9FF),
        secondary = Color(0xFF38BDF8),
        onSecondary = Color(0xFF04253B),
        secondaryContainer = Color(0xFF113857),
        onSecondaryContainer = Color(0xFFC8EEFF),
        tertiary = Color(0xFF7DD3FC),
        background = Color(0xFF080E1B),
        onBackground = Color(0xFFF1F5F9),
        surface = Color(0xFF080E1B),
        onSurface = Color(0xFFF1F5F9),
        surfaceVariant = Color(0xFF1B2942),
        onSurfaceVariant = Color(0xFF94A3B8),
        surfaceContainerLowest = Color(0xFF060B15),
        surfaceContainerLow = Color(0xFF0F182B),
        surfaceContainer = Color(0xFF132038),
        surfaceContainerHigh = Color(0xFF192946),
        surfaceContainerHighest = Color(0xFF213456),
        outline = Color(0xFF2B3F66),
        outlineVariant = Color(0xFF1F3050),
        error = Color(0xFFF87171),
        errorContainer = Color(0xFF451219),
        onErrorContainer = Color(0xFFFECACA),
    )

    AccentTheme.EMERALD -> darkColorScheme(
        primary = Color(0xFF34D399),
        onPrimary = Color(0xFF032C1E),
        primaryContainer = Color(0xFF0B3F2E),
        onPrimaryContainer = Color(0xFFD1FAE5),
        secondary = Color(0xFF2DD4BF),
        onSecondary = Color(0xFF042F2E),
        secondaryContainer = Color(0xFF0D4441),
        onSecondaryContainer = Color(0xFFCCFBF1),
        background = Color(0xFF071310),
        onBackground = Color(0xFFECFDF5),
        surface = Color(0xFF071310),
        onSurface = Color(0xFFECFDF5),
        surfaceVariant = Color(0xFF163029),
        onSurfaceVariant = Color(0xFF94B0A6),
        surfaceContainerLowest = Color(0xFF050E0C),
        surfaceContainerLow = Color(0xFF0D1E19),
        surfaceContainer = Color(0xFF112721),
        surfaceContainerHigh = Color(0xFF17322B),
        surfaceContainerHighest = Color(0xFF1E3E35),
        outline = Color(0xFF284D42),
        outlineVariant = Color(0xFF1B3930),
        error = Color(0xFFF87171),
        errorContainer = Color(0xFF451219),
        onErrorContainer = Color(0xFFFECACA),
    )

    AccentTheme.AMETHYST -> darkColorScheme(
        primary = Color(0xFFA78BFA),
        onPrimary = Color(0xFF23084E),
        primaryContainer = Color(0xFF361C69),
        onPrimaryContainer = Color(0xFFEDE9FE),
        secondary = Color(0xFFC084FC),
        onSecondary = Color(0xFF2D0A4E),
        secondaryContainer = Color(0xFF441B69),
        onSecondaryContainer = Color(0xFFF3E8FF),
        background = Color(0xFF0D0A1A),
        onBackground = Color(0xFFF5F3FF),
        surface = Color(0xFF0D0A1A),
        onSurface = Color(0xFFF5F3FF),
        surfaceVariant = Color(0xFF241D3F),
        onSurfaceVariant = Color(0xFFA69DC4),
        surfaceContainerLowest = Color(0xFF090712),
        surfaceContainerLow = Color(0xFF151029),
        surfaceContainer = Color(0xFF1B1534),
        surfaceContainerHigh = Color(0xFF231C42),
        surfaceContainerHighest = Color(0xFF2C2452),
        outline = Color(0xFF3B316B),
        outlineVariant = Color(0xFF2A224F),
        error = Color(0xFFF87171),
        errorContainer = Color(0xFF451219),
        onErrorContainer = Color(0xFFFECACA),
    )

    AccentTheme.AMBER -> darkColorScheme(
        primary = Color(0xFFFBBF24),
        onPrimary = Color(0xFF3A1C03),
        primaryContainer = Color(0xFF522E09),
        onPrimaryContainer = Color(0xFFFEF3C7),
        secondary = Color(0xFFFB923C),
        onSecondary = Color(0xFF3B1704),
        secondaryContainer = Color(0xFF57260C),
        onSecondaryContainer = Color(0xFFFFEDD5),
        background = Color(0xFF130F0A),
        onBackground = Color(0xFFFAFAF9),
        surface = Color(0xFF130F0A),
        onSurface = Color(0xFFFAFAF9),
        surfaceVariant = Color(0xFF2E251B),
        onSurfaceVariant = Color(0xFFB5A99B),
        surfaceContainerLowest = Color(0xFF0D0A07),
        surfaceContainerLow = Color(0xFF1C1610),
        surfaceContainer = Color(0xFF241D15),
        surfaceContainerHigh = Color(0xFF2E251B),
        surfaceContainerHighest = Color(0xFF392E22),
        outline = Color(0xFF4F4030),
        outlineVariant = Color(0xFF3B3023),
        error = Color(0xFFF87171),
        errorContainer = Color(0xFF451219),
        onErrorContainer = Color(0xFFFECACA),
    )

    AccentTheme.ROSE -> darkColorScheme(
        primary = Color(0xFFFB7185),
        onPrimary = Color(0xFF430819),
        primaryContainer = Color(0xFF5F1429),
        onPrimaryContainer = Color(0xFFFFE4E6),
        secondary = Color(0xFFF472B6),
        onSecondary = Color(0xFF420A27),
        secondaryContainer = Color(0xFF5E163B),
        onSecondaryContainer = Color(0xFFFCE7F3),
        background = Color(0xFF150A10),
        onBackground = Color(0xFFFFF1F2),
        surface = Color(0xFF150A10),
        onSurface = Color(0xFFFFF1F2),
        surfaceVariant = Color(0xFF321B26),
        onSurfaceVariant = Color(0xFFC2A0AE),
        surfaceContainerLowest = Color(0xFF0F070B),
        surfaceContainerLow = Color(0xFF1F1018),
        surfaceContainer = Color(0xFF28151F),
        surfaceContainerHigh = Color(0xFF321B27),
        surfaceContainerHighest = Color(0xFF3E2231),
        outline = Color(0xFF553043),
        outlineVariant = Color(0xFF3F2332),
        error = Color(0xFFF87171),
        errorContainer = Color(0xFF451219),
        onErrorContainer = Color(0xFFFECACA),
    )
}

private fun paletteFor(accent: AccentTheme, dark: Boolean): AppPalette {
    val hero = when (accent) {
        AccentTheme.SAPPHIRE -> if (dark) {
            Triple(listOf(Color(0xFF0A2458), Color(0xFF1449A8), Color(0xFF0284C7)), Color(0xFF38BDF8), Color(0xFF818CF8))
        } else {
            Triple(listOf(Color(0xFF0B2E78), Color(0xFF155CC9), Color(0xFF0EA5E9)), Color(0xFF7DD3FC), Color(0xFFA5F3FC))
        }

        AccentTheme.EMERALD -> if (dark) {
            Triple(listOf(Color(0xFF063B2D), Color(0xFF057A55), Color(0xFF0D9488)), Color(0xFF34D399), Color(0xFFFBBF24))
        } else {
            Triple(listOf(Color(0xFF064E3B), Color(0xFF059669), Color(0xFF14B8A6)), Color(0xFF6EE7B7), Color(0xFFFDE68A))
        }

        AccentTheme.AMETHYST -> if (dark) {
            Triple(listOf(Color(0xFF2E1065), Color(0xFF5B21B6), Color(0xFF9333EA)), Color(0xFFC084FC), Color(0xFF38BDF8))
        } else {
            Triple(listOf(Color(0xFF3B0764), Color(0xFF6D28D9), Color(0xFFA855F7)), Color(0xFFD8B4FE), Color(0xFF93C5FD))
        }

        AccentTheme.AMBER -> if (dark) {
            Triple(listOf(Color(0xFF592507), Color(0xFFB45309), Color(0xFFD97706)), Color(0xFFFCD34D), Color(0xFFFB923C))
        } else {
            Triple(listOf(Color(0xFF78350F), Color(0xFFD97706), Color(0xFFF59E0B)), Color(0xFFFDE68A), Color(0xFFFDBA74))
        }

        AccentTheme.ROSE -> if (dark) {
            Triple(listOf(Color(0xFF5C0D26), Color(0xFFBE123C), Color(0xFFE11D48)), Color(0xFFFDA4AF), Color(0xFFF472B6))
        } else {
            Triple(listOf(Color(0xFF881337), Color(0xFFE11D48), Color(0xFFFB7185)), Color(0xFFFECDD3), Color(0xFFFBCFE8))
        }
    }

    val scheme = if (dark) darkSchemeFor(accent) else lightSchemeFor(accent)
    return if (dark) {
        AppPalette(
            isDark = true,
            accent = accent,
            heroGradient = hero.first,
            heroGlowPrimary = hero.second,
            heroGlowSecondary = hero.third,
            cardSurface = scheme.surfaceContainerLow,
            cardSurfaceElevated = scheme.surfaceContainer,
            cardBorder = scheme.outlineVariant.copy(alpha = 0.9f),
            subtleDivider = scheme.outlineVariant.copy(alpha = 0.65f),
            income = Color(0xFF34D399),
            incomeContainer = Color(0xFF0A2E23),
            expense = Color(0xFFFB7185),
            expenseContainer = Color(0xFF3A1322),
            transfer = Color(0xFF60A5FA),
            transferContainer = Color(0xFF132A4E),
            warning = Color(0xFFFBBF24),
            warningContainer = Color(0xFF3A290B),
            critical = Color(0xFFF87171),
            criticalContainer = Color(0xFF411419),
            track = scheme.surfaceContainerHighest,
            categoryColors = JewelDark,
        )
    } else {
        AppPalette(
            isDark = false,
            accent = accent,
            heroGradient = hero.first,
            heroGlowPrimary = hero.second,
            heroGlowSecondary = hero.third,
            cardSurface = Color.White,
            cardSurfaceElevated = Color.White,
            cardBorder = scheme.outlineVariant,
            subtleDivider = scheme.outlineVariant.copy(alpha = 0.7f),
            income = Color(0xFF059669),
            incomeContainer = Color(0xFFDCFCE7),
            expense = Color(0xFFE11D48),
            expenseContainer = Color(0xFFFFE4E6),
            transfer = Color(0xFF2563EB),
            transferContainer = Color(0xFFDBEAFE),
            warning = Color(0xFFD97706),
            warningContainer = Color(0xFFFEF3C7),
            critical = Color(0xFFDC2626),
            criticalContainer = Color(0xFFFEE2E2),
            track = scheme.surfaceContainerHigh,
            categoryColors = JewelLight,
        )
    }
}

private val AppTypography = Typography(
    displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalPalette = staticCompositionLocalOf { paletteFor(AccentTheme.SAPPHIRE, false) }
val LocalChart = staticCompositionLocalOf {
    ChartColors(Color(0xFF059669), Color(0xFFE11D48), Color(0xFFD97706), Color(0xFFDC2626), Color(0xFFE4EEFA))
}
val LocalHideAmounts = compositionLocalOf { false }

@Composable
fun resolveDarkTheme(mode: ThemeMode): Boolean = when (mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun AppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentTheme: AccentTheme = AccentTheme.SAPPHIRE,
    hideAmounts: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = resolveDarkTheme(themeMode)
    val scheme = if (dark) darkSchemeFor(accentTheme) else lightSchemeFor(accentTheme)
    val palette = paletteFor(accentTheme, dark)
    val chart = ChartColors(palette.income, palette.expense, palette.warning, palette.critical, palette.track)
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalChart provides chart,
        LocalHideAmounts provides hideAmounts,
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
