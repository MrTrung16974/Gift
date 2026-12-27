package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.CategoryEntity
import vn.personal.sochitieu.data.CategoryRuleEntity

object Categorizer {
    /** Từ khóa dài hơn được ưu tiên, để "GRABFOOD" thắng "GRAB". */
    fun categorize(content: String, rules: List<CategoryRuleEntity>): Long? = match(content, rules)?.categoryId

    /** Từ khóa nào quyết định danh mục của [content]. */
    fun match(content: String, rules: List<CategoryRuleEntity>): CategoryRuleEntity? {
        val folded = content.foldForKeywords()
        return rules.sortedByDescending { it.keyword.length }.firstOrNull { containsWord(folded, it.keyword.foldVietnamese()) }
    }

    class Default(val name: String, val isBill: Boolean, vararg val keywords: String)

    val DEFAULTS = listOf(
        Default("Ăn uống", false, "GRABFOOD", "SHOPEEFOOD", "BEFOOD", "HIGHLANDS", "KFC", "CAFE", "COFFEE", "AN TRUA", "AN SANG", "AN TOI"),
        Default("Di chuyển", false, "GRAB", "BE GROUP", "XANH SM", "PETROLIMEX", "XANG", "VETC", "EPASS"),
        Default("Mua sắm", false, "SHOPEE", "LAZADA", "TIKI", "TIKTOK SHOP", "WINMART", "BACH HOA XANH", "COOPMART"),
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
        "Mua sắm" to listOf("QUAN AO", "MY PHAM", "SIEU THI"),
        "Sức khỏe" to listOf("KHAM BENH", "MUA THUOC", "NHA KHOA", "KHAM RANG"),
        "Giải trí" to listOf("XEM PHIM", "KARAOKE"),
    )

    /** Từ khóa của [MORE] chưa có; danh mục đã xóa hoặc đổi tên, từ khóa người dùng đã đặt ở mục khác thì bỏ qua. */
    fun missing(categories: List<CategoryEntity>, rules: List<CategoryRuleEntity>): List<CategoryRuleEntity> {
        val known = rules.map { it.keyword.foldVietnamese() }.toSet()
        return MORE.flatMap { (name, words) ->
            val id = categories.find { it.name.foldVietnamese() == name.foldVietnamese() }?.id ?: return@flatMap emptyList()
            words.filter { it !in known }.map { CategoryRuleEntity(keyword = it, categoryId = id) }
        }
    }
}
