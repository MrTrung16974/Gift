package vn.personal.sochitieu.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Khóa database ngẫu nhiên, được bọc bằng khóa trong Android Keystore. Khóa Keystore không đòi xác thực
 * người dùng, vì service phải ghi được giao dịch khi màn hình đang khóa.
 */
object DatabaseKey {
    private const val ALIAS = "sochitieu_db"
    private const val PREFS = "db_key"
    private const val VALUE = "wrapped"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    fun get(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(VALUE, null)
        val raw = if (stored != null) {
            unwrap(Base64.decode(stored, Base64.NO_WRAP))
        } else {
            // commit() đồng bộ: mất khóa sau khi đã tạo database là mất toàn bộ dữ liệu.
            ByteArray(32).also(SecureRandom()::nextBytes).also { key ->
                prefs.edit(commit = true) { putString(VALUE, Base64.encodeToString(wrap(key), Base64.NO_WRAP)) }
            }
        }
        // Cú pháp khóa thô của SQLCipher, bỏ qua bước dẫn xuất vì khóa đã ngẫu nhiên 256 bit.
        return "x'${raw.joinToString("") { "%02x".format(it) }}'".toByteArray()
    }

    private fun wrap(key: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, masterKey()) }
        return c.iv + c.doFinal(key)
    }

    private fun unwrap(data: ByteArray): ByteArray {
        val c = Cipher.getInstance(TRANSFORM)
        c.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(128, data, 0, 12))
        return c.doFinal(data, 12, data.size - 12)
    }

    private fun masterKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }
}
