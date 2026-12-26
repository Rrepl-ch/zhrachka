package com.example.a1.service

import com.example.a1.model.AiProvider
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
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

data class PlannedDayQueries(
    val dayName: String,
    val breakfastQuery: String,
    val lunchQuery: String,
    val dinnerQuery: String
)

/**
 * Универсальный клиент для подключения любой нейросети:
 * - OpenAI-совместимые API (OpenAI, DeepSeek, Groq, OpenRouter, Mistral, Ollama, LM Studio и др.)
 * - Google Gemini REST API
 * - Anthropic Claude Messages API
 */
class UniversalAiService {

    private val gson = Gson()

    suspend fun fetchAvailableModels(settings: AiSettings): Result<List<String>> = withContext(Dispatchers.IO) {
        if (settings.baseUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Сначала укажите Base URL."))
        }
        if (settings.provider == AiProvider.ANTHROPIC) {
            return@withContext Result.success(
                listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest")
            )
        }
        if (settings.provider == AiProvider.GEMINI && settings.apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Сначала вставьте API-ключ Gemini."))
        }

        var conn: HttpURLConnection? = null
        try {
            val trimmedBase = settings.baseUrl.trim().trimEnd('/')
            val endpoint = when (settings.provider) {
                AiProvider.GEMINI -> {
                    val encodedKey = URLEncoder.encode(settings.apiKey.trim(), "UTF-8")
                    "$trimmedBase/models?key=$encodedKey"
                }
                AiProvider.OPENAI_COMPATIBLE -> {
                    val root = trimmedBase.removeSuffix("/chat/completions")
                    "$root/models"
                }
                AiProvider.ANTHROPIC -> "$trimmedBase/models"
            }

            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 20_000
                if (settings.provider == AiProvider.OPENAI_COMPATIBLE && settings.apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${settings.apiKey.trim()}")
                }
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException(extractApiErrorMessage(text, code)))
            }

            val root = JsonParser.parseString(text).asJsonObject
            val models = when (settings.provider) {
                AiProvider.GEMINI -> {
                    root.getAsJsonArray("models")?.mapNotNull { elem ->
                        val obj = elem.asJsonObject
                        val methods = obj.getAsJsonArray("supportedGenerationMethods")
                            ?.mapNotNull { runCatching { it.asString }.getOrNull() }
                            .orEmpty()
                        if (methods.isNotEmpty() && !methods.contains("generateContent")) {
                            null
                        } else {
                            obj.getStringOrNull("name")?.removePrefix("models/")
                        }
                    }.orEmpty()
                }
                else -> {
                    root.getAsJsonArray("data")?.mapNotNull { elem ->
                        elem.asJsonObject.getStringOrNull("id")
                    }.orEmpty()
                }
            }.distinct().sorted().take(40)

