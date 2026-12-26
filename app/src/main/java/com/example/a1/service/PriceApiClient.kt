package com.example.a1.service

import com.example.a1.model.PriceApiSettings
import com.example.a1.model.ProductVariant
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder

/**
 * Клиент для внешнего Price API (например, развёрнутого на Vercel).
 * Полностью отключаем через настройку PriceApiSettings.enabled = false.
 */
class PriceApiClient {

    suspend fun checkHealth(settings: PriceApiSettings): Result<String> = withContext(Dispatchers.IO) {
        val base = settings.baseUrl.trim().trimEnd('/')
        if (base.isBlank() || (!base.startsWith("http://") && !base.startsWith("https://"))) {
            return@withContext Result.failure(
                IllegalArgumentException("Укажите корректный URL сервера (начинается с https://).")
            )
        }
        val endpoint = "$base/api/health"
        getJson(endpoint, settings.apiKey).mapCatching { body ->
            val root = JsonParser.parseString(body).asJsonObject
            val mode = root.get("mode")?.let { if (it.isJsonNull) "" else it.asString }.orEmpty()
            if (mode.isNotBlank()) "Сервер доступен (режим: $mode)." else "Сервер доступен."
        }
    }

    suspend fun fetchVariants(
        settings: PriceApiSettings,
        query: String,
        stores: List<String>
    ): Result<List<ProductVariant>> = withContext(Dispatchers.IO) {
        if (!settings.isReady) {
            return@withContext Result.failure(
                IllegalStateException("Сервер цен отключён или не настроен.")
            )
        }
        val base = settings.baseUrl.trim().trimEnd('/')
        val encodedQ = URLEncoder.encode(query.trim(), "UTF-8")
        val encodedStores = URLEncoder.encode(stores.joinToString(","), "UTF-8")
        val endpoint = "$base/api/prices?q=$encodedQ&stores=$encodedStores"

        getJson(endpoint, settings.apiKey).mapCatching { body ->
            val root = JsonParser.parseString(body).asJsonObject
            val arr = root.getAsJsonArray("items")
                ?: throw IllegalStateException("Сервер вернул неожиданный формат (нет массива items).")
            arr.mapIndexedNotNull { idx, elem ->
                if (!elem.isJsonObject) return@mapIndexedNotNull null
                val obj = elem.asJsonObject
                val flavors = obj.get("availableFlavors")?.let { fe ->
                    if (fe.isJsonArray) {
                        fe.asJsonArray.mapNotNull { runCatching { it.asString.trim() }.getOrNull() }
                            .filter { it.isNotEmpty() }
                    } else emptyList()
                }.orEmpty()
                val price = obj.get("priceByn")?.let {
                    if (it.isJsonNull) null else runCatching { it.asDouble }.getOrNull()
                } ?: return@mapIndexedNotNull null

                ProductVariant(
                    id = obj.str("id") ?: "srv_${query.hashCode()}_$idx",
                    brand = obj.str("brand") ?: "Без бренда",
                    title = obj.str("title") ?: query,
                    unit = obj.str("unit").orEmpty(),
                    priceByn = price,
                    storeName = obj.str("storeName") ?: stores.firstOrNull() ?: "Евроопт",
                    isFlavorGroup = obj.get("isFlavorGroup")?.let {
                        if (it.isJsonNull) null else runCatching { it.asBoolean }.getOrNull()
                    } ?: flavors.isNotEmpty(),
                    availableFlavors = flavors
                )
            }
        }
    }

    private fun getJson(endpoint: String, apiKey: String): Result<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code in 200..299) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("Сервер цен вернул HTTP $code."))
            }
        } catch (_: SocketTimeoutException) {
            Result.failure(IllegalStateException("Таймаут ответа от сервера цен. Вы можете отключить его в настройках."))
        } catch (e: Exception) {
            Result.failure(Exception("Ошибка сервера цен: ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            conn?.disconnect()
        }
    }

    private fun com.google.gson.JsonObject.str(key: String): String? {
        val elem = get(key) ?: return null
        if (elem.isJsonNull || !elem.isJsonPrimitive) return null
        return runCatching { elem.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
    }
}
