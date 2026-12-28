package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity
import vn.personal.sochitieu.data.TransactionEntity

object Categorizer {
    /** Từ khóa dài hơn được ưu tiên, để "GRABFOOD" thắng "GRAB". */
    fun categorize(content: String, rules: List<CategoryRuleEntity>): Long? = match(content, rules)?.categoryId

    /** Từ khóa nào quyết định danh mục của [content]. */
    fun match(content: String, rules: List<CategoryRuleEntity>): CategoryRuleEntity? {
        val folded = content.foldForKeywords()
        return rules.sortedByDescending { it.keyword.length }.firstOrNull { containsWord(folded, it.keyword.foldVietnamese()) }
    }

    const val SHOPPING = "Mua sắm"
    const val GROCERIES = "Đi chợ, siêu thị"

    class Default(val name: String, val isBill: Boolean, vararg val keywords: String)

    val DEFAULTS = listOf(
        Default("Ăn uống", false, "GRABFOOD", "SHOPEEFOOD", "BEFOOD", "HIGHLANDS", "KFC", "CAFE", "COFFEE", "AN TRUA", "AN SANG", "AN TOI"),
        Default(GROCERIES, false, "WINMART", "BACH HOA XANH", "COOPMART"),
        Default("Di chuyển", false, "GRAB", "BE GROUP", "XANH SM", "PETROLIMEX", "XANG", "VETC", "EPASS"),
        Default(SHOPPING, false, "SHOPEE", "LAZADA", "TIKI", "TIKTOK SHOP"),
        Default("Hóa đơn", true, "EVN", "TIEN DIEN", "TIEN NUOC", "TIEN NHA", "INTERNET", "FPT TELECOM", "VNPT", "VIETTEL", "MOBIFONE", "VINAPHONE"),
        Default("Sức khỏe", false, "BENH VIEN", "NHA THUOC", "PHARMACITY", "LONG CHAU"),
        Default("Giải trí", false, "NETFLIX", "SPOTIFY", "CGV", "YOUTUBE"),
        Default("Khác", false),
    )

    /**
     * Từ khóa thêm sau, cho cả máy đã dùng từ trước. Dùng cụm từ thay vì chữ đơn dễ trùng:
     * "COM" có trong "SHOPEE.COM", "PHO" trong "THANH PHO", "LAU" là "lâu".
     */
    val MORE = listOf(
        "Ăn uống" to listOf(
            "COM TRUA", "COM TOI", "COM TAM", "COM GA", "COM SUON", "COM VAN PHONG", "TIEN COM", "AN COM", "QUAN COM",
            "PHO BO", "PHO GA", "AN PHO", "QUAN PHO", "BUN BO", "BUN CHA", "BUN DAU", "BUN RIEU", "BANH MI", "AN LAU", "AN VAT", "DO UONG",
            "CA PHE", "TRA SUA", "TRA DA", "NHAU", "PHUC LONG", "KATINAT", "STARBUCKS", "LOTTERIA", "JOLLIBEE", "PIZZA",
        ),
        "Di chuyển" to listOf("GUI XE", "GIU XE", "RUA XE", "SUA XE", "VE XE", "VE TAU", "VE MAY BAY", "TAXI", "PHI CAU DUONG"),
        GROCERIES to listOf("SIEU THI"),
        SHOPPING to listOf("QUAN AO", "MY PHAM"),
        "Sức khỏe" to listOf("KHAM BENH", "MUA THUOC", "NHA KHOA", "KHAM RANG"),
        "Giải trí" to listOf("XEM PHIM", "KARAOKE"),
    )

    /** Từ khóa siêu thị bản cũ để ở Mua sắm, nay thuộc [GROCERIES]; từ khóa người dùng đã chuyển sang mục khác thì để nguyên. */
    fun misplacedGroceries(categories: List<CategoryEntity>, rules: List<CategoryRuleEntity>): List<CategoryRuleEntity> {
        val shopping = categories.find { it.name.foldVietnamese() == SHOPPING.foldVietnamese() }?.id ?: return emptyList()
        val words = (DEFAULTS.first { it.name == GROCERIES }.keywords.toList() + MORE.first { it.first == GROCERIES }.second).toSet()
        return rules.filter { it.categoryId == shopping && it.keyword.foldVietnamese() in words }
    }

    /** Khoản đã được tự xếp vào Mua sắm vì một từ khóa trong [moved]. Khoản người dùng tự chọn thì không đụng tới. */
    fun filedBy(moved: List<CategoryRuleEntity>, rules: List<CategoryRuleEntity>, txs: List<TransactionEntity>): List<TransactionEntity> {
        val ids = moved.map { it.id }.toSet()
        return txs.filter { tx ->
            tx.categorySource == CategorySource.KEYWORD && tx.billId == null &&
                match(tx.content, rules)?.let { it.id in ids && it.categoryId == tx.categoryId } == true
        }
    }

    /** Từ khóa của [MORE] chưa có; danh mục đã xóa hoặc đổi tên, từ khóa người dùng đã đặt ở mục khác thì bỏ qua. */
    fun missing(categories: List<CategoryEntity>, rules: List<CategoryRuleEntity>): List<CategoryRuleEntity> {
        val known = rules.map { it.keyword.foldVietnamese() }.toSet()
        return MORE.flatMap { (name, words) ->
            val id = categories.find { it.name.foldVietnamese() == name.foldVietnamese() }?.id ?: return@flatMap emptyList()
            words.filter { it !in known }.map { CategoryRuleEntity(keyword = it, categoryId = id) }
        }
    }
}