            if (models.isEmpty()) {
                Result.failure(IllegalStateException("API вернул пустой список моделей."))
            } else {
                Result.success(models)
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(IllegalStateException("Таймаут при загрузке списка моделей. Проверьте интернет/VPN."))
        } catch (e: Exception) {
            Result.failure(Exception("Не удалось загрузить модели: ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun testConnection(
        settings: AiSettings,
        foodProfile: UserFoodProfile = UserFoodProfile()
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!settings.isConfigured) {
            return@withContext Result.failure(
                IllegalStateException("Заполните Base URL, название модели и API-ключ.")
            )
        }
        val systemPrompt = settings.buildEffectiveSystemPrompt(foodProfile)
        val userPrompt = "Ответь одной короткой фразой на русском: подтверди, что подключение к приложению «Жрачка» работает."

        callModel(settings, systemPrompt, userPrompt, expectJson = false).map { reply ->
            reply.trim().take(200).ifBlank { "Соединение установлено успешно." }
        }
    }

    suspend fun fetchProductVariantsWithAi(
        settings: AiSettings,
        ingredientName: String,
        selectedStores: List<String>
    ): Result<List<ProductVariant>> = withContext(Dispatchers.IO) {
        if (!settings.isConfigured) {
            return@withContext Result.failure(
                IllegalStateException("API-ключ не настроен. Откройте настройки (⚙).")
            )
        }
        val stores = if (selectedStores.isEmpty()) listOf("Евроопт", "Соседи") else selectedStores
        val systemPrompt = """
            Ты помощник по покупкам продуктов в Беларуси.
            Возвращай ТОЛЬКО валидный JSON-массив вариантов производителей/марок для указанного продукта, которые продаются в магазинах: ${stores.joinToString(", ")}.
            Если у продукта много вкусов по одной цене (творожки, йогурты, сырки, соки), НЕ перечисляй каждый вкус отдельной позицией — объедини бренд в 1 запись с "isFlavorGroup": true и списком популярных вкусов в "availableFlavors".
            Формат строго без markdown:
            [
              {
                "brand": "Савушкин",
                "title": "Молоко 3.2%",
                "unit": "1 л",
                "priceByn": 2.45,
                "storeName": "${stores.first()}",
                "isFlavorGroup": false,
                "availableFlavors": []
              }
            ]
        """.trimIndent()

        val userPrompt = "Найди 4–6 реальных вариантов (марок/производителей) в Беларуси для продукта: «$ingredientName»."
        callModel(settings, systemPrompt, userPrompt, expectJson = false).mapCatching { text ->
            val arr = extractJsonArray(text)
                ?: throw IllegalStateException("Модель не вернула JSON-список вариантов.")
            val list = arr.mapIndexedNotNull { idx, elem ->
                if (!elem.isJsonObject) return@mapIndexedNotNull null
                val obj = elem.asJsonObject
                val rawStore = obj.getStringOrNull("storeName") ?: stores.first()
                val matchedStore = stores.find { it.equals(rawStore, ignoreCase = true) } ?: stores.first()
                val flavors = obj.getArrOrNull("availableFlavors")
                    ?.mapNotNull { runCatching { it.asString.trim() }.getOrNull()?.takeIf { s -> s.isNotEmpty() } }
                    .orEmpty()
                ProductVariant(
                    id = "ai_${ingredientName.hashCode()}_$idx",
                    brand = obj.getStringOrNull("brand") ?: "Марка ${idx + 1}",
                    title = obj.getStringOrNull("title") ?: ingredientName,
                    unit = obj.getStringOrNull("unit") ?: "",
                    priceByn = obj.getDoubleOrNull("priceByn") ?: 2.50,
                    storeName = matchedStore,
                    isFlavorGroup = obj.get("isFlavorGroup")?.let {
                        if (it.isJsonNull) null else runCatching { it.asBoolean }.getOrNull()
                    } ?: flavors.isNotEmpty(),
                    availableFlavors = flavors
                )
            }
            if (list.isEmpty()) throw IllegalStateException("Не найдено вариантов для этого продукта.")
            list
        }
    }

    /**
     * Нейросеть НЕ выдумывает рецепты, а придумывает короткие поисковые запросы
     * для реального сайта рецептов (povar.ru) с учётом фильтров, продуктов и вкусов пользователя.
     */
    suspend fun planSearchQueriesForFinder(
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        maxTimeMinutes: Int,
        categories: Set<RecipeCategory>,
        mode: CombinationMode,
        forTwoDays: Boolean,
        count: Int = 5,
        customQuery: String = "",
        excludeTitles: List<String> = emptyList()
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (!settings.isConfigured) {
            return@withContext Result.failure(IllegalStateException("ИИ не настроен"))
        }

        val categoriesText = if (categories.isEmpty()) "любые" else categories.joinToString(", ") { it.displayName }
        val systemPrompt = buildString {
            appendLine("Ты — умный кулинарный помощник приложения «Жрачка». Твоя задача — НЕ придумывать рецепты целиком, а придумать короткие и точные поисковые запросы на русском языке для поиска НАСТОЯЩИХ рецептов на сайте povar.ru.")
            appendLine("Правила:")
            appendLine("- Каждый запрос — 2–4 слова (как человек ищет на кулинарном сайте), например: \"курица с овощами\", \"паста болоньезе\", \"суп с фрикадельками\", \"гречка с грибами\".")
            appendLine("- Не пиши лишних слов вроде \"рецепт\", \"как приготовить\", \"вкусный\".")
            appendLine("- Все запросы должны быть РАЗНЫМИ по основному продукту/способу приготовления.")
            appendLine("- Возвращай СТРОГО валидный JSON-массив строк без markdown и пояснений: [\"запрос 1\", \"запрос 2\"]")
            if (foodProfile.hasAnyData()) {
                appendLine()
                appendLine("Профиль вкусов (СТРОГО учитывать, исключи нелюбимые продукты и аллергены):")
                appendLine(foodProfile.toPromptText())
            }
        }

        val userPrompt = buildString {
            appendLine("Придумай ровно $count разных поисковых запросов для povar.ru.")
            if (customQuery.isNotBlank()) {
                appendLine("Главное пожелание / продукты в холодильнике: ${customQuery.trim()}")
            }
            appendLine("Категории: $categoriesText")
            appendLine("Время готовки: до $maxTimeMinutes мин")
            appendLine("Подача: ${mode.displayName}")
            if (forTwoDays) appendLine("Блюда должны хорошо храниться 2 дня (тушёное, запечённое, супы, паста, рагу).")
            if (excludeTitles.isNotEmpty()) {
                appendLine("НЕ предлагай похожие на уже показанные: ${excludeTitles.takeLast(20).joinToString(", ")}")
            }
            append("Верни ТОЛЬКО JSON-массив из $count строк.")
        }

        callModel(settings, systemPrompt, userPrompt, expectJson = false).mapCatching { text ->
            val arr = extractJsonArray(text)
                ?: throw IllegalStateException("ИИ не вернул JSON-список поисковых запросов.")
            val queries = arr.mapNotNull { elem ->
                runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.length >= 3 }
            }.distinct().take(count)
            if (queries.isEmpty()) throw IllegalStateException("Пустой список поисковых запросов от ИИ.")
            queries
        }
    }

