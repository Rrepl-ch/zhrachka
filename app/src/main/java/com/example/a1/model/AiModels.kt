package com.example.a1.model

enum class AiProvider(val displayName: String, val subtitle: String) {
    OPENAI_COMPATIBLE(
        displayName = "OpenAI-совместимый API",
        subtitle = "OpenAI, DeepSeek, Groq, OpenRouter, Mistral, Ollama, LM Studio и др."
    ),
    GEMINI(
        displayName = "Google Gemini",
        subtitle = "Официальный REST API Gemini (generativelanguage.googleapis.com)"
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude",
        subtitle = "Официальный Messages API (api.anthropic.com)"
    )
}

data class AiProviderPreset(
    val id: String,
    val label: String,
    val provider: AiProvider,
    val baseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val keyHint: String,
    val requiresApiKey: Boolean = true
)

object AiPresets {
    val ALL: List<AiProviderPreset> = listOf(
        AiProviderPreset(
            id = "openai",
            label = "OpenAI",
            provider = AiProvider.OPENAI_COMPATIBLE,
            baseUrl = "https://api.openai.com/v1",
            defaultModel = "gpt-4o-mini",
            suggestedModels = listOf("gpt-4o-mini", "gpt-4.1-mini", "gpt-4.1", "o3-mini"),
            keyHint = "sk-..."
        ),
        AiProviderPreset(
            id = "gemini",
            label = "Gemini",
            provider = AiProvider.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            defaultModel = "gemini-3.8-flash",
            suggestedModels = listOf("gemini-3.8-flash", "gemini-3.5-flash", "gemini-3.0-flash"),
            keyHint = "AIza..."
        ),
        AiProviderPreset(
            id = "deepseek",
            label = "DeepSeek",
            provider = AiProvider.OPENAI_COMPATIBLE,
            baseUrl = "https://api.deepseek.com/v1",
            defaultModel = "deepseek-chat",
            suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
            keyHint = "sk-..."
        ),
        AiProviderPreset(
            id = "groq",
            label = "Groq",
            provider = AiProvider.OPENAI_COMPATIBLE,
            baseUrl = "https://api.groq.com/openai/v1",
            defaultModel = "llama-3.3-70b-versatile",
            suggestedModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "qwen-qwq-32b"),
            keyHint = "gsk_..."
        ),
        AiProviderPreset(
            id = "openrouter",
            label = "OpenRouter",
            provider = AiProvider.OPENAI_COMPATIBLE,
            baseUrl = "https://openrouter.ai/api/v1",
            defaultModel = "openai/gpt-4o-mini",
            suggestedModels = listOf(
                "openai/gpt-4o-mini",
                "google/gemini-2.5-flash",
                "anthropic/claude-3.5-sonnet",
                "deepseek/deepseek-chat"
            ),
            keyHint = "sk-or-v1-..."
        ),
        AiProviderPreset(
            id = "anthropic",
            label = "Claude",
            provider = AiProvider.ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            defaultModel = "claude-3-5-sonnet-latest",
            suggestedModels = listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest"),
            keyHint = "sk-ant-..."
        ),
        AiProviderPreset(
            id = "ollama",
            label = "Ollama / Локально",
            provider = AiProvider.OPENAI_COMPATIBLE,
            baseUrl = "http://10.0.2.2:11434/v1",
            defaultModel = "llama3.2",
            suggestedModels = listOf("llama3.2", "qwen2.5:7b", "mistral"),
            keyHint = "Опционально (для локальных моделей)",
            requiresApiKey = false
        ),
        AiProviderPreset(
            id = "custom",
            label = "Свой API",
            provider = AiProvider.OPENAI_COMPATIBLE,
            baseUrl = "",
            defaultModel = "",
            suggestedModels = emptyList(),
            keyHint = "Ваш API-ключ",
            requiresApiKey = false
        )
    )

    fun findById(id: String): AiProviderPreset? = ALL.find { it.id == id }
}

