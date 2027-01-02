package vn.personal.sochitieu.data

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import java.security.SecureRandom

/**
 * Khóa database ngẫu nhiên, được bọc bằng khóa trong Android Keystore. Khóa Keystore không đòi xác thực
 * người dùng, vì service phải ghi được giao dịch khi màn hình đang khóa.
 */
object DatabaseKey {
    private val box = KeystoreBox("sochitieu_db")
    private const val PREFS = "db_key"
    private const val VALUE = "wrapped"

    fun get(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(VALUE, null)
        val raw = if (stored != null) {
            box.unwrap(Base64.decode(stored, Base64.NO_WRAP))
        } else {
            // commit() đồng bộ: mất khóa sau khi đã tạo database là mất toàn bộ dữ liệu.
            ByteArray(32).also(SecureRandom()::nextBytes).also { key ->
                prefs.edit(commit = true) { putString(VALUE, Base64.encodeToString(box.wrap(key), Base64.NO_WRAP)) }
            }
        }
        // Cú pháp khóa thô của SQLCipher, bỏ qua bước dẫn xuất vì khóa đã ngẫu nhiên 256 bit.
        return "x'${raw.joinToString("") { "%02x".format(it) }}'".toByteArray()
    }
}
