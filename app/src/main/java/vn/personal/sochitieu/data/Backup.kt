package vn.personal.sochitieu.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import vn.personal.sochitieu.domain.BackupCrypto
import vn.personal.sochitieu.domain.BackupException
import vn.personal.sochitieu.domain.MonthCycle
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

@Serializable
data class BackupData(
    val version: Int = VERSION,
    val transactions: List<TransactionEntity>,
    val rejectedPairs: List<RejectedPairEntity>,
    val ownAccounts: List<OwnAccountEntity>,
    val categories: List<CategoryEntity>,
    val rules: List<CategoryRuleEntity>,
    val budgets: List<BudgetEntity>,
    val receipts: List<ReceiptEntity>,
    val sources: List<BankSourceEntity>,
    /** Có từ phiên bản 2; file cũ không có trường này. */
    val bills: List<MonthlyBillEntity> = emptyList(),
    /** Có từ phiên bản 3. */
    val balanceChecks: List<BalanceCheckEntity> = emptyList(),
    /** Có từ phiên bản 7. */
    val planGroups: List<PlanGroupEntity> = emptyList(),
    /** Có từ phiên bản 9: sổ trong file đã phân loại theo cách nào; 0 thì phân loại lại sau khi khôi phục. */
    val reclassifiedVersion: Int = 0,
    /** Có từ phiên bản 10. */
    val goals: List<GoalEntity> = emptyList(),
    /** Có từ phiên bản 12; null thì giữ cài đặt đang có trên máy. Từ phiên bản 13, tháng của các lần đóng định kỳ ghi theo cách chia này. */
    val monthStartDay: Int? = null,
    val monthStarts: Map<Int, String> = emptyMap(),
) {
    companion object { const val VERSION = 19 }
}

@OptIn(ExperimentalSerializationApi::class)
class Backup(private val context: Context, private val db: AppDatabase, private val receipts: ReceiptStore, private val settings: Settings) {
    private val json = Json { encodeDefaults = true }
    private val dao get() = db.dao()

    suspend fun export(target: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        withTemp { zip ->
            val cycle = settings.monthCycle.value
            val data = db.withTransaction {
                BackupData(
                    transactions = dao.transactions(), rejectedPairs = dao.rejectedPairs(), ownAccounts = dao.ownAccounts(),
                    categories = dao.categories(), rules = dao.rules(), budgets = dao.budgets(),
                    receipts = dao.receipts(), sources = dao.sources(), bills = dao.bills(), balanceChecks = dao.balanceChecks(),
                    planGroups = dao.planGroups(), reclassifiedVersion = settings.reclassifiedVersion,
                    goals = dao.goals(),
                    monthStartDay = cycle.startDay, monthStarts = cycle.exceptions.mapValues { it.value.toString() },
                )
            }
            ZipOutputStream(zip.outputStream()).use { out ->
                out.putNextEntry(ZipEntry(DATA))
                json.encodeToStream(BackupData.serializer(), data, out) // Ghi thẳng ra file, sổ lớn không phải nằm trọn trong bộ nhớ.
                data.receipts.map { receipts.file(it.fileName) }.filter { it.exists() }.distinct().forEach { f ->
                    out.putNextEntry(ZipEntry("$IMAGES${f.name}"))
                    f.inputStream().use { it.copyTo(out) }
                }
            }
            val stream = context.contentResolver.openOutputStream(target, "wt") ?: throw BackupException("Không ghi được file.")
            stream.use { out -> zip.inputStream().use { BackupCrypto.encrypt(it, out, password) } }
        }
    }

    /** Giải mã lại cả file vừa ghi để chắc chắn khôi phục được; không đụng tới dữ liệu. */
    suspend fun verify(source: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        withTemp { file ->
            val input = context.contentResolver.openInputStream(source) ?: throw BackupException("Không đọc lại được file vừa ghi.")
            input.use { i -> file.outputStream().use { BackupCrypto.decrypt(i, it, password) } }
            ZipFile(file).use { zip -> if (zip.getEntry(DATA) == null) throw BackupException("File sao lưu không có dữ liệu.") }
        }
    }

    /** Thay toàn bộ dữ liệu hiện tại. Mọi kiểm tra chạy xong trước khi ghi vào database. */
    suspend fun restore(source: Uri, password: CharArray) = withContext(Dispatchers.IO) {
        withTemp { file ->
            val input = context.contentResolver.openInputStream(source) ?: throw BackupException("Không đọc được file.")
            input.use { i -> file.outputStream().use { BackupCrypto.decrypt(i, it, password) } }
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(DATA) ?: throw BackupException("File sao lưu không có dữ liệu.")
                val data = try {
                    zip.getInputStream(entry).use { json.decodeFromStream(BackupData.serializer(), it) }
                } catch (e: SerializationException) {
                    throw BackupException("Không đọc được dữ liệu; file có thể đến từ phiên bản mới hơn.", e)
                }
                if (data.version > BackupData.VERSION) throw BackupException("File đến từ phiên bản mới hơn của ứng dụng.")

                val cycle = try {
                    data.monthStartDay?.let { day -> MonthCycle(day.coerceIn(1, 31), data.monthStarts.mapValues { LocalDate.parse(it.value) }) }
                } catch (e: DateTimeParseException) {
                    throw BackupException("Không đọc được ngày bắt đầu tháng trong file.", e)
                }

                // Tên ảnh là UUID nên ghi trước không đè ảnh đang có.
                zip.entries().asSequence()
                    .filter { it.name.startsWith(IMAGES) && ReceiptStore.NAME.matches(it.name.removePrefix(IMAGES)) }
                    .forEach { e ->
                        zip.getInputStream(e).use { i ->
                            receipts.file(e.name.removePrefix(IMAGES)).outputStream().use { i.copyTo(it) }
                        }
                    }
                db.withTransaction { replaceAll(data) }
                settings.reclassifiedVersion = data.reclassifiedVersion
                if (cycle != null) settings.setMonthCycle(cycle)
                settings.billCycle = if (cycle != null && data.version >= 13) cycle else MonthCycle()
                val keep = data.receipts.map { it.fileName }.toSet()
                receipts.dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            }
        }
    }

    private suspend fun replaceAll(d: BackupData) {
        // Xóa bảng cha sẽ kéo theo receipts và category_rules.
        dao.clearTransactions(); dao.clearRejected(); dao.clearOwnAccounts(); dao.clearBudgets()
        dao.clearCategories(); dao.clearAlertState(); dao.clearSources(); dao.clearBills(); dao.clearBalanceChecks()
        dao.clearPlanGroups(); dao.clearGoals()
        dao.insertCategories(d.categories); dao.insertRules(d.rules); dao.insertBudgets(d.budgets)
        dao.insertTransactions(d.transactions); dao.insertReceipts(d.receipts); dao.insertRejected(d.rejectedPairs)
        dao.insertOwnAccounts(d.ownAccounts); dao.insertSources(d.sources); dao.insertBills(d.bills); dao.insertBalanceChecks(d.balanceChecks)
        dao.insertPlanGroups(d.planGroups); dao.insertGoals(d.goals)
    }

    private inline fun <T> withTemp(block: (File) -> T): T {
        val file = File.createTempFile("backup", null, context.cacheDir)
        try { return block(file) } finally { file.delete() }
    }

    private companion object { const val DATA = "data.json"; const val IMAGES = "receipts/" }
}