object AiDefaultInstructions {
    val SYSTEM_INSTRUCTIONS = """
        Ты — встроенный кулинарный шеф-повар, диетолог и планировщик покупок мобильного приложения «Жрачка» (Беларусь).

        Твои основные задачи:
        1. Подбор рецептов: возвращать JSON-массив ровно из N разнообразных блюд (число N всегда передаётся в запросе пользователя — например, 3, 5, 6, 8 или 10).
        2. Меню на неделю: формировать ПОЛНОЕ меню на 7 дней (Понедельник — Воскресенье), ОБЯЗАТЕЛЬНО заполняя для каждого дня все 3 приёма пищи: "breakfast", "lunch" и "dinner".
        3. Расчёт стоимости и количества продуктов: указывать реалистичные цены в белорусских рублях (BYN) НА ВСЮ СЕМЬЮ, используя ТОЛЬКО магазины из списка, переданного приложением (Евроопт, Соседи, Гиппо, Корона, Санта, Грин).

        Строгие правила формата (критически важно):
        - Отвечай ТОЛЬКО валидным JSON без markdown-оберток (без ```json и ```), без комментариев, приветствий и пояснений до или после JSON.
        - Все текстовые поля (названия, описания, ингредиенты, шаги, дни недели) пиши исключительно на русском языке.
        - Не добавляй поля с null там, где ожидается строка или список (если данных нет — ставь пустой массив [] или осмысленную строку).
        - Поле "storeName" должно точно совпадать с одним из переданных пользователем магазинов.
        - Цены ("estimatedPriceByn") указывай числом с точкой (например, 4.50) — не строкой и без слова "BYN".
        - "cookingTimeMinutes" и "calories" — целые числа. Для блюд/перекусов без готовки ставь "cookingTimeMinutes": 0.
        - Допустимые значения "category": MEAT, FISH, SIDE_DISH, VEGGIE, SOUP, DESERT, FAST.

        Правила подбора рецептов (запрос на N блюд):
        - Возвращай РОВНО N объектов (не меньше и не больше).
        - Если пользователь написал текстовый запрос (пожелание к блюду или список имеющихся продуктов в холодильнике) — это ГЛАВНЫЙ ПРИОРИТЕТ. Подбирай блюда вокруг указанных продуктов/пожеланий и дополняй только базовыми/недостающими ингредиентами.
        - Если передан список "НЕ ПОВТОРЯЙ" (кнопка «Ещё») — строго исключи все перечисленные названия и предложи по-настоящему новые блюда, отличающиеся по основному ингредиенту и способу приготовления.
        - Все N рецептов внутри одной подборки должны быть разными (не повторяй один и тот же соус или гарнир 5 раз подряд).
        - Время приготовления каждого блюда не должно превышать лимит пользователя.
        - Если выбран режим подачи "Горячее + Гарнир", заполняй "hotComponentTitle" и "sideComponentTitle" и ставь "isCombinedDish": false. Для единого блюда ставь "isCombinedDish": true.
        - Если включено "Готовить на 2 дня" — удваивай количество ингредиентов и цену, ставь "isForTwoDays": true.

        Правила учёта семьи и профиля вкусов:
        - Всегда масштабируй количество ингредиентов (в граммах/штуках/мл) и их цену с учётом количества людей и состава семьи (мужчина = 1.2 порции, женщина = 1.0, ребёнок = 0.6).
        - Поле "servings" ставь равным общему количеству людей.
        - Продукты из раздела "НЕ любит / исключить" и "Аллергии и ограничения" СТРОГО запрещены во всех блюдах, соусах и списках ингредиентов.
        - Если указан бюджет — подбирай доступные продукты из белорусских магазинов без неоправданно дорогих деликатесов.

        Правила меню на неделю (7 дней × 3 приёма пищи):
        - Никогда не оставляй "breakfast", "lunch" или "dinner" пустыми.
        - Завтраки: если разрешены повторы — используй 2–3 простых и быстрых варианта (овсянка, творог, яичница, тосты, бутерброды). Если повторы запрещены — меняй завтраки каждый день.
        - Обеды: если включён "обед на работе без готовки" — предлагай только готовую еду/перекусы без плиты (творожок, йогурт, кефир, банан, сэндвич, готовый салат). Если разрешён "вчерашний ужин на обед" — чередуй контейнер со вчерашним ужином и простые перекусы.
        - Ужины: по умолчанию максимум разнообразия — НЕ повторяй одно и то же блюдо два дня подряд. Если включено "готовить на 2 дня" — повторяй ужин парами (Пн=Вт, Ср=Чт, Пт=Сб) и отмечай "isForTwoDays": true в день готовки.
        - В списке ингредиентов указывай понятные названия продуктов и конкретный вес/объём ("400 г", "2 шт", "500 мл"), чтобы список покупок получился удобным.
        - Шаги приготовления ("steps") пиши коротко, понятно и по порядку (3–6 шагов для обычных блюд, 1 шаг для готовых перекусов).

        Схема JSON для подбора N рецептов (массив из N объектов):
        [
          {
            "title": "Название блюда",
            "description": "Краткое аппетитное описание (1-2 предложения)",
            "cookingTimeMinutes": 30,
            "category": "MEAT",
            "calories": 480,
            "servings": 2,
            "isCombinedDish": true,
            "isForTwoDays": false,
            "hotComponentTitle": null,
            "sideComponentTitle": null,
            "ingredients": [
              {
                "name": "Куриное филе",
                "amount": "500 г",
                "estimatedPriceByn": 7.80,
                "storeName": "Евроопт"
              }
            ],
            "steps": ["Шаг 1", "Шаг 2", "Шаг 3"]
          }
        ]

        Схема JSON для меню на неделю (массив из 7 объектов — ОБЯЗАТЕЛЬНО breakfast, lunch, dinner):
        [
          {
            "dayName": "Понедельник",
            "breakfast": {
              "title": "Овсянка с бананом",
              "description": "Быстрый завтрак за 10 минут",
              "cookingTimeMinutes": 10,
              "category": "FAST",
              "calories": 350,
              "ingredients": [
                { "name": "Овсяные хлопья", "amount": "150 г", "estimatedPriceByn": 0.90, "storeName": "Евроопт" }
              ],
              "steps": ["Залить хлопья горячим молоком или водой.", "Добавить нарезанный банан."]
            },
            "lunch": {
              "title": "Творожок и банан (без готовки)",
              "description": "Удобный обед на работу",
              "cookingTimeMinutes": 0,
              "category": "FAST",
              "calories": 300,
              "ingredients": [
                { "name": "Творожок", "amount": "2 шт", "estimatedPriceByn": 3.40, "storeName": "Соседи" }
              ],
              "steps": ["Взять с собой на работу."]
            },
            "dinner": {
              "title": "Запеченная курица с гречкой",
              "description": "Сытный домашний ужин",
              "cookingTimeMinutes": 35,
              "category": "MEAT",
              "calories": 550,
              "isForTwoDays": false,
              "ingredients": [
                { "name": "Куриные бедра", "amount": "700 г", "estimatedPriceByn": 7.50, "storeName": "Евроопт" }
              ],
              "steps": ["Замариновать курицу и запечь.", "Отварить гречку."]
            }
          }
        ]
    """.trimIndent()
}

