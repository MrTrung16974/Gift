package vn.personal.sochitieu

import org.junit.Assert.assertEquals
import org.junit.Test
import vn.personal.sochitieu.domain.CategorySource
import vn.personal.sochitieu.domain.MealCategory

class MealCategoryTest {
    private val food = 1L
    private val travel = 2L
    private val hotpot = tx(1, content = "lau")
    private val taxi = tx(2, content = "taxi", categoryId = travel).copy(categorySource = CategorySource.KEYWORD)
    private val beer = tx(3, content = "bia")

    @Test fun pickingOneFilesTheWholeMeal() {
        val changed = MealCategory.follow(1, listOf(hotpot, taxi, beer), food)
        assertEquals(listOf(2L to food, 3L to food), changed.map { it.id to it.categoryId })
        assertEquals("không học theo khoản đi kèm", setOf(CategorySource.FORGOTTEN), changed.map { it.categorySource }.toSet())
    }

    @Test fun pickingReplacesEarlierPicksAndCanBeCleared() {
        val manual = taxi.copy(categorySource = CategorySource.MANUAL)
        assertEquals(listOf(food), MealCategory.follow(1, listOf(hotpot, manual), food).map { it.categoryId })
        val cleared = MealCategory.follow(1, listOf(hotpot, manual), null).single()
        assertEquals(null to CategorySource.NONE, cleared.categoryId to cleared.categorySource)
    }

    @Test fun billsAndSplitUpExpensesAreLeftAlone() {
        assertEquals(emptyList<Any>(), MealCategory.follow(1, listOf(hotpot, taxi.copy(billId = 9), beer.copy(parts = "2:100000")), food))
    }

    @Test fun joiningFillsGuessesButKeepsPicks() {
        val picked = hotpot.copy(categoryId = food, categorySource = CategorySource.MANUAL)
        assertEquals(listOf(2L to food, 3L to food), MealCategory.joined(1, listOf(picked, taxi, beer)).map { it.id to it.categoryId })
        assertEquals("mục tự chọn hơn mục app đoán của khoản đang mở", listOf(2L to food), MealCategory.joined(2, listOf(picked, taxi)).map { it.id to it.categoryId })
        assertEquals(listOf(3L), MealCategory.joined(1, listOf(picked, taxi.copy(categorySource = CategorySource.MANUAL), beer)).map { it.id })
        assertEquals(emptyList<Any>(), MealCategory.joined(1, listOf(hotpot, beer)))
        assertEquals(emptyList<Any>(), MealCategory.joined(1, listOf(picked)))
    }
}