    /**
     * Нейросеть планирует РАЗНООБРАЗНОЕ меню на 7 дней в виде коротких поисковых запросов
     * для сайта povar.ru (никаких выдуманных рецептов!).
     */
    suspend fun planWeeklySearchQueries(
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        weeklySettings: WeeklyMenuSettings,
        excludeTitles: List<String> = emptyList()
    ): Result<List<PlannedDayQueries>> = withContext(Dispatchers.IO) {
        if (!settings.isConfigured) {
            return@withContext Result.failure(IllegalStateException("ИИ не настроен"))
        }

        val themes = listOf(
            "домашняя европейская кухня",
            "сытные блюда с акцентом на запекание и крупы",
            "лёгкие блюда с курицей, рыбой и овощами",
            "итальянские, средиземноморские и домашние мотивы",
            "быстрые сковородные и тушёные блюда на каждый день",
            "разнообразные супы, паста, рагу и блюда из духовки"
        )
        val randomTheme = themes.random()
        val seed = (1000..9999).random()

        val systemPrompt = buildString {
            appendLine("Ты — планировщик меню приложения «Жрачка». Составь разнообразный план на 7 дней (Понедельник — Воскресенье) в виде КОРОТКИХ поисковых запросов для сайта povar.ru (2–4 слова, без слова \"рецепт\").")
            appendLine("Специальные значения:")
            appendLine("- \"PREVIOUS_DINNER\" для lunchQuery, если в обед берётся вчерашний ужин с собой.")
            appendLine("- \"SAME_AS_PREVIOUS\" для dinnerQuery, если ужин готовится на 2 дня и повторяет предыдущий день.")
            appendLine("Правила:")
            appendLine("- Отвечай ТОЛЬКО валидным JSON-массивом из 7 объектов без markdown и комментариев.")
            appendLine("- ВСЕ 7 дней (включая ПОНЕДЕЛЬНИК и ВОСКРЕСЕНЬЕ) должны быть свежими и разными по продуктам и способам готовки.")
            appendLine("- НЕ копируй шаблонные названия блюд; каждый раз придумывай новую комбинацию на всю неделю.")
            appendLine("- Формат (замени значения на реальные разные запросы):")
            appendLine("[{\"dayName\":\"Понедельник\",\"breakfastQuery\":\"<запрос завтрака>\",\"lunchQuery\":\"<запрос обеда>\",\"dinnerQuery\":\"<запрос ужина>\"}]")
            if (foodProfile.hasAnyData()) {
                appendLine()
                appendLine("Профиль вкусов (СТРОГО исключи нелюбимые продукты и аллергены):")
                appendLine(foodProfile.toPromptText())
            }
        }

        val userPrompt = buildString {
            appendLine("Вариант #$seed. Тематическое направление недели: $randomTheme.")
            appendLine("Составь НОВЫЙ план на 7 дней (Понедельник — Воскресенье) по правилам:")
            appendLine(weeklySettings.toPromptText())
            if (excludeTitles.isNotEmpty()) {
                appendLine("СТРОГО НЕ ПОВТОРЯЙ блюда из предыдущего меню (особенно в понедельник и воскресенье): ${excludeTitles.take(28).joinToString(", ")}")
            }
            append("Верни ТОЛЬКО JSON-массив из 7 объектов.")
        }

        callModel(settings, systemPrompt, userPrompt, expectJson = false).mapCatching { text ->
            val arr = extractJsonArray(text)
                ?: throw IllegalStateException("ИИ не вернул JSON-план меню.")
            val fallbackBreakfasts = listOf("блинчики с творогом", "омлет с помидорами", "сырники", "гречневая каша", "тосты с яйцом", "манная каша", "яичница с беконом").shuffled()
            val fallbackDinners = listOf("рыба запеченная", "бефстроганов", "тефтели в соусе", "паста карбонара", "рагу овощное", "куриные котлеты", "плов домашний").shuffled()
            val days = arr.mapIndexedNotNull { idx, elem ->
                if (!elem.isJsonObject) return@mapIndexedNotNull null
                val obj = elem.asJsonObject
                val dayName = obj.getStringOrNull("dayName") ?: return@mapIndexedNotNull null
                val bq = obj.getStringOrNull("breakfastQuery")?.takeIf { !it.startsWith("<") }
                    ?: fallbackBreakfasts[idx % fallbackBreakfasts.size]
                val lq = obj.getStringOrNull("lunchQuery")?.takeIf { !it.startsWith("<") }
                    ?: if (weeklySettings.lunchFromPreviousDinner && idx > 0) "PREVIOUS_DINNER" else "салат с курицей"
                val dq = obj.getStringOrNull("dinnerQuery")?.takeIf { !it.startsWith("<") }
                    ?: fallbackDinners[idx % fallbackDinners.size]
                PlannedDayQueries(
                    dayName = dayName,
                    breakfastQuery = bq,
                    lunchQuery = lq,
                    dinnerQuery = dq
                )
            }
            if (days.isEmpty()) throw IllegalStateException("Пустой план меню от ИИ.")
            days
        }
    }

