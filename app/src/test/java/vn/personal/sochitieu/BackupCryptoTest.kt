package vn.personal.sochitieu

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import vn.personal.sochitieu.domain.BackupCrypto
import vn.personal.sochitieu.domain.BackupException
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class BackupCryptoTest {
    private fun encrypt(data: ByteArray) = ByteArrayOutputStream().also { BackupCrypto.encrypt(data.inputStream(), it, "mat khau".toCharArray()) }.toByteArray()
    private fun decrypt(data: ByteArray, password: String = "mat khau") =
        ByteArrayOutputStream().also { BackupCrypto.decrypt(data.inputStream(), it, password.toCharArray()) }.toByteArray()

    @Test fun roundTripAroundChunkBoundaries() = listOf(0, 1, 1 shl 20, (1 shl 20) + 1, 2_500_000).forEach { size ->
        val data = Random(size).nextBytes(size)
        assertArrayEquals(data, decrypt(encrypt(data)))
    }

    @Test fun rejectsWrongPasswordTamperingAndTruncation() {
        val good = encrypt(Random(1).nextBytes(2_500_000))
        fun fails(data: ByteArray, password: String = "mat khau") { assertThrows(BackupException::class.java) { decrypt(data, password) } }
        fails(good, "sai")
        fails(good.clone().also { it[5_000] = (it[5_000] + 1).toByte() })
        fails(good.copyOf(good.size - 10))
        // Cắt đúng ranh giới khối đầu tiên: 7 + 16 + 8 byte đầu file, rồi 5 + 1 MB + 16.
        fails(good.copyOf(31 + 5 + (1 shl 20) + 16))
        fails("khong phai file sao luu".toByteArray())
    }
}
