package vn.personal.sochitieu.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.BudgetPeriod
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.TxType

@Serializable
@Entity(tableName = "transactions", indices = [Index("occurredAt"), Index("postedAt"), Index("fingerprint")])
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bank: Bank,
    val direction: Direction,
    val type: TxType,
    val amount: Long,
    /** Phí lộ ra khi gộp chuyển khoản lệch số tiền; chỉ có ở chiều OUT và được tính là chi. */
    val feeAmount: Long = 0,
    val balance: Long? = null,
    val occurredAt: Long,
    /** Lúc thông báo được đăng (hoặc lúc nhập tay). */
    val postedAt: Long,
    val timeFromText: Boolean = false,
    val content: String,
    val categoryId: Long? = null,
    val transferState: TransferState = TransferState.NONE,
    val linkedTransactionId: Long? = null,
    /** Đọc bằng bộ đọc chung, chưa được xác nhận: không tính vào tổng. */
    val needsReview: Boolean = false,
    val fingerprint: String = "",
    /** Khoản hàng tháng mà giao dịch này trả, và tháng được trả (có thể khác tháng giao dịch). */
    val billId: Long? = null,
    val billMonth: Int? = null,
    /** Người dùng đã tự chọn (kể cả chọn "không phải"): không tự gắn lại. */
    @ColumnInfo(defaultValue = "0") val billManual: Boolean = false,
    /** Cặp chuyển nội bộ có số tài khoản của mình làm chứng, không chỉ trùng số tiền và giờ. */
    @ColumnInfo(defaultValue = "0") val accountVerified: Boolean = false,
    /** Số tài khoản, tên người nhận đọc được từ thông báo hoặc biên lai; xem Payee. */
    @ColumnInfo(defaultValue = "") val payee: String = "",
    @ColumnInfo(defaultValue = "NONE") val categorySource: CategorySource = CategorySource.NONE,
    /** Khoản chi chia cho mấy người, gồm cả mình; 0 = không chia. Xem Splits. */
    @ColumnInfo(defaultValue = "0") val people: Int = 0,
    /** Tổng tiền chờ người khác trả lại, và số đã nhận. [reimbursed] do Ledger tính, không sửa tay. */
    @ColumnInfo(defaultValue = "0") val owed: Long = 0,
    @ColumnInfo(defaultValue = "0") val reimbursed: Long = 0,
    /** Khoản tiền vào này là người khác trả lại cho khoản chi nào. */
    val repaysId: Long? = null,
    /** Người dùng chọn có đem khoản thu này chia theo kế hoạch tháng không; null = tự đoán, xem PlanIncome. */
    val inPlan: Boolean? = null,
    /** Phần tiền thuộc mục khác với [categoryId], dạng "mục:số tiền;…"; trống = không chia. Xem Parts. */
    @ColumnInfo(defaultValue = "") val parts: String = "",
    /** Số từng người khác phải trả khi chia không đều, dạng "số tiền;…", tổng luôn bằng [owed]; trống = chia đều. Xem Splits. */
    @ColumnInfo(defaultValue = "") val shares: String = "",
    /**
     * Các khoản chi cộng lại để chia chung (một bữa ăn trả nhiều lần) có cùng số này, là id của một khoản trong nhóm; null = chia riêng.
     * [people], [shares] giống nhau ở mọi khoản; [owed], [reimbursed] là phần của riêng khoản này. Xem Splits.
     */
    val splitGroup: Long? = null,
    /** Tên những người khác, theo thứ tự của Splits.sharesOf, dạng "Nam;;Lan"; chỗ trống là chưa đặt tên. Giống nhau ở mọi khoản chia chung. */
    @ColumnInfo(defaultValue = "") val names: String = "",
    /** Người dùng chọn khoản trả lại này là của ai trong [names], dạng "Nam;Lan"; trống = tự đoán. Xem Splits.payersOf. */
    @ColumnInfo(defaultValue = "") val payer: String = "",
    /** Một lần chuyển trả cho nhiều bữa: phần của các khoản chi khác [repaysId], dạng "id:số tiền;…"; còn lại là của [repaysId]. Xem Splits.pieces. */
    @ColumnInfo(defaultValue = "") val repayParts: String = "",
    /**
     * Tiền người khác đã trả cho cùng bữa, dạng "vị trí trong [names]:số tiền:nội dung;…". Không phải tiền của mình nên không nằm trong
     * [amount] và không được tính là chi; chỉ dùng để chia. Giống nhau ở mọi khoản chia chung. Xem Splits.extrasOf.
     */
    @ColumnInfo(defaultValue = "") val extras: String = "",
    /** Khi có [extras] hoặc [solo] và chia không đều: phần từng người khác phải chịu, dạng "số tiền;…"; trống = chia đều. Xem Splits.portionsOf. */
    @ColumnInfo(defaultValue = "") val portions: String = "",
    /** Số mình tự chịu riêng, trừ ra trước rồi phần còn lại mới chia đều (có cả mình). Giống nhau ở mọi khoản chia chung. */
    @ColumnInfo(defaultValue = "0") val solo: Long = 0,
)