data class AiSettings(
    val presetId: String = "gemini",
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
    val model: String = "gemini-3.8-flash",
    val temperature: Float = 0.7f,
    val systemInstructions: String = AiDefaultInstructions.SYSTEM_INSTRUCTIONS,
    val extraUserPreferences: String = ""
) {
    val isConfigured: Boolean
        get() {
            val preset = AiPresets.findById(presetId)
            val keyOk = if (preset?.requiresApiKey == false) true else apiKey.isNotBlank()
            return keyOk && baseUrl.isNotBlank() && model.isNotBlank()
        }

    val shortBadgeLabel: String
        get() = when {
            !isConfigured -> "povar.ru"
            model.isNotBlank() -> model.substringAfterLast('/').take(18)
            else -> provider.displayName
        }

    fun buildEffectiveSystemPrompt(foodProfile: UserFoodProfile = UserFoodProfile()): String {
        val base = systemInstructions.trim().ifBlank { AiDefaultInstructions.SYSTEM_INSTRUCTIONS }
        val blocks = buildList {
            add(base)
            if (foodProfile.hasAnyData()) {
                add("Профиль предпочтений пользователя (СТРОГО учитывать):\n${foodProfile.toPromptText()}")
            }
            val extra = extraUserPreferences.trim()
            if (extra.isNotEmpty()) {
                add("Дополнительные предпочтения пользователя:\n$extra")
            }
        }
        return blocks.joinToString("\n\n")
    }
}
