package vn.personal.sochitieu.ui

import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.personal.sochitieu.container
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.ReceiptEntity
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.ReceiptDraft
import vn.personal.sochitieu.domain.ReceiptParser
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.formatVnd
import vn.personal.sochitieu.domain.sameAsReceipt
import vn.personal.sochitieu.service.ReceiptReader

/** Nhận ảnh biên lai được chia sẻ, đọc chữ trên máy rồi cho người dùng xem lại trước khi lưu. */
class ShareReceiptActivity : FragmentActivity() {
    private var shared by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (container.settings.hasPin) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        shared = imageFrom(intent)
        if (shared == null) {
            toast("Không nhận được ảnh biên lai.")
            finish()
            return
        }
        val from = referrer?.takeIf { it.scheme == "android-app" }?.host
        setContent {
            val settings = container.settings
            val theme by settings.themeMode.collectAsStateWithLifecycle()
            val accent by settings.accentTheme.collectAsStateWithLifecycle()
            AppTheme(themeMode = theme, accentTheme = accent, hideAmounts = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (AppLock.locked && settings.hasPin) {
                        LockScreen(this) { AppLock.locked = false }
                    } else {
                        shared?.let { ReceiptForm(it, from, ::finish) }
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppLock.locked = true
    }

    /** Chỉ nhận content:// từ app khác: activity này mở cho mọi app nên không đọc đường dẫn file tùy ý. */
    private fun imageFrom(intent: Intent): Uri? {
        if (intent.action != Intent.ACTION_SEND) return null
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return null
        return uri.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT && it.authority != "$packageName.files" }
    }
}

private sealed interface Reading {
    data object Busy : Reading
    data object Failed : Reading
    /** draft rỗng nếu có ảnh nhưng không nhận dạng được chữ. */
    data class Done(val image: Bitmap, val draft: ReceiptDraft) : Reading
}

@Composable
private fun ReceiptForm(uri: Uri, fromPackage: String?, onClose: () -> Unit) {
    val c = rememberContainer()
    var reading by remember { mutableStateOf<Reading>(Reading.Busy) }
    var bank by remember { mutableStateOf<Bank?>(null) }
    LaunchedEffect(uri) {
        reading = withContext(Dispatchers.Default) {
            try {
                val image = c.receipts.decode(uri, maxSide = 2400)
                val now = System.currentTimeMillis()
                val lines = try {
                    ReceiptReader.read(image)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ReceiptReader", "Không nhận dạng được chữ", e)
                    emptyList()
                }
                Reading.Done(image, ReceiptParser().parse(lines, now))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Reading.Failed
            }
        }
        // App gửi ảnh cho biết ngân hàng; gửi từ thư viện ảnh thì đoán theo lần trước.
        bank = fromPackage?.let { c.dao.source(it)?.bank } ?: c.settings.lastReceiptBank
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ghi từ biên lai", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            TextButton(onClose) { Text("Hủy") }
        }
        when (val r = reading) {
            Reading.Busy -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Hint("Đang đọc biên lai trên máy…")
            }
            Reading.Failed -> Hint("Không mở được ảnh này. Hãy thử chụp màn hình biên lai rồi chia sẻ lại.")
            is Reading.Done -> Form(r, bank, { bank = it }, onClose)
        }
    }
}

