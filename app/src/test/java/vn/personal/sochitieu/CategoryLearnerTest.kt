package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.domain.Categorizer
import vn.personal.sochitieu.domain.CategoryLearner
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.Payee

class CategoryLearnerTest {
    private val food = 1L
    private val move = 2L
    private val rules = listOf(CategoryRuleEntity(keyword = "GRAB", categoryId = move))
    private val own = listOf("0381234567", "Nguyễn Văn An")
    private fun pick(id: Long, category: Long, content: String = "ck", payee: String = "", source: CategorySource = CategorySource.MANUAL) =
        tx(id, content = content, categoryId = category).copy(payee = payee, categorySource = source)
    private fun guess(content: String, payee: String, vararg history: vn.personal.sochitieu.data.TransactionEntity) =
        CategoryLearner.guess(tx(99, content = content).copy(payee = payee), history.toList(), rules, own)

    @Test fun readsThePayeeButNeverMyself() {
        assertEquals("19031234568888", Payee.of("TK 03xxx789|GD: -50,000VND|SD: 1,234,567VND|ND: chuyen den TK 19031234568888", own))
        assertEquals("CO LAN", Payee.of("Số tiền: 50.000\nNgười nhận: Cô Lan\nNgân hàng: Techcombank", own))
        assertEquals("19031234568888|CO LAN", Payee.of("Đến: 19031234568888 - CO LAN", own))
        assertEquals("", Payee.of("Người nhận: NGUYEN VAN AN\nđến tài khoản 0381234567", own))
        assertEquals("", Payee.of("TK 03xxx789|GD: -50,000VND 22/12/26 10:00|SD: 1,234,567VND|ND: GRAB thanh toan", own))
    }

    @Test fun contentKeyKeepsOnlyWhatIdentifiesThePurchase() {
        fun key(s: String) = CategoryLearner.contentKey(s, own)
        assertEquals(key("com trua 22/12"), key("Cơm trưa chuyen khoan FT26357123"))
        assertEquals("CO LAN", key("NGUYEN VAN AN chuyen tien cho co Lan"))
        listOf("NGUYEN VAN AN chuyen tien", "TRAN THI BICH chuyen khoan", "Chuyển khoản", "ck 123", "TK 03xxx vừa giảm 50.000 VND").forEach { assertNull(it, key(it)) }
    }

    @Test fun suggestsAfterOnePickAndDecidesAfterTwo() {
        val once = guess("ck", "CO LAN", pick(1, food, payee = "CO LAN"))
        assertEquals(null to listOf(food), once.categoryId to once.suggestions)
        val twice = guess("ck", "19031234568888|CO LAN", pick(1, food, payee = "CO LAN"), pick(2, food, payee = "19031234568888"))
        assertEquals(food to CategorySource.LEARNED, twice.categoryId to twice.source)
        assertEquals(food, guess("com trua 25/12", "", pick(1, food, "com trua"), pick(2, food, "com trua 23/12")).categoryId)
    }

    @Test fun asksWhenThePayeeServesSeveralPurposes() {
        val g = guess("GRAB", "VO", pick(1, food, payee = "VO"), pick(2, food, payee = "VO"), pick(3, move, payee = "VO"))
        assertEquals(null to listOf(food, move), g.categoryId to g.suggestions)
    }

    @Test fun learnsOnlyFromTheUser() {
        assertNull(guess("ck", "CO LAN", pick(1, food, payee = "CO LAN", source = CategorySource.LEARNED), pick(2, food, payee = "CO LAN")).categoryId)
        assertNull(guess("ck", "CO LAN", pick(1, food, payee = "CO LAN", source = CategorySource.FORGOTTEN), pick(2, food, payee = "CO LAN", source = CategorySource.FORGOTTEN)).categoryId)
    }

    @Test fun repeatedCorrectionsBeatTheKeyword() {
        assertEquals(move to CategorySource.KEYWORD, guess("GRAB", "").let { it.categoryId to it.source })
        val once = guess("GRAB", "", pick(1, food, "GRAB"))
        assertEquals("sửa một lần thì hỏi lại", null to listOf(food, move), once.categoryId to once.suggestions)
        assertNull("nội dung khác nhưng cùng từ khóa", guess("GRAB chuyen xe toi", "", pick(1, food, "GRAB mon ngon")).categoryId)
        assertEquals("chọn lại đúng mục thì từ khóa chạy tiếp", move, guess("GRAB xe", "", pick(1, food, "GRAB mon ngon"), pick(2, move, "GRAB ve nha")).categoryId)
        assertEquals(food, guess("GRAB", "", pick(1, food, "GRAB"), pick(2, food, "GRAB thanh toan")).categoryId)
    }

    @Test fun amountAndHourOnlyOrderTheSuggestions() {
        fun at(id: Long, category: Long, amount: Long, time: String) = tx(id, amount = amount, content = "ck", categoryId = category, time = at("2026-12-${time}:00")).copy(categorySource = CategorySource.MANUAL)
        val history = listOf(
            at(1, food, 40_000, "20T12:10"), at(2, food, 45_000, "21T11:50"), at(3, move, 40_000, "20T18:00"), at(4, move, 42_000, "21T18:20"),
            at(5, 3, 2_000_000, "20T12:00"), at(6, 3, 2_100_000, "21T12:00"), at(7, 4, 40_000, "19T12:00"),
        )
        val habits = CategoryLearner.Habits(history, rules, own, ZONE)
        fun ask(amount: Long, time: String, content: String = "ck") = habits.guess(tx(99, amount = amount, content = content, time = at("2026-12-22T$time:00")))
        assertEquals("trưa 40k", null to listOf(food), ask(40_000, "12:05").let { it.categoryId to it.suggestions })
        assertEquals("chiều 40k", listOf(move), ask(40_000, "18:10").suggestions)
        assertEquals("số tiền lớn", listOf(3L), ask(2_000_000, "12:00").suggestions)
        assertEquals("không giống lần nào", emptyList<Long>(), ask(40_000, "03:00").suggestions)
        assertEquals("từ khóa vẫn quyết định", move, ask(40_000, "12:05", "GRAB").categoryId)
        assertEquals("qua nửa đêm", listOf(food), CategoryLearner.Habits(listOf(at(1, food, 40_000, "20T23:30"), at(2, food, 40_000, "21T23:40")), rules, own, ZONE)
            .guess(tx(99, amount = 40_000, time = at("2026-12-23T00:20:00"))).suggestions)
    }

