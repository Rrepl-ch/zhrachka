package com.example.a1.service

import com.example.a1.model.IngredientItem
import com.example.a1.model.Recipe
import com.example.a1.model.RecipeCategory
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

/**
 * Клиент поиска РЕАЛЬНЫХ рецептов с кулинарного сайта (povar.ru)
 * через наш serverless-эндпоинт на Vercel (/api/recipes).
 */
class RecipeSearchClient {

    suspend fun searchRecipes(
        baseUrl: String,
        query: String,
        limit: Int = 5,
        page: Int = 1,
        defaultStore: String = "Евроопт"
    ): Result<List<Recipe>> = withContext(Dispatchers.IO) {
        val normalizedBase = baseUrl.trim().trimEnd('/').ifBlank { DEFAULT_VERCEL_URL }
        val encodedQ = URLEncoder.encode(query.trim().ifBlank { "ужин" }, "UTF-8")
        val encodedStore = URLEncoder.encode(defaultStore, "UTF-8")
        val safeLimit = limit.coerceIn(1, 10)
        val safePage = page.coerceAtLeast(1)
        val endpoint = "$normalizedBase/api/recipes?q=$encodedQ&limit=$safeLimit&page=$safePage&store=$encodedStore"

        var conn: HttpURLConnection? = null
        try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Сервер рецептов вернул HTTP $code.")
                )
            }

            val root = JsonParser.parseString(text).asJsonObject
            val arr = root.getAsJsonArray("items")
                ?: return@withContext Result.failure(
                    IllegalStateException("Сервер рецептов вернул пустой ответ.")
                )

            val recipes = arr.mapNotNull { elem ->
                if (!elem.isJsonObject) return@mapNotNull null
                val obj = elem.asJsonObject
                val title = obj.str("title") ?: return@mapNotNull null
                val catName = obj.str("category") ?: "MEAT"
                val category = runCatching { RecipeCategory.valueOf(catName) }
                    .getOrDefault(RecipeCategory.MEAT)

                val ingredients = obj.get("ingredients")?.let { ie ->
                    if (ie.isJsonArray) {
                        ie.asJsonArray.mapNotNull { ingEl ->
                            if (!ingEl.isJsonObject) return@mapNotNull null
                            val io = ingEl.asJsonObject
                            IngredientItem(
                                name = io.str("name") ?: return@mapNotNull null,
                                amount = io.str("amount") ?: "по рецепту",
                                estimatedPriceByn = io.get("estimatedPriceByn")?.let {
                                    if (it.isJsonNull) null else runCatching { it.asDouble }.getOrNull()
                                } ?: 2.0,
                                storeName = io.str("storeName") ?: defaultStore
                            )
                        }
                    } else emptyList()
                }.orEmpty()

                val steps = obj.get("steps")?.let { se ->
                    if (se.isJsonArray) {
                        se.asJsonArray.mapNotNull { stepEl ->
                            runCatching { stepEl.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
                        }
                    } else emptyList()
                }.orEmpty()

                Recipe(
                    id = obj.str("id") ?: "site_${title.hashCode()}",
                    title = title,
                    description = obj.str("description") ?: "Рецепт с povar.ru",
                    cookingTimeMinutes = obj.get("cookingTimeMinutes")?.let {
                        if (it.isJsonNull) null else runCatching { it.asInt }.getOrNull()
                    } ?: 30,
                    category = category,
                    imageUrl = obj.str("imageUrl").orEmpty(),
                    calories = obj.get("calories")?.let {
                        if (it.isJsonNull) null else runCatching { it.asInt }.getOrNull()
                    } ?: 450,
                    sourceUrl = obj.str("sourceUrl") ?: "https://povar.ru/",
                    ingredients = ingredients,
                    steps = steps,
                    isFromAi = false,
                    createdAtMillis = System.currentTimeMillis()
                )
            }
            Result.success(recipes)
        } catch (_: SocketTimeoutException) {
            Result.failure(IllegalStateException("Таймаут поиска рецептов на сайте. Попробуйте ещё раз."))
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка поиска рецептов: ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            conn?.disconnect()
        }
    }

    private fun com.google.gson.JsonObject.str(key: String): String? {
        val elem = get(key) ?: return null
        if (elem.isJsonNull || !elem.isJsonPrimitive) return null
        return runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    companion object {
        const val DEFAULT_VERCEL_URL = "https://zhrachka-price-api.vercel.app"
    }
}
