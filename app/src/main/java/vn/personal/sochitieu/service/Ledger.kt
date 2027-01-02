package vn.personal.sochitieu.service

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import vn.personal.sochitieu.data.AppDatabase
import vn.personal.sochitieu.data.BalanceCheckEntity
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.GoalEntity
import vn.personal.sochitieu.data.MonthlyBillEntity
import vn.personal.sochitieu.data.OwnAccountEntity
import vn.personal.sochitieu.data.RawNotificationEntity
import vn.personal.sochitieu.data.ReceiptStore
import vn.personal.sochitieu.data.Settings
import vn.personal.sochitieu.data.TransactionEntity
import vn.personal.sochitieu.domain.BalanceGap
import vn.personal.sochitieu.domain.BalanceReconciler
import vn.personal.sochitieu.domain.Bank
import vn.personal.sochitieu.domain.Categorizer
import vn.personal.sochitieu.domain.CategoryLearner
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.Deduplicator
import vn.personal.sochitieu.domain.Direction
import vn.personal.sochitieu.domain.Goals
import vn.personal.sochitieu.domain.MonthlyBills
import vn.personal.sochitieu.domain.Part
import vn.personal.sochitieu.domain.Parts
import vn.personal.sochitieu.domain.Payee
import vn.personal.sochitieu.domain.Refunds
import vn.personal.sochitieu.domain.Savings
import vn.personal.sochitieu.domain.Splits
import vn.personal.sochitieu.domain.TransferMatcher
import vn.personal.sochitieu.domain.TransferState
import vn.personal.sochitieu.domain.MealCategory
import vn.personal.sochitieu.domain.MonthPlan
import vn.personal.sochitieu.domain.foldForKeywords
import vn.personal.sochitieu.domain.foldVietnamese
import vn.personal.sochitieu.data.PlanGroupEntity
import vn.personal.sochitieu.domain.TxType
import vn.personal.sochitieu.domain.defaultType
import vn.personal.sochitieu.domain.parser.GenericParser
import vn.personal.sochitieu.domain.parser.ParsedTransaction
import vn.personal.sochitieu.domain.parser.ParserRegistry
import vn.personal.sochitieu.domain.toIndex
import vn.personal.sochitieu.domain.toLocalDate
import vn.personal.sochitieu.work.Work
import java.time.ZoneId

