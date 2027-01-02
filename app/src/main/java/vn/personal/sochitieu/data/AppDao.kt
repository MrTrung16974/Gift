package vn.personal.sochitieu.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Direction

@Dao
interface AppDao {
    // Giao dịch
    @Insert suspend fun insert(tx: TransactionEntity): Long
    @Update suspend fun update(vararg tx: TransactionEntity)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTransaction(id: Long)
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun transaction(id: Long): TransactionEntity?
    @Query("SELECT * FROM transactions ORDER BY occurredAt DESC, id DESC") fun observeTransactions(): Flow<List<TransactionEntity>>
    @Query("SELECT * FROM transactions ORDER BY id") suspend fun transactions(): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE occurredAt >= :from AND occurredAt < :until")
    suspend fun transactionsBetween(from: Long, until: Long): List<TransactionEntity>
    /**
     * Đủ để tính hạn mức và kế hoạch của kỳ này: giao dịch trong kỳ, mọi lần đóng khoản định kỳ, mọi lần chọn tiền đem chia,
     * mọi khoản được trả lại cùng tiền trả lại (có thể nằm ở hai tháng khác nhau, xem Splits.carried).
     */
    @Query("""SELECT * FROM transactions WHERE (occurredAt >= :from AND occurredAt < :until) OR billId IS NOT NULL OR inPlan IS NOT NULL
        OR repaysId IS NOT NULL OR reimbursed > 0 OR splitGroup IS NOT NULL OR id IN (SELECT repaysId FROM transactions WHERE repaysId IS NOT NULL)""")
    suspend fun transactionsForAlerts(from: Long, until: Long): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE type = 'INCOME' AND repaysId IS NULL AND inPlan IS NULL") suspend fun unmarkedIncome(): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE categoryId IS NOT NULL AND categorySource = 'NONE' AND billId IS NULL") suspend fun unlabelledPicks(): List<TransactionEntity>
    @Query("SELECT categoryId FROM transactions WHERE categoryId IS NOT NULL GROUP BY categoryId ORDER BY COUNT(*) DESC") suspend fun commonCategories(): List<Long>
    @Query("SELECT * FROM transactions WHERE fingerprint = :fingerprint") suspend fun byFingerprint(fingerprint: String): List<TransactionEntity>
    @Query("""SELECT * FROM transactions WHERE linkedTransactionId IS NULL AND amount = :amount
        AND direction = :direction AND bank != :notBank""")
    suspend fun matchPool(amount: Long, direction: Direction, notBank: Bank): List<TransactionEntity>
    @Query("SELECT * FROM transactions WHERE transferState = 'PENDING'") suspend fun pendingTransfers(): List<TransactionEntity>

    @Query("""SELECT * FROM transactions WHERE bank = :bank AND direction = :direction AND amount = :amount
        AND occurredAt BETWEEN :from AND :until""")
    suspend fun similar(bank: Bank, direction: Direction, amount: Long, from: Long, until: Long): List<TransactionEntity>

    /** Giao dịch có dính tới chia tiền với người khác. */
    @Query("""SELECT * FROM transactions WHERE repaysId IS NOT NULL OR people > 0 OR owed > 0 OR reimbursed > 0 OR splitGroup IS NOT NULL
        OR id IN (SELECT repaysId FROM transactions WHERE repaysId IS NOT NULL)""")
    suspend fun splitTransactions(): List<TransactionEntity>

    // Thông báo thô
    /** @return -1 nếu thông báo này đã được lưu. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertRaw(raw: RawNotificationEntity): Long
    @Query("UPDATE raw_notifications SET parsed = 1 WHERE id = :id") suspend fun markParsed(id: Long)
    /** Giữ lại dòng để không xử lý lại, chỉ bỏ nội dung. */
    @Query("UPDATE raw_notifications SET title = '', text = '(đã bỏ nội dung có OTP)' WHERE id = :id") suspend fun eraseRaw(id: Long)
    @Query("SELECT * FROM raw_notifications ORDER BY postedAt DESC") fun observeRaw(): Flow<List<RawNotificationEntity>>
    @Query("SELECT * FROM raw_notifications WHERE bank = :bank AND postedAt = :postedAt") suspend fun rawAt(bank: Bank, postedAt: Long): List<RawNotificationEntity>
    @Query("DELETE FROM raw_notifications WHERE postedAt < :before") suspend fun deleteRawBefore(before: Long)

    // Chuyển khoản nội bộ
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun reject(pair: RejectedPairEntity)
    @Delete suspend fun unreject(pair: RejectedPairEntity)
    @Query("DELETE FROM rejected_pairs WHERE firstId = :id OR secondId = :id") suspend fun deleteRejectedOf(id: Long)
    @Query("SELECT * FROM rejected_pairs") suspend fun rejectedPairs(): List<RejectedPairEntity>
    @Query("SELECT * FROM rejected_pairs") fun observeRejected(): Flow<List<RejectedPairEntity>>
    @Upsert suspend fun upsert(account: OwnAccountEntity)
    @Delete suspend fun delete(account: OwnAccountEntity)
    @Query("SELECT * FROM own_accounts ORDER BY id") fun observeOwnAccounts(): Flow<List<OwnAccountEntity>>
    @Query("SELECT * FROM own_accounts") suspend fun ownAccounts(): List<OwnAccountEntity>

    // Danh mục
    /** Những lần người dùng tự chọn danh mục, để học theo. */
    @Query("SELECT * FROM transactions WHERE categorySource = 'MANUAL' AND categoryId IS NOT NULL AND billId IS NULL")
    suspend fun manualPicks(): List<TransactionEntity>
    @Insert suspend fun insert(category: CategoryEntity): Long
    @Update suspend fun update(category: CategoryEntity)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)
    @Query("UPDATE transactions SET categoryId = NULL, categorySource = 'NONE' WHERE categoryId = :categoryId")
    suspend fun clearCategoryOnTransactions(categoryId: Long)
    @Query("SELECT * FROM transactions WHERE parts != ''") suspend fun transactionsWithParts(): List<TransactionEntity>
    @Query("UPDATE monthly_bills SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategoryOnBills(categoryId: Long)
    @Query("SELECT * FROM categories ORDER BY id") fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories") suspend fun categories(): List<CategoryEntity>
    @Insert suspend fun insert(rule: CategoryRuleEntity)
    @Update suspend fun update(rule: CategoryRuleEntity)
    @Delete suspend fun delete(rule: CategoryRuleEntity)
    @Query("SELECT * FROM category_rules ORDER BY categoryId, keyword") fun observeRules(): Flow<List<CategoryRuleEntity>>
    @Query("SELECT * FROM category_rules") suspend fun rules(): List<CategoryRuleEntity>

    // Hạn mức
    @Upsert suspend fun upsert(budget: BudgetEntity)
    @Delete suspend fun delete(budget: BudgetEntity)
    @Query("SELECT * FROM budgets ORDER BY period, id") fun observeBudgets(): Flow<List<BudgetEntity>>
    @Query("SELECT * FROM budgets") suspend fun budgets(): List<BudgetEntity>
    @Query("SELECT level FROM alert_state WHERE budgetId = :budgetId AND periodStart = :periodStart")
    suspend fun alertLevel(budgetId: Long, periodStart: Long): Int?
    @Upsert suspend fun upsert(state: AlertStateEntity)
    @Query("DELETE FROM alert_state WHERE periodStart < :before") suspend fun deleteAlertStateBefore(before: Long)
    @Query("DELETE FROM alert_state WHERE budgetId = :budgetId") suspend fun deleteAlertState(budgetId: Long)

    // Khoản hàng tháng
    /** @return id mới, hoặc -1 nếu là cập nhật. */
    @Upsert suspend fun upsert(bill: MonthlyBillEntity): Long
    @Delete suspend fun delete(bill: MonthlyBillEntity)
    @Query("SELECT * FROM monthly_bills ORDER BY dueDay, id") fun observeBills(): Flow<List<MonthlyBillEntity>>
    @Query("SELECT * FROM monthly_bills") suspend fun bills(): List<MonthlyBillEntity>
    @Query("SELECT * FROM transactions WHERE billId = :billId") suspend fun transactionsOfBill(billId: Long): List<TransactionEntity>
    @Query("UPDATE transactions SET billId = NULL, billMonth = NULL WHERE billId = :billId AND billManual = 0")
    suspend fun clearAutoBill(billId: Long)
    @Query("UPDATE transactions SET billId = NULL, billMonth = NULL, billManual = 0 WHERE billId = :billId")
    suspend fun clearBill(billId: Long)

    // Kế hoạch tháng
    @Insert suspend fun insert(group: PlanGroupEntity): Long
    @Upsert suspend fun upsert(group: PlanGroupEntity): Long
    @Query("DELETE FROM plan_groups WHERE id = :id") suspend fun deletePlanGroup(id: Long)
    @Query("SELECT * FROM plan_groups ORDER BY position, id") fun observePlanGroups(): Flow<List<PlanGroupEntity>>
    @Query("SELECT * FROM plan_groups ORDER BY position, id") suspend fun planGroups(): List<PlanGroupEntity>
    @Insert suspend fun insert(goal: GoalEntity): Long
    @Update suspend fun update(goal: GoalEntity)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoal(id: Long)
    @Query("SELECT * FROM goals ORDER BY id") fun observeGoals(): Flow<List<GoalEntity>>
    @Query("SELECT * FROM goals ORDER BY id") suspend fun goals(): List<GoalEntity>
    @Query("UPDATE plan_groups SET goalId = NULL WHERE goalId = :goalId") suspend fun clearGoalOnPlanGroups(goalId: Long)
    @Query("UPDATE plan_groups SET goalId = :goalId WHERE id IN (:ids)") suspend fun setPlanGroupGoal(ids: List<Long>, goalId: Long)
    @Query("UPDATE categories SET planGroupId = NULL WHERE planGroupId = :groupId") suspend fun clearPlanGroupOnCategories(groupId: Long)
    @Query("UPDATE monthly_bills SET planGroupId = NULL WHERE planGroupId = :groupId") suspend fun clearPlanGroupOnBills(groupId: Long)
    @Query("UPDATE categories SET planGroupId = :groupId WHERE id IN (:ids)") suspend fun setCategoryPlanGroup(ids: List<Long>, groupId: Long)
    @Query("UPDATE monthly_bills SET planGroupId = :groupId WHERE id IN (:ids)") suspend fun setBillPlanGroup(ids: List<Long>, groupId: Long)

    // Đối chiếu số dư
    @Insert suspend fun insert(check: BalanceCheckEntity)
    @Query("SELECT * FROM balance_checks ORDER BY checkedAt DESC, id DESC") fun observeBalanceChecks(): Flow<List<BalanceCheckEntity>>
    @Query("SELECT * FROM balance_checks") suspend fun balanceChecks(): List<BalanceCheckEntity>
    @Query("DELETE FROM balance_checks WHERE bank = :bank") suspend fun deleteBalanceChecks(bank: Bank)

    /** Khoản ghi từ biên lai hoặc suy ra từ ngân hàng bên kia, đang chờ thông báo của chính giao dịch đó (nếu có). */
    @Query("""SELECT * FROM transactions WHERE (fingerprint LIKE 'receipt|%' OR fingerprint LIKE 'inferred|%') AND balance IS NULL
        AND bank = :bank AND direction = :direction AND amount = :amount AND occurredAt BETWEEN :from AND :until ORDER BY occurredAt""")
    suspend fun awaitingNotification(bank: Bank, direction: Direction, amount: Long, from: Long, until: Long): List<TransactionEntity>

    // Hóa đơn
    @Insert suspend fun insert(receipt: ReceiptEntity)
    @Delete suspend fun delete(receipt: ReceiptEntity)
    @Query("SELECT * FROM receipts") fun observeReceipts(): Flow<List<ReceiptEntity>>
    @Query("SELECT * FROM receipts") suspend fun receipts(): List<ReceiptEntity>
    @Query("SELECT * FROM receipts WHERE transactionId = :txId") suspend fun receiptsOf(txId: Long): List<ReceiptEntity>

    // Nguồn thông báo
    @Upsert suspend fun upsert(source: BankSourceEntity)
    @Query("DELETE FROM bank_sources WHERE packageName = :packageName") suspend fun deleteSource(packageName: String)
    @Query("SELECT * FROM bank_sources") fun observeSources(): Flow<List<BankSourceEntity>>
    @Query("SELECT * FROM bank_sources") suspend fun sources(): List<BankSourceEntity>
    @Query("SELECT * FROM bank_sources WHERE packageName = :packageName") suspend fun source(packageName: String): BankSourceEntity?

    // Khôi phục
    @Insert suspend fun insertTransactions(items: List<TransactionEntity>)
    @Insert suspend fun insertRejected(items: List<RejectedPairEntity>)
    @Insert suspend fun insertOwnAccounts(items: List<OwnAccountEntity>)
    @Insert suspend fun insertCategories(items: List<CategoryEntity>)
    @Insert suspend fun insertRules(items: List<CategoryRuleEntity>)
    @Insert suspend fun insertBudgets(items: List<BudgetEntity>)
    @Insert suspend fun insertReceipts(items: List<ReceiptEntity>)
    @Insert suspend fun insertBills(items: List<MonthlyBillEntity>)
    @Insert suspend fun insertBalanceChecks(items: List<BalanceCheckEntity>)
    @Insert suspend fun insertPlanGroups(items: List<PlanGroupEntity>)
    @Insert suspend fun insertGoals(items: List<GoalEntity>)
    @Insert suspend fun insertSources(items: List<BankSourceEntity>)
    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM rejected_pairs") suspend fun clearRejected()
    @Query("DELETE FROM own_accounts") suspend fun clearOwnAccounts()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM alert_state") suspend fun clearAlertState()
    @Query("DELETE FROM bank_sources") suspend fun clearSources()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM monthly_bills") suspend fun clearBills()
    @Query("DELETE FROM balance_checks") suspend fun clearBalanceChecks()
    @Query("DELETE FROM plan_groups") suspend fun clearPlanGroups()
    @Query("DELETE FROM goals") suspend fun clearGoals()
}
