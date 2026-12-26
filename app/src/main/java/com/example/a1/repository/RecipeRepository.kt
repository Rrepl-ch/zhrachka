package com.example.a1.repository

import com.example.a1.model.AiSettings
import com.example.a1.model.CombinationMode
import com.example.a1.model.HouseholdProfile
import com.example.a1.model.IngredientItem
import com.example.a1.model.ProductVariant
import com.example.a1.model.Recipe
import com.example.a1.model.RecipeCategory
import com.example.a1.model.UserFoodProfile
import com.example.a1.model.WeeklyDayPlan
import com.example.a1.model.WeeklyMenuSettings
import com.example.a1.service.PlannedDayQueries
import com.example.a1.service.RecipeSearchClient
import com.example.a1.service.RecipeUrlParser
import com.example.a1.service.UniversalAiService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class AiOutcome<T>(
    val data: T,
    val isFromAi: Boolean,
    val errorMessage: String? = null
)

class RecipeRepository(
    private val aiService: UniversalAiService = UniversalAiService(),
    private val urlParser: RecipeUrlParser = RecipeUrlParser(),
    private val searchClient: RecipeSearchClient = RecipeSearchClient()
) {

    suspend fun searchRealRecipes(
        baseUrl: String,
        query: String,
        limit: Int,
        page: Int,
        defaultStore: String
    ): Result<List<Recipe>> = searchClient.searchRecipes(
        baseUrl = baseUrl,
        query = query,
        limit = limit,
        page = page,
        defaultStore = defaultStore
    )

    /**
     * Главный режим подбора: нейросеть ПРИДУМЫВАЕТ поисковые запросы,
     * а реальные рецепты (с фото и шагами) ВСЕГДА парсятся с сайта povar.ru.
     */
    suspend fun recommendRealRecipesSmart(
        baseUrl: String,
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        household: HouseholdProfile,
        maxTimeMinutes: Int,
        categories: Set<RecipeCategory>,
        mode: CombinationMode,
        forTwoDays: Boolean,
        count: Int,
        customQuery: String,
        defaultStore: String,
        page: Int,
        excludeTitles: List<String>
    ): AiOutcome<List<Recipe>> = coroutineScope {
        val plannedQueries: List<String> = if (settings.isConfigured) {
            aiService.planSearchQueriesForFinder(
                settings = settings,
                foodProfile = foodProfile,
                maxTimeMinutes = maxTimeMinutes,
                categories = categories,
                mode = mode,
                forTwoDays = forTwoDays,
                count = count,
                customQuery = customQuery,
                excludeTitles = excludeTitles
            ).getOrNull().orEmpty()
        } else {
            emptyList()
        }

        val scale = household.portionMultiplier / 2.0 * (if (forTwoDays) 2.0 else 1.0)
        val excludeLower = excludeTitles.map { it.trim().lowercase() }.toSet()

        val foundRecipes: List<Recipe> = if (plannedQueries.isNotEmpty()) {
            val fetchedLists = plannedQueries.map { q ->
                async {
                    searchClient.searchRecipes(
                        baseUrl = baseUrl,
                        query = q,
                        limit = 2,
                        page = page,
                        defaultStore = defaultStore
                    ).getOrNull().orEmpty()
                }
            }.awaitAll()

            val unique = mutableListOf<Recipe>()
            val seenIds = mutableSetOf<String>()
            val seenTitles = excludeLower.toMutableSet()
            for (list in fetchedLists) {
                val pick = list.firstOrNull { r ->
                    !seenIds.contains(r.id) && !seenTitles.contains(r.title.trim().lowercase())
                }
                if (pick != null) {
                    seenIds.add(pick.id)
                    seenTitles.add(pick.title.trim().lowercase())
                    unique.add(scaleRecipe(pick, scale, household.totalPeople, forTwoDays))
                }
            }
            unique
        } else {
            val directQuery = customQuery.trim().ifBlank {
                if (categories.isNotEmpty()) {
                    categories.joinToString(" ") {
                        when (it) {
                            RecipeCategory.MEAT -> "мясо"
                            RecipeCategory.FISH -> "рыба"
                            RecipeCategory.SIDE_DISH -> "гарнир"
                            RecipeCategory.VEGGIE -> "овощной салат"
                            RecipeCategory.SOUP -> "суп"
                            RecipeCategory.DESERT -> "десерт"
                            RecipeCategory.FAST -> "быстрый ужин"
                        }
                    }
                } else {
                    "ужин"
                }
            }
            val directResult = searchClient.searchRecipes(
                baseUrl = baseUrl,
                query = directQuery,
                limit = count,
                page = page,
                defaultStore = defaultStore
            )
            val items = directResult.getOrElse { err ->
                return@coroutineScope AiOutcome(
                    data = emptyList(),
                    isFromAi = false,
                    errorMessage = err.localizedMessage ?: "Не удалось загрузить рецепты с сайта."
                )
            }
            items.filter { !excludeLower.contains(it.title.trim().lowercase()) }
                .map { scaleRecipe(it, scale, household.totalPeople, forTwoDays) }
        }

        AiOutcome(
            data = foundRecipes,
            isFromAi = plannedQueries.isNotEmpty()
        )
    }

    /**
     * Главное меню на неделю: нейросеть составляет ПЛАН поисковых запросов (завтрак/обед/ужин),
     * а все блюда подтягиваются с реального сайта povar.ru.
     */
    suspend fun generateRealWeeklyMenuSmart(
        baseUrl: String,
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        household: HouseholdProfile,
        weeklySettings: WeeklyMenuSettings,
        defaultStore: String,
        excludeTitles: List<String> = emptyList()
    ): AiOutcome<List<WeeklyDayPlan>> = coroutineScope {
        val aiPlan = if (settings.isConfigured) {
            aiService.planWeeklySearchQueries(
                settings = settings,
                foodProfile = foodProfile,
                weeklySettings = weeklySettings,
                excludeTitles = excludeTitles
            ).getOrNull()
        } else {
            null
        }

        val dayPlans: List<PlannedDayQueries> = if (!aiPlan.isNullOrEmpty()) {
            aiPlan
        } else {
            buildDefaultWeeklyQueries(weeklySettings)
        }

        val uniqueQueries = dayPlans
            .flatMap { listOf(it.breakfastQuery, it.lunchQuery, it.dinnerQuery) }
            .filter {
                it.isNotBlank() &&
                    !it.equals("PREVIOUS_DINNER", ignoreCase = true) &&
                    !it.equals("SAME_AS_PREVIOUS", ignoreCase = true)
            }
            .distinct()

        val excludeLower = excludeTitles.map { it.trim().lowercase() }.toSet()
        val randomPage = (1..3).random()

        val queryCache = mutableMapOf<String, List<Recipe>>()
        val results = uniqueQueries.map { q ->
            async {
                val foundList = searchClient.searchRecipes(
                    baseUrl = baseUrl,
                    query = q,
                    limit = 5,
                    page = randomPage,
                    defaultStore = defaultStore
                ).getOrNull().orEmpty().ifEmpty {
                    searchClient.searchRecipes(
                        baseUrl = baseUrl,
                        query = q,
                        limit = 5,
                        page = 1,
                        defaultStore = defaultStore
                    ).getOrNull().orEmpty()
                }
                if (foundList.isNotEmpty()) q to foundList else null
            }
        }.awaitAll()

        results.filterNotNull().forEach { (q, list) -> queryCache[q] = list }

        if (queryCache.isEmpty()) {
            return@coroutineScope AiOutcome(
                data = emptyList(),
                isFromAi = false,
                errorMessage = "Не удалось загрузить рецепты с сайта для меню недели."
            )
        }

        val scale = household.portionMultiplier / 2.0
        var previousDinner: Recipe? = null
        val usedRecipeIds = mutableSetOf<String>()

        fun pickFresh(candidates: List<Recipe>?, allowReuse: Boolean = false): Recipe? {
            if (candidates.isNullOrEmpty()) return null
            val notExcludedAndUnused = candidates.filter {
                !excludeLower.contains(it.title.trim().lowercase()) && !usedRecipeIds.contains(it.id)
            }
            val unused = candidates.filter { !usedRecipeIds.contains(it.id) }
            val notExcluded = candidates.filter { !excludeLower.contains(it.title.trim().lowercase()) }
            val picked = notExcludedAndUnused.randomOrNull()
                ?: (if (!allowReuse) unused.randomOrNull() else null)
                ?: notExcluded.randomOrNull()
                ?: candidates.randomOrNull()
            if (picked != null && !allowReuse) {
                usedRecipeIds.add(picked.id)
            }
            return picked
        }

        val repeatedBreakfastPool = mutableListOf<Recipe>()

        val weekly = dayPlans.map { dq ->
            val breakfastRaw = if (weeklySettings.allowRepeatingBreakfasts && repeatedBreakfastPool.size >= 2) {
                repeatedBreakfastPool.random()
            } else {
                val chosen = pickFresh(queryCache[dq.breakfastQuery], allowReuse = weeklySettings.allowRepeatingBreakfasts)
                    ?: quickBreakfasts.random()
                if (weeklySettings.allowRepeatingBreakfasts && repeatedBreakfastPool.none { it.id == chosen.id }) {
                    repeatedBreakfastPool.add(chosen)
                }
                chosen
            }

            val dinnerRaw = if (dq.dinnerQuery.equals("SAME_AS_PREVIOUS", ignoreCase = true) && previousDinner != null) {
                previousDinner!!
            } else {
                pickFresh(queryCache[dq.dinnerQuery])
                    ?: pickFresh(queryCache.values.flatten())
                    ?: cachedRecipes.random()
            }

            val lunchRaw = when {
                dq.lunchQuery.equals("PREVIOUS_DINNER", ignoreCase = true) && previousDinner != null -> {
                    previousDinner!!.copy(
                        title = "С собой: ${previousDinner!!.title}",
                        description = "Вчерашний ужин в контейнере (без готовки).",
                        cookingTimeMinutes = 0,
                        ingredients = emptyList(),
                        steps = listOf("Взять с собой в контейнере.")
                    )
                }
                else -> pickFresh(queryCache[dq.lunchQuery]) ?: noCookLunches.random()
            }

            previousDinner = dinnerRaw

            WeeklyDayPlan(
                dayName = dq.dayName,
                breakfast = scaleRecipe(breakfastRaw, scale, household.totalPeople, false),
                lunch = if (lunchRaw.ingredients.isNotEmpty()) {
                    scaleRecipe(lunchRaw, scale, household.totalPeople, false)
                } else lunchRaw,
                dinner = scaleRecipe(
                    dinnerRaw,
                    scale,
                    household.totalPeople,
                    forTwoDays = dq.dinnerQuery.equals("SAME_AS_PREVIOUS", ignoreCase = true)
                )
            )
        }

        AiOutcome(
            data = weekly,
            isFromAi = !aiPlan.isNullOrEmpty()
        )
    }

    private fun buildDefaultWeeklyQueries(weeklySettings: WeeklyMenuSettings): List<PlannedDayQueries> {
        val days = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
        val allBreakfasts = listOf(
            "овсянка с бананом",
            "творог со сметаной",
            "омлет с сыром",
            "сырники",
            "тосты с яйцом",
            "блинчики с творогом",
            "гречневая каша",
            "яичница с помидорами",
            "рисовая каша",
            "горячие бутерброды",
            "запеканка творожная",
            "оладьи на кефире"
        ).shuffled()

        val breakfasts = if (weeklySettings.allowRepeatingBreakfasts) {
            allBreakfasts.take(2)
        } else {
            allBreakfasts
        }

        val allDinners = listOf(
            "куриное филе с овощами",
            "паста болоньезе",
            "запеченная рыба с картофелем",
            "свинина с гречкой",
            "куриный суп с лапшой",
            "драники со сметаной",
            "тефтели в томатном соусе",
            "бефстроганов из говядины",
            "плов с курицей",
            "котлеты с пюре",
            "овощное рагу с мясом",
            "запеченные куриные бедра",
            "паста карбонара",
            "борщ домашний",
            "рыбные котлеты",
            "тушеная капуста с мясом",
            "индейка с рисом",
            "гуляш из свинины",
            "шаурма домашняя",
            "запеченный картофель с мясом",
            "курица терияки с рисом"
        ).shuffled()

        val workLunches = listOf(
            "творожок банан",
            "салат с курицей",
            "цезарь с курицей",
            "греческий салат",
            "бутерброд с сыром",
            "сэндвич с курицей",
            "йогурт с фруктами",
            "рулетики из лаваша"
        ).shuffled()

        return days.mapIndexed { idx, day ->
            val dinnerQ = if (weeklySettings.cookForTwoDays && idx % 2 == 1) {
                "SAME_AS_PREVIOUS"
            } else {
                allDinners[idx % allDinners.size]
            }
            val lunchQ = when {
                weeklySettings.lunchFromPreviousDinner && idx > 0 -> "PREVIOUS_DINNER"
                weeklySettings.workLunchNoCooking -> workLunches[idx % workLunches.size]
                else -> allDinners[(idx + 7) % allDinners.size]
            }
            PlannedDayQueries(
                dayName = day,
                breakfastQuery = breakfasts[idx % breakfasts.size],
                lunchQuery = lunchQ,
                dinnerQuery = dinnerQ
            )
        }
    }

    private val cachedRecipes: List<Recipe> = buildDefaultRecipes()
    private val quickBreakfasts: List<Recipe> = buildQuickBreakfasts()
    private val noCookLunches: List<Recipe> = buildNoCookLunches()

    suspend fun testAiConnection(
        settings: AiSettings,
        foodProfile: UserFoodProfile
    ): Result<String> = aiService.testConnection(settings, foodProfile)

    suspend fun fetchAvailableModels(settings: AiSettings): Result<List<String>> =
        aiService.fetchAvailableModels(settings)

    suspend fun fetchProductVariantsWithAi(
        settings: AiSettings,
        ingredientName: String,
        selectedStores: List<String>
    ): Result<List<ProductVariant>> =
        aiService.fetchProductVariantsWithAi(settings, ingredientName, selectedStores)

    suspend fun importRecipeFromUrl(url: String, defaultStore: String): Result<Recipe> =
        urlParser.parseRecipeFromUrl(url, defaultStore)

    suspend fun recommendRecipesWithAi(
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        household: HouseholdProfile,
        maxTimeMinutes: Int,
        categories: Set<RecipeCategory>,
        mode: CombinationMode,
        selectedStores: List<String>,
        forTwoDays: Boolean,
        count: Int = 5,
        customQuery: String = "",
        excludeTitles: List<String> = emptyList()
    ): AiOutcome<List<Recipe>> {
        val result = aiService.generateAiRecipes(
            settings = settings,
            foodProfile = foodProfile,
            household = household,
            maxTimeMinutes = maxTimeMinutes,
            categories = categories,
            mode = mode,
            selectedStores = selectedStores,
            forTwoDays = forTwoDays,
            count = count,
            customQuery = customQuery,
            excludeTitles = excludeTitles
        )
        return result.fold(
            onSuccess = { recipes -> AiOutcome(data = recipes, isFromAi = true) },
            onFailure = { error ->
                AiOutcome(
                    data = recommendLocalRecipes(
                        maxTimeMinutes = maxTimeMinutes,
                        categories = categories,
                        mode = mode,
                        household = household,
                        forTwoDays = forTwoDays,
                        count = count
                    ),
                    isFromAi = false,
                    errorMessage = error.localizedMessage ?: "Не удалось получить рецепты от нейросети."
                )
            }
        )
    }

    suspend fun generateWeeklyBalancedPlanWithAi(
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        household: HouseholdProfile,
        weeklySettings: WeeklyMenuSettings,
        selectedStores: List<String>
    ): AiOutcome<List<WeeklyDayPlan>> {
        val result = aiService.generateAiWeeklyMenu(
            settings = settings,
            foodProfile = foodProfile,
            household = household,
            weeklySettings = weeklySettings,
            selectedStores = selectedStores
        )
        return result.fold(
            onSuccess = { plan -> AiOutcome(data = plan, isFromAi = true) },
            onFailure = { error ->
                AiOutcome(
                    data = generateWeeklyBalancedPlan(household, weeklySettings),
                    isFromAi = false,
                    errorMessage = error.localizedMessage ?: "Не удалось сгенерировать меню через ИИ."
                )
            }
        )
    }

    fun getAllRecipes(): List<Recipe> = cachedRecipes

    fun recommendLocalRecipes(
        maxTimeMinutes: Int,
        categories: Set<RecipeCategory>,
        mode: CombinationMode,
        household: HouseholdProfile = HouseholdProfile(),
        forTwoDays: Boolean = false,
        count: Int = 5
    ): List<Recipe> {
        val pool = cachedRecipes.filter { recipe ->
            val timeOk = recipe.cookingTimeMinutes <= maxTimeMinutes
            val catOk = categories.isEmpty() || categories.contains(recipe.category)
            val modeOk = when (mode) {
                CombinationMode.ANY -> true
                CombinationMode.SINGLE_DISH -> recipe.isCombinedDish
                CombinationMode.HOT_PLUS_SIDE -> !recipe.isCombinedDish || recipe.sideComponentTitle != null
            }
            timeOk && catOk && modeOk
        }

        val fallbackPool = if (pool.size >= count) {
            pool
        } else {
            (pool + cachedRecipes.filter { categories.isEmpty() || categories.contains(it.category) } + cachedRecipes)
                .distinctBy { it.id }
        }

        val scale = household.portionMultiplier / 2.0 * (if (forTwoDays) 2.0 else 1.0)
        return fallbackPool.take(count).map { recipe ->
            scaleRecipe(recipe, scale, household.totalPeople, forTwoDays)
        }
    }

    fun generateWeeklyBalancedPlan(
        household: HouseholdProfile = HouseholdProfile(),
        weeklySettings: WeeklyMenuSettings = WeeklyMenuSettings()
    ): List<WeeklyDayPlan> {
        val days = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
        val dinners = cachedRecipes.filter { it.category != RecipeCategory.DESERT && it.category != RecipeCategory.FAST }
            .ifEmpty { cachedRecipes }
        val scale = household.portionMultiplier / 2.0

        var previousDinner: Recipe? = null
        return days.mapIndexed { index, dayName ->
            val breakfastBase = if (weeklySettings.allowRepeatingBreakfasts) {
                quickBreakfasts[index % 2]
            } else {
                quickBreakfasts[index % quickBreakfasts.size]
            }

            val dinnerBase = if (weeklySettings.cookForTwoDays && index % 2 == 1 && previousDinner != null) {
                previousDinner!!
            } else {
                dinners[(index / (if (weeklySettings.cookForTwoDays) 2 else 1)) % dinners.size]
            }

            val dinnerScaled = scaleRecipe(
                dinnerBase,
                scale,
                household.totalPeople,
                forTwoDays = weeklySettings.cookForTwoDays && index % 2 == 0
            )

            val lunchBase = when {
                weeklySettings.lunchFromPreviousDinner && previousDinner != null -> {
                    previousDinner!!.copy(
                        title = "С собой: ${previousDinner!!.title}",
                        description = "Вчерашний ужин в контейнере — удобно и без готовки.",
                        cookingTimeMinutes = 0,
                        ingredients = emptyList(),
                        steps = listOf("Разогреть или взять с собой в контейнере.")
                    )
                }
                weeklySettings.workLunchNoCooking -> noCookLunches[index % noCookLunches.size]
                else -> cachedRecipes[(index + 2) % cachedRecipes.size]
            }

            val lunchScaled = if (lunchBase.ingredients.isNotEmpty()) {
                scaleRecipe(lunchBase, scale, household.totalPeople, false)
            } else {
                lunchBase
            }

            previousDinner = dinnerBase

            WeeklyDayPlan(
                dayName = dayName,
                breakfast = scaleRecipe(breakfastBase, scale, household.totalPeople, false),
                lunch = lunchScaled,
                dinner = dinnerScaled
            )
        }
    }

    private fun scaleRecipe(recipe: Recipe, factor: Double, servings: Int, forTwoDays: Boolean): Recipe {
        val safeFactor = factor.coerceIn(0.3, 10.0)
        return recipe.copy(
            servings = servings,
            isForTwoDays = forTwoDays,
            ingredients = recipe.ingredients.map { ing ->
                ing.copy(
                    estimatedPriceByn = ((ing.estimatedPriceByn * safeFactor) * 100).toInt() / 100.0
                )
            }
        )
    }

    private fun buildQuickBreakfasts(): List<Recipe> = listOf(
        Recipe(
            id = "b_oatmeal_banana",
            title = "Овсянка с бананом и мёдом",
            description = "Быстрый и сытный завтрак за 10 минут.",
            cookingTimeMinutes = 10,
            category = RecipeCategory.FAST,
            calories = 340,
            ingredients = listOf(
                IngredientItem(name = "Овсяные хлопья", amount = "150 г", estimatedPriceByn = 0.80, storeName = "Евроопт"),
                IngredientItem(name = "Бананы", amount = "2 шт", estimatedPriceByn = 1.60, storeName = "Соседи"),
                IngredientItem(name = "Молоко 3.2%", amount = "300 мл", estimatedPriceByn = 0.90, storeName = "Евроопт")
            ),
            steps = listOf("Отварить овсянку на молоке 5–7 минут.", "Добавить нарезанный банан и ложку мёда.")
        ),
        Recipe(
            id = "b_cottage_cheese",
            title = "Творог со сметаной и ягодами",
            description = "Белковый завтрак без долгой готовки.",
            cookingTimeMinutes = 5,
            category = RecipeCategory.FAST,
            calories = 310,
            ingredients = listOf(
                IngredientItem(name = "Творог 5%", amount = "300 г", estimatedPriceByn = 2.90, storeName = "Евроопт"),
                IngredientItem(name = "Сметана 15%", amount = "100 г", estimatedPriceByn = 0.95, storeName = "Гиппо")
            ),
            steps = listOf("Выложить творог, добавить сметану и перемешать.")
        ),
        Recipe(
            id = "b_toast_egg",
            title = "Тосты с яйцом и сыром",
            description = "Хрустящие горячие тосты к утреннему кофе.",
            cookingTimeMinutes = 10,
            category = RecipeCategory.FAST,
            calories = 390,
            ingredients = listOf(
                IngredientItem(name = "Хлеб для тостов", amount = "4 ломтика", estimatedPriceByn = 1.10, storeName = "Соседи"),
                IngredientItem(name = "Яйца куриные", amount = "2 шт", estimatedPriceByn = 1.50, storeName = "Евроопт"),
                IngredientItem(name = "Сыр твердый", amount = "60 г", estimatedPriceByn = 1.80, storeName = "Гиппо")
            ),
            steps = listOf("Поджарить тосты.", "Пожарить яйца и выложить сверху с сыром.")
        )
    )

    private fun buildNoCookLunches(): List<Recipe> = listOf(
        Recipe(
            id = "l_work_quark",
            title = "Творожок, йогурт и банан (на работу)",
            description = "Обед без готовки — удобно взять с собой.",
            cookingTimeMinutes = 0,
            category = RecipeCategory.FAST,
            calories = 360,
            ingredients = listOf(
                IngredientItem(name = "Творожок глазированный/мягкий", amount = "2 шт", estimatedPriceByn = 3.20, storeName = "Соседи"),
                IngredientItem(name = "Йогурт питьевой", amount = "1 шт", estimatedPriceByn = 2.10, storeName = "Евроопт")
            ),
            steps = listOf("Употребить без приготовления.")
        ),
        Recipe(
            id = "l_work_sandwich",
            title = "Готовый сэндвич и салат (без готовки)",
            description = "Быстрый офисный обед.",
            cookingTimeMinutes = 0,
            category = RecipeCategory.FAST,
            calories = 420,
            ingredients = listOf(
                IngredientItem(name = "Сэндвич готовый", amount = "1 шт", estimatedPriceByn = 4.50, storeName = "Корона"),
                IngredientItem(name = "Яблоки", amount = "2 шт", estimatedPriceByn = 1.20, storeName = "Евроопт")
            ),
            steps = listOf("Взять с собой на работу.")
        )
    )

    private fun buildDefaultRecipes(): List<Recipe> = listOf(
        Recipe(
            id = "r_spaghetti_bolognese",
            title = "Спагетти Болоньезе с фаршем",
            description = "Сочное классическое итальянское паста-блюдо с мясным соусом и томатами.",
            cookingTimeMinutes = 25,
            category = RecipeCategory.MEAT,
            calories = 580,
            sourceUrl = "https://www.russianfood.com/recipes/bytype/?fid=927",
            isCombinedDish = true,
            ingredients = listOf(
                IngredientItem(name = "Фарш говяжий", amount = "400 г", estimatedPriceByn = 7.90, storeName = "Евроопт"),
                IngredientItem(name = "Спагетти", amount = "300 г", estimatedPriceByn = 2.40, storeName = "Гиппо"),
                IngredientItem(name = "Томатная паста", amount = "200 г", estimatedPriceByn = 1.80, storeName = "Соседи"),
                IngredientItem(name = "Чеснок и лук", amount = "2 шт", estimatedPriceByn = 0.90, storeName = "Евроопт")
            ),
            steps = listOf(
                "Обжарить мелко нарезанный лук и чеснок до золотистого цвета.",
                "Добавить фарш, обжаривать 10 минут, разбивая лопаткой.",
                "Влить томатную пасту, тушить на медленном огне 10 минут.",
                "Отварить спагетти аль-денте и смешать с соусом."
            )
        ),
        Recipe(
            id = "r_chicken_curry_rice",
            title = "Курица Карри с рисом",
            description = "Ароматная нежная грудка в сливочно-карри соусе с рассыпчатым рисом.",
            cookingTimeMinutes = 30,
            category = RecipeCategory.MEAT,
            calories = 520,
            sourceUrl = "https://www.russianfood.com/recipes/bytype/?fid=928",
            isCombinedDish = false,
            hotComponentTitle = "Курица в соусе карри",
            sideComponentTitle = "Рис Басмати",
            ingredients = listOf(
                IngredientItem(name = "Куриное филе", amount = "500 г", estimatedPriceByn = 6.50, storeName = "Евроопт"),
                IngredientItem(name = "Рис Басмати", amount = "250 г", estimatedPriceByn = 3.20, storeName = "Корона"),
                IngredientItem(name = "Сливки 20%", amount = "200 мл", estimatedPriceByn = 2.10, storeName = "Гиппо"),
                IngredientItem(name = "Приправа Карри", amount = "1 пачка", estimatedPriceByn = 1.10, storeName = "Евроопт")
            ),
            steps = listOf(
                "Нарезать филе кубиками и обжарить 7 минут.",
                "Добавить карри, влить сливки и тушить 12 минут.",
                "Отдельно отварить рис в подсоленной воде."
            )
        ),
        Recipe(
            id = "r_quick_omelette_bacon",
            title = "Быстрый омлет с беконом и сыром",
            description = "Сытный экспресс-ужин или завтрак всего за 15 минут.",
            cookingTimeMinutes = 15,
            category = RecipeCategory.FAST,
            calories = 410,
            sourceUrl = "https://www.russianfood.com/recipes/bytype/?fid=929",
            isCombinedDish = true,
            ingredients = listOf(
                IngredientItem(name = "Яйца куриные C0", amount = "4 шт", estimatedPriceByn = 3.10, storeName = "Евроопт"),
                IngredientItem(name = "Бекон нарезка", amount = "100 г", estimatedPriceByn = 3.80, storeName = "Гиппо"),
                IngredientItem(name = "Сыр твердый", amount = "80 г", estimatedPriceByn = 2.50, storeName = "Соседи")
            ),
            steps = listOf(
                "Обжарить бекон на сухой сковороде 3 минуты.",
                "Взбить яйца со щепоткой соли и вылить на бекон.",
                "Посыпать тертым сыром, накрыть крышкой на 5 минут."
            )
        ),
        Recipe(
            id = "r_salmon_steak_baked",
            title = "Стейк из лосося с запеченным картофелем",
            description = "Питательное и полезное блюдо с омега-3 и зеленью.",
            cookingTimeMinutes = 35,
            category = RecipeCategory.FISH,
            calories = 610,
            sourceUrl = "https://www.russianfood.com/recipes/bytype/?fid=930",
            isCombinedDish = false,
            hotComponentTitle = "Стейк из лосося",
            sideComponentTitle = "Запеченный молодой картофель",
            ingredients = listOf(
                IngredientItem(name = "Стейк лосося", amount = "300 г", estimatedPriceByn = 14.50, storeName = "Корона"),
                IngredientItem(name = "Картофель молодой", amount = "400 г", estimatedPriceByn = 1.20, storeName = "Евроопт"),
                IngredientItem(name = "Лимон и розмарин", amount = "1 шт", estimatedPriceByn = 1.00, storeName = "Гиппо")
            ),
            steps = listOf(
                "Картофель нарезать дольками, полить маслом и запекать 25 мин при 200°C.",
                "Стейк лосося сбрызнуть лимоном и запечь 15 минут."
            )
        ),
        Recipe(
            id = "r_chicken_soup",
            title = "Домашний куриный суп с лапшой",
            description = "Лёгкий и согревающий суп с морковью и зеленью.",
            cookingTimeMinutes = 40,
            category = RecipeCategory.SOUP,
            calories = 280,
            isCombinedDish = true,
            ingredients = listOf(
                IngredientItem(name = "Куриные голени", amount = "500 г", estimatedPriceByn = 4.90, storeName = "Евроопт"),
                IngredientItem(name = "Морковь и лук", amount = "300 г", estimatedPriceByn = 1.10, storeName = "Санта"),
                IngredientItem(name = "Лапша яичная", amount = "150 г", estimatedPriceByn = 1.60, storeName = "Соседи")
            ),
            steps = listOf(
                "Отварить куриный бульон 25 минут.",
                "Добавить нарезанную морковь, лук и картофель.",
                "Всыпать лапшу и варить еще 7 минут."
            )
        ),
        Recipe(
            id = "r_buckwheat_mushrooms",
            title = "Гречка с шампиньонами и луком",
            description = "Сытный овощной ужин с ароматными жареными грибами.",
            cookingTimeMinutes = 25,
            category = RecipeCategory.VEGGIE,
            calories = 370,
            isCombinedDish = false,
            hotComponentTitle = "Жареные шампиньоны с луком",
            sideComponentTitle = "Рассыпчатая гречка",
            ingredients = listOf(
                IngredientItem(name = "Гречневая крупа", amount = "300 г", estimatedPriceByn = 1.70, storeName = "Евроопт"),
                IngredientItem(name = "Шампиньоны свежие", amount = "300 г", estimatedPriceByn = 3.60, storeName = "Санта"),
                IngredientItem(name = "Лук репчатый", amount = "1 шт", estimatedPriceByn = 0.50, storeName = "Грин")
            ),
            steps = listOf(
                "Отварить гречку в подсоленной воде.",
                "Обжарить нарезанные шампиньоны с луком 10 минут.",
                "Смешать с гречкой и подавать горячим."
            )
        ),
        Recipe(
            id = "r_draniki_sour_cream",
            title = "Белорусские драники со сметаной",
            description = "Хрустящие золотистые картофельные оладьи.",
            cookingTimeMinutes = 30,
            category = RecipeCategory.SIDE_DISH,
            calories = 460,
            isCombinedDish = true,
            ingredients = listOf(
                IngredientItem(name = "Картофель", amount = "800 г", estimatedPriceByn = 1.40, storeName = "Евроопт"),
                IngredientItem(name = "Яйцо куриное", amount = "1 шт", estimatedPriceByn = 0.75, storeName = "Евроопт"),
                IngredientItem(name = "Сметана 20%", amount = "200 г", estimatedPriceByn = 2.10, storeName = "Гиппо")
            ),
            steps = listOf(
                "Натереть картофель и лук на мелкой терке, отжать лишнюю жидкость.",
                "Добавить яйцо, немного муки и соль.",
                "Жарить на разогретом масле до золотистой корочки."
            )
        ),
        Recipe(
            id = "r_syrniki_quick",
            title = "Нежные сырники на сковороде",
            description = "Сладкий десерт или завтрак к чаю.",
            cookingTimeMinutes = 20,
            category = RecipeCategory.DESERT,
            calories = 390,
            isCombinedDish = true,
            ingredients = listOf(
                IngredientItem(name = "Творог 5%", amount = "400 г", estimatedPriceByn = 3.90, storeName = "Евроопт"),
                IngredientItem(name = "Яйцо куриное", amount = "1 шт", estimatedPriceByn = 0.75, storeName = "Евроопт"),
                IngredientItem(name = "Мука и сахар", amount = "100 г", estimatedPriceByn = 0.60, storeName = "Соседи")
            ),
            steps = listOf(
                "Размять творог с яйцом, сахаром и мукой.",
                "Сформировать сырники и обжарить по 3 минуты с каждой стороны."
            )
        )
    )
}
