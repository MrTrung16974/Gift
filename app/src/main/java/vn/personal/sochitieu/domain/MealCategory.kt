package vn.personal.sochitieu.domain

import vn.personal.sochitieu.data.TransactionEntity

/** Các khoản chia chung một bữa dùng chung danh mục. */
object MealCategory {
    /**
     * Những khoản phải ghi lại khi người dùng chọn [categoryId] cho khoản [pickedId] trong nhóm [items].
     * Khoản định kỳ và khoản đã tách ra nhiều mục được giữ nguyên.
     */
    fun follow(pickedId: Long, items: List<TransactionEntity>, categoryId: Long?): List<TransactionEntity> =
        items.filter { it.id != pickedId && it.canFollow() && it.categoryId != categoryId }.map { it.filed(categoryId) }

    /** Vừa gộp [items] thành một bữa: khoản chưa có mục hoặc do app tự xếp thì theo mục của bữa; mục người dùng tự chọn được giữ. */
    fun joined(openerId: Long, items: List<TransactionEntity>): List<TransactionEntity> {
        if (items.size < 2) return emptyList()
        // Khoản đang mở được ưu tiên, nhưng mục tự chọn luôn hơn mục app đoán.
        val order = items.filter { it.canFollow() && it.categoryId != null }.sortedBy { it.id != openerId }
        val category = (order.find { it.chosen() } ?: order.firstOrNull())?.categoryId ?: return emptyList()
        return items.filter { it.canFollow() && !it.chosen() && it.categoryId != category }.map { it.filed(category) }
    }

    private fun TransactionEntity.canFollow() = type == TxType.EXPENSE && billId == null && parts.isEmpty()
    private fun TransactionEntity.chosen() = categoryId != null && (categorySource == CategorySource.MANUAL || categorySource == CategorySource.FORGOTTEN)

    /** FORGOTTEN: giữ danh mục nhưng không học theo, để taxi chung bữa lẩu không làm mọi chuyến taxi thành Ăn uống. */
    private fun TransactionEntity.filed(category: Long?) =
        copy(categoryId = category, categorySource = if (category == null) CategorySource.NONE else CategorySource.FORGOTTEN)
}
