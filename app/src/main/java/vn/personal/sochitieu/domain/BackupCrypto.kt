package vn.personal.sochitieu.domain

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

fun pbkdf2(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
    val spec = PBEKeySpec(password, salt, iterations, 256)
    try {
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

/**
 * AES-256-GCM theo khối 1 MB, để không phải giữ cả file trong bộ nhớ. Mỗi khối có nonce riêng và cờ
 * "khối cuối" trong AAD, nên đổi thứ tự hoặc cắt cụt file đều bị phát hiện.
 *
 * Định dạng: MAGIC | salt(16) | noncePrefix(8) | { isLast(1) | length(4) | ciphertext }*
 */
object BackupCrypto {
    private val MAGIC = "SCTBK1\n".toByteArray()
    private const val ITERATIONS = 600_000
    private const val CHUNK = 1 shl 20
    private const val TAG = 16

    fun encrypt(input: InputStream, output: OutputStream, password: CharArray) {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val prefix = ByteArray(8).also(random::nextBytes)
        val key = SecretKeySpec(pbkdf2(password, salt, ITERATIONS), "AES")
        output.write(MAGIC); output.write(salt); output.write(prefix)

        var current = readChunk(input)
        var index = 0
        while (true) {
            val next = if (current.size == CHUNK) readChunk(input) else ByteArray(0)
            val last = next.isEmpty()
            val encrypted = cipher(Cipher.ENCRYPT_MODE, key, prefix, index++, last).doFinal(current)
            output.write(if (last) 1 else 0)
            output.write(ByteBuffer.allocate(4).putInt(encrypted.size).array())
            output.write(encrypted)
            if (last) break
            current = next
        }
        output.flush()
    }

    /** Ghi dần ra [output]; nơi gọi chỉ được dùng kết quả khi hàm này trả về bình thường. */
    fun decrypt(input: InputStream, output: OutputStream, password: CharArray) {
        try {
            val data = DataInputStream(input)
            val magic = ByteArray(MAGIC.size).also(data::readFully)
            if (!magic.contentEquals(MAGIC)) throw BackupException("Đây không phải file sao lưu của ứng dụng.")
            val salt = ByteArray(16).also(data::readFully)
            val prefix = ByteArray(8).also(data::readFully)
            val key = SecretKeySpec(pbkdf2(password, salt, ITERATIONS), "AES")
            var index = 0
            while (true) {
                val last = data.readByte() == 1.toByte()
                val size = data.readInt()
                if (size !in TAG..CHUNK + TAG) throw BackupException("File sao lưu bị hỏng.")
                val chunk = ByteArray(size).also(data::readFully)
                output.write(cipher(Cipher.DECRYPT_MODE, key, prefix, index++, last).doFinal(chunk))
                if (last) break
            }
            output.flush()
        } catch (e: EOFException) {
            throw BackupException("File sao lưu bị thiếu dữ liệu.", e)
        } catch (e: GeneralSecurityException) {
            throw BackupException("Sai mật khẩu hoặc file sao lưu bị hỏng.", e)
        }
    }

    private fun cipher(mode: Int, key: SecretKeySpec, prefix: ByteArray, index: Int, last: Boolean): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(128, ByteBuffer.allocate(12).put(prefix).putInt(index).array()))
            updateAAD(byteArrayOf(if (last) 1 else 0))
        }

    private fun readChunk(input: InputStream): ByteArray {
        val buf = ByteArray(CHUNK)
        var n = 0
        while (n < CHUNK) {
            val r = input.read(buf, n, CHUNK - n)
            if (r < 0) break
            n += r
        }
        return if (n == CHUNK) buf else buf.copyOf(n)
    }
}
