package vn.personal.sochitieu.service

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import vn.personal.sochitieu.domain.OcrLine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Nhận dạng chữ trong ảnh, chạy trên máy bằng mô hình nằm sẵn trong app. */
object ReceiptReader {
    suspend fun read(bitmap: Bitmap): List<OcrLine> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            return suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { result ->
                        cont.resume(
                            result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                                line.boundingBox?.let { OcrLine(line.text, it.left, it.top, it.right, it.bottom) }
                            },
                        )
                    }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
        } finally {
            recognizer.close()
        }
    }
}
