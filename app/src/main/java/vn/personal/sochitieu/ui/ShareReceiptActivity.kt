package vn.personal.sochitieu.ui

import android.content.ContentResolver
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.service.ReceiptReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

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
            val dark = resolveDarkTheme(theme)

            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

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
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconSquircle(AppIcons.Receipt, MaterialTheme.colorScheme.primary, size = 40.dp, iconSize = 19.dp)
            Column(Modifier.weight(1f)) {
                Text("Ghi từ biên lai", style = MaterialTheme.typography.headlineSmall)
                Hint("Đọc chữ offline trên máy")
            }
            Box(
                Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, "Đóng", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }

        when (val r = reading) {
            Reading.Busy -> GlassCard(contentPadding = 28.dp) {
                Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(strokeWidth = 3.dp)
                    Text("Đang đọc biên lai trên máy…", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Xử lý hoàn toàn offline, ảnh không rời khỏi thiết bị của bạn.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Reading.Failed -> EmptyStateCard(
                icon = AppIcons.Receipt,
                title = "Không mở được ảnh này",
                subtitle = "Hãy thử chụp màn hình biên lai rồi chia sẻ lại tới Sổ Chi Tiêu.",
                actionLabel = "Đóng",
                onAction = onClose,
            )

            is Reading.Done -> Form(r, bank, { bank = it }, onClose)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Form(r: Reading.Done, bank: Bank?, onBank: (Bank) -> Unit, onClose: () -> Unit) {
    val c = rememberContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalPalette.current
    val zone = ZoneId.systemDefault()
    val categories by observe { it.observeCategories() }
    val txs by observeAllTransactions()
    val draft = r.draft
    var amount by remember { mutableStateOf(draft.amounts.firstOrNull()?.toString().orEmpty()) }
    var content by remember { mutableStateOf(draft.content) }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var at by remember { mutableLongStateOf(draft.occurredAt ?: System.currentTimeMillis()) }
    var keepImage by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var previewFull by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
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

    if (pickingDate) {
        val state = rememberDatePickerState(at.toLocalDate(zone).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let {
                        val date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        val time = Instant.ofEpochMilli(at).atZone(zone).toLocalTime()
                        at = date.atTime(time).atZone(zone).toInstant().toEpochMilli()
                    }
                    pickingDate = false
                }) { Text("Chọn") }
            },
            dismissButton = { TextButton({ pickingDate = false }) { Text("Hủy") } },
        ) { DatePicker(state) }
    }

    // 1. Xem trước ảnh biên lai ngay đầu màn hình để đối chiếu nhanh
    Box(
        Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, palette.cardBorder, RoundedCornerShape(20.dp))
            .clickable { previewFull = true },
    ) {
        Image(
            bitmap = image,
            contentDescription = "Ảnh biên lai, chạm để phóng to",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
        )
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (draft.amounts.isEmpty()) "Không tự đọc được số tiền · Chạm để xem ảnh"
                else "Chạm ảnh để phóng to và đối chiếu lại",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.22f)) {
                Text(
                    "Phóng to",
                    Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    // 2. Các cảnh báo quan trọng (nếu có)
    if (draft.notCompleted) {
        NoticeBanner(
            icon = AppIcons.AlertTriangle,
            tint = palette.warning,
            container = palette.warningContainer,
            title = "Giao dịch có vẻ chưa hoàn tất",
            detail = "Biên lai có dấu hiệu thất bại hoặc đang xử lý. Hãy kiểm tra kỹ trước khi lưu.",
        )
    }

    if (ownTarget != null) {
        NoticeBanner(
            icon = AppIcons.SwapHorizontal,
            tint = palette.transfer,
            container = palette.transferContainer,
            title = "Phát hiện chuyển khoản nội bộ",
            detail = "Trên biên lai có số tài khoản ${ownTarget.label} của bạn, nên khoản này sẽ được lưu là chuyển nội bộ.",
        )
    }

    val ready = value > 0 && bank != null && !saving
    if (existing != null) {
        NoticeBanner(
            icon = AppIcons.AlertTriangle,
            tint = palette.warning,
            container = palette.warningContainer,
            title = "Có thể giao dịch này đã ghi rồi",
            detail = "${formatVnd(existing.amount)} · ${dateTimeText(existing.occurredAt)} · ${existing.content}",
            action = if (keepImage) {
                {
                    FilledTonalButton(
                        onClick = { save { existing.id to "Đã gắn ảnh vào giao dịch có sẵn." } },
                        enabled = ready,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Chỉ gắn ảnh vào giao dịch đó") }
                }
            } else null,
        )
    }

    // 3. Thẻ Số tiền & Ngân hàng
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MoneyInputField(
                label = "Số tiền đã chuyển",
                digits = amount,
                onDigitsChange = { amount = it },
                presets = emptyList(),
                showZeroZeroZero = false,
            )
            if (draft.amounts.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Hint("Số khác đọc được trên biên lai")
                    Choices(draft.amounts, value, ::formatVnd) { amount = it.toString() }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Chuyển từ", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Choices<Bank?>(Bank.entries, bank, { if (it == Bank.OTHER) "Khác" else it!!.label }) { onBank(it!!) }
                if (bank == null) {
                    Text(
                        "Chọn ngân hàng bạn đã dùng để chuyển.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning,
                    )
                }
            }
        }
    }

    // 4. Thẻ Nội dung, Thời gian & Danh mục
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                label = { Text("Nội dung và người nhận") },
                colors = appTextFieldColors(),
            )

            // Ngày giờ giao dịch (cho phép chỉnh nhanh)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Thời gian", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StatusPill(dateTimeText(at), MaterialTheme.colorScheme.primary)
                }
                val today = LocalDate.now(zone)
                val currentDate = at.toLocalDate(zone)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(today to "Hôm nay", today.minusDays(1) to "Hôm qua").forEach { (d, label) ->
                        val active = currentDate == d
                        Surface(
                            onClick = {
                                val time = Instant.ofEpochMilli(at).atZone(zone).toLocalTime()
                                at = d.atTime(time).atZone(zone).toInstant().toEpochMilli()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                label,
                                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingDate = true },
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(if (currentDate != today && currentDate != today.minusDays(1)) currentDate.show() else "Chọn ngày")
                    }
                }
                if (draft.occurredAt == null) {
                    Hint("Biên lai không có giờ rõ ràng nên tạm lấy giờ hiện tại.")
                } else {
                    TextButton({ at = System.currentTimeMillis() }) { Text("Đặt về giờ hiện tại") }
                }
            }

            if (ownTarget == null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Danh mục", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Choices<CategoryEntity?>(listOf(null) + categories, categories.find { it.id == categoryId }, { it?.name ?: "Tự động" }) { categoryId = it?.id }
                }
            }
        }
    }

    // 5. Tùy chọn lưu ảnh
    GlassCard(contentPadding = 12.dp) {
        SettingRow(
            title = "Lưu kèm ảnh biên lai",
            detail = "Ảnh nằm trong bộ nhớ riêng của app",
            icon = AppIcons.Photo,
        ) { Switch(keepImage, { keepImage = it }) }
    }

    // 6. Nút hành động chính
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
        enabled = ready,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        if (saving) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.width(8.dp))
            Text("Đang lưu…", style = MaterialTheme.typography.titleMedium)
        } else {
            Text(
                when {
                    existing != null -> "Vẫn ghi thành khoản mới"
                    ownTarget != null -> "Lưu chuyển nội bộ"
                    else -> "Lưu khoản chi"
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }

    // Xem ảnh biên lai phóng to toàn màn hình
    if (previewFull) {
        Dialog(
            onDismissRequest = { previewFull = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.92f))
                    .clickable { previewFull = false },
                contentAlignment = Alignment.Center,
            ) {
                Image(image, "Ảnh biên lai phóng to", Modifier.fillMaxSize().padding(16.dp), contentScale = ContentScale.Fit)
                IconButton(
                    onClick = { previewFull = false },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .safeDrawingPadding()
                        .padding(16.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f)),
                ) {
                    Icon(Icons.Default.Close, "Đóng", tint = Color.White)
                }
            }
        }
    }
}
