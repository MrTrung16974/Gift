package vn.personal.sochitieu.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Base64
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.data.Backup
import vn.personal.sochitieu.data.KeystoreBox
import vn.personal.sochitieu.domain.BackupException
import vn.personal.sochitieu.domain.BackupSchedule
import java.time.LocalDate

/**
 * Tự tạo bản sao lưu mã hóa mỗi tuần vào thư mục người dùng chọn. Mật khẩu do người dùng đặt, lưu trên máy dưới dạng
 * đã bọc bằng Keystore; sang máy khác vẫn phải tự nhập lại.
 */
class AutoBackup(private val context: Context, private val backup: Backup) {
    /** @param folder null là đang tắt. @param lastAt lần thành công gần nhất. */
    data class State(val folder: Uri?, val lastAt: Long, val error: String?) {
        val folderName: String
            get() = folder?.let { DocumentsContract.getTreeDocumentId(it).substringAfter(':') }.orEmpty().ifBlank { "thư mục đã chọn" }
    }

    private val prefs = context.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val box = KeystoreBox("sochitieu_backup")
    private val mutex = Mutex()
    private val resolver get() = context.contentResolver

    private val current = MutableStateFlow(read())
    val state: StateFlow<State> = current

    private fun read() = State(prefs.getString(FOLDER, null)?.let(Uri::parse), prefs.getLong(LAST, 0), prefs.getString(ERROR, null))

    /** Bật, hoặc đổi thư mục và mật khẩu, rồi tạo luôn bản đầu tiên. @return lỗi, null nếu thành công. */
    suspend fun enable(folder: Uri, password: String): String? = mutex.withLock {
        withContext(Dispatchers.IO) {
            resolver.takePersistableUriPermission(folder, ACCESS)
            val wrapped = Base64.encodeToString(box.wrap(password.toByteArray()), Base64.NO_WRAP)
            val old = current.value.folder
            prefs.edit(commit = true) {
                putString(FOLDER, folder.toString()); putString(PASSWORD, wrapped); remove(ERROR); remove(LAST)
                if (old != folder) remove(FILES) // Bản ở thư mục cũ để nguyên, không còn quyền và cũng không nên tự xóa.
            }
            if (old != null && old != folder) release(old)
            current.value = read()
        }
        create()
    }

    /** Các bản đã tạo được giữ nguyên. */
    suspend fun disable() = mutex.withLock {
        current.value.folder?.let(::release)
        prefs.edit(commit = true) { clear() }
        current.value = read()
        NotificationManagerCompat.from(context).cancel(Notifications.BACKUP_ID)
    }

    suspend fun runNow(): String? = mutex.withLock { create() }

    suspend fun runIfDue(now: Long = System.currentTimeMillis()) = mutex.withLock {
        if (current.value.folder == null || !BackupSchedule.isDue(current.value.lastAt, now)) return@withLock
        val known = current.value.error != null
        val error = create() ?: return@withLock
        // Báo một lần khi bắt đầu hỏng; những ngày sau vẫn thử lại nhưng không nhắc dồn.
        if (!known) Notifications.post(
            context, Notifications.BACKUP_ID,
            Notifications.builder(context, Notifications.REPORTS, "Chưa tự sao lưu được", "$error Mở Cài đặt → Sao lưu & khôi phục để sửa.", "Mở ứng dụng để xem").build(),
        )
    }

    private suspend fun create(): String? = withContext(Dispatchers.IO) {
        val folder = current.value.folder ?: return@withContext null
        var made: Uri? = null
        val error = try {
            val password = String(box.unwrap(Base64.decode(prefs.getString(PASSWORD, null), Base64.NO_WRAP))).toCharArray()
            val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
            val file = DocumentsContract.createDocument(resolver, parent, MIME, BackupSchedule.fileName(LocalDate.now()))
                ?: throw BackupException("Không tạo được file trong thư mục đã chọn.")
            made = file
            backup.export(file, password)
            backup.verify(file, password) // Bản hỏng mà tưởng là có còn tệ hơn không có.
            // Chỉ xóa bản thừa do chính lần cài này tạo: cài lại app rồi thì các bản cũ là thứ người dùng đang cần.
            val (keep, extra) = BackupSchedule.split(prefs.getString(FILES, "").orEmpty().lines().filter { it.isNotBlank() }, file.toString())
            prefs.edit(commit = true) { putString(FILES, keep.joinToString("\n")); putLong(LAST, System.currentTimeMillis()); remove(ERROR) }
            extra.forEach { delete(Uri.parse(it)) }
            NotificationManagerCompat.from(context).cancel(Notifications.BACKUP_ID)
            null
        } catch (e: CancellationException) {
            made?.let(::delete)
            throw e
        } catch (e: Exception) {
            made?.let(::delete)
            when (e) {
                is BackupException -> e.message!!
                is SecurityException, is java.io.FileNotFoundException, is IllegalArgumentException -> "Không mở được thư mục sao lưu, có thể nó đã bị xóa hoặc đổi tên."
                else -> "Không ghi được bản sao lưu, máy có thể đã hết bộ nhớ."
            }
        }
        if (error != null) prefs.edit(commit = true) { putString(ERROR, error) }
        current.value = read()
        error
    }

    /** Người dùng có thể đã tự xóa hoặc chuyển file đi. */
    private fun delete(file: Uri) { runCatching { DocumentsContract.deleteDocument(resolver, file) } }

    private fun release(folder: Uri) { runCatching { resolver.releasePersistableUriPermission(folder, ACCESS) } }

    private companion object {
        const val FOLDER = "folder"
        const val PASSWORD = "password"
        const val LAST = "last_at"
        const val ERROR = "error"
        const val FILES = "files"
        const val MIME = "application/octet-stream"
        const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
