package vn.personal.sochitieu.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.ReceiptEntity
import java.io.File

@Composable
fun ReceiptSection(txId: Long) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val receipts by observe { it.observeReceipts() }
    val photo = File(context.cacheDir, "camera/receipt.jpg")

    // Chạy trong scope của app: xoay màn hình giữa chừng không làm mất ảnh.
    fun save(uri: Uri, temp: File? = null) = c.scope.launch(Dispatchers.IO) {
        try {
            c.dao.insert(ReceiptEntity(transactionId = txId, fileName = c.receipts.import(uri)))
        } catch (_: Exception) {
            withContext(Dispatchers.Main) { context.toast("Không lưu được ảnh này.") }
        } finally {
            temp?.delete()
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> save(uri) } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { if (it) save(Uri.fromFile(photo), photo) }

    SectionTitle("Ảnh hóa đơn")
    receipts.filter { it.transactionId == txId }.forEach { r ->
        val image by produceState<ImageBitmap?>(null, r.fileName) {
            value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(c.receipts.file(r.fileName).path)?.asImageBitmap() }
        }
        image?.let { Image(it, "Ảnh hóa đơn", Modifier.fillMaxWidth().heightIn(max = 320.dp)) }
        TextButton({ scope.launch { c.dao.delete(r); c.receipts.file(r.fileName).delete() } }) { Text("Xóa ảnh") }
    }
    Row {
        TextButton({
            photo.parentFile?.mkdirs()
            AppLock.awaitingResult = true
            try {
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", photo))
            } catch (_: android.content.ActivityNotFoundException) {
                AppLock.awaitingResult = false
                context.toast("Máy này không có ứng dụng camera.")
            }
        }) { Text("Chụp ảnh") }
        TextButton({
            AppLock.awaitingResult = true
            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Text("Chọn ảnh") }
    }
}
