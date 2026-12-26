package vn.personal.sochitieu.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
    val palette = LocalPalette.current
    val receipts by observe { it.observeReceipts() }
    val txReceipts = remember(receipts, txId) { receipts.filter { it.transactionId == txId } }
    var previewImage by remember { mutableStateOf<ImageBitmap?>(null) }
    val photo = remember(context) { File(context.cacheDir, "camera/receipt.jpg") }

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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(AppIcons.Receipt, MaterialTheme.colorScheme.primary, size = 36.dp, iconSize = 17.dp)
            Column(Modifier.weight(1f)) {
                Text("Ảnh hóa đơn", style = MaterialTheme.typography.titleSmall)
                Hint(if (txReceipts.isEmpty()) "Lưu kèm biên lai hoặc hóa đơn mua hàng" else "${txReceipts.size} ảnh · chạm ảnh để phóng to")
            }
            if (txReceipts.isNotEmpty()) {
                StatusPill(txReceipts.size.toString(), MaterialTheme.colorScheme.primary)
            }
        }
        txReceipts.forEach { r ->
            val image by produceState<ImageBitmap?>(null, r.fileName) {
                value = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(c.receipts.file(r.fileName).path)?.asImageBitmap()
                }
            }
            image?.let { bmp ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
                        .clickable { previewImage = bmp },
                ) {
                    Image(
                        bmp,
                        contentDescription = "Ảnh hóa đơn, chạm để phóng to",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    IconButton(
                        onClick = {
                            scope.launch {
                                c.dao.delete(r)
                                withContext(Dispatchers.IO) { c.receipts.file(r.fileName).delete() }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(AppIcons.Trash, "Xóa ảnh", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(
                onClick = {
                    photo.parentFile?.mkdirs()
                    AppLock.awaitingResult = true
                    try {
                        camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", photo))
                    } catch (_: android.content.ActivityNotFoundException) {
                        AppLock.awaitingResult = false
                        context.toast("Máy này không có ứng dụng camera.")
                    }
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(AppIcons.Camera, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Chụp ảnh")
            }
            FilledTonalButton(
                onClick = {
                    AppLock.awaitingResult = true
                    gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(AppIcons.Photo, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Chọn ảnh")
            }
        }
    }

    previewImage?.let { bmp ->
        Dialog(
            onDismissRequest = { previewImage = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { previewImage = null },
                contentAlignment = Alignment.Center,
            ) {
                Image(bmp, "Ảnh hóa đơn phóng to", Modifier.fillMaxWidth().padding(16.dp), contentScale = ContentScale.Fit)
                IconButton(
                    onClick = { previewImage = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(20.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f)),
                ) {
                    Icon(Icons.Default.Close, "Đóng", tint = Color.White)
                }
            }
        }
    }
}