    suspend fun generateAiRecipes(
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
    ): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        if (!settings.isConfigured) {
            return@withContext Result.failure(
                IllegalStateException("API-ключ нейросети не настроен. Откройте настройки (⚙) и подключите модель.")
            )
        }

        val stores = if (selectedStores.isEmpty()) listOf("Евроопт", "Соседи") else selectedStores
        val categoriesText = if (categories.isEmpty()) {
            "Любые (сделай разнообразный подбор)"
        } else {
            categories.joinToString(", ") { it.displayName }
        }
        val twoDaysText = if (forTwoDays) {
            "ДА (рассчитай количество продуктов и цены с запасом на 2 дня, поставь \"isForTwoDays\": true)"
        } else {
            "НЕТ (обычная порция на 1 прием пищи)"
        }
        val customQueryBlock = if (customQuery.isNotBlank()) {
            "- ПОЖЕЛАНИЕ ПОЛЬЗОВАТЕЛЯ (главный приоритет! Если перечислены имеющиеся продукты — старайся использовать именно их): ${customQuery.trim()}"
        } else {
            ""
        }
        val excludeBlock = if (excludeTitles.isNotEmpty()) {
            "- НЕ ПОВТОРЯЙ эти уже показанные блюда: ${excludeTitles.takeLast(20).joinToString(", ")}"
        } else {
            ""
        }

        val userPrompt = buildString {
            appendLine("Подбери ровно $count разнообразных рецептов на русском языке.")
            appendLine("Параметры пользователя:")
            if (customQueryBlock.isNotEmpty()) appendLine(customQueryBlock)
            appendLine("- Максимальное время приготовления: $maxTimeMinutes минут")
            appendLine("- Выбранные категории: $categoriesText")
            appendLine("- Режим подачи: ${mode.displayName} (${mode.name})")
            appendLine("- Готовить на 2 дня: $twoDaysText")
            appendLine("- ${household.toPromptText()}")
            appendLine("- Доступные магазины (используй ТОЛЬКО их): ${stores.joinToString(", ")}")
            if (excludeBlock.isNotEmpty()) appendLine(excludeBlock)
            appendLine()
            append("Верни строго JSON-массив из $count объектов по схеме из системных инструкций (без ```json и лишнего текста).")
        }

        val rawResult = callModel(
            settings = settings,
            systemPrompt = settings.buildEffectiveSystemPrompt(foodProfile),
            userPrompt = userPrompt,
            expectJson = false
        )

