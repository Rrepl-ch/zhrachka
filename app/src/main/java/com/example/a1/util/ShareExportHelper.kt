package com.example.a1.util

import android.content.Context
import android.content.Intent
import com.example.a1.model.HouseholdProfile
import com.example.a1.model.Recipe
import com.example.a1.model.WeeklyDayPlan
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.util.Locale

enum class SharePayloadType {
    WEEKLY_MENU,
    RECIPE
}

data class SharePayload(
    val app: String = "zhrachka",
    val version: Int = 1,
    val type: SharePayloadType = SharePayloadType.WEEKLY_MENU,
    val title: String = "",
    val exportedAt: Long = System.currentTimeMillis(),
    val household: HouseholdProfile? = null,
    val weeklyPlan: List<WeeklyDayPlan>? = null,
    val recipe: Recipe? = null
)

object ShareExportHelper {

    private const val START_MARKER = "---ZHRACHKA_DATA---"
    private const val END_MARKER = "---END_ZHRACHKA---"

    private val prettyGson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val compactGson: Gson = Gson()

    fun encodeWeeklyMenu(
        weeklyPlan: List<WeeklyDayPlan>,
        household: HouseholdProfile
    ): String {
        val payload = SharePayload(
            type = SharePayloadType.WEEKLY_MENU,
            title = "Меню на неделю (${household.summaryText})",
            household = household,
            weeklyPlan = weeklyPlan
        )
        return prettyGson.toJson(payload)
    }

    fun encodeRecipe(recipe: Recipe): String {
        val payload = SharePayload(
            type = SharePayloadType.RECIPE,
            title = recipe.title,
            recipe = recipe
        )
        return prettyGson.toJson(payload)
    }

    fun buildShareTextForMenu(
        weeklyPlan: List<WeeklyDayPlan>,
        household: HouseholdProfile
    ): String {
        val payload = SharePayload(
            type = SharePayloadType.WEEKLY_MENU,
            title = "Меню на неделю (${household.summaryText})",
            household = household,
            weeklyPlan = weeklyPlan
        )
        val totalByn = weeklyPlan.sumOf { it.totalPriceByn }
        val summary = buildString {
            appendLine("🍳 Меню на неделю из «Жрачки» (${household.summaryText}, ~${String.format(Locale.US, "%.2f", totalByn)} BYN)")
            appendLine()
            weeklyPlan.forEach { day ->
                appendLine("📅 ${day.dayName}:")
                day.breakfast?.let { appendLine("  • Завтрак: ${it.title}") }
                day.lunch?.let { appendLine("  • Обед: ${it.title}") }
                day.dinner?.let { appendLine("  • Ужин: ${it.title}") }
            }
            appendLine()
            appendLine("Чтобы открыть с предпросмотром: скопируй это сообщение и вставь в «Жрачка» → Меню недели → Импорт.")
            appendLine(START_MARKER)
            appendLine(compactGson.toJson(payload))
            appendLine(END_MARKER)
        }
        return summary
    }

    fun buildShareTextForRecipe(recipe: Recipe): String {
        val payload = SharePayload(
            type = SharePayloadType.RECIPE,
            title = recipe.title,
            recipe = recipe
        )
        val summary = buildString {
            appendLine("🍳 Рецепт из «Жрачки»: ${recipe.title}")
            appendLine("${recipe.category.emoji} ${recipe.category.displayName} • ${recipe.cookingTimeMinutes} мин • ~${String.format(Locale.US, "%.2f", recipe.totalPriceByn)} BYN")
            if (recipe.ingredients.isNotEmpty()) {
                appendLine("Ингредиенты:")
                recipe.ingredients.forEach { appendLine("  • ${it.name} (${it.amount})") }
            }
            appendLine()
            appendLine("Чтобы добавить с предпросмотром: скопируй это сообщение и вставь в «Жрачка» → Меню недели → Импорт.")
            appendLine(START_MARKER)
            appendLine(compactGson.toJson(payload))
            appendLine(END_MARKER)
        }
        return summary
    }

    fun parseSharePayload(rawInput: String): Result<SharePayload> {
        val text = rawInput.trim()
        if (text.isEmpty()) {
            return Result.failure(IllegalArgumentException("Вставьте текст сообщения или выберите JSON-файл."))
        }

        val jsonCandidate = if (text.contains(START_MARKER) && text.contains(END_MARKER)) {
            text.substringAfter(START_MARKER).substringBefore(END_MARKER).trim()
        } else {
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start != -1 && end > start) text.substring(start, end + 1) else text
        }

        return runCatching {
            val payload = compactGson.fromJson(jsonCandidate, SharePayload::class.java)
                ?: throw IllegalStateException("Пустые данные импорта.")
            if (payload.app != "zhrachka") {
                throw IllegalStateException("Это не файл/сообщение приложения «Жрачка».")
            }
            when (payload.type) {
                SharePayloadType.WEEKLY_MENU -> {
                    if (payload.weeklyPlan.isNullOrEmpty()) {
                        throw IllegalStateException("В импортированном меню нет ни одного дня.")
                    }
                }
                SharePayloadType.RECIPE -> {
                    if (payload.recipe == null) {
                        throw IllegalStateException("В импортированных данных отсутствует рецепт.")
                    }
                }
            }
            payload
        }.recoverCatching { err ->
            throw IllegalStateException(
                "Не удалось распознать данные: ${err.localizedMessage ?: "неверный формат JSON"}"
            )
        }
    }

    fun sharePlainText(context: Context, title: String, text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, title)
        context.startActivity(chooser)
    }
}
