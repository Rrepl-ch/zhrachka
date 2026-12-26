package com.example.a1.model

import java.util.Locale
import java.util.UUID

enum class RecipeCategory(val displayName: String, val emoji: String) {
    MEAT("Мясное", "🥩"),
    FISH("Рыба и морепродукты", "🐟"),
    SIDE_DISH("Гарнир", "🍚"),
    VEGGIE("Овощное / Легкое", "🥗"),
    SOUP("Супы", "🍲"),
    DESERT("Десерты", "🍰"),
    FAST("Быстрый перекус", "⚡")
}

enum class CombinationMode(val displayName: String) {
    ANY("Любой вариант"),
    SINGLE_DISH("Единое блюдо"),
    HOT_PLUS_SIDE("Горячее + Гарнир")
}

enum class MealSlot(val displayName: String, val emoji: String) {
    BREAKFAST("Завтрак", "🌅"),
    LUNCH("Обед", "☀️"),
    DINNER("Ужин", "🌙")
}

data class HouseholdProfile(
    val menCount: Int = 1,
    val womenCount: Int = 1,
    val childrenCount: Int = 0
) {
    val totalPeople: Int
        get() = (menCount + womenCount + childrenCount).coerceAtLeast(1)

    /**
     * Коэффициент порций относительно 1 стандартной порции:
     * мужчина = 1.2, женщина = 1.0, ребенок = 0.6
     */
    val portionMultiplier: Double
        get() = (menCount * 1.2 + womenCount * 1.0 + childrenCount * 0.6).coerceAtLeast(0.6)

    val summaryText: String
        get() = buildList {
            if (menCount > 0) add("М: $menCount")
            if (womenCount > 0) add("Ж: $womenCount")
            if (childrenCount > 0) add("Дет: $childrenCount")
        }.ifEmpty { listOf("1 чел") }.joinToString(", ")

    fun toPromptText(): String {
        val parts = buildList {
            if (menCount > 0) add("мужчин: $menCount")
            if (womenCount > 0) add("женщин: $womenCount")
            if (childrenCount > 0) add("детей: $childrenCount")
        }.ifEmpty { listOf("1 взрослый") }
        val mult = String.format(Locale.US, "%.1f", portionMultiplier)
        return "Количество людей: $totalPeople (${parts.joinToString(", ")}). " +
            "Рассчитывай размер порций, количество ингредиентов и цены на всю семью (коэффициент порций ≈ $mult от 1 стандартной порции)."
    }
}

data class UserFoodProfile(
    val likes: String = "",
    val dislikes: String = "",
    val allergies: String = "",
    val budgetNote: String = ""
) {
    fun hasAnyData(): Boolean =
        likes.isNotBlank() || dislikes.isNotBlank() || allergies.isNotBlank() || budgetNote.isNotBlank()

    fun toPromptText(): String = buildList {
        if (likes.isNotBlank()) add("Любит: ${likes.trim()}")
        if (dislikes.isNotBlank()) add("НЕ любит / исключить: ${dislikes.trim()}")
        if (allergies.isNotBlank()) add("Аллергии и ограничения: ${allergies.trim()}")
        if (budgetNote.isNotBlank()) add("Бюджет: ${budgetNote.trim()}")
    }.joinToString("\n")
}

