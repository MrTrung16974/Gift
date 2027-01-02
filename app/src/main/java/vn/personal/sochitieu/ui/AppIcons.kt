package vn.personal.sochitieu.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import vn.personal.sochitieu.domain.foldVietnamese

/** Bộ biểu tượng vector gọn nhẹ tự vẽ (không cần kéo thêm material-icons-extended). */
object AppIcons {
    private fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private val stroke = SolidColor(Color.Black)

    val Wallet: ImageVector by lazy {
        strokeIcon("Wallet") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 7f)
                curveTo(3f, 5.9f, 3.9f, 5f, 5f, 5f)
                horizontalLineTo(19f)
                curveTo(20.1f, 5f, 21f, 5.9f, 21f, 7f)
                verticalLineTo(17f)
                curveTo(21f, 18.1f, 20.1f, 19f, 19f, 19f)
                horizontalLineTo(5f)
                curveTo(3.9f, 19f, 3f, 18.1f, 3f, 17f)
                close()
                moveTo(15f, 10f)
                horizontalLineTo(21f)
                verticalLineTo(14f)
                horizontalLineTo(15f)
                curveTo(13.9f, 14f, 13f, 13.1f, 13f, 12f)
                curveTo(13f, 10.9f, 13.9f, 10f, 15f, 10f)
                close()
            }
            path(fill = stroke) {
                moveTo(16.2f, 12f)
                arcTo(1f, 1f, 0f, true, true, 14.2f, 12f)
                arcTo(1f, 1f, 0f, true, true, 16.2f, 12f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(2f, 12f)
                curveTo(4.5f, 7.5f, 8f, 5.5f, 12f, 5.5f)
                curveTo(16f, 5.5f, 19.5f, 7.5f, 22f, 12f)
                curveTo(19.5f, 16.5f, 16f, 18.5f, 12f, 18.5f)
                curveTo(8f, 18.5f, 4.5f, 16.5f, 2f, 12f)
                close()
                moveTo(15f, 12f)
                arcTo(3f, 3f, 0f, true, true, 9f, 12f)
                arcTo(3f, 3f, 0f, true, true, 15f, 12f)
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 3f)
                lineTo(21f, 21f)
                moveTo(10.6f, 10.6f)
                arcTo(3f, 3f, 0f, false, false, 13.4f, 13.4f)
                moveTo(9.9f, 5.7f)
                curveTo(10.6f, 5.55f, 11.3f, 5.5f, 12f, 5.5f)
                curveTo(16f, 5.5f, 19.5f, 7.5f, 22f, 12f)
                curveTo(21.2f, 13.4f, 20.2f, 14.6f, 19.1f, 15.6f)
                moveTo(6.3f, 7.3f)
                curveTo(4.6f, 8.5f, 3.1f, 10.1f, 2f, 12f)
                curveTo(4.5f, 16.5f, 8f, 18.5f, 12f, 18.5f)
                curveTo(13.6f, 18.5f, 15.1f, 18.1f, 16.5f, 17.4f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(18f, 11f)
                arcTo(7f, 7f, 0f, true, true, 4f, 11f)
                arcTo(7f, 7f, 0f, true, true, 18f, 11f)
                moveTo(20.5f, 20.5f)
                lineTo(16.2f, 16.2f)
            }
        }
    }

    val ArrowDownLeft: ImageVector by lazy {
        strokeIcon("ArrowDownLeft") {
            path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(17f, 7f)
                lineTo(7f, 17f)
                moveTo(15f, 17f)
                horizontalLineTo(7f)
                verticalLineTo(9f)
            }
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        strokeIcon("ArrowUpRight") {
            path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(7f, 17f)
                lineTo(17f, 7f)
                moveTo(9f, 7f)
                horizontalLineTo(17f)
                verticalLineTo(15f)
            }
        }
    }

    val SwapHorizontal: ImageVector by lazy {
        strokeIcon("SwapHorizontal") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 9f)
                horizontalLineTo(20f)
                moveTo(16f, 5f)
                lineTo(20f, 9f)
                lineTo(16f, 13f)
                moveTo(20f, 15f)
                horizontalLineTo(4f)
                moveTo(8f, 11f)
                lineTo(4f, 15f)
                lineTo(8f, 19f)
            }
        }
    }

    val Target: ImageVector by lazy {
        strokeIcon("Target") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(21f, 12f)
                arcTo(9f, 9f, 0f, true, true, 3f, 12f)
                arcTo(9f, 9f, 0f, true, true, 21f, 12f)
                moveTo(17f, 12f)
                arcTo(5f, 5f, 0f, true, true, 7f, 12f)
                arcTo(5f, 5f, 0f, true, true, 17f, 12f)
            }
            path(fill = stroke) {
                moveTo(13.5f, 12f)
                arcTo(1.5f, 1.5f, 0f, true, true, 10.5f, 12f)
                arcTo(1.5f, 1.5f, 0f, true, true, 13.5f, 12f)
            }
        }
    }

    val CalendarCheck: ImageVector by lazy {
        strokeIcon("CalendarCheck") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 5f)
                horizontalLineTo(19f)
                curveTo(20.1f, 5f, 21f, 5.9f, 21f, 7f)
                verticalLineTo(19f)
                curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
                horizontalLineTo(5f)
                curveTo(3.9f, 21f, 3f, 20.1f, 3f, 19f)
                verticalLineTo(7f)
                curveTo(3f, 5.9f, 3.9f, 5f, 5f, 5f)
                close()
                moveTo(8f, 3f)
                verticalLineTo(6.5f)
                moveTo(16f, 3f)
                verticalLineTo(6.5f)
                moveTo(3f, 9.5f)
                horizontalLineTo(21f)
                moveTo(9f, 15f)
                lineTo(11f, 17f)
                lineTo(15.5f, 12.5f)
            }
        }
    }

    val ChartBar: ImageVector by lazy {
        strokeIcon("ChartBar") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 20f)
                horizontalLineTo(20f)
                moveTo(7f, 16f)
                verticalLineTo(11f)
                moveTo(12f, 16f)
                verticalLineTo(6f)
                moveTo(17f, 16f)
                verticalLineTo(9f)
            }
        }
    }

    val ShieldLock: ImageVector by lazy {
        strokeIcon("ShieldLock") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3f)
                lineTo(19f, 6f)
                verticalLineTo(11.5f)
                curveTo(19f, 16f, 16f, 19.6f, 12f, 21f)
                curveTo(8f, 19.6f, 5f, 16f, 5f, 11.5f)
                verticalLineTo(6f)
                close()
                moveTo(9.5f, 12f)
                lineTo(11.3f, 13.8f)
                lineTo(14.8f, 10.3f)
            }
        }
    }

    val Fingerprint: ImageVector by lazy {
        strokeIcon("Fingerprint") {
            path(stroke = stroke, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 11f)
                verticalLineTo(16f)
                moveTo(9f, 11f)
                curveTo(9f, 9.3f, 10.3f, 8f, 12f, 8f)
                curveTo(13.7f, 8f, 15f, 9.3f, 15f, 11f)
                verticalLineTo(14.5f)
                moveTo(6.2f, 13.5f)
                curveTo(6.1f, 12.7f, 6f, 11.9f, 6f, 11f)
                curveTo(6f, 7.7f, 8.7f, 5f, 12f, 5f)
                curveTo(15.3f, 5f, 18f, 7.7f, 18f, 11f)
                curveTo(18f, 13.8f, 17.4f, 16.2f, 16.5f, 18f)
                moveTo(9f, 14.5f)
                curveTo(9f, 16.5f, 8.6f, 18.2f, 8f, 19.5f)
                moveTo(12.2f, 19f)
                curveTo(12.1f, 19.4f, 12f, 19.7f, 11.8f, 20f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        strokeIcon("Backspace") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(9f, 6f)
                horizontalLineTo(19f)
                curveTo(20.1f, 6f, 21f, 6.9f, 21f, 8f)
                verticalLineTo(16f)
                curveTo(21f, 17.1f, 20.1f, 18f, 19f, 18f)
                horizontalLineTo(9f)
                lineTo(3.5f, 12f)
                close()
                moveTo(12f, 9.5f)
                lineTo(17f, 14.5f)
                moveTo(17f, 9.5f)
                lineTo(12f, 14.5f)
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        strokeIcon("Sparkles") {
            path(fill = stroke, pathFillType = PathFillType.NonZero) {
                moveTo(12f, 2.5f)
                lineTo(13.8f, 8.2f)
                lineTo(19.5f, 10f)
                lineTo(13.8f, 11.8f)
                lineTo(12f, 17.5f)
                lineTo(10.2f, 11.8f)
                lineTo(4.5f, 10f)
                lineTo(10.2f, 8.2f)
                close()
                moveTo(18.5f, 15f)
                lineTo(19.3f, 17.4f)
                lineTo(21.7f, 18.2f)
                lineTo(19.3f, 19f)
                lineTo(18.5f, 21.4f)
                lineTo(17.7f, 19f)
                lineTo(15.3f, 18.2f)
                lineTo(17.7f, 17.4f)
                close()
            }
        }
    }

    val Food: ImageVector by lazy {
        strokeIcon("Food") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 11f)
                horizontalLineTo(16f)
                verticalLineTo(15f)
                curveTo(16f, 17.8f, 13.8f, 20f, 11f, 20f)
                horizontalLineTo(9f)
                curveTo(6.2f, 20f, 4f, 17.8f, 4f, 15f)
                close()
                moveTo(16f, 12f)
                horizontalLineTo(18.5f)
                curveTo(19.9f, 12f, 21f, 13.1f, 21f, 14.5f)
                curveTo(21f, 15.9f, 19.9f, 17f, 18.5f, 17f)
                horizontalLineTo(16f)
                moveTo(7.5f, 5f)
                curveTo(7.5f, 6.2f, 8.5f, 6.8f, 8.5f, 8f)
                moveTo(11.5f, 5f)
                curveTo(11.5f, 6.2f, 12.5f, 6.8f, 12.5f, 8f)
            }
        }
    }

    val Transport: ImageVector by lazy {
        strokeIcon("Transport") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 11f)
                lineTo(6.8f, 6.5f)
                curveTo(7.1f, 5.6f, 7.9f, 5f, 8.9f, 5f)
                horizontalLineTo(15.1f)
                curveTo(16.1f, 5f, 16.9f, 5.6f, 17.2f, 6.5f)
                lineTo(19f, 11f)
                moveTo(3.5f, 11f)
                horizontalLineTo(20.5f)
                verticalLineTo(16.5f)
                curveTo(20.5f, 17.1f, 20f, 17.5f, 19.5f, 17.5f)
                horizontalLineTo(4.5f)
                curveTo(4f, 17.5f, 3.5f, 17.1f, 3.5f, 16.5f)
                close()
                moveTo(6f, 17.5f)
                verticalLineTo(19.5f)
                moveTo(18f, 17.5f)
                verticalLineTo(19.5f)
            }
            path(fill = stroke) {
                moveTo(8f, 14f)
                arcTo(1f, 1f, 0f, true, true, 6f, 14f)
                arcTo(1f, 1f, 0f, true, true, 8f, 14f)
                moveTo(18f, 14f)
                arcTo(1f, 1f, 0f, true, true, 16f, 14f)
                arcTo(1f, 1f, 0f, true, true, 18f, 14f)
            }
        }
    }

    val ShoppingBag: ImageVector by lazy {
        strokeIcon("ShoppingBag") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 8f)
                horizontalLineTo(18f)
                lineTo(19f, 20f)
                horizontalLineTo(5f)
                close()
                moveTo(9f, 8f)
                verticalLineTo(6.5f)
                curveTo(9f, 4.8f, 10.3f, 3.5f, 12f, 3.5f)
                curveTo(13.7f, 3.5f, 15f, 4.8f, 15f, 6.5f)
                verticalLineTo(8f)
            }
        }
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("Bolt") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(13f, 2.5f)
                lineTo(5.5f, 13f)
                horizontalLineTo(12f)
                lineTo(11f, 21.5f)
                lineTo(18.5f, 11f)
                horizontalLineTo(12f)
                close()
            }
        }
    }

    val Heart: ImageVector by lazy {
        strokeIcon("Heart") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 20f)
                curveTo(12f, 20f, 4f, 14.8f, 4f, 9.2f)
                curveTo(4f, 6.7f, 6f, 5f, 8.3f, 5f)
                curveTo(9.9f, 5f, 11.2f, 5.9f, 12f, 7.1f)
                curveTo(12.8f, 5.9f, 14.1f, 5f, 15.7f, 5f)
                curveTo(18f, 5f, 20f, 6.7f, 20f, 9.2f)
                curveTo(20f, 14.8f, 12f, 20f, 12f, 20f)
                close()
            }
        }
    }

    val Entertainment: ImageVector by lazy {
        strokeIcon("Entertainment") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3.5f)
                lineTo(14.6f, 8.8f)
                lineTo(20.5f, 9.6f)
                lineTo(16.2f, 13.8f)
                lineTo(17.2f, 19.6f)
                lineTo(12f, 16.9f)
                lineTo(6.8f, 19.6f)
                lineTo(7.8f, 13.8f)
                lineTo(3.5f, 9.6f)
                lineTo(9.4f, 8.8f)
                close()
            }
        }
    }

    val Home: ImageVector by lazy {
        strokeIcon("Home") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3.5f, 11f)
                lineTo(12f, 3.5f)
                lineTo(20.5f, 11f)
                moveTo(5.5f, 9.5f)
                verticalLineTo(19.5f)
                horizontalLineTo(18.5f)
                verticalLineTo(9.5f)
                moveTo(10f, 19.5f)
                verticalLineTo(14f)
                horizontalLineTo(14f)
                verticalLineTo(19.5f)
            }
        }
    }

    val Tag: ImageVector by lazy {
        strokeIcon("Tag") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3.5f, 11.5f)
                verticalLineTo(4.5f)
                horizontalLineTo(10.5f)
                lineTo(20f, 14f)
                lineTo(13f, 21f)
                close()
            }
            path(fill = stroke) {
                moveTo(8.5f, 8.5f)
                arcTo(1.2f, 1.2f, 0f, true, true, 6.1f, 8.5f)
                arcTo(1.2f, 1.2f, 0f, true, true, 8.5f, 8.5f)
            }
        }
    }

    val Bank: ImageVector by lazy {
        strokeIcon("Bank") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 9.5f)
                lineTo(12f, 4f)
                lineTo(21f, 9.5f)
                close()
                moveTo(5f, 10f)
                verticalLineTo(17.5f)
                moveTo(9.5f, 10f)
                verticalLineTo(17.5f)
                moveTo(14.5f, 10f)
                verticalLineTo(17.5f)
                moveTo(19f, 10f)
                verticalLineTo(17.5f)
                moveTo(3f, 19.5f)
                horizontalLineTo(21f)
            }
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 16f)
                verticalLineTo(10.5f)
                curveTo(6f, 7.2f, 8.7f, 4.5f, 12f, 4.5f)
                curveTo(15.3f, 4.5f, 18f, 7.2f, 18f, 10.5f)
                verticalLineTo(16f)
                lineTo(20f, 18f)
                horizontalLineTo(4f)
                close()
                moveTo(10f, 18.5f)
                curveTo(10.4f, 19.6f, 11.1f, 20.2f, 12f, 20.2f)
                curveTo(12.9f, 20.2f, 13.6f, 19.6f, 14f, 18.5f)
            }
        }
    }

    val Palette: ImageVector by lazy {
        strokeIcon("Palette") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3.5f)
                curveTo(7.3f, 3.5f, 3.5f, 7.3f, 3.5f, 12f)
                curveTo(3.5f, 16.7f, 7.3f, 20.5f, 12f, 20.5f)
                curveTo(13.2f, 20.5f, 14f, 19.7f, 14f, 18.7f)
                curveTo(14f, 18.1f, 13.8f, 17.6f, 13.5f, 17.2f)
                curveTo(13.2f, 16.8f, 13.4f, 16f, 14.1f, 16f)
                horizontalLineTo(16.2f)
                curveTo(18.9f, 16f, 20.5f, 14.1f, 20.5f, 11.6f)
                curveTo(20.5f, 7.1f, 16.7f, 3.5f, 12f, 3.5f)
                close()
            }
            path(fill = stroke) {
                moveTo(8.5f, 11f)
                arcTo(1.1f, 1.1f, 0f, true, true, 6.3f, 11f)
                arcTo(1.1f, 1.1f, 0f, true, true, 8.5f, 11f)
                moveTo(11.3f, 8f)
                arcTo(1.1f, 1.1f, 0f, true, true, 9.1f, 8f)
                arcTo(1.1f, 1.1f, 0f, true, true, 11.3f, 8f)
                moveTo(15.5f, 8.5f)
                arcTo(1.1f, 1.1f, 0f, true, true, 13.3f, 8.5f)
                arcTo(1.1f, 1.1f, 0f, true, true, 15.5f, 8.5f)
            }
        }
    }

    val BackupCloud: ImageVector by lazy {
        strokeIcon("BackupCloud") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f)
                verticalLineTo(14f)
                moveTo(8.5f, 10.5f)
                lineTo(12f, 14f)
                lineTo(15.5f, 10.5f)
                moveTo(4.5f, 15.5f)
                verticalLineTo(18f)
                curveTo(4.5f, 19.1f, 5.4f, 20f, 6.5f, 20f)
                horizontalLineTo(17.5f)
                curveTo(18.6f, 20f, 19.5f, 19.1f, 19.5f, 18f)
                verticalLineTo(15.5f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        strokeIcon("Camera") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 8f)
                horizontalLineTo(7f)
                lineTo(8.5f, 5.5f)
                horizontalLineTo(15.5f)
                lineTo(17f, 8f)
                horizontalLineTo(20f)
                curveTo(20.6f, 8f, 21f, 8.4f, 21f, 9f)
                verticalLineTo(18f)
                curveTo(21f, 18.6f, 20.6f, 19f, 20f, 19f)
                horizontalLineTo(4f)
                curveTo(3.4f, 19f, 3f, 18.6f, 3f, 18f)
                verticalLineTo(9f)
                curveTo(3f, 8.4f, 3.4f, 8f, 4f, 8f)
                close()
                moveTo(15.5f, 13.5f)
                arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 13.5f)
                arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 13.5f)
            }
        }
    }

    val Photo: ImageVector by lazy {
        strokeIcon("Photo") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 5f)
                horizontalLineTo(20f)
                verticalLineTo(19f)
                horizontalLineTo(4f)
                close()
                moveTo(4.5f, 16f)
                lineTo(9.5f, 11f)
                lineTo(13.5f, 15f)
                lineTo(16f, 12.5f)
                lineTo(19.5f, 16f)
            }
            path(fill = stroke) {
                moveTo(10f, 8.8f)
                arcTo(1.2f, 1.2f, 0f, true, true, 7.6f, 8.8f)
                arcTo(1.2f, 1.2f, 0f, true, true, 10f, 8.8f)
            }
        }
    }

    val UserCard: ImageVector by lazy {
        strokeIcon("UserCard") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(15.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, true, true, 8.5f, 8f)
                arcTo(3.5f, 3.5f, 0f, true, true, 15.5f, 8f)
                moveTo(5f, 19.5f)
                curveTo(5.6f, 16.2f, 8.5f, 14.5f, 12f, 14.5f)
                curveTo(15.5f, 14.5f, 18.4f, 16.2f, 19f, 19.5f)
            }
        }
    }

    val DocumentText: ImageVector by lazy {
        strokeIcon("DocumentText") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(6f, 3.5f)
                horizontalLineTo(14f)
                lineTo(18.5f, 8f)
                verticalLineTo(20.5f)
                horizontalLineTo(6f)
                close()
                moveTo(14f, 3.5f)
                verticalLineTo(8f)
                horizontalLineTo(18.5f)
                moveTo(9f, 12f)
                horizontalLineTo(15f)
                moveTo(9f, 15.5f)
                horizontalLineTo(13.5f)
            }
        }
    }

    val EditPen: ImageVector by lazy {
        strokeIcon("EditPen") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 20f)
                lineTo(5.5f, 14.5f)
                lineTo(15.5f, 4.5f)
                curveTo(16.3f, 3.7f, 17.7f, 3.7f, 18.5f, 4.5f)
                lineTo(19.5f, 5.5f)
                curveTo(20.3f, 6.3f, 20.3f, 7.7f, 19.5f, 8.5f)
                lineTo(9.5f, 18.5f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4.5f, 7f)
                horizontalLineTo(19.5f)
                moveTo(9f, 7f)
                verticalLineTo(4.8f)
                horizontalLineTo(15f)
                verticalLineTo(7f)
                moveTo(6.5f, 7f)
                lineTo(7.5f, 19.5f)
                horizontalLineTo(16.5f)
                lineTo(17.5f, 7f)
                moveTo(10f, 11f)
                verticalLineTo(16f)
                moveTo(14f, 11f)
                verticalLineTo(16f)
            }
        }
    }

    val Sliders: ImageVector by lazy {
        strokeIcon("Sliders") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(4f, 7f)
                horizontalLineTo(10f)
                moveTo(14f, 7f)
                horizontalLineTo(20f)
                moveTo(14f, 7f)
                arcTo(2f, 2f, 0f, true, true, 10f, 7f)
                arcTo(2f, 2f, 0f, true, true, 14f, 7f)
                moveTo(4f, 17f)
                horizontalLineTo(8f)
                moveTo(12f, 17f)
                horizontalLineTo(20f)
                moveTo(12f, 17f)
                arcTo(2f, 2f, 0f, true, true, 8f, 17f)
                arcTo(2f, 2f, 0f, true, true, 12f, 17f)
            }
        }
    }

    /** Biểu tượng tích lũy / gửi tiết kiệm (hũ tiền và đồng xu). */
    val Savings: ImageVector by lazy {
        strokeIcon("Savings") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                // Thân hũ / ống tiết kiệm
                moveTo(5.5f, 13.5f)
                curveTo(5.5f, 10.2f, 8.2f, 8.5f, 12f, 8.5f)
                curveTo(15.8f, 8.5f, 18.5f, 10.2f, 18.5f, 13.5f)
                curveTo(18.5f, 17.2f, 16f, 20f, 12f, 20f)
                curveTo(8f, 20f, 5.5f, 17.2f, 5.5f, 13.5f)
                close()
                // Khe nhét tiền
                moveTo(9.5f, 12.2f)
                horizontalLineTo(14.5f)
                // Đồng xu phía trên
                moveTo(14.3f, 5.2f)
                arcTo(2.3f, 2.3f, 0f, true, true, 9.7f, 5.2f)
                arcTo(2.3f, 2.3f, 0f, true, true, 14.3f, 5.2f)
            }
        }
    }

    /** Biểu tượng mục tiêu tích lũy (cờ mốc). */
    val Flag: ImageVector by lazy {
        strokeIcon("Flag") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5.5f, 20.5f)
                verticalLineTo(4f)
                moveTo(5.5f, 4.5f)
                horizontalLineTo(16.5f)
                curveTo(17.8f, 4.5f, 18.5f, 5.3f, 18.5f, 6.4f)
                verticalLineTo(11.6f)
                curveTo(18.5f, 12.7f, 17.8f, 13.5f, 16.5f, 13.5f)
                horizontalLineTo(5.5f)
            }
        }
    }

    /** Biểu tượng chia tiền nhóm (nhiều người). */
    val Users: ImageVector by lazy {
        strokeIcon("Users") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                // Người chính
                moveTo(12.2f, 8.2f)
                arcTo(3.2f, 3.2f, 0f, true, true, 5.8f, 8.2f)
                arcTo(3.2f, 3.2f, 0f, true, true, 12.2f, 8.2f)
                moveTo(3f, 19f)
                curveTo(3.5f, 16f, 6f, 14.2f, 9f, 14.2f)
                curveTo(12f, 14.2f, 14.5f, 16f, 15f, 19f)
                // Người thứ hai bên phải
                moveTo(15.2f, 6.2f)
                curveTo(16.8f, 6.5f, 18f, 7.8f, 18f, 9.4f)
                curveTo(18f, 10.9f, 16.9f, 12.1f, 15.4f, 12.4f)
                moveTo(16.8f, 14.6f)
                curveTo(18.9f, 15.2f, 20.5f, 16.8f, 21f, 19f)
            }
        }
    }

    /** Biểu tượng biên lai / hóa đơn chia sẻ. */
    val Receipt: ImageVector by lazy {
        strokeIcon("Receipt") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5.5f, 4f)
                curveTo(5.5f, 3.4f, 6f, 3f, 6.5f, 3f)
                horizontalLineTo(17.5f)
                curveTo(18f, 3f, 18.5f, 3.4f, 18.5f, 4f)
                verticalLineTo(20.5f)
                lineTo(15.5f, 18.5f)
                lineTo(12f, 20.5f)
                lineTo(8.5f, 18.5f)
                lineTo(5.5f, 20.5f)
                close()
                moveTo(8.8f, 8.2f)
                horizontalLineTo(15.2f)
                moveTo(8.8f, 11.8f)
                horizontalLineTo(15.2f)
                moveTo(8.8f, 15.2f)
                horizontalLineTo(12.6f)
            }
        }
    }

    /** Biểu tượng chia kế hoạch (biểu đồ tròn). */
    val PieChart: ImageVector by lazy {
        strokeIcon("PieChart") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 3.5f)
                verticalLineTo(12f)
                horizontalLineTo(20.5f)
                curveTo(20.5f, 16.7f, 16.7f, 20.5f, 12f, 20.5f)
                curveTo(7.3f, 20.5f, 3.5f, 16.7f, 3.5f, 12f)
                curveTo(3.5f, 7.3f, 7.3f, 3.5f, 12f, 3.5f)
                close()
                moveTo(14.8f, 4.2f)
                curveTo(17.5f, 5f, 19.5f, 7f, 20.2f, 9.5f)
                horizontalLineTo(14.8f)
                close()
            }
        }
    }

    /** Biểu tượng đối chiếu cân bằng số dư. */
    val Scale: ImageVector by lazy {
        strokeIcon("Scale") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 4f)
                verticalLineTo(20f)
                moveTo(7.5f, 20f)
                horizontalLineTo(16.5f)
                moveTo(4.5f, 7.5f)
                horizontalLineTo(19.5f)
                moveTo(6.5f, 7.5f)
                lineTo(4f, 13.5f)
                horizontalLineTo(9f)
                close()
                moveTo(17.5f, 7.5f)
                lineTo(15f, 13.5f)
                horizontalLineTo(20f)
                close()
            }
        }
    }

    /** Biểu tượng cảnh báo mềm mại. */
    val AlertTriangle: ImageVector by lazy {
        strokeIcon("AlertTriangle") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(10.6f, 4.8f)
                curveTo(11.2f, 3.7f, 12.8f, 3.7f, 13.4f, 4.8f)
                lineTo(20.6f, 17.6f)
                curveTo(21.2f, 18.7f, 20.4f, 20f, 19.2f, 20f)
                horizontalLineTo(4.8f)
                curveTo(3.6f, 20f, 2.8f, 18.7f, 3.4f, 17.6f)
                close()
                moveTo(12f, 9.5f)
                verticalLineTo(13.5f)
            }
            path(fill = stroke) {
                moveTo(13f, 16.5f)
                arcTo(1f, 1f, 0f, true, true, 11f, 16.5f)
                arcTo(1f, 1f, 0f, true, true, 13f, 16.5f)
            }
        }
    }

    /** Biểu tượng xe đẩy siêu thị cho mục Đi chợ, siêu thị. */
    val ShoppingCart: ImageVector by lazy {
        strokeIcon("ShoppingCart") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(3f, 5f)
                horizontalLineTo(5.6f)
                lineTo(7.8f, 14.5f)
                curveTo(8f, 15.4f, 8.8f, 16f, 9.7f, 16f)
                horizontalLineTo(17.8f)
                curveTo(18.7f, 16f, 19.5f, 15.4f, 19.7f, 14.5f)
                lineTo(21f, 8.5f)
                horizontalLineTo(6.5f)
            }
            path(fill = stroke) {
                moveTo(10.5f, 19.5f)
                arcTo(1.3f, 1.3f, 0f, true, true, 7.9f, 19.5f)
                arcTo(1.3f, 1.3f, 0f, true, true, 10.5f, 19.5f)
                moveTo(18.5f, 19.5f)
                arcTo(1.3f, 1.3f, 0f, true, true, 15.9f, 19.5f)
                arcTo(1.3f, 1.3f, 0f, true, true, 18.5f, 19.5f)
            }
        }
    }

    /** Biểu tượng dấu tích gọn gàng. */
    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(stroke = stroke, strokeLineWidth = 2.2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.3f)
                lineTo(19f, 7.5f)
            }
        }
    }

    /** Biểu tượng hoàn tác. */
    val Undo: ImageVector by lazy {
        strokeIcon("Undo") {
            path(stroke = stroke, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(8f, 8f)
                lineTo(4f, 12f)
                lineTo(8f, 16f)
                moveTo(4.5f, 12f)
                horizontalLineTo(14.5f)
                curveTo(17.5f, 12f, 20f, 14.2f, 20f, 17f)
                curveTo(20f, 18.2f, 19.5f, 19.3f, 18.6f, 20f)
            }
        }
    }

    /** Biểu tượng gửi tin nhắn / chia sẻ. */
    val Send: ImageVector by lazy {
        strokeIcon("Send") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(20.5f, 3.5f)
                lineTo(10.5f, 13.5f)
                moveTo(20.5f, 3.5f)
                lineTo(14f, 20.5f)
                lineTo(10.5f, 13.5f)
                lineTo(3.5f, 10f)
                close()
            }
        }
    }

    /** Biểu tượng sao chép nội dung. */
    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(11f, 9f)
                horizontalLineTo(18f)
                curveTo(19.1f, 9f, 20f, 9.9f, 20f, 11f)
                verticalLineTo(19f)
                curveTo(20f, 20.1f, 19.1f, 21f, 18f, 21f)
                horizontalLineTo(11f)
                curveTo(9.9f, 21f, 9f, 20.1f, 9f, 19f)
                verticalLineTo(11f)
                curveTo(9f, 9.9f, 9.9f, 9f, 11f, 9f)
                close()
                moveTo(6f, 15f)
                horizontalLineTo(5.5f)
                curveTo(4.7f, 15f, 4f, 14.3f, 4f, 13.5f)
                verticalLineTo(5.5f)
                curveTo(4f, 4.7f, 4.7f, 4f, 5.5f, 4f)
                horizontalLineTo(13.5f)
                curveTo(14.3f, 4f, 15f, 4.7f, 15f, 5.5f)
                verticalLineTo(6f)
            }
        }
    }
}

