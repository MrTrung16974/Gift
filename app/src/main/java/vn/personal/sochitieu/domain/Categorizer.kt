package vn.personal.sochitieu.domain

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
}