    @Test fun addedKeywordsMatchPhrasesNotLookalikes() {
        val categories = Categorizer.DEFAULTS.mapIndexed { i, d -> CategoryEntity(i + 1L, d.name) }
        val old = Categorizer.DEFAULTS.flatMapIndexed { i, d -> d.keywords.map { CategoryRuleEntity(keyword = it, categoryId = i + 1L) } }
        val all = old + Categorizer.missing(categories, old)
        fun name(content: String) = Categorizer.categorize(content, all)?.let { id -> categories.single { it.id == id }.name }
        assertEquals(listOf("Ăn uống", "Ăn uống", "Ăn uống", "Di chuyển", "Sức khỏe"), listOf("Cơm trưa", "trà sữa", "ăn phở", "gửi xe", "mua thuốc").map(::name))
        assertEquals(listOf(null, null, null, "Mua sắm"), listOf("ung ho thanh pho", "lau lam moi gap", "GD tai ABC.COM", "SHOPEE.COM").map(::name))
        assertEquals("chạy lại không thêm nữa", 0, Categorizer.missing(categories, all).size)
        assertEquals("từ khóa bạn đã đặt chỗ khác thì giữ", true, Categorizer.missing(categories, old + CategoryRuleEntity(keyword = "trà sữa", categoryId = 7)).none { it.keyword == "TRA SUA" })
        assertEquals("danh mục đã xóa", emptyList<CategoryRuleEntity>(), Categorizer.missing(emptyList(), old))
    }

    @Test fun movesSupermarketsOutOfShopping() {
        val shopping = 3L
        val categories = listOf(CategoryEntity(food, "Ăn uống"), CategoryEntity(shopping, "Mua sắm"))
        val rules = listOf("SHOPEE" to shopping, "WINMART" to shopping, "SIEU THI" to shopping, "COOPMART" to food)
            .mapIndexed { i, (word, id) -> CategoryRuleEntity(i + 1L, word, id) }
        val moved = Categorizer.misplacedGroceries(categories, rules)
        assertEquals("từ khóa bạn đã chuyển đi thì giữ", listOf("WINMART", "SIEU THI"), moved.map { it.keyword })
        assertEquals("không còn mục Mua sắm", emptyList<CategoryRuleEntity>(), Categorizer.misplacedGroceries(categories.take(1), rules))
        val txs = listOf(
            pick(1, shopping, "WINMART Q1", source = CategorySource.KEYWORD), pick(2, shopping, "WINMART Q1"),
            pick(3, shopping, "SHOPEE", source = CategorySource.KEYWORD), pick(4, food, "COOPMART", source = CategorySource.KEYWORD),
        )
        assertEquals("chỉ khoản tự xếp theo từ khóa siêu thị", listOf(1L), Categorizer.filedBy(moved, rules, txs).map { it.id })
    }

    @Test fun findsSimilarOnesButKeepsWhatTheUserChose() {
        val chosen = pick(1, food, payee = "CO LAN")
        val all = listOf(
            chosen, tx(2).copy(payee = "CO LAN|19031234568888"), pick(3, move, payee = "CO LAN", source = CategorySource.KEYWORD),
            pick(4, move, payee = "CO LAN"), tx(5).copy(payee = "ANH BA"), tx(6).copy(payee = "CO LAN", billId = 1), pick(7, food, payee = "CO LAN", source = CategorySource.LEARNED),
        )
        assertEquals(listOf(2L, 3L), CategoryLearner.similar(chosen, all, own).map { it.id }.sorted())
        assertEquals(emptyList<Long>(), CategoryLearner.similar(chosen.copy(categoryId = null), all, own).map { it.id })
    }

    @Test fun groupsUncategorizedByPayeeThenContent() {
        val all = listOf(
            tx(1, content = "an trua").copy(payee = "CO LAN"), tx(2, content = "ck").copy(payee = "19031234568888"),
            tx(3, content = "tien hoa").copy(payee = "CO LAN|19031234568888"), tx(4, content = "an trua").copy(payee = "ANH BA"),
            tx(5, content = "Tra sua 21/12"), tx(6, content = "tra sua"), tx(7), tx(8), pick(9, food, "tra sua"), tx(10, type = vn.personal.sochitieu.domain.TxType.SAVING),
        )
        val groups = CategoryLearner.groups(all, rules, own)
        assertEquals(setOf(setOf(1L, 2L, 3L), setOf(5L, 6L), setOf(4L), setOf(7L), setOf(8L)), groups.map { g -> g.txs.map { it.id }.toSet() }.toSet())
        assertEquals("CO LAN" to true, groups.first().let { it.title to it.mixed })
        assertEquals(listOf(food), groups.single { g -> g.txs.any { it.id == 5L } }.suggestions)
    }

    @Test fun contentMustNotContradictThePayee() {
        assertNull(guess("com trua", "CO LAN", pick(1, food, "com trua"), pick(2, food, "com trua"), pick(3, move, payee = "CO LAN")).categoryId)
    }
}