/** Khoản phải đóng hàng tháng: tiền nhà, điện, trả góp... Tháng lưu theo YearMonth.toIndex(). */
@Serializable
@Entity(tableName = "monthly_bills")
data class MonthlyBillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Số tiền dự kiến; số thực đóng lấy từ giao dịch. */
    val expectedAmount: Long,
    val dueDay: Int,
    /** Từ khóa nhận diện, cách nhau bằng dấu phẩy. Trống = chỉ gắn tay. */
    val keywords: String = "",
    val categoryId: Long? = null,
    val startMonth: Int,
    /** Tháng cuối còn phải đóng; null = chưa ngừng. */
    val endMonth: Int? = null,
    /** Nhóm trong kế hoạch tháng; null = theo danh mục, không có nữa thì là chi phí cố định riêng. */
    val planGroupId: Long? = null,
    /** Mấy tháng đóng một lần: 1, 6 hoặc 12. [expectedAmount] là số tiền của cả lần đóng. */
    @ColumnInfo(defaultValue = "1") val everyMonths: Int = 1,
    /** Một tháng phải đóng, làm mốc tính các kỳ khác; chỉ dùng khi [everyMonths] > 1. */
    val dueMonth: Int? = null,
)

/** Một khoản khi chia tiền thu vào hàng tháng: số tiền cố định, hoặc tỷ lệ của phần còn lại. */
@Serializable
@Entity(tableName = "plan_groups")
data class PlanGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val percent: Int = 0,
    /** Khác null thì được trừ trước, không chia theo tỷ lệ. */
    val fixedAmount: Long? = null,
    /** Nhóm nhận các khoản gửi tiết kiệm. */
    val isSavings: Boolean = false,
    val position: Int = 0,
    /** Mục tiêu tích lũy nhận tiền của nhóm này. */
    val goalId: Long? = null,
)

/** Mục tiêu tích lũy. Số hiện có = [saved] + tiền vào các nhóm nối với nó sau [since]. */
@Serializable
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Long,
    val saved: Long = 0,
    val since: Long = 0,
)

@Entity(tableName = "raw_notifications", indices = [Index("postedAt"), Index("dedupKey", unique = true)])
data class RawNotificationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val bank: Bank,
    val title: String,
    val text: String,
    val postedAt: Long,
    val dedupKey: String,
    val parsed: Boolean = false,
)

/** Cặp người dùng đã tách; không được tự ghép lại. Luôn lưu firstId < secondId. */
@Serializable
@Entity(tableName = "rejected_pairs", primaryKeys = ["firstId", "secondId"])
data class RejectedPairEntity(val firstId: Long, val secondId: Long)

@Serializable
@Entity(tableName = "own_accounts")
data class OwnAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Số tài khoản hoặc tên chủ tài khoản. */
    val value: String,
    /** Ngân hàng của số tài khoản; null với tên, hoặc số lưu từ phiên bản cũ. */
    val bank: Bank? = null,
)

@Serializable
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Khoản thuộc nhóm này được liệt kê ở mục hóa đơn của báo cáo. */
    val isBill: Boolean = false,
    /** Nhóm trong kế hoạch tháng. */
    val planGroupId: Long? = null,
)

@Serializable
@Entity(
    tableName = "category_rules",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("categoryId")],
)
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyword: String,
    val categoryId: Long,
)

@Serializable
@Entity(
    tableName = "budgets",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("categoryId")],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val period: BudgetPeriod,
    /** null = tổng chi tiêu. */
    val categoryId: Long? = null,
    val limitAmount: Long,
    /** Hạn mức ngày tự chia đều tiền được chia cho cả tháng (xem DailyShares); khi đó [limitAmount] không được dùng. */
    @ColumnInfo(defaultValue = "0") val autoDaily: Boolean = false,
)

/** Mức cảnh báo đã bắn cho từng hạn mức trong từng kỳ. */
@Entity(tableName = "alert_state", primaryKeys = ["budgetId", "periodStart"])
data class AlertStateEntity(val budgetId: Long, val periodStart: Long, val level: Int)

@Serializable
@Entity(
    tableName = "receipts",
    foreignKeys = [ForeignKey(TransactionEntity::class, ["id"], ["transactionId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("transactionId")],
)
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionId: Long,
    val fileName: String,
)

@Serializable
@Entity(tableName = "bank_sources")
data class BankSourceEntity(@PrimaryKey val packageName: String, val bank: Bank, val appLabel: String)

/** Số dư người dùng tự nhập, làm mốc để tính lần đối chiếu sau. */
@Serializable
@Entity(tableName = "balance_checks", indices = [Index("bank", "checkedAt")])
data class BalanceCheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val bank: Bank,
    val balance: Long,
    val checkedAt: Long,
)
