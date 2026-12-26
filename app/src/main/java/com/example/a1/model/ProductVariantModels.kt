package com.example.a1.model

data class ProductVariant(
    val id: String,
    val brand: String,
    val title: String,
    val unit: String = "",
    val priceByn: Double,
    val storeName: String = "Евроопт",
    val isFlavorGroup: Boolean = false,
    val availableFlavors: List<String> = emptyList()
) {
    val displayTitle: String
        get() = buildString {
            append(brand)
            if (title.isNotBlank() && !title.equals(brand, ignoreCase = true)) {
                append(" • ")
                append(title)
            }
            if (unit.isNotBlank()) {
                append(" ($unit)")
            }
        }
}

data class SavedProductPreference(
    val normalizedKey: String,
    val variant: ProductVariant,
    val flavorNote: String = ""
)

data class PriceApiSettings(
    val enabled: Boolean = true,
    val baseUrl: String = DEFAULT_SERVER_URL,
    val apiKey: String = ""
) {
    val isReady: Boolean
        get() = enabled && baseUrl.isNotBlank() &&
            (baseUrl.startsWith("http://") || baseUrl.startsWith("https://"))

    companion object {
        const val DEFAULT_SERVER_URL = "https://zhrachka-price-api.vercel.app"
    }
}

object ProductVariantCatalog {

    private val flavorKeywords = listOf(
        "творожок", "творожк", "йогурт", "сырок", "сырков", "сок ", "батончик", "каш", "пудинг", "десерт"
    )