@Composable
private fun Form(r: Reading.Done, bank: Bank?, onBank: (Bank) -> Unit, onClose: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val categories by observe { it.observeCategories() }
    val txs by observe { it.observeTransactions() }
    val draft = r.draft
    var amount by remember { mutableStateOf(draft.amounts.firstOrNull()?.toString().orEmpty()) }
    var content by remember { mutableStateOf(draft.content) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var at by remember { mutableLongStateOf(draft.occurredAt ?: System.currentTimeMillis()) }
    var keepImage by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    val image = remember(r) { r.image.asImageBitmap() }
    val value = amount.toLongOrNull() ?: 0
    val own by observe { it.observeOwnAccounts() }
    val ownTarget = remember(own, bank) { bank?.let { TransferMatcher.ownCounterpart(draft.fullText, it, own) } }
    val existing = remember(txs, bank, value, at) { bank?.let { sameAsReceipt(txs, it, value, at) } }

    /** Chạy trong scope của app, để đóng màn hình giữa chừng không làm lưu dở. */
    fun save(target: suspend () -> Pair<Long, String>) {
        saving = true
        scope.launch {
            val message = withContext(c.scope.coroutineContext) {
                try {
                    val (id, done) = target()
                    if (keepImage) {
                        val name = withContext(Dispatchers.IO) { c.receipts.save(r.image) }
                        c.dao.insert(ReceiptEntity(transactionId = id, fileName = name))
                    }
                    done
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("ReceiptReader", "Không lưu được biên lai", e)
                    null
                }
            }
            saving = false
            context.toast(message ?: "Không lưu được đầy đủ. Hãy kiểm tra lại trong Sổ Chi Tiêu.")
            if (message != null) onClose()
        }
    }

    if (draft.notCompleted) {
        Text("⚠ Biên lai có vẻ ghi giao dịch thất bại hoặc đang xử lý. Hãy kiểm tra trước khi lưu.", color = palette.warning, fontWeight = FontWeight.SemiBold)
    }
    if (draft.amounts.isEmpty()) {
        Hint("Không đọc được số tiền trên ảnh. Bạn nhập giúp nhé.")
    } else {
        Hint("Hãy so lại với ảnh, chữ nhận dạng có thể sai.")
    }
    MoneyInputField(label = "Số tiền đã chuyển", digits = amount, onDigitsChange = { amount = it }, presets = emptyList(), showZeroZeroZero = false)
    if (draft.amounts.size > 1) {
        Column {
            Hint("Số khác trên biên lai")
            Choices(draft.amounts, value, ::formatVnd) { amount = it.toString() }
        }
    }
    Column {
        Text("Chuyển từ", style = MaterialTheme.typography.labelLarge)
        Choices<Bank?>(Bank.entries, bank, { if (it == Bank.OTHER) "Khác" else it!!.label }) { onBank(it!!) }
        if (bank == null) Hint("Chọn ngân hàng bạn đã dùng để chuyển.")
    }
    OutlinedTextField(
        content, { content = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        label = { Text("Nội dung và người nhận") },
    )
    Column {
        Text("Thời gian: ${dateTimeText(at)}")
        if (draft.occurredAt == null) Hint("Biên lai không có thời gian rõ ràng nên lấy giờ hiện tại. Bạn có thể sửa ngày sau khi lưu.")
        else TextButton({ at = System.currentTimeMillis() }) { Text("Dùng giờ hiện tại") }
    }
    Column {
        Text("Danh mục", style = MaterialTheme.typography.labelLarge)
        Choices<CategoryEntity?>(listOf(null) + categories, categories.find { it.id == categoryId }, { it?.name ?: "Tự động" }) { categoryId = it?.id }
    }
    SettingRow("Lưu kèm ảnh biên lai", "Ảnh nằm trong bộ nhớ riêng của app") { Switch(keepImage, { keepImage = it }) }

    if (ownTarget != null) Hint("Trên biên lai có số tài khoản ${ownTarget.label} của bạn, nên khoản này sẽ được ghi là chuyển nội bộ.")
    val ready = value > 0 && bank != null && !saving
    if (existing != null) {
        GlassCard {
            Text("Có thể đã ghi rồi", fontWeight = FontWeight.SemiBold, color = palette.warning)
            Hint("${formatVnd(existing.amount)} · ${dateTimeText(existing.occurredAt)} · ${existing.content}")
            if (keepImage) {
                TextButton({ save { existing.id to "Đã gắn ảnh vào giao dịch có sẵn." } }, enabled = ready) { Text("Chỉ gắn ảnh vào giao dịch đó") }
            }
        }
    }
    Button(
        onClick = {
            save {
                val tx = c.ledger.addFromReceipt(bank!!, value, at, content.trim().ifEmpty { "Chuyển khoản" }, categoryId, draft.fullText, draft.recipient)
                c.settings.lastReceiptBank = bank
                tx.id to when (tx.type) {
                    TxType.TRANSFER -> "Đã ghi và ghép là chuyển nội bộ."
                    TxType.SAVING -> "Đã ghi là gửi tiết kiệm ${formatVnd(value)}."
                    else -> "Đã ghi khoản chi ${formatVnd(value)}."
                }
            }
        },
        enabled = ready, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
    ) { Text(if (existing != null) "Vẫn ghi thành khoản mới" else "Lưu khoản chi") }
    Image(image, "Ảnh biên lai", Modifier.fillMaxWidth().heightIn(max = 900.dp))
}
