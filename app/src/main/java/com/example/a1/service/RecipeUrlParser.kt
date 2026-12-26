package com.example.a1.service

import com.example.a1.model.IngredientItem
import com.example.a1.model.Recipe
import com.example.a1.model.RecipeCategory
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Простой парсер рецептов по ссылке через стандартную разметку schema.org/Recipe (JSON-LD),
 * которую поддерживают большинство популярных кулинарных сайтов (povar.ru, eda.ru, 1000.menu, gotovim-doma и др.).
 */
class RecipeUrlParser {

    suspend fun parseRecipeFromUrl(urlString: String, defaultStore: String = "Евроопт"): Result<Recipe> =
        withContext(Dispatchers.IO) {
            val normalizedUrl = urlString.trim()
            if (!normalizedUrl.startsWith("http://") && !normalizedUrl.startsWith("https://")) {
                return@withContext Result.failure(
                    IllegalArgumentException("Введите корректную ссылку (начинается с https://).")
                )
            }

            var conn: HttpURLConnection? = null
            try {
                conn = (URL(normalizedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 20_000
                    instanceFollowRedirects = true
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
                    )
                    setRequestProperty("Accept", "text/html,application/xhtml+xml")
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(
                        IllegalStateException("Сайт вернул код $code. Попробуйте другую ссылку.")
                    )
                }

                val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val recipeJson = findJsonLdRecipe(html)
                    ?: return@withContext Result.failure(
                        IllegalStateException("На странице не найдена разметка рецепта (JSON-LD Recipe).")
                    )

                val title = recipeJson.str("name") ?: "Импортированный рецепт"
                val description = recipeJson.str("description")?.take(240)
                    ?: "Импортировано по ссылке $normalizedUrl"
                val totalMinutes = parseIsoDurationMinutes(recipeJson.str("totalTime"))
                    ?: parseIsoDurationMinutes(recipeJson.str("cookTime"))
                    ?: 30

                val ingredients = recipeJson.getAsJsonArray("recipeIngredient")
                    ?.mapNotNull { elem ->
                        val line = runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
                            ?: return@mapNotNull null
                        IngredientItem(
                            name = line,
                            amount = "по рецепту",
                            estimatedPriceByn = 2.0,
                            storeName = defaultStore
                        )
                    }.orEmpty()

                val steps = extractSteps(recipeJson.get("recipeInstructions"))
                val category = guessCategory(title, recipeJson.str("recipeCategory"))
                val imageUrl = extractImageUrl(recipeJson.get("image"), html, normalizedUrl)

                Result.success(
                    Recipe(
                        title = title,
                        description = description,
                        cookingTimeMinutes = totalMinutes.coerceAtLeast(1),
                        category = category,
                        imageUrl = imageUrl,
                        sourceUrl = normalizedUrl,
                        ingredients = ingredients,
                        steps = steps,
                        isFromAi = false,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
            } catch (e: Exception) {
                Result.failure(
                    Exception("Не удалось разобрать рецепт: ${e.localizedMessage ?: e.javaClass.simpleName}", e)
                )
            } finally {
                conn?.disconnect()
            }
        }

    private fun findJsonLdRecipe(html: String): JsonObject? {
        val regex = Regex(
            """<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (match in regex.findAll(html)) {
            val content = match.groupValues.getOrNull(1)?.trim() ?: continue
            val root = runCatching { JsonParser.parseString(content) }.getOrNull() ?: continue
            val found = searchRecipeElement(root)
            if (found != null) return found
        }
        return null
    }

    private fun searchRecipeElement(elem: JsonElement): JsonObject? {
        return when {
            elem.isJsonObject -> {
                val obj = elem.asJsonObject
                val typeElem = obj.get("@type")
                val isRecipe = when {
                    typeElem == null -> false
                    typeElem.isJsonPrimitive -> typeElem.asString.equals("Recipe", ignoreCase = true)
                    typeElem.isJsonArray -> typeElem.asJsonArray.any {
                        runCatching { it.asString.equals("Recipe", ignoreCase = true) }.getOrDefault(false)
                    }
                    else -> false
                }
                if (isRecipe) return obj
                obj.get("@graph")?.let { graph -> searchRecipeElement(graph) }
            }
            elem.isJsonArray -> {
                elem.asJsonArray.firstNotNullOfOrNull { child -> searchRecipeElement(child) }
            }
            else -> null
        }
    }

    private fun extractSteps(elem: JsonElement?): List<String> {
        if (elem == null || elem.isJsonNull) return emptyList()
        return when {
            elem.isJsonPrimitive -> listOf(elem.asString.trim()).filter { it.isNotEmpty() }
            elem.isJsonArray -> elem.asJsonArray.flatMap { item ->
                when {
                    item.isJsonPrimitive -> listOf(item.asString.trim())
                    item.isJsonObject -> {
                        val obj = item.asJsonObject
                        val text = obj.str("text") ?: obj.str("name")
                        if (!text.isNullOrBlank()) listOf(text) else extractSteps(obj.get("itemListElement"))
                    }
                    else -> emptyList()
                }
            }.filter { it.isNotEmpty() }
            else -> emptyList()
        }
    }

    private fun parseIsoDurationMinutes(iso: String?): Int? {
        if (iso.isNullOrBlank()) return null
        val hours = Regex("""(\d+)H""", RegexOption.IGNORE_CASE).find(iso)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = Regex("""(\d+)M""", RegexOption.IGNORE_CASE).find(iso)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val total = hours * 60 + mins
        return if (total > 0) total else null
    }

    private fun guessCategory(title: String, rawCat: String?): RecipeCategory {
        val text = "$title ${rawCat.orEmpty()}".lowercase()
        return when {
            text.contains("суп") || text.contains("борщ") || text.contains("солянк") || text.contains("уха") -> RecipeCategory.SOUP
            text.contains("рыб") || text.contains("лосос") || text.contains("кревет") || text.contains("треск") -> RecipeCategory.FISH
            text.contains("салат") || text.contains("овощ") || text.contains("рагу") -> RecipeCategory.VEGGIE
            text.contains("торт") || text.contains("пирог") || text.contains("кекс") || text.contains("десерт") || text.contains("блин") -> RecipeCategory.DESERT
            text.contains("омлет") || text.contains("бутер") || text.contains("сэндвич") || text.contains("завтрак") -> RecipeCategory.FAST
            text.contains("гарнир") || text.contains("пюре") || text.contains("гречк") || text.contains("рис ") -> RecipeCategory.SIDE_DISH
            else -> RecipeCategory.MEAT
        }
    }

    private fun extractImageUrl(imageElem: JsonElement?, html: String, pageUrl: String): String {
        val fromJsonLd = extractImageFromElement(imageElem)
        val raw = fromJsonLd ?: extractOgImage(html) ?: return ""
        return normalizeImageUrl(raw, pageUrl)
    }

    private fun extractImageFromElement(elem: JsonElement?): String? {
        if (elem == null || elem.isJsonNull) return null
        return when {
            elem.isJsonPrimitive -> runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
            elem.isJsonObject -> elem.asJsonObject.str("url") ?: elem.asJsonObject.str("contentUrl")
            elem.isJsonArray -> elem.asJsonArray.firstNotNullOfOrNull { extractImageFromElement(it) }
            else -> null
        }
    }

    private fun extractOgImage(html: String): String? {
        val patterns = listOf(
            Regex("""<meta[^>]*property=["']og:image["'][^>]*content=["']([^"']+)["']""", RegexOption.IGNORE_CASE),
            Regex("""<meta[^>]*content=["']([^"']+)["'][^>]*property=["']og:image["']""", RegexOption.IGNORE_CASE)
        )
        for (pattern in patterns) {
            val match = pattern.find(html)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrEmpty()) return match
        }
        return null
    }

    private fun normalizeImageUrl(raw: String, pageUrl: String): String {
        return when {
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.startsWith("//") -> "https:$raw"
            raw.startsWith("/") -> {
                val url = runCatching { URL(pageUrl) }.getOrNull() ?: return ""
                "${url.protocol}://${url.host}$raw"
            }
            else -> raw
        }
    }

    private fun JsonObject.str(key: String): String? {
        val elem = get(key) ?: return null
        if (elem.isJsonNull) return null
        return runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