data class WeeklyMenuSettings(
    val allowRepeatingBreakfasts: Boolean = true,
    val workLunchNoCooking: Boolean = true,
    val lunchFromPreviousDinner: Boolean = true,
    val cookForTwoDays: Boolean = false
) {
    fun toPromptText(): String = buildList {
        if (allowRepeatingBreakfasts) {
            add("Завтраки: можно повторять простые и быстрые варианты (овсянка, творог, яичница, тосты, бутерброды), чтобы не тратить время утром.")
        } else {
            add("Завтраки: старайся делать разнообразными, не повторять два дня подряд.")
        }
        when {
            workLunchNoCooking && lunchFromPreviousDinner -> {
                add("Обеды: пользователь на работе и готовить НЕ может. Чередуй варианты «вчерашний ужин с собой» (контейнер) и готовые перекусы без готовки (творожок, йогурт, банан, кефир, сэндвич, готовый салат).")
            }
            workLunchNoCooking -> {
                add("Обеды: пользователь на работе и готовить НЕ может. Предлагай только еду без готовки (творожок, йогурт, сэндвич, салат, фрукты, кефир, булка, готовый обед).")
            }
            lunchFromPreviousDinner -> {
                add("Обеды: можно брать вчерашний ужин на обед следующего дня, чтобы не готовить лишний раз.")
            }
            else -> {
                add("Обеды: полноценные блюда с разнообразием, не повторять два дня подряд.")
            }
        }
        if (cookForTwoDays) {
            add("Режим готовки ужинов: ГОТОВИТЬ НА 2 ДНЯ. Ужин понедельника можно повторять во вторник, среды — в четверг, пятницы — в субботу (указывай это в описании, например «Порция на 2 дня»).")
        } else {
            add("Режим готовки ужинов: максимум разнообразия — не повторять одно и то же блюдо два дня подряд.")
        }
    }.joinToString("\n")
}

data class IngredientItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val amount: String,
    val estimatedPriceByn: Double,
    val storeName: String = "Евроопт",
    val isBought: Boolean = false,
    val selectedBrandLabel: String = "",
    val flavorNote: String = "",
    val isPreferred: Boolean = false
)

data class Recipe(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val cookingTimeMinutes: Int,
    val category: RecipeCategory,
    val imageUrl: String = "",
    val calories: Int = 450,
    val sourceUrl: String = "https://www.russianfood.com/",
    val ingredients: List<IngredientItem> = emptyList(),
    val isCombinedDish: Boolean = true,
    val hotComponentTitle: String? = null,
    val sideComponentTitle: String? = null,
    val steps: List<String> = emptyList(),
    val servings: Int = 2,
    val isForTwoDays: Boolean = false,
    val isFromAi: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val totalPriceByn: Double
        get() = ingredients.sumOf { it.estimatedPriceByn }
}

enum class CatalogFilterTab(val title: String) {
    ALL("Все"),
    FAVORITES("Любимые"),
    NEW_AI("Новые от ИИ")
}

data class WeeklyDayPlan(
    val dayName: String,
    val breakfast: Recipe? = null,
    val lunch: Recipe? = null,
    val dinner: Recipe? = null
) {
    val totalPriceByn: Double
        get() = (breakfast?.totalPriceByn ?: 0.0) +
            (lunch?.totalPriceByn ?: 0.0) +
            (dinner?.totalPriceByn ?: 0.0)

    fun mealFor(slot: MealSlot): Recipe? = when (slot) {
        MealSlot.BREAKFAST -> breakfast
        MealSlot.LUNCH -> lunch
        MealSlot.DINNER -> dinner
    }

    fun withMeal(slot: MealSlot, recipe: Recipe?): WeeklyDayPlan = when (slot) {
        MealSlot.BREAKFAST -> copy(breakfast = recipe)
        MealSlot.LUNCH -> copy(lunch = recipe)
        MealSlot.DINNER -> copy(dinner = recipe)
    }
}

enum class AppTab(val title: String, val emoji: String) {
    FINDER("Подбор", "🪄"),
    CATALOG("Рецепты", "📖"),
    WEEKLY_PLAN("Меню недели", "📅"),
    SHOPPING_LIST("Покупки", "🛒")
}

object StoreConstants {
    val ALL_BELARUS_STORES = listOf(
        "Евроопт",
        "Соседи",
        "Гиппо",
        "Корона",
        "Санта",
        "Грин"
    )

    /**
     * Ориентировочные ценовые коэффициенты сетей для режима «Всё в одном магазине»
     * (используются как предварительная оценка, когда нет точных цен по каждой позиции).
     */
    val APPROX_PRICE_MULTIPLIERS: Map<String, Double> = mapOf(
        "Евроопт" to 0.96,
        "Санта" to 0.98,
        "Соседи" to 1.00,
        "Гиппо" to 1.02,
        "Корона" to 1.08,
        "Грин" to 1.06
    )

    fun multiplierFor(storeName: String): Double = APPROX_PRICE_MULTIPLIERS[storeName] ?: 1.00
}