    fun normalizeKey(ingredientName: String): String {
        return ingredientName.trim().lowercase()
            .replace(Regex("""\s*\d+[.,]?\d*\s*%"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun isMultiFlavorProduct(name: String): Boolean {
        val lower = name.lowercase()
        return flavorKeywords.any { lower.contains(it) }
    }

    fun getDefaultVariants(ingredientName: String, fallbackPrice: Double, fallbackStore: String): List<ProductVariant> {
        val lower = ingredientName.lowercase()
        return when {
            lower.contains("молок") -> listOf(
                ProductVariant("m_sav_32", "Савушкин", "Молоко 3.2%", "1 л", 2.45, "Евроопт"),
                ProductVariant("m_bk_32", "Бабушкина крынка", "Молоко 3.2%", "930 мл", 2.29, "Соседи"),
                ProductVariant("m_mm_32", "Молочный мир", "Молоко 3.2%", "1 л", 2.35, "Гиппо"),
                ProductVariant("m_bl_25", "Брест-Литовск", "Молоко 2.5%", "900 мл", 2.59, "Корона"),
                ProductVariant("m_sv_15", "Славянские традиции", "Молоко 1.5%", "1 л", 1.99, "Санта")
            )

            lower.contains("творожок") || lower.contains("творожк") -> listOf(
                ProductVariant(
                    id = "tv_sav_grp",
                    brand = "Савушкин",
                    title = "Творожок (линейка, любой вкус)",
                    unit = "120 г",
                    priceByn = 1.69,
                    storeName = "Евроопт",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Ваниль", "Клубника", "Персик", "Черника", "Вишня", "Кокос-миндаль")
                ),
                ProductVariant(
                    id = "tv_dan_grp",
                    brand = "Даниссимо / Danone",
                    title = "Творожок (линейка, любой вкус)",
                    unit = "130 г",
                    priceByn = 2.45,
                    storeName = "Корона",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Карамель", "Шоколадная крошка", "Клубника", "Ваниль")
                ),
                ProductVariant(
                    id = "tv_bl_grp",
                    brand = "Минская марка",
                    title = "Творожок мягкий (любой вкус)",
                    unit = "100 г",
                    priceByn = 1.49,
                    storeName = "Соседи",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Натуральный", "Ваниль", "Персик", "Клубника")
                )
            )

            lower.contains("йогурт") -> listOf(
                ProductVariant(
                    id = "y_sav_grp",
                    brand = "Савушкин / Teos",
                    title = "Йогурт (линейка, любой вкус)",
                    unit = "140 г",
                    priceByn = 1.95,
                    storeName = "Евроопт",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Греческий", "Клубника", "Черника", "Персик-маракуйя", "Без сахара")
                ),
                ProductVariant(
                    id = "y_act_grp",
                    brand = "Активиа / Danone",
                    title = "Йогурт питьевой (любой вкус)",
                    unit = "270 г",
                    priceByn = 2.65,
                    storeName = "Гиппо",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Натуральный", "Клубника", "Чернослив", "Злаки")
                )
            )

            lower.contains("творог") -> listOf(
                ProductVariant("c_sav_5", "Савушкин", "Творог 5%", "350 г", 3.85, "Евроопт"),
                ProductVariant("c_bl_5", "Брест-Литовск", "Творог рассыпчатый 5%", "300 г", 3.69, "Корона"),
                ProductVariant("c_bk_5", "Бабушкина крынка", "Творог 5%", "350 г", 3.49, "Соседи"),
                ProductVariant("c_mm_9", "Минская марка", "Творог 9%", "200 г", 2.45, "Гиппо")
            )

            lower.contains("сметан") -> listOf(
                ProductVariant("sm_sav_15", "Савушкин", "Сметана 15%", "350 г", 3.15, "Евроопт"),
                ProductVariant("sm_bk_20", "Бабушкина крынка", "Сметана 20%", "350 г", 3.25, "Соседи"),
                ProductVariant("sm_bl_20", "Брест-Литовск", "Сметана 20%", "350 г", 3.49, "Корона"),
                ProductVariant("sm_mm_15", "Минская марка", "Сметана 15%", "380 г", 2.99, "Санта")
            )

            lower.contains("сыр") && !lower.contains("сырок") -> listOf(
                ProductVariant("ch_bl_cls", "Брест-Литовск", "Классический 45%", "200 г", 5.99, "Евроопт"),
                ProductVariant("ch_bl_sl", "Брест-Литовск", "Сливочный 50%", "200 г", 6.29, "Корона"),
                ProductVariant("ch_sav_g", "Савушкин", "Гауда 45%", "200 г", 5.49, "Гиппо"),
                ProductVariant("ch_mm_r", "Молочный мир", "Российский 50%", "200 г", 4.95, "Соседи")
            )

            lower.contains("сырок") -> listOf(
                ProductVariant(
                    id = "sr_sav_grp",
                    brand = "Савушкин",
                    title = "Сырок глазированный (любой вкус)",
                    unit = "45 г",
                    priceByn = 1.09,
                    storeName = "Евроопт",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Ваниль", "Сгущенка", "Какао", "Кокос", "Клубника")
                ),
                ProductVariant(
                    id = "sr_mm_grp",
                    brand = "Беллакт / Молочный мир",
                    title = "Сырок глазированный (любой вкус)",
                    unit = "40 г",
                    priceByn = 0.89,
                    storeName = "Соседи",
                    isFlavorGroup = true,
                    availableFlavors = listOf("Любой", "Ваниль", "Шоколад", "Сгущенка", "Клубника")
                )
            )

            lower.contains("яйц") -> listOf(
                ProductVariant("e_sol_c0", "Солигорская птицефабрика", "Яйца С0", "10 шт", 3.99, "Евроопт"),
                ProductVariant("e_abc_c1", "АВС", "Яйца С1", "10 шт", 3.55, "Соседи"),
                ProductVariant("e_bar_c1", "Барановичская", "Яйца С1", "10 шт", 3.45, "Гиппо"),
                ProductVariant("e_1m_c0", "1-я Минская", "Яйца С0", "10 шт", 4.19, "Корона")
            )

            lower.contains("курин") && lower.contains("филе") -> listOf(
                ProductVariant("pf_dz", "Дзержинка", "Филе цыплёнка-бройлера", "1 кг", 13.90, "Евроопт"),
                ProductVariant("pf_pk", "Петруха", "Филе грудки", "1 кг", 14.50, "Корона"),
                ProductVariant("pf_gl", "Ганна", "Филе куриное", "1 кг", 13.50, "Соседи")
            )

            lower.contains("гречк") -> listOf(
                ProductVariant("g_eb", "Евроопт / Красная цена", "Гречка ядрица", "800 г", 2.19, "Евроопт"),
                ProductVariant("g_ec", "Эколайн", "Гречка отборная", "800 г", 2.95, "Гиппо"),
                ProductVariant("g_ms", "Мистраль", "Гречка ядрица", "900 г", 3.79, "Корона")
            )

            lower.contains("спагетт") || lower.contains("макарон") -> listOf(
                ProductVariant("p_bar", "Barilla", "Спагетти №5", "450 г", 4.99, "Корона"),
                ProductVariant("p_mak", "Макфа", "Спагетти", "450 г", 2.79, "Евроопт"),
                ProductVariant("p_bor", "Боримак", "Макаронные изделия", "500 г", 1.99, "Соседи")
            )

            lower.contains("хлеб") -> listOf(
                ProductVariant("b_mh", "Минскхлебпром", "Хлеб тостовый", "500 г", 2.49, "Евроопт"),
                ProductVariant("b_nar", "Нарочанский", "Хлеб ржано-пшеничный", "550 г", 2.65, "Соседи"),
                ProductVariant("b_dom", "Своя пекарня", "Батон / хлеб свежий", "400 г", 2.19, "Гиппо")
            )

            else -> listOf(
                ProductVariant(
                    id = "gen_base",
                    brand = "Стандартный выбор",
                    title = ingredientName,
                    unit = "",
                    priceByn = fallbackPrice,
                    storeName = fallbackStore,
                    isFlavorGroup = isMultiFlavorProduct(ingredientName),
                    availableFlavors = if (isMultiFlavorProduct(ingredientName)) {
                        listOf("Любой", "Ваниль", "Клубника", "Шоколад", "Без сахара")
                    } else {
                        emptyList()
                    }
                ),
                ProductVariant(
                    id = "gen_eco",
                    brand = "Бюджетная марка / СТМ",
                    title = ingredientName,
                    unit = "",
                    priceByn = ((fallbackPrice * 0.85) * 100).toInt() / 100.0,
                    storeName = fallbackStore
                ),
                ProductVariant(
                    id = "gen_prem",
                    brand = "Премиум марка",
                    title = ingredientName,
                    unit = "",
                    priceByn = ((fallbackPrice * 1.25) * 100).toInt() / 100.0,
                    storeName = fallbackStore
                )
            )
        }
    }
}
