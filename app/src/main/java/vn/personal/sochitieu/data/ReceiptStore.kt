package vn.personal.sochitieu.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import java.io.File
import java.util.UUID
import kotlin.math.max

/** Ảnh hóa đơn trong bộ nhớ riêng của app. */
class ReceiptStore(private val context: Context) {
    val dir = File(context.filesDir, "receipts").apply { mkdirs() }

    fun file(name: String): File {
        require(NAME.matches(name)) { "Tên ảnh không hợp lệ" }
        return File(dir, name)
    }

    fun import(uri: Uri): String = save(decode(uri))

    /** Lưu với cạnh dài tối đa [MAX_SIDE]: vẫn đọc rõ chữ, dung lượng nhỏ hơn nhiều so với ảnh gốc. */
    fun save(bitmap: Bitmap): String {
        val scale = MAX_SIDE.toFloat() / max(bitmap.width, bitmap.height)
        val small = if (scale < 1) Bitmap.createScaledBitmap(bitmap, max(1, (bitmap.width * scale).toInt()), max(1, (bitmap.height * scale).toInt()), true) else bitmap
        val name = "${UUID.randomUUID()}.jpg"
        file(name).outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        return name
    }

    /** @param maxSide cạnh dài mong muốn; ảnh trả về có thể lớn hơn nhưng dưới gấp đôi. */
    fun decode(uri: Uri, maxSide: Int = MAX_SIDE): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetSampleSize(max(1, max(info.size.width, info.size.height) / maxSide))
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val options = BitmapFactory.Options().apply { inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / maxSide) }
        return context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Không đọc được ảnh")
    }

    companion object {
        private const val MAX_SIDE = 1600
        val NAME = Regex("[0-9a-f-]{36}\\.jpg")
    }
}