        rawResult.mapCatching { text ->
            val defaultStore = stores.first()
            val array = extractJsonArray(text)
            if (array != null && array.size() > 0) {
                val parsed = array.mapNotNull { elem ->
                    if (!elem.isJsonObject) return@mapNotNull null
                    parseRecipeObject(
                        json = elem.asJsonObject,
                        fallbackCategory = categories.firstOrNull() ?: RecipeCategory.MEAT,
                        fallbackTime = maxTimeMinutes,
                        defaultStore = defaultStore,
                        allowedStores = stores,
                        mode = mode,
                        servings = household.totalPeople,
                        forTwoDays = forTwoDays
                    )
                }
                if (parsed.isNotEmpty()) return@mapCatching parsed
            }

            // Fallback если модель вернула один объект вместо массива
            val single = extractJsonObject(text)
                ?: throw IllegalStateException("Нейросеть вернула ответ не в формате JSON.")
            listOf(
                parseRecipeObject(
                    json = single,
                    fallbackCategory = categories.firstOrNull() ?: RecipeCategory.MEAT,
                    fallbackTime = maxTimeMinutes,
                    defaultStore = defaultStore,
                    allowedStores = stores,
                    mode = mode,
                    servings = household.totalPeople,
                    forTwoDays = forTwoDays
                )
            )
        }
    }

    suspend fun generateAiWeeklyMenu(
        settings: AiSettings,
        foodProfile: UserFoodProfile,
        household: HouseholdProfile,
        weeklySettings: WeeklyMenuSettings,
        selectedStores: List<String>
    ): Result<List<WeeklyDayPlan>> = withContext(Dispatchers.IO) {
        if (!settings.isConfigured) {
            return@withContext Result.failure(
                IllegalStateException("API-ключ нейросети не настроен. Откройте настройки (⚙) и подключите модель.")
            )
        }

        val stores = if (selectedStores.isEmpty()) listOf("Евроопт", "Соседи") else selectedStores
        val defaultStore = stores.first()

        val userPrompt = """
            Сформируй ПОЛНОЕ меню на 7 дней недели (Понедельник — Воскресенье).
            ОБЯЗАТЕЛЬНО заполни для КАЖДОГО дня ВСЕ 3 приема пищи: "breakfast", "lunch" и "dinner".

            Состав семьи и порции:
            ${household.toPromptText()}

            Правила недельного меню:
            ${weeklySettings.toPromptText()}

            Доступные магазины (используй ТОЛЬКО их в storeName): ${stores.joinToString(", ")}.

            Верни строго JSON-массив из 7 объектов по схеме из системных инструкций (без ```json и пояснений).
        """.trimIndent()

        val rawResult = callModel(
            settings = settings,
            systemPrompt = settings.buildEffectiveSystemPrompt(foodProfile),
            userPrompt = userPrompt,
            expectJson = false
        )

        rawResult.mapCatching { text ->
            val jsonArray = extractJsonArray(text)
                ?: throw IllegalStateException("Нейросеть не вернула JSON-массив меню.")

            val days = mutableListOf<WeeklyDayPlan>()
            for (element in jsonArray) {
                if (!element.isJsonObject) continue
                val obj = element.asJsonObject
                val dayName = obj.getStringOrNull("dayName") ?: "День ${days.size + 1}"

                val breakfast = obj.getObjOrNull("breakfast")?.let {
                    parseRecipeObject(
                        json = it,
                        fallbackCategory = RecipeCategory.FAST,
                        fallbackTime = 10,
                        defaultStore = defaultStore,
                        allowedStores = stores,
                        mode = CombinationMode.SINGLE_DISH,
                        servings = household.totalPeople,
                        forTwoDays = false
                    )
                }

                val lunch = obj.getObjOrNull("lunch")?.let {
                    parseRecipeObject(
                        json = it,
                        fallbackCategory = RecipeCategory.FAST,
                        fallbackTime = if (weeklySettings.workLunchNoCooking) 0 else 25,
                        defaultStore = defaultStore,
                        allowedStores = stores,
                        mode = CombinationMode.SINGLE_DISH,
                        servings = household.totalPeople,
                        forTwoDays = false
                    )
                }

                val dinner = obj.getObjOrNull("dinner")?.let {
                    parseRecipeObject(
                        json = it,
                        fallbackCategory = RecipeCategory.MEAT,
                        fallbackTime = 35,
                        defaultStore = defaultStore,
                        allowedStores = stores,
                        mode = CombinationMode.ANY,
                        servings = household.totalPeople,
                        forTwoDays = weeklySettings.cookForTwoDays
                    )
                } ?: obj.getStringOrNull("dinnerTitle")?.let { legacyTitle ->
                    val price = obj.getDoubleOrNull("priceByn") ?: 7.0
                    val parsedIngredients = parseIngredientsFromJson(obj, defaultStore, stores)
                    Recipe(
                        title = legacyTitle,
                        description = obj.getStringOrNull("description") ?: "Ужин от нейросети",
                        cookingTimeMinutes = obj.getIntOrNull("cookingTimeMinutes") ?: 30,
                        category = RecipeCategory.MEAT,
                        calories = obj.getIntOrNull("calories") ?: 480,
                        servings = household.totalPeople,
                        ingredients = parsedIngredients.ifEmpty {
                            listOf(
                                IngredientItem(
                                    name = "Набор для: $legacyTitle",
                                    amount = "1 набор",
                                    estimatedPriceByn = price,
                                    storeName = defaultStore
                                )
                            )
                        },
                        steps = parseStepsFromJson(obj)
                    )
                }

                days.add(
                    WeeklyDayPlan(
                        dayName = dayName,
                        breakfast = breakfast,
                        lunch = lunch,
                        dinner = dinner
                    )
                )
            }

            if (days.isEmpty()) {
                throw IllegalStateException("Список дней в ответе нейросети пуст.")
            }
            days
        }
    }

    private fun parseRecipeObject(
        json: JsonObject,
        fallbackCategory: RecipeCategory,
        fallbackTime: Int,
        defaultStore: String,
        allowedStores: List<String>,
        mode: CombinationMode,
        servings: Int,
        forTwoDays: Boolean
    ): Recipe {
        val rawCategory = json.getStringOrNull("category")
        val category = rawCategory?.let { name ->
            runCatching { RecipeCategory.valueOf(name.uppercase()) }.getOrNull()
        } ?: fallbackCategory
        val isCombined = json.get("isCombinedDish")?.let {
            if (it.isJsonNull) null else runCatching { it.asBoolean }.getOrNull()
        } ?: (mode != CombinationMode.HOT_PLUS_SIDE)

        val rawPrice = json.getDoubleOrNull("priceByn")
        val ingredients = parseIngredientsFromJson(json, defaultStore, allowedStores).ifEmpty {
            if (rawPrice != null) {
                listOf(
                    IngredientItem(
                        name = "Набор продуктов: ${json.getStringOrNull("title") ?: "блюдо"}",
                        amount = "$servings порц.",
                        estimatedPriceByn = rawPrice,
                        storeName = defaultStore
                    )
                )
            } else {
                emptyList()
            }
        }

        return Recipe(
            title = json.getStringOrNull("title") ?: "Блюдо от ИИ",
            description = json.getStringOrNull("description") ?: "Рецепт сгенерирован нейросетью.",
            cookingTimeMinutes = (json.getIntOrNull("cookingTimeMinutes") ?: fallbackTime).coerceAtLeast(0),
            category = category,
            calories = (json.getIntOrNull("calories") ?: 450).coerceAtLeast(0),
            sourceUrl = json.getStringOrNull("sourceUrl") ?: "https://www.russianfood.com/",
            isCombinedDish = isCombined,
            hotComponentTitle = json.getStringOrNull("hotComponentTitle"),
            sideComponentTitle = json.getStringOrNull("sideComponentTitle"),
            ingredients = ingredients,
            steps = parseStepsFromJson(json),
            servings = (json.getIntOrNull("servings") ?: servings).coerceAtLeast(1),
            isForTwoDays = json.get("isForTwoDays")?.let {
                if (it.isJsonNull) null else runCatching { it.asBoolean }.getOrNull()
            } ?: forTwoDays,
            isFromAi = true,
            createdAtMillis = System.currentTimeMillis()
        )
    }

    private fun callModel(
        settings: AiSettings,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean
    ): Result<String> {
        return try {
            when (settings.provider) {
                AiProvider.OPENAI_COMPATIBLE -> callOpenAiCompatible(settings, systemPrompt, userPrompt, expectJson)
                AiProvider.GEMINI -> callGemini(settings, systemPrompt, userPrompt, expectJson)
                AiProvider.ANTHROPIC -> callAnthropic(settings, systemPrompt, userPrompt)
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Ошибка сетевого запроса к ИИ", e))
        }
    }

    private fun callOpenAiCompatible(
        settings: AiSettings,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean
    ): Result<String> {
        val trimmedBase = settings.baseUrl.trim().trimEnd('/')
        val endpoint = when {
            trimmedBase.endsWith("/chat/completions") -> trimmedBase
            trimmedBase.endsWith("/v1") -> "$trimmedBase/chat/completions"
            else -> "$trimmedBase/chat/completions"
        }

        val body = JsonObject().apply {
            addProperty("model", settings.model.trim())
            addProperty("temperature", settings.temperature.toDouble())
            val messages = JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", systemPrompt)
                })
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", userPrompt)
                })
            }
            add("messages", messages)
            if (expectJson && trimmedBase.contains("api.openai.com")) {
                add("response_format", JsonObject().apply {
                    addProperty("type", "json_object")
                })
            }
        }

        val headers = buildMap {
            put("Content-Type", "application/json; charset=UTF-8")
            if (settings.apiKey.isNotBlank()) {
                put("Authorization", "Bearer ${settings.apiKey.trim()}")
            }
            if (trimmedBase.contains("openrouter.ai")) {
                put("X-Title", "Zhrachka Android App")
            }
        }

        val responseResult = postJson(endpoint, headers, gson.toJson(body))
        return responseResult.mapCatching { responseText ->
            val root = JsonParser.parseString(responseText).asJsonObject
            val choices = root.getAsJsonArray("choices")
                ?: throw IllegalStateException("В ответе отсутствует поле choices.")
            if (choices.size() == 0) {
                throw IllegalStateException("Модель вернула пустой список вариантов.")
            }
            val message = choices[0].asJsonObject.getObjOrNull("message")
                ?: throw IllegalStateException("В ответе отсутствует message.")
            val contentText = message.getStringOrNull("content")
            if (contentText != null) {
                contentText
            } else {
                // Некоторые reasoning-модели (например, через OpenRouter) кладут ответ в reasoning / reasoning_content
                message.getStringOrNull("reasoning")
                    ?: message.getStringOrNull("reasoning_content")
                    ?: throw IllegalStateException("Модель вернула пустой ответ (content = null). Попробуйте модель покрупнее.")
            }
        }
    }

    private fun callGemini(
        settings: AiSettings,
        systemPrompt: String,
        userPrompt: String,
        expectJson: Boolean
    ): Result<String> {
        val base = settings.baseUrl.trim().trimEnd('/')
            .ifBlank { "https://generativelanguage.googleapis.com/v1beta" }
        val modelName = settings.model.trim().removePrefix("models/")
        val encodedKey = URLEncoder.encode(settings.apiKey.trim(), "UTF-8")
        val endpoint = "$base/models/$modelName:generateContent?key=$encodedKey"

        val body = JsonObject().apply {
            add("system_instruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", systemPrompt) })
                })
            })
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", userPrompt) })
                    })
                })
            })
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", settings.temperature.toDouble())
                if (expectJson) {
                    addProperty("responseMimeType", "application/json")
                }
            })
        }

        val headers = mapOf("Content-Type" to "application/json; charset=UTF-8")
        val responseResult = postJson(endpoint, headers, gson.toJson(body))
        return responseResult.mapCatching { responseText ->
            val root = JsonParser.parseString(responseText).asJsonObject
            val candidates = root.getAsJsonArray("candidates")
                ?: throw IllegalStateException("В ответе Gemini отсутствует поле candidates.")
            if (candidates.size() == 0) {
                throw IllegalStateException("Gemini вернул пустой ответ.")
            }
            val content = candidates[0].asJsonObject.getObjOrNull("content")
                ?: throw IllegalStateException("В ответе Gemini отсутствует content.")
            val parts = content.getArrOrNull("parts")
                ?: throw IllegalStateException("В ответе Gemini отсутствует parts.")
            if (parts.size() == 0) {
                throw IllegalStateException("Gemini вернул пустой список parts.")
            }
            parts[0].asJsonObject.getStringOrNull("text")
                ?: throw IllegalStateException("Пустой текст ответа Gemini.")
        }
    }

    private fun callAnthropic(
        settings: AiSettings,
        systemPrompt: String,
        userPrompt: String
    ): Result<String> {
        val trimmedBase = settings.baseUrl.trim().trimEnd('/')
            .ifBlank { "https://api.anthropic.com/v1" }
        val endpoint = if (trimmedBase.endsWith("/messages")) trimmedBase else "$trimmedBase/messages"

        val body = JsonObject().apply {
            addProperty("model", settings.model.trim())
            addProperty("max_tokens", 4096)
            addProperty("temperature", settings.temperature.toDouble())
            addProperty("system", systemPrompt)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", userPrompt)
                })
            })
        }

        val headers = mapOf(
            "Content-Type" to "application/json; charset=UTF-8",
            "x-api-key" to settings.apiKey.trim(),
            "anthropic-version" to "2023-06-01"
        )

        val responseResult = postJson(endpoint, headers, gson.toJson(body))
        return responseResult.mapCatching { responseText ->
            val root = JsonParser.parseString(responseText).asJsonObject
            val content = root.getArrOrNull("content")
                ?: throw IllegalStateException("В ответе Claude отсутствует поле content.")
            if (content.size() == 0) {
                throw IllegalStateException("Claude вернул пустой ответ.")
            }
            content[0].asJsonObject.getStringOrNull("text")
                ?: throw IllegalStateException("Пустой текст ответа Claude.")
        }
    }

    private fun postJson(
        endpoint: String,
        headers: Map<String, String>,
        jsonBody: String
    ): Result<String> {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 25_000
                readTimeout = 90_000
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(jsonBody)
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (code in 200..299) {
                Result.success(responseText)
            } else {
                val conciseErr = extractApiErrorMessage(responseText, code)
                Result.failure(IllegalStateException(conciseErr))
            }
        } catch (e: SocketTimeoutException) {
            Result.failure(
                IllegalStateException("Превышено время ожидания ответа от ИИ (90 сек). Попробуйте более быструю модель или проверьте интернет/VPN.")
            )
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка соединения: ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractApiErrorMessage(errorBody: String, httpCode: Int): String {
        val parsedMsg = runCatching {
            val root = JsonParser.parseString(errorBody).asJsonObject
            root.getAsJsonObject("error")?.get("message")?.asString
                ?: root.get("message")?.asString
        }.getOrNull()

        val hint = when (httpCode) {
            401, 403 -> "Проверьте API-ключ и права доступа."
            404 -> "Проверьте Base URL и название модели."
            429 -> "Превышен лимит запросов или квота."
            else -> ""
        }

        val detail = parsedMsg?.take(400)?.ifBlank { null } ?: "код ответа $httpCode"
        return listOf("Ошибка API ($httpCode): $detail", hint)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    private fun stripCodeFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.substringAfter('\n', text)
            if (text.endsWith("```")) {
                text = text.removeSuffix("```")
            }
        }
        return text.trim()
    }

    private fun extractJsonObject(raw: String): JsonObject? {
        val cleaned = stripCodeFences(raw)
        runCatching {
            val elem = JsonParser.parseString(cleaned)
            if (elem.isJsonObject) return elem.asJsonObject
        }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start != -1 && end > start) {
            return runCatching {
                JsonParser.parseString(cleaned.substring(start, end + 1)).asJsonObject
            }.getOrNull()
        }
        return null
    }

    private fun extractJsonArray(raw: String): JsonArray? {
        val cleaned = stripCodeFences(raw)
        runCatching {
            val elem = JsonParser.parseString(cleaned)
            if (elem.isJsonArray) return elem.asJsonArray
            if (elem.isJsonObject) {
                val obj = elem.asJsonObject
                val firstArray = obj.entrySet().firstOrNull { it.value.isJsonArray }?.value?.asJsonArray
                if (firstArray != null) return firstArray
            }
        }
        val start = cleaned.indexOf('[')
        val end = cleaned.lastIndexOf(']')
        if (start != -1 && end > start) {
            return runCatching {
                JsonParser.parseString(cleaned.substring(start, end + 1)).asJsonArray
            }.getOrNull()
        }
        return null
    }

    private fun parseIngredientsFromJson(
        json: JsonObject,
        defaultStore: String,
        allowedStores: List<String>
    ): List<IngredientItem> {
        val arr = json.getAsJsonArray("ingredients") ?: return emptyList()
        return arr.mapNotNull { elem ->
            if (!elem.isJsonObject) return@mapNotNull null
            val obj = elem.asJsonObject
            val rawStore = obj.getStringOrNull("storeName") ?: defaultStore
            val matchedStore = allowedStores.find { it.equals(rawStore, ignoreCase = true) } ?: defaultStore
            IngredientItem(
                name = obj.getStringOrNull("name") ?: "Продукт",
                amount = obj.getStringOrNull("amount") ?: "1 шт",
                estimatedPriceByn = obj.getDoubleOrNull("estimatedPriceByn") ?: 2.50,
                storeName = matchedStore
            )
        }
    }

    private fun parseStepsFromJson(json: JsonObject): List<String> {
        val arr = json.getAsJsonArray("steps") ?: return emptyList()
        return arr.mapNotNull { elem ->
            runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
    }

    private fun JsonObject.getObjOrNull(key: String): JsonObject? {
        val elem = get(key) ?: return null
        return if (elem.isJsonObject) elem.asJsonObject else null
    }

    private fun JsonObject.getArrOrNull(key: String): JsonArray? {
        val elem = get(key) ?: return null
        return if (elem.isJsonArray) elem.asJsonArray else null
    }

    private fun JsonObject.getStringOrNull(key: String): String? {
        val elem = get(key) ?: return null
        if (elem.isJsonNull || !elem.isJsonPrimitive) return null
        return runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.getIntOrNull(key: String): Int? {
        val elem = get(key) ?: return null
        if (elem.isJsonNull) return null
        return runCatching { elem.asInt }.getOrNull()
    }

    private fun JsonObject.getDoubleOrNull(key: String): Double? {
        val elem = get(key) ?: return null
        if (elem.isJsonNull) return null
        return runCatching { elem.asDouble }.getOrNull()
    }
}
