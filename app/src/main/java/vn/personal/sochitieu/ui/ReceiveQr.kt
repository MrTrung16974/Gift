package vn.personal.sochitieu.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.domain.BankQr
import java.io.File

/**
 * Mã QR nhận tiền: lấy từ ảnh trong máy hoặc ảnh vừa sao chép, rồi gửi hay sao chép lại cho mọi người quét.
 * Một mã dùng chung cho mọi lần đòi tiền. App chỉ giữ nội dung mã và tự vẽ lại, không giữ ảnh gốc.
 * @param account tài khoản đang ghi trong tin nhắn. @param onAccount điền tài khoản đọc được từ mã.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReceiveQr(account: String, onAccount: (String) -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    var payload by remember { mutableStateOf(c.settings.receiveQr) }

    val accept = { found: String? ->
        if (found == null) {
            context.toast("Không thấy mã QR trong ảnh này. Hãy chọn ảnh rõ hơn, thấy trọn mã.")
        } else {
            val clean = BankQr.withoutAmount(found)
            payload = clean
            c.settings.receiveQr = clean
            BankQr.parse(clean)?.let { if (!BankQr.fits(clean, account)) onAccount(it.line) }
        }
    }
    val read = { uri: Uri ->
        scope.launch {
            accept(withContext(Dispatchers.Default) { runCatching { readQr(c.receipts.decode(uri)) }.getOrNull() })
        }
        Unit
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(read) }
    val pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val paste: () -> Unit = {
        val item = context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val text = item?.text?.toString()?.trim()
        when {
            item?.uri != null -> read(item.uri)
            text != null && BankQr.parse(text) != null -> accept(text)
            else -> context.toast("Chưa có ảnh QR nào được sao chép. Bạn dùng nút Tải ảnh QR lên nhé.")
        }
        Unit
    }

    val primary = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, palette.cardBorder),
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val saved = payload.isNotEmpty()
            val fits = saved && BankQr.fits(payload, account)
            // Dòng dưới ảnh luôn là tài khoản của chính mã, kể cả khi tin nhắn đang ghi tài khoản khác.
            val owner = if (fits) account else BankQr.parse(payload)?.line.orEmpty()
            val picture = remember(payload) { payload.takeIf { it.isNotEmpty() }?.let { runCatching { drawQr(it, 480) }.getOrNull() } }
            if (picture != null) {
                Image(picture.asImageBitmap(), "Mã QR nhận tiền", Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mã QR nhận tiền", style = MaterialTheme.typography.labelLarge)
                Hint(
                    when {
                        fits -> "Dùng chung cho mọi lần đòi tiền. Gửi QR trước, rồi gửi tin nhắn."
                        saved -> "Mã này là của $owner. Tin nhắn chưa ghi tài khoản này."
                        else -> "Tải ảnh QR ngân hàng lên một lần, dùng cho mọi lần đòi tiền. App tự điền số tài khoản."
                    },
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (saved) {
                        StatusPill("Gửi QR", primary, icon = AppIcons.Send, onClick = { scope.launch { shareQr(context, payload, owner) } })
                        StatusPill("Sao chép QR", primary, icon = AppIcons.Copy, onClick = {
                            scope.launch {
                                val uri = qrFile(context, payload, owner)
                                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newUri(context.contentResolver, "Mã QR", uri))
                                context.toast("Đã sao chép ảnh QR.")
                            }
                        })
                    }
                    if (saved && !fits) StatusPill("Ghi tài khoản này", primary, icon = AppIcons.Bank, onClick = { onAccount(owner) })
                    StatusPill(if (saved) "Đổi QR" else "Tải ảnh QR lên", primary, icon = AppIcons.Photo, onClick = pick)
                    if (!saved) StatusPill("Dán QR", primary, onClick = paste)
                    if (saved) {
                        StatusPill("Xóa QR", MaterialTheme.colorScheme.onSurfaceVariant, onClick = {
                            payload = ""
                            c.settings.receiveQr = ""
                        })
                    }
                }
            }
        }
    }
}

private suspend fun shareQr(context: Context, payload: String, account: String) {
    val uri = qrFile(context, payload, account)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newUri(context.contentResolver, "Mã QR", uri)
    context.startActivity(Intent.createChooser(send, "Gửi mã QR"))
}

/** Ảnh QR kèm dòng tài khoản bên dưới, ghi vào bộ nhớ tạm để app khác đọc. */
private suspend fun qrFile(context: Context, payload: String, account: String): Uri = withContext(Dispatchers.IO) {
    val qr = drawQr(payload, 900)
    val label = account.trim()
    val image = Bitmap.createBitmap(qr.width, qr.height + if (label.isEmpty()) 0 else 110, Bitmap.Config.ARGB_8888)
    Canvas(image).apply {
        drawColor(android.graphics.Color.WHITE)
        drawBitmap(qr, 0f, 0f, null)
        if (label.isNotEmpty()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 44f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
            val room = image.width - 60f
            if (paint.measureText(label) > room) paint.textSize *= room / paint.measureText(label)
            drawText(label, image.width / 2f, qr.height + 40f, paint)
        }
    }
    val file = File(context.cacheDir, "qr/qr-nhan-tien.png").apply { parentFile?.mkdirs() }
    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

private fun drawQr(payload: String, size: Int): Bitmap {
    val matrix = QRCodeWriter().encode(
        payload, BarcodeFormat.QR_CODE, size, size,
        mapOf(EncodeHintType.MARGIN to 3, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"),
    )
    val pixels = IntArray(matrix.width * matrix.height) { if (matrix[it % matrix.width, it / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
}

/** Ảnh chụp màn hình thường có mã nhỏ hoặc nền màu, nên thử vài cỡ và hai cách tách đen trắng. */
private fun readQr(image: Bitmap): String? {
    val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.CHARACTER_SET to "UTF-8")
    for (scale in listOf(1f, 0.5f, 0.25f)) {
        val w = (image.width * scale).toInt()
        val h = (image.height * scale).toInt()
        if (w < 60 || h < 60) break
        val small = if (scale == 1f) image else Bitmap.createScaledBitmap(image, w, h, true)
        val pixels = IntArray(w * h).also { small.getPixels(it, 0, w, 0, 0, w, h) }
        val source = RGBLuminanceSource(w, h, pixels)
        for (binarizer in listOf(HybridBinarizer(source), GlobalHistogramBinarizer(source), HybridBinarizer(source.invert()))) {
            try {
                return QRCodeReader().decode(BinaryBitmap(binarizer), hints).text
            } catch (_: ReaderException) {
                // Thử cách tiếp theo.
            }
        }
    }
    return null
}