/** Nơi duy nhất ghi giao dịch. Mọi thay đổi chạy tuần tự rồi tính lại cảnh báo. */
class Ledger(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: Settings,
    private val alerts: AlertManager,
    private val asker: CategoryAsker,
    private val receipts: ReceiptStore,
    private val scope: CoroutineScope,
    private val parsers: ParserRegistry = ParserRegistry(),
) {
    private val dao = db.dao()
    private val mutex = Mutex()

    private suspend fun <T> change(block: suspend () -> T): T {
        val result = mutex.withLock { db.withTransaction { block().also { repairSplits() } } }
        alerts.evaluate()
        asker.refresh()
        return result
    }

    private suspend fun repairSplits() = Splits.repair(dao.splitTransactions()).forEach { dao.update(it) }

    /** @param people gồm cả mình; dưới 2 là thôi chia. Tiền đã gắn vẫn giữ. */
    suspend fun setSplit(id: Long, people: Int) = change {
        editSplit(id) { Splits.split(it, people) }
    }

    /** Sửa cách chia của khoản [id], hoặc của cả nhóm nếu nó đang được chia chung. */
    private suspend fun editSplit(id: Long, edit: (TransactionEntity) -> TransactionEntity?) {
        val tx = dao.transaction(id)?.takeIf { it.type == TxType.EXPENSE } ?: return
        val items = Splits.groupOf(tx, dao.splitTransactions())
        edit(Splits.whole(items))?.let { whole -> Splits.spread(whole, items).forEach { dao.update(it.copy(needsReview = false)) } }
    }

    /** Mình chịu riêng [amount], phần còn lại chia đều; 0 là bỏ. */
    suspend fun setSolo(id: Long, amount: Long) = change {
        editSplit(id) { Splits.planned(Splits.withSolo(it, amount), it.amount, it.people) }
    }

    /** Tiền mặt mình đã trả cho bữa nhưng chưa ghi vào sổ. */
    data class Cash(val amount: Long, val label: String)

    /**
     * Cộng khoản [id] với các khoản [others] rồi chia chung; khoản không còn trong [others] thì tách ra.
     * @param draft cách chia đang sửa: số người, tên, tiền người khác trả. @param cash được ghi thành khoản chi thật rồi cộng vào nhóm.
     */
    suspend fun splitTogether(id: Long, others: Set<Long>, draft: TransactionEntity, cash: List<Cash> = emptyList()) = change {
        val opener = dao.transaction(id)?.takeIf { it.type == TxType.EXPENSE } ?: return@change
        val added = cash.map { item ->
            val tx = categorized(
                TransactionEntity(
                    bank = Bank.OTHER, direction = Direction.OUT, type = TxType.EXPENSE, amount = item.amount, occurredAt = opener.occurredAt, postedAt = System.currentTimeMillis(),
                    content = item.label, fingerprint = Deduplicator.fingerprint(Bank.OTHER, Direction.OUT, item.amount, item.label),
                ),
            )
            // Không đoán được thì theo mục của bữa; không phải người dùng tự chọn nên app không học theo.
            dao.insert(if (tx.categoryId == null && opener.categoryId != null) tx.copy(categoryId = opener.categoryId, categorySource = CategorySource.KEYWORD) else tx)
        }
        val joined = others + added
        val all = (dao.splitTransactions() + (joined + id).mapNotNull { dao.transaction(it) }).distinctBy { it.id }
        Splits.together(id, joined, draft.people, all, draft).forEach { dao.update(it) }
        MealCategory.joined(id, mealOf(id)).forEach { dao.update(it) }
    }

    /** Chia không đều: [others] là phần từng người khác, phần còn lại là của mình; [origins] xem Splits.reseated. Tiền đã gắn vẫn giữ. */
    suspend fun setShares(id: Long, others: List<Long>, names: List<String>, origins: List<Int?>) = change {
        renamePayers(id, names)
        editSplit(id) { Splits.withShares(Splits.reseated(it, origins, names), others) }
    }

    /** Đặt tên từng người, theo thứ tự Splits.sharesOf. */
    suspend fun setNames(id: Long, names: List<String>) = change {
        renamePayers(id, names)
        editSplit(id) { it.copy(names = Splits.formatNames(names)) }
    }

    /** Đổi tên một người thì khoản đã chọn là của người đó đổi theo. */
    private suspend fun renamePayers(id: Long, names: List<String>) {
        val all = dao.splitTransactions()
        val items = Splits.groupOf(all.find { it.id == id } ?: return, all)
        val old = Splits.namesOf(Splits.whole(items))
        if (old.size != names.size) return
        val renamed = old.zip(names.map { it.trim() }).toMap()
        val ids = Splits.receivedFor(items, all).map { it.id }.toSet()
        all.filter { it.id in ids && it.payer.isNotEmpty() }.forEach { tx ->
            // Trả cho nhiều bữa thì bữa khác có thể vẫn dùng tên cũ.
            val payers = tx.payer.split(';').flatMap { listOfNotNull(renamed[it] ?: it, it.takeIf { tx.repayParts.isNotEmpty() }) }
            dao.update(tx.copy(payer = Splits.formatNames(payers.filter { it.isNotEmpty() }.distinct())))
        }
    }

    /** Khoản trả lại này là của ai; rỗng là để app tự đoán. */
    suspend fun setPayer(incomeId: Long, names: List<String>) = change {
        dao.transaction(incomeId)?.takeIf { it.repaysId != null }?.let { dao.update(it.copy(payer = Splits.formatNames(names))) }
        Unit
    }

    /** Sửa tay tổng số chờ nhận, hoặc thôi chờ phần còn lại. */
    suspend fun setOwed(id: Long, owed: Long) = change {
        editSplit(id) { it.copy(owed = owed, shares = if (Splits.isSettled(it)) "" else it.shares) }
    }

    /** Khoản tiền vào này là người khác trả lại cho [expenseId]; null là gỡ ra. */
    suspend fun setRepays(incomeId: Long, expenseId: Long?) = change {
        val tx = dao.transaction(incomeId)?.takeIf { it.type == TxType.INCOME } ?: return@change
        if (expenseId != null && dao.transaction(expenseId)?.type != TxType.EXPENSE) return@change
        // Gỡ một khoản hoàn tiền nghĩa là thu nhập thật: ghi lại để không tự gắn nữa.
        val inPlan = if (expenseId == null && Refunds.isRefund(tx.content)) false else tx.inPlan
        dao.update(tx.copy(repaysId = expenseId, repayParts = "", payer = "", inPlan = inPlan, needsReview = false))
    }

    private fun debtOf(name: String, all: List<TransactionEntity>) = Splits.debts(all).find { it.name.foldVietnamese() == name.foldVietnamese() }

    /** Khoản tiền vào này là [name] trả cho mọi bữa còn nợ, bữa cũ trước. */
    suspend fun settleDebt(name: String, incomeId: Long) = change {
        val tx = dao.transaction(incomeId)?.takeIf { it.type == TxType.INCOME && it.repaysId == null } ?: return@change
        debtOf(name, dao.splitTransactions())?.let { dao.update(Splits.settle(tx, it)) }
        Unit
    }

    /** [name] trả tiền mặt hết mọi bữa còn nợ. */
    suspend fun settleDebtInCash(name: String, now: Long = System.currentTimeMillis()) = change {
        val debt = debtOf(name, dao.splitTransactions()) ?: return@change
        val content = "Trả tiền mặt: ${debt.name}, ${debt.meals.size} khoản"
        val cash = TransactionEntity(
            bank = Bank.OTHER, direction = Direction.IN, type = TxType.INCOME, amount = debt.total, occurredAt = now, postedAt = now,
            content = content, fingerprint = Deduplicator.fingerprint(Bank.OTHER, Direction.IN, debt.total, content),
        )
        dao.insert(Splits.settle(cash, debt))
        Unit
    }

    suspend fun receiveCash(expenseId: Long, amount: Long, payer: String = "", now: Long = System.currentTimeMillis()) = change {
        val expense = dao.transaction(expenseId)?.takeIf { it.type == TxType.EXPENSE } ?: return@change
        val content = "Trả tiền mặt: ${Splits.whole(Splits.groupOf(expense, dao.splitTransactions())).content}".trim().trimEnd(':')
        dao.insert(
            TransactionEntity(
                bank = Bank.OTHER, direction = Direction.IN, type = TxType.INCOME, amount = amount, occurredAt = now, postedAt = now,
                content = content, fingerprint = Deduplicator.fingerprint(Bank.OTHER, Direction.IN, amount, content), repaysId = expenseId, payer = payer,
            ),
        )
        Unit
    }

    /** Có đem khoản thu này chia theo kế hoạch tháng không; các khoản cùng nội dung sau này theo lựa chọn đó. */
    suspend fun setInPlan(id: Long, inPlan: Boolean) = change {
        dao.transaction(id)?.let { dao.update(it.copy(inPlan = inPlan)) }
        Unit
    }

    suspend fun seedCategories() = mutex.withLock {
        db.withTransaction {
            if (dao.categories().isEmpty()) {
                Categorizer.DEFAULTS.forEach { d ->
                    val id = dao.insert(CategoryEntity(name = d.name, isBill = d.isBill))
                    d.keywords.forEach { dao.insert(CategoryRuleEntity(keyword = it, categoryId = id)) }
                }
            }
            seedPlan()
            if (!settings.spendingTagsAdded) addSpendingTags()
            if (!settings.groceriesSplit) splitGroceries()
            if (!settings.moreKeywordsAdded) Categorizer.missing(dao.categories(), dao.rules()).forEach { dao.insert(it) }
        }
        settings.spendingTagsAdded = true
        settings.moreKeywordsAdded = true
        settings.groceriesSplit = true
    }

    /** Sổ cũ: tách tiền đi chợ khỏi Mua sắm để tính vào Thực phẩm, và đổi tên nhóm Giải trí cố định. */
    private suspend fun splitGroceries() {
        val groups = dao.planGroups()
        if (groups.none { it.name.foldVietnamese() == MonthPlan.FUN_GROUP.foldVietnamese() }) {
            groups.find { it.name == MonthPlan.OLD_FUN_GROUP }?.let { dao.upsert(it.copy(name = MonthPlan.FUN_GROUP)) }
        }
        val categories = dao.categories()
        val rules = dao.rules()
        val id = categories.find { it.name.foldVietnamese() == Categorizer.GROCERIES.foldVietnamese() }?.id
            ?: dao.insert(CategoryEntity(name = Categorizer.GROCERIES, planGroupId = MonthPlan.guessGroup(Categorizer.GROCERIES, groups)?.id))
        val moved = Categorizer.misplacedGroceries(categories, rules)
        if (moved.isEmpty()) return
        Categorizer.filedBy(moved, rules, dao.transactions()).forEach { dao.update(it.copy(categoryId = id)) }
        moved.forEach { dao.update(it.copy(categoryId = id)) }
    }

    /** Thêm các mục chi hay gặp vào nhóm Tiêu dùng; mục trùng tên người dùng đã có thì để nguyên. */
    private suspend fun addSpendingTags() {
        val names = dao.categories().map { it.name.foldVietnamese() }
        val group = MonthPlan.guessGroup("Tiêu dùng", dao.planGroups())?.id
        MonthPlan.SPENDING_TAGS.filter { (name, _) -> name.foldVietnamese() !in names }.forEach { (name, keywords) ->
            val id = dao.insert(CategoryEntity(name = name, planGroupId = group))
            keywords.forEach { dao.insert(CategoryRuleEntity(keyword = it, categoryId = id)) }
        }
    }

    /** Mục chi mới trong nhóm [groupId]. @return id của nó, hoặc của mục cùng tên đã có. */
    suspend fun addCategory(name: String, groupId: Long): Long = change {
        val clean = name.trim()
        dao.categories().find { it.name.foldVietnamese() == clean.foldVietnamese() }?.id ?: dao.insert(CategoryEntity(name = clean, planGroupId = groupId))
    }

    /** Tạo kế hoạch tháng lần đầu và xếp sẵn danh mục, khoản định kỳ vào nhóm; người dùng sửa lại được. */
    private suspend fun seedPlan() {
        if (dao.planGroups().isNotEmpty()) return
        MonthPlan.DEFAULTS.forEach { dao.insert(it) }
        val groups = dao.planGroups()
        val names = dao.categories().map { it.name.foldVietnamese() }.toSet()
        MonthPlan.EXTRA_CATEGORIES.filter { (name, _) -> name.foldVietnamese() !in names }.forEach { (name, keywords) ->
            val id = dao.insert(CategoryEntity(name = name))
            keywords.forEach { dao.insert(CategoryRuleEntity(keyword = it, categoryId = id)) }
        }
        dao.categories().filter { it.planGroupId == null }.forEach { c ->
            MonthPlan.guessGroup(c.name, groups)?.let { dao.setCategoryPlanGroup(listOf(c.id), it.id) }
        }
        dao.bills().filter { it.planGroupId == null }.forEach { b ->
            MonthPlan.guessGroup(b.name, groups)?.let { dao.setBillPlanGroup(listOf(b.id), it.id) }
        }
    }

    /** Lưu một khoản của kế hoạch cùng các danh mục và khoản định kỳ thuộc về nó. */
    suspend fun savePlanGroup(group: PlanGroupEntity, categoryIds: Set<Long>, billIds: Set<Long>) = change {
        val before = dao.categories().filter { it.planGroupId == group.id }.map { it.id }.toSet() to dao.bills().filter { it.planGroupId == group.id }.map { it.id }.toSet()
        if (before != categoryIds to billIds) settleGoals()
        val id = if (group.id == 0L) {
            dao.insert(group.copy(position = (dao.planGroups().maxOfOrNull { it.position } ?: -1) + 1))
        } else {
            dao.upsert(group)
            group.id
        }
        dao.clearPlanGroupOnCategories(id)
        dao.clearPlanGroupOnBills(id)
        dao.setCategoryPlanGroup(categoryIds.toList(), id)
        dao.setBillPlanGroup(billIds.toList(), id)
    }

    /**
     * Chốt số đã tích được của mọi mục tiêu. Gọi trước khi đổi cách nối khoản, danh mục,
     * nếu không tiền cũ sẽ chạy theo cách nối mới.
     */
    private suspend fun settleGoals(now: Long = System.currentTimeMillis()) {
        val goals = dao.goals().ifEmpty { return }
        val sums = Goals(dao.transactions(), dao.planGroups(), dao.categories(), dao.bills(), ZoneId.systemDefault())
        goals.forEach { dao.update(it.copy(saved = sums.saved(it), since = now)) }
    }

    /** @param saved số hiện có người dùng vừa nhập; null thì giữ số app đang tính. */
    suspend fun saveGoal(goal: GoalEntity, saved: Long?, groupIds: Set<Long>, now: Long = System.currentTimeMillis()) = change {
        val linked = dao.planGroups().filter { goal.id != 0L && it.goalId == goal.id }.map { it.id }.toSet()
        if (linked != groupIds) settleGoals(now)
        val old = dao.goals().find { it.id == goal.id }
        val next = goal.copy(saved = saved ?: old?.saved ?: 0, since = if (saved != null || old == null) now else old.since)
        val id = if (old == null) dao.insert(next.copy(id = 0)) else goal.id.also { dao.update(next) }
        dao.clearGoalOnPlanGroups(id)
        dao.setPlanGroupGoal(groupIds.toList(), id)
    }

    suspend fun deleteGoal(id: Long) = change {
        dao.clearGoalOnPlanGroups(id)
        dao.deleteGoal(id)
    }

    suspend fun deletePlanGroup(id: Long) = change {
        settleGoals()
        dao.clearPlanGroupOnCategories(id)
        dao.clearPlanGroupOnBills(id)
        dao.deletePlanGroup(id)
        alerts.forgetPlanGroup(id)
    }

    suspend fun ingest(raw: RawNotificationEntity) {
        val saved = change {
            val rawId = dao.insertRaw(raw)
            if (rawId == -1L) return@change null
            val parsed = parsers.parse(raw.bank, raw.title, raw.text, raw.postedAt)
            if (parsed == null) {
                if (GenericParser.mentionsOtp(raw.text)) dao.eraseRaw(rawId) // Không giữ mã OTP.
                return@change null
            }
            dao.markParsed(rawId)
            val fingerprint = Deduplicator.fingerprint(raw.bank, parsed.direction, parsed.amount, parsed.content)
            if (Deduplicator.isDuplicate(parsed, raw.postedAt, dao.byFingerprint(fingerprint))) return@change null
            if (reportedByOtherApp(raw, parsed)) return@change null

            val awaiting = dao.awaitingNotification(
                raw.bank, parsed.direction, parsed.amount,
                parsed.occurredAt - Deduplicator.AWAIT_WINDOW, parsed.occurredAt + Deduplicator.AWAIT_WINDOW,
            ).minByOrNull { kotlin.math.abs(it.occurredAt - parsed.occurredAt) }
            if (awaiting != null) {
                // Biên lai: giữ nội dung và danh mục người dùng đã xem lại. Vế tự suy ra: lấy nội dung thật.
                dao.update(
                    awaiting.copy(
                        balance = parsed.balance, postedAt = raw.postedAt, occurredAt = parsed.occurredAt,
                        timeFromText = parsed.timeFromText, fingerprint = fingerprint,
                        content = if (Deduplicator.isInferred(awaiting)) parsed.content else awaiting.content,
                        payee = if (parsed.direction == Direction.OUT) Payee.merge(awaiting.payee, payeeIn("${raw.title}\n${raw.text}")) else awaiting.payee,
                    ),
                )
                return@change null
            }

            val pending = parsed.direction == Direction.OUT &&
                TransferMatcher.mentionsOwnAccount(parsed.content, dao.ownAccounts())
            if (Savings.isSavingsAccountSide(parsed.direction, parsed.content)) {
                // Tất toán: tài khoản thanh toán luôn báo số thực nhận, thường gồm cả lãi nên không khớp số trừ ở sổ.
                if (parsed.direction == Direction.OUT) return@change null
                // Tài khoản thanh toán đã báo thì bỏ qua; chưa báo thì ghi tạm, thông báo thật đến sau sẽ thay vào.
                val paid = dao.similar(
                    raw.bank, parsed.direction.opposite(), parsed.amount,
                    parsed.occurredAt - Deduplicator.AWAIT_WINDOW, parsed.occurredAt + Deduplicator.AWAIT_WINDOW,
                ).any { it.type == TxType.SAVING }
                if (!paid) dao.insert(paymentSide(raw.bank, parsed.direction, parsed.amount, parsed.occurredAt, raw.postedAt, parsed.content))
                return@change null
            }

            val type = Savings.typeOf(parsed.direction, parsed.content)
            insertAndMatch(
                TransactionEntity(
                    bank = raw.bank, direction = parsed.direction, type = type,
                    amount = parsed.amount, balance = parsed.balance,
                    occurredAt = parsed.occurredAt, postedAt = raw.postedAt, timeFromText = parsed.timeFromText,
                    content = parsed.content,
                    transferState = if (pending) TransferState.PENDING else TransferState.NONE,
                    // Chỉ khoản chi cần xác nhận. Tiền vào hoặc là thu, hoặc được ghép thành chuyển nội bộ ngay bên dưới.
                    needsReview = type == TxType.EXPENSE && !parsed.confident && !settings.trustGenericParser, fingerprint = fingerprint,
                ),
                "${raw.title}\n${raw.text}",
            )
        }
        if (saved == null) return
        if (saved.transferState == TransferState.PENDING) schedulePendingChecks() else askCategory(saved)
    }

    private suspend fun askCategory(tx: TransactionEntity) {
        if (tx.type == TxType.EXPENSE && tx.categoryId == null) asker.ask(tx.id, guess(tx).suggestions)
        if (tx.type == TxType.INCOME) asker.askRepayment(tx.id)
    }

    suspend fun addManual(bank: Bank, direction: Direction, amount: Long, occurredAt: Long, content: String, categoryId: Long?) = change {
        insertAndMatch(
            TransactionEntity(
                bank = bank, direction = direction, type = Savings.typeOf(direction, content), amount = amount,
                occurredAt = occurredAt, postedAt = occurredAt, content = content,
                categoryId = categoryId, categorySource = sourceOf(categoryId),
                fingerprint = Deduplicator.fingerprint(bank, direction, amount, content),
            ),
        )
    }

    /** Khoản chi người dùng đã xem lại từ ảnh biên lai. */
    suspend fun addFromReceipt(bank: Bank, amount: Long, occurredAt: Long, content: String, categoryId: Long?, fullText: String, recipient: String?): TransactionEntity = change {
        insertAndMatch(
            TransactionEntity(
                bank = bank, direction = Direction.OUT, type = Savings.typeOf(Direction.OUT, content), amount = amount,
                occurredAt = occurredAt, postedAt = occurredAt, timeFromText = true, content = content, // Chia sẻ trễ vẫn so theo giờ chuyển.
                categoryId = categoryId, categorySource = sourceOf(categoryId),
                payee = recipient?.let { payeeIn("Người nhận: $it") }.orEmpty(),
                fingerprint = Deduplicator.receiptFingerprint(bank, amount, content),
            ),
            fullText,
        )
    }.also { askCategory(it) }

    /** Khoản ở tài khoản thanh toán, suy ra từ biến động [direction] của sổ tiết kiệm. */
    private fun paymentSide(bank: Bank, direction: Direction, amount: Long, occurredAt: Long, postedAt: Long, content: String): TransactionEntity {
        val opposite = direction.opposite()
        return TransactionEntity(
            bank = bank, direction = opposite, type = TxType.SAVING, amount = amount, occurredAt = occurredAt, postedAt = postedAt,
            content = content, fingerprint = Deduplicator.inferredFingerprint(bank, opposite, amount, content),
        )
    }

    /** Thông báo có số tài khoản của mình ở ngân hàng khác: tự ghi thành chuyển nội bộ, tạo luôn vế còn thiếu. */
    private suspend fun linkOwnAccount(tx: TransactionEntity, text: String): TransactionEntity {
        if (tx.linkedTransactionId != null) return tx
        val counterpart = TransferMatcher.ownCounterpart(text, tx.bank, dao.ownAccounts()) ?: return tx
        // Có sẵn giao dịch thật ở đúng ngân hàng đó: ghép với nó, hoặc để người dùng chọn nếu có nhiều.
        val rejected = dao.rejectedPairs().toSet()
        val real = dao.matchPool(tx.amount, tx.direction.opposite(), tx.bank).filter { it.bank == counterpart && TransferMatcher.isCandidate(tx, it, rejected) }
        if (real.size > 1) return tx
        if (real.size == 1) {
            linkPair(tx, real.single(), TransferState.AUTO, verified = true)
            return dao.transaction(tx.id)!!
        }
        return createLeg(tx, counterpart, TransferState.AUTO)
    }

    private fun Direction.opposite() = if (this == Direction.IN) Direction.OUT else Direction.IN

    private suspend fun createLeg(tx: TransactionEntity, bank: Bank, state: TransferState): TransactionEntity {
        val direction = tx.direction.opposite()
        val content = if (direction == Direction.OUT) "Chuyển sang ${tx.bank.label}" else "Nhận từ ${tx.bank.label}"
        val leg = TransactionEntity(
            bank = bank, direction = direction, type = direction.defaultType(), amount = tx.amount, occurredAt = tx.occurredAt,
            postedAt = tx.postedAt, timeFromText = tx.timeFromText, content = content,
            fingerprint = Deduplicator.inferredFingerprint(bank, direction, tx.amount, content),
        )
        linkPair(tx, leg.copy(id = dao.insert(leg)), state, verified = state == TransferState.AUTO)
        return dao.transaction(tx.id)!!
    }

    /** Người dùng cho biết khoản này là chuyển từ hoặc sang một ngân hàng khác của mình. */
    suspend fun markOwnTransfer(id: Long, bank: Bank) = change {
        val tx = dao.transaction(id) ?: return@change
        if (tx.linkedTransactionId == null && tx.bank != bank) createLeg(tx, bank, TransferState.MANUAL)
    }

    /**
     * Lưu tài khoản của mình rồi dò lại giao dịch cũ. Bản thô của thông báo (giữ 14 ngày) được đọc lại
     * vì số tài khoản thường nằm ngoài phần nội dung.
     * @return số giao dịch vừa được nhận ra là chuyển nội bộ.
     */
    suspend fun saveOwnAccount(account: OwnAccountEntity): Int = change {
        dao.upsert(account)
        val split = dao.rejectedPairs().flatMap { listOf(it.firstId, it.secondId) }.toSet()
        dao.transactions().filter { it.linkedTransactionId == null && it.id !in split }.count { old ->
            val tx = dao.transaction(old.id)!! // Có thể vừa được ghép ở vòng trước.
            tx.linkedTransactionId == null && linkOwnAccount(tx, textOf(tx)).linkedTransactionId != null
        }
    }

    /** Lưu số dư mới làm mốc, không ghi thêm giao dịch. */
    suspend fun setBalance(bank: Bank, balance: Long, now: Long = System.currentTimeMillis()) = change {
        dao.insert(BalanceCheckEntity(bank = bank, balance = balance, checkedAt = now))
    }

    /**
     * Ghi phần chênh lệch rồi lưu số dư mới làm mốc.
     * @param counterpartId giao dịch ở ngân hàng khác, nếu phần chênh lệch là chuyển nội bộ.
     * @return false nếu số liệu vừa thay đổi, người dùng cần xem lại.
     */
    suspend fun recordGap(bank: Bank, gap: BalanceGap, counterpartId: Long? = null, now: Long = System.currentTimeMillis()): Boolean = change {
        val last = dao.balanceChecks().filter { it.bank == bank }.maxWithOrNull(compareBy({ it.checkedAt }, { it.id })) ?: return@change false
        if (gap.difference == 0L || BalanceReconciler.expected(last, dao.transactions()) != gap.expected) return@change false
        val direction = if (gap.difference < 0) Direction.OUT else Direction.IN
        val amount = kotlin.math.abs(gap.difference)
        val other = counterpartId?.let {
            dao.transaction(it)?.takeIf { o -> o.linkedTransactionId == null && o.direction != direction } ?: return@change false
        }
        val content = when {
            other != null -> "Chuyển nội bộ (đối chiếu số dư)"
            direction == Direction.OUT -> "Chi chưa rõ (đối chiếu số dư)"
            else -> "Thu chưa rõ (đối chiếu số dư)"
        }
        val tx = TransactionEntity(
            bank = bank, direction = direction, type = direction.defaultType(), amount = amount,
            occurredAt = other?.occurredAt ?: now, postedAt = now, content = content,
            fingerprint = Deduplicator.fingerprint(bank, direction, amount, content), billManual = true,
        )
        // Không tự ghép: khoản chênh lệch không có giờ thật để so.
        val saved = tx.copy(id = dao.insert(tx))
        if (other != null) linkPair(saved, other, TransferState.MANUAL)
        dao.insert(BalanceCheckEntity(bank = bank, balance = gap.actual, checkedAt = now))
        true
    }

    suspend fun forgetBalance(bank: Bank) = change { dao.deleteBalanceChecks(bank) }

    private fun sourceOf(chosen: Long?) = if (chosen == null) CategorySource.NONE else CategorySource.MANUAL

    private suspend fun ownNames() = dao.ownAccounts().map { it.value }
    private suspend fun payeeIn(text: String) = Payee.of(text, ownNames())
    private suspend fun guess(tx: TransactionEntity) = CategoryLearner.guess(tx, dao.manualPicks(), dao.rules(), ownNames())

    /** Tự xếp danh mục cho khoản chi còn trống; không chắc thì để trống. */
    private suspend fun categorized(tx: TransactionEntity): TransactionEntity {
        if (tx.type != TxType.EXPENSE || tx.categoryId != null) return tx
        val guess = guess(tx)
        return tx.copy(categoryId = guess.categoryId, categorySource = guess.source)
    }

    /** Cùng giao dịch được báo qua hai kênh, ví dụ app ngân hàng và Zalo: nội dung khác nhau nên phải so số tiền và giờ. */
    private suspend fun reportedByOtherApp(raw: RawNotificationEntity, parsed: ParsedTransaction): Boolean =
        dao.similar(raw.bank, parsed.direction, parsed.amount, parsed.occurredAt - Deduplicator.AWAIT_WINDOW, parsed.occurredAt + Deduplicator.AWAIT_WINDOW)
            .filter { it.balance == null || parsed.balance == null || it.balance == parsed.balance }
            .any { old -> dao.rawAt(old.bank, old.postedAt).let { r -> r.isNotEmpty() && r.none { it.packageName == raw.packageName } } }

    /** Mọi chữ biết được về một giao dịch, gồm cả thông báo gốc nếu còn giữ. */
    private suspend fun textOf(tx: TransactionEntity) =
        (listOf(tx.content) + dao.rawAt(tx.bank, tx.postedAt).map { "${it.title}\n${it.text}" }).joinToString("\n")

    private suspend fun evidence(a: TransactionEntity, aText: String, b: TransactionEntity, own: List<OwnAccountEntity>): TransferMatcher.Evidence {
        val bText = textOf(b)
        return if (a.direction == Direction.OUT) TransferMatcher.evidence(aText, a.bank, bText, b.bank, own)
        else TransferMatcher.evidence(bText, b.bank, aText, a.bank, own)
    }

    /** @param text toàn bộ chữ trên thông báo hoặc biên lai, để đối chiếu số tài khoản. */
    private suspend fun insertAndMatch(tx: TransactionEntity, text: String = tx.content): TransactionEntity =
        linkRefund(insertAndPair(tx, text))

    private suspend fun linkRefund(tx: TransactionEntity): TransactionEntity {
        if (!Refunds.isLoose(tx)) return tx
        val expense = Refunds.match(tx, (dao.transactionsBetween(tx.occurredAt - Refunds.LOOK_BACK, tx.occurredAt + Refunds.LOOK_AHEAD + 1) + dao.splitTransactions()).distinctBy { it.id }) ?: return tx
        dao.update(expense.copy(needsReview = false), tx.copy(repaysId = expense.id))
        repairSplits() // Để khoản hoàn kế tiếp thấy đúng phần chưa hoàn.
        return dao.transaction(tx.id)!!
    }

    /** Gắn các khoản hoàn tiền đã ghi từ trước; khoản người dùng đã gỡ ra thì để nguyên. */
    suspend fun matchRefunds() {
        val loose = dao.unmarkedIncome().filter(Refunds::isLoose).ifEmpty { return }
        change { loose.mapNotNull { dao.transaction(it.id) }.forEach { linkRefund(it) } }
    }

    private suspend fun insertAndPair(tx: TransactionEntity, text: String): TransactionEntity {
        val named = if (tx.direction == Direction.OUT) tx.copy(payee = Payee.merge(tx.payee, payeeIn(text))) else tx
        val billed = withBill(categorized(named), dao.bills())
        val saved = billed.copy(id = dao.insert(billed))
        val opposite = if (saved.direction == Direction.IN) Direction.OUT else Direction.IN
        val rejected = dao.rejectedPairs().toSet()
        val own = dao.ownAccounts()
        val judged = dao.matchPool(saved.amount, opposite, saved.bank).filter { TransferMatcher.isCandidate(saved, it, rejected) }
            .map { it to evidence(saved, text, it, own) }
        // Có số tài khoản làm chứng thì chọn được ngay cả khi nhiều khoản trùng số tiền.
        val confirmed = judged.filter { it.second == TransferMatcher.Evidence.CONFIRMED }
        val possible = confirmed.ifEmpty { judged.filter { it.second != TransferMatcher.Evidence.CONFLICT } }
        if (possible.size == 1) {
            linkPair(saved, possible.single().first, TransferState.AUTO, verified = confirmed.isNotEmpty())
            return dao.transaction(saved.id)!!
        }
        return if (possible.isEmpty()) linkOwnAccount(saved, text) else saved
    }

    /** Gắn khoản hàng tháng theo từ khóa. Chuyển nội bộ cũng được gắn, nhưng chỉ có tác dụng nếu bị tách ra. */
    private suspend fun withBill(tx: TransactionEntity, bills: List<MonthlyBillEntity>): TransactionEntity {
        if (tx.direction != Direction.OUT || tx.billId != null || tx.billManual) return tx
        val bill = MonthlyBills.match(tx.content, bills) ?: return tx
        val month = billMonthFor(tx, bill) ?: return tx
        return tx.copy(
            billId = bill.id, billMonth = month, categoryId = bill.categoryId ?: tx.categoryId,
            categorySource = if (bill.categoryId != null) CategorySource.KEYWORD else tx.categorySource,
        )
    }

    private suspend fun billMonthFor(tx: TransactionEntity, bill: MonthlyBillEntity): Int? {
        val paid = dao.transactionsOfBill(bill.id).filter { it.id != tx.id && MonthlyBills.isPayment(it) }.mapNotNull { it.billMonth }.toSet()
        return MonthlyBills.monthFor(bill, tx.occurredAt.toLocalDate(ZoneId.systemDefault()), paid, settings.monthCycle.value)
    }

    /** Ngày bắt đầu tháng đã đổi thì chuyển các lần đóng định kỳ sang đúng tháng; không đổi thì không làm gì. */
    suspend fun syncBillMonths() {
        if (settings.billCycle == settings.monthCycle.value) return
        change {
            val cycle = settings.monthCycle.value
            dao.bills().forEach { bill ->
                val txs = dao.transactionsOfBill(bill.id)
                val (moved, months) = MonthlyBills.moveTo(cycle, settings.billCycle, bill, txs, ZoneId.systemDefault())
                if (moved != bill) dao.upsert(moved)
                txs.forEach { tx -> months[tx.id]?.let { dao.update(tx.copy(billMonth = it)) } }
            }
            settings.billCycle = cycle
        }
    }

    /** Lưu khoản hàng tháng rồi dò lại các giao dịch đã có; lựa chọn tay của người dùng được giữ nguyên. */
    suspend fun saveBill(bill: MonthlyBillEntity) = change {
        val group = if (bill.id == 0L && bill.categoryId == null) MonthPlan.guessGroup(bill.name, dao.planGroups())?.id else bill.planGroupId
        val newId = dao.upsert(bill.copy(planGroupId = group))
        val id = if (bill.id == 0L) newId else bill.id
        dao.clearAutoBill(id)
        val bills = dao.bills()
        dao.transactions().sortedBy { it.occurredAt }.forEach { tx ->
            val billed = withBill(tx, bills)
            // Danh mục đã có thể do người dùng chọn, nên chỉ điền khi còn trống.
            if (billed.billId == id && tx.billId == null) dao.update(
                if (tx.categoryId != null) billed.copy(categoryId = tx.categoryId, categorySource = tx.categorySource) else billed,
            )
        }
    }

    suspend fun deleteBill(bill: MonthlyBillEntity) = change {
        dao.clearBill(bill.id)
        dao.delete(bill)
    }

    /** @param month null = tự chọn tháng. bill null = không phải khoản hàng tháng. */
    suspend fun setBill(txId: Long, bill: MonthlyBillEntity?, month: Int? = null) = change {
        val tx = dao.transaction(txId) ?: return@change
        val target = bill?.let { month ?: billMonthFor(tx, it) ?: settings.monthCycle.value.monthOf(tx.occurredAt.toLocalDate(ZoneId.systemDefault())).toIndex() }
        dao.update(
            tx.copy(
                billId = bill?.id, billMonth = target, billManual = true, categoryId = bill?.categoryId ?: tx.categoryId,
                categorySource = if (bill?.categoryId != null) CategorySource.KEYWORD else tx.categorySource,
            ),
        )
    }

    /** Khoản đóng không qua thông báo ngân hàng (tiền mặt, ngân hàng khác). */
    suspend fun payBillManually(
        bill: MonthlyBillEntity,
        month: Int,
        amount: Long,
        bank: Bank = Bank.OTHER,
        now: Long = System.currentTimeMillis(),
    ) = change {
        insertAndMatch(
            TransactionEntity(
                bank = bank, direction = Direction.OUT, type = TxType.EXPENSE, amount = amount, occurredAt = now, postedAt = now,
                content = bill.name, categoryId = bill.categoryId,
                categorySource = if (bill.categoryId != null) CategorySource.KEYWORD else CategorySource.NONE,
                fingerprint = Deduplicator.fingerprint(bank, Direction.OUT, amount, bill.name),
                billId = bill.id, billMonth = month, billManual = true,
            ),
        )
        Unit
    }

    /** Cập nhật thông tin giao dịch (không phá cặp chuyển nội bộ đang liên kết). */
    suspend fun updateTransaction(
        id: Long,
        bank: Bank,
        direction: Direction,
        amount: Long,
        occurredAt: Long,
        content: String,
        categoryId: Long?,
    ) = change {
        val current = dao.transaction(id) ?: return@change
        val cleanContent = content.trim()
        val updated = if (current.type == TxType.TRANSFER) {
            current.copy(occurredAt = occurredAt, content = cleanContent)
        } else {
            val whole = Splits.whole(Splits.groupOf(current, dao.splitTransactions()))
            // Loại tiết kiệm đã chọn được giữ, trừ khi đổi chiều tiền.
            val nextType = if (direction == current.direction) current.type else Savings.typeOf(direction, cleanContent)
            current.copy(
                bank = bank,
                direction = direction,
                type = nextType,
                amount = amount,
                // Chia đều thì tính lại theo số tiền mới; số nhập tay được giữ. Chia chung thì chỉ tổng của nhóm là quan trọng, repair phân lại.
                owed = current.owed + Splits.owedAfter(whole, whole.amount - current.amount + amount) - whole.owed,
                occurredAt = occurredAt,
                content = cleanContent,
                categoryId = if (nextType == TxType.EXPENSE) categoryId else null,
                categorySource = when {
                    nextType != TxType.EXPENSE -> CategorySource.NONE
                    categoryId == current.categoryId -> current.categorySource
                    else -> sourceOf(categoryId)
                },
                billId = if (nextType == TxType.EXPENSE) current.billId else null,
                billMonth = if (nextType == TxType.EXPENSE) current.billMonth else null,
                fingerprint = if (current.fingerprint.startsWith(Deduplicator.RECEIPT) && direction == Direction.OUT) {
                    Deduplicator.receiptFingerprint(bank, amount, cleanContent)
                } else {
                    Deduplicator.fingerprint(bank, direction, amount, cleanContent)
                },
                needsReview = false,
            )
        }
        dao.update(updated)
        if (updated.type == TxType.EXPENSE && updated.categoryId != current.categoryId) fileMeal(id, updated.categoryId)
    }

    suspend fun updateCategory(category: CategoryEntity) = change {
        dao.update(category.copy(name = category.name.trim()))
    }

    suspend fun deleteCategory(categoryId: Long) = change {
        settleGoals()
        dao.budgets().filter { it.categoryId == categoryId }.forEach { b ->
            alerts.cancel(b)
            dao.deleteAlertState(b.id)
        }
        dao.transactionsWithParts().forEach { tx ->
            val parts = Parts.parse(tx.parts)
            if (parts.any { it.categoryId == categoryId }) {
                dao.update(tx.copy(parts = Parts.format(parts.map { if (it.categoryId == categoryId) it.copy(categoryId = null) else it })))
            }
        }
        dao.clearCategoryOnTransactions(categoryId)
        dao.clearCategoryOnBills(categoryId)
        dao.deleteCategory(categoryId)
    }

    /** Đoán lại, theo thói quen và từ khóa, cho các khoản chi chưa có danh mục. */
    suspend fun recategorizeUncategorized(): Int = change {
        var count = 0
        dao.transactions().filter { it.type == TxType.EXPENSE && it.categoryId == null }.forEach { tx ->
            val next = categorized(withPayee(tx))
            if (next.categoryId != null) {
                dao.update(next)
                count++
            }
        }
        count
    }

    private suspend fun linkPair(a: TransactionEntity, b: TransactionEntity, state: TransferState, verified: Boolean = false) {
        val (out, into) = if (a.direction == Direction.OUT) a to b else b to a
        dao.update(
            out.copy(
                type = TxType.TRANSFER, transferState = state, linkedTransactionId = into.id,
                feeAmount = (out.amount - into.amount).coerceAtLeast(0), needsReview = false, accountVerified = verified,
            ),
            into.copy(
                type = TxType.TRANSFER, transferState = state, linkedTransactionId = out.id, needsReview = false, accountVerified = verified,
            ),
        )
    }

    /** @return false nếu hai giao dịch không thể là một cặp chuyển khoản. */
    suspend fun linkManually(firstId: Long, secondId: Long): Boolean = change {
        val a = dao.transaction(firstId) ?: return@change false
        val b = dao.transaction(secondId) ?: return@change false
        if (a.direction == b.direction || a.linkedTransactionId != null || b.linkedTransactionId != null) return@change false
        dao.unreject(TransferMatcher.pairOf(a.id, b.id))
        linkPair(a, b, TransferState.MANUAL)
        true
    }

    /** Người dùng xác nhận một cặp tự ghép là đúng. */
    suspend fun confirmTransfer(id: Long) = change {
        val tx = dao.transaction(id) ?: return@change
        listOfNotNull(tx, tx.linkedTransactionId?.let { dao.transaction(it) }).forEach { dao.update(it.copy(transferState = TransferState.MANUAL)) }
    }

    suspend fun unlink(id: Long) = change {
        val tx = dao.transaction(id) ?: return@change
        val other = tx.linkedTransactionId?.let { dao.transaction(it) }
        // Vế do app tự tạo không phải giao dịch thật, nên biến mất khi tách.
        listOfNotNull(tx, other).forEach { if (Deduplicator.isInferred(it)) removeTransaction(it.id) else dao.update(it.unlinked()) }
        if (other != null) dao.reject(TransferMatcher.pairOf(tx.id, other.id))
    }

    /** @return tên các ảnh cần xóa sau khi ghi xong. */
    private suspend fun removeTransaction(id: Long): List<String> {
        val files = dao.receiptsOf(id).map { it.fileName }
        dao.deleteRejectedOf(id)
        Splits.without(id, dao.splitTransactions()).forEach { dao.update(it) }
        dao.deleteTransaction(id)
        return files
    }

    private fun TransactionEntity.unlinked() = copy(
        type = Savings.typeOf(direction, content), transferState = TransferState.NONE, linkedTransactionId = null, feeAmount = 0, accountVerified = false,
    )

    /** Người dùng cho biết khoản này là (hoặc không phải) gửi hay rút tiết kiệm. */
    suspend fun setSaving(id: Long, saving: Boolean) = change {
        val tx = dao.transaction(id) ?: return@change
        if (tx.type == TxType.TRANSFER) return@change
        dao.update(tx.copy(type = if (saving) TxType.SAVING else tx.direction.defaultType(), needsReview = false))
    }

    /** Chạy một lần cho mỗi lần đổi cách nhận diện; sau đó lựa chọn tay của người dùng luôn được giữ. */
    suspend fun reclassifyOnce() {
        if (settings.reclassifiedVersion >= RECLASSIFY_VERSION) return
        change {
            if (settings.reclassifiedVersion < 3) dao.transactions().filter { it.type != TxType.TRANSFER }.forEach { tx ->
                val type = if (Savings.matches(tx.direction, tx.content)) TxType.SAVING else tx.type
                val next = tx.copy(type = type, needsReview = tx.needsReview && type == TxType.EXPENSE)
                if (next != tx) dao.update(next)
            }
            // Bản cũ ghi cả hai mặt của một lần gửi tiết kiệm: giữ khoản ở tài khoản thanh toán, bỏ mặt ở sổ tiết kiệm.
            val (sides, payments) = dao.transactions().filter { it.type == TxType.SAVING }
                .partition { Savings.isSavingsAccountSide(it.direction, it.content) }
            val free = payments.toMutableList()
            sides.filter { dao.receiptsOf(it.id).isEmpty() }.sortedBy { it.occurredAt }.forEach { side ->
                val payment = free.filter {
                    it.bank == side.bank && it.direction != side.direction &&
                        (if (side.direction == Direction.IN) it.amount == side.amount else it.amount in side.amount..side.amount * 13 / 10) &&
                        kotlin.math.abs(it.occurredAt - side.occurredAt) <= Deduplicator.AWAIT_WINDOW
                }.minByOrNull { kotlin.math.abs(it.occurredAt - side.occurredAt) }
                if (payment != null) free.remove(payment)
                else dao.insert(paymentSide(side.bank, side.direction, side.amount, side.occurredAt, side.postedAt, side.content))
                removeTransaction(side.id)
            }
            // "GD THE TREN INTERNET" từng bị hiểu là tiền mạng.
            val bills = dao.bills()
            dao.transactions().filter { it.type == TxType.EXPENSE && it.content.foldForKeywords() != it.content.foldVietnamese() }.forEach { tx ->
                val wrongBill = tx.billId != null && !tx.billManual && MonthlyBills.match(tx.content, bills)?.id != tx.billId
                val free = if (wrongBill) tx.copy(billId = null, billMonth = null) else tx
                val next = if (free.categorySource == CategorySource.KEYWORD && free.billId == null) {
                    categorized(free.copy(categoryId = null, categorySource = CategorySource.NONE))
                } else free
                if (next != tx) dao.update(next)
            }
        }
        settings.reclassifiedVersion = RECLASSIFY_VERSION
    }

    suspend fun confirm(id: Long) = change {
        dao.transaction(id)?.let { dao.update(it.copy(needsReview = false)) }
        Unit
    }

    suspend fun confirmAll() = change {
        dao.transactions().filter { it.needsReview }.forEach { dao.update(it.copy(needsReview = false)) }
    }

    /** Giao dịch từ bản cũ chưa có người nhận: đọc lại từ thông báo gốc nếu còn giữ. */
    private suspend fun withPayee(tx: TransactionEntity) =
        if (tx.payee.isEmpty() && tx.direction == Direction.OUT) tx.copy(payee = payeeIn(textOf(tx))) else tx

    private suspend fun mealOf(id: Long) = dao.transaction(id)?.let { Splits.groupOf(it, dao.splitTransactions()) }.orEmpty()

    /** Chọn mục cho một khoản là chọn cho cả bữa chia chung với nó. */
    private suspend fun fileMeal(id: Long, categoryId: Long?) = MealCategory.follow(id, mealOf(id), categoryId).forEach { dao.update(it) }

    suspend fun setCategory(id: Long, categoryId: Long?) = change {
        dao.transaction(id)?.let {
            dao.update(withPayee(it).copy(categoryId = categoryId, categorySource = sourceOf(categoryId)))
            fileMeal(id, categoryId)
        }
        Unit
    }

    /** Danh mục của một giao dịch trước khi được xếp hàng loạt, để hoàn tác. */
    data class Before(val id: Long, val categoryId: Long?, val source: CategorySource, val now: Long)

    /** Xếp nhiều khoản chi vào [categoryId] trong một lần; coi như người dùng tự chọn từng khoản. */
    suspend fun setCategories(ids: List<Long>, categoryId: Long): List<Before> = change {
        val picked = ids.mapNotNull { dao.transaction(it) }.filter { it.type == TxType.EXPENSE && it.billId == null }
        // Ghi lại mục cũ của cả những khoản chung bữa, để hoàn tác được hết.
        val meals = picked.filter { it.splitGroup != null }.flatMap { mealOf(it.id) }.distinctBy { it.id }.filter { tx -> picked.none { it.id == tx.id } }
        val followers = MealCategory.follow(0, meals, categoryId)
        picked.forEach { dao.update(withPayee(it).copy(categoryId = categoryId, categorySource = CategorySource.MANUAL)) }
        followers.forEach { dao.update(it) }
        (picked + meals.filter { tx -> followers.any { it.id == tx.id } }).map { Before(it.id, it.categoryId, it.categorySource, categoryId) }
    }

    /** Khoản đã được đổi sang mục khác sau đó thì để nguyên. */
    suspend fun undoCategories(before: List<Before>) = change {
        before.forEach { b ->
            dao.transaction(b.id)?.takeIf { it.categoryId == b.now }?.let { dao.update(it.copy(categoryId = b.categoryId, categorySource = b.source)) }
        }
    }

    /** Chia khoản chi ra nhiều mục: [extra] là các phần tách ra, phần còn lại thuộc [categoryId]. Danh sách trống là thôi chia. */
    suspend fun setParts(id: Long, categoryId: Long?, extra: List<Part>) = change {
        val tx = dao.transaction(id)?.takeIf { it.type == TxType.EXPENSE } ?: return@change
        if (extra.sumOf { it.amount } >= tx.amount) return@change
        dao.update(
            withPayee(tx).copy(
                categoryId = categoryId, categorySource = if (categoryId == tx.categoryId) tx.categorySource else sourceOf(categoryId),
                parts = Parts.format(extra), needsReview = false,
                // Đã chia ra các mục thì không để từ khóa gắn cả khoản vào một hóa đơn.
                billManual = tx.billManual || extra.isNotEmpty(),
            ),
        )
    }

    /** Chọn mục cho phần chưa phân loại của giao dịch, không đụng tới phần đã có mục. */
    suspend fun fillCategory(id: Long, categoryId: Long) = change {
        val tx = dao.transaction(id) ?: return@change
        val parts = Parts.format(Parts.parse(tx.parts).map { if (it.categoryId == null) it.copy(categoryId = categoryId) else it })
        val main = tx.categoryId == null || parts == tx.parts
        dao.update(withPayee(tx).copy(parts = parts, categoryId = if (main) categoryId else tx.categoryId, categorySource = if (main) CategorySource.MANUAL else tx.categorySource))
        if (main) fileMeal(id, categoryId)
    }

    /** Tiền gửi [id] để dành vào nhóm [groupId]; nhóm chưa có danh mục thì dùng danh mục cùng tên, không có nữa thì tạo. */
    suspend fun setSavingGroup(id: Long, groupId: Long) = change {
        val tx = dao.transaction(id)?.takeIf { it.type == TxType.SAVING } ?: return@change
        val group = dao.planGroups().find { it.id == groupId } ?: return@change
        val categoryId = if (group.isSavings) null else {
            val categories = dao.categories()
            fun CategoryEntity.sameName() = name.foldVietnamese() == group.name.foldVietnamese()
            val own = categories.filter { it.planGroupId == groupId }
            (own.find { it.sameName() } ?: own.firstOrNull())?.id
                ?: categories.find { it.planGroupId == null && it.sameName() }?.also { dao.setCategoryPlanGroup(listOf(it.id), groupId) }?.id
                ?: dao.insert(CategoryEntity(name = group.name, planGroupId = groupId))
        }
        dao.update(withPayee(tx).copy(categoryId = categoryId, categorySource = sourceOf(categoryId)))
    }

    /** Chọn từ nút trên thông báo: người dùng đã thấy số tiền, nên coi như xác nhận luôn. */
    suspend fun pickCategory(id: Long, categoryId: Long) = change {
        val tx = dao.transaction(id) ?: return@change
        if (tx.type != TxType.EXPENSE || dao.categories().none { it.id == categoryId }) return@change
        dao.update(withPayee(tx).copy(categoryId = categoryId, categorySource = CategorySource.MANUAL, needsReview = false))
        fileMeal(id, categoryId)
    }

    /** Thôi đoán theo những lần đã chọn cho người nhận hoặc nội dung này; danh mục của các khoản cũ giữ nguyên. */
    suspend fun forgetHabit(id: Long) = change {
        val tx = dao.transaction(id) ?: return@change
        val own = ownNames()
        (dao.manualPicks().filter { CategoryLearner.sameHabit(it, tx, own) } + tx).distinctBy { it.id }
            .forEach { dao.update(it.copy(categorySource = CategorySource.FORGOTTEN)) }
    }

    /** Sổ (hoặc bản sao lưu) cũ không ghi ai chọn danh mục: khác với từ khóa thì là người dùng chọn. */
    suspend fun labelOldCategories() {
        val old = dao.unlabelledPicks()
        if (old.isEmpty()) return
        change {
            val rules = dao.rules()
            old.mapNotNull { dao.transaction(it.id) }.filter { it.categoryId != null && it.categorySource == CategorySource.NONE }.forEach { tx ->
                val source = if (Categorizer.categorize(tx.content, rules) == tx.categoryId) CategorySource.KEYWORD else CategorySource.MANUAL
                dao.update(withPayee(tx).copy(categorySource = source))
            }
        }
    }

    suspend fun delete(id: Long) {
        val files = change {
            val tx = dao.transaction(id) ?: return@change emptyList()
            val other = tx.linkedTransactionId?.let { dao.transaction(it) }
            val files = removeTransaction(id)
            if (other == null) return@change files
            if (Deduplicator.isInferred(other)) return@change files + removeTransaction(other.id)
            dao.update(other.unlinked())
            // Xóa vế tự tạo nghĩa là không đồng ý: đừng tạo lại ở lần dò sau.
            if (Deduplicator.isInferred(tx)) dao.reject(TransferMatcher.pairOf(id, other.id))
            files
        }
        files.forEach { receipts.file(it).delete() }
    }

    /** Quá cửa sổ khớp mà không có thông báo đối ứng: trở lại khoản chi thường. */
    suspend fun settlePending(now: Long = System.currentTimeMillis()) {
        change {
            dao.pendingTransfers().filter { now - it.postedAt > TransferMatcher.WINDOW_MS }
                .onEach { dao.update(it.copy(transferState = TransferState.NONE)) }
        }.forEach { askCategory(it) }
    }

    private fun schedulePendingChecks() {
        // WorkManager dự phòng cho trường hợp tiến trình bị tắt trước khi hết giờ chờ.
        Work.schedulePendingCheck(context)
        scope.launch {
            delay(AlertManager.DEFER_MS + 500)
            alerts.evaluate()
            delay(TransferMatcher.WINDOW_MS - AlertManager.DEFER_MS)
            settlePending()
        }
    }

    private companion object { const val RECLASSIFY_VERSION = 4 }
}