data class CategoryVisual(val icon: ImageVector, val color: Color)

/** Ánh xạ biểu tượng và màu ngọc cho từng danh mục (kể cả danh mục người dùng tự tạo). */
fun categoryVisual(name: String?, palette: AppPalette, isBill: Boolean = false): CategoryVisual {
    val folded = name.orEmpty().foldVietnamese()
    val colors = palette.categoryColors
    return when {
        folded.contains("TIET KIEM") || folded.contains("TICH KIEM") ->
            CategoryVisual(AppIcons.Savings, colors[3])
        folded.contains("QUY") || folded.contains("DAU TU") || folded.contains("CHUNG KHOAN") ->
            CategoryVisual(AppIcons.Sparkles, colors[6])
        folded.contains("CHO NO") || folded.contains("CHO VAY") || folded.contains("TRA NO") || folded.contains("TRA GOP") ->
            CategoryVisual(AppIcons.SwapHorizontal, colors[7])
        folded.contains("AN UONG") || folded.contains("CAFE") || folded.contains("DO AN") || folded.contains("THUC PHAM") ->
            CategoryVisual(AppIcons.Food, colors[1])
        folded.contains("DI CHUYEN") || folded.contains("DI LAI") || folded.contains("XE") || folded.contains("XANG") ->
            CategoryVisual(AppIcons.Transport, colors[0])
        folded.contains("DI CHO") || folded.contains("SIEU THI") ->
            CategoryVisual(AppIcons.ShoppingCart, colors[6])
        folded.contains("MUA SAM") || folded.contains("SHOP") || folded.contains("QUAN AO") || folded.contains("TIEU DUNG") ->
            CategoryVisual(AppIcons.ShoppingBag, colors[2])
        isBill || folded.contains("HOA DON") || folded.contains("DIEN") || folded.contains("NUOC") || folded.contains("INTERNET") ->
            CategoryVisual(AppIcons.Bolt, colors[5])
        folded.contains("NHA") || folded.contains("PHONG") ->
            CategoryVisual(AppIcons.Home, colors[6])
        folded.contains("SUC KHOE") || folded.contains("THUOC") || folded.contains("Y TE") ->
            CategoryVisual(AppIcons.Heart, colors[3])
        folded.contains("GIAI TRI") || folded.contains("PHIM") || folded.contains("DU LICH") ->
            CategoryVisual(AppIcons.Entertainment, colors[4])
        folded.isBlank() || folded == "KHAC" || folded == "CHUA PHAN LOAI" ->
            CategoryVisual(AppIcons.Tag, colors[7])
        else -> {
            val idx = kotlin.math.abs(folded.hashCode()) % colors.size
            CategoryVisual(AppIcons.Tag, colors[idx])
        }
    }
}
