package com.example.a1.data

import android.content.Context
import android.content.SharedPreferences
import com.example.a1.model.AiDefaultInstructions
import com.example.a1.model.AiPresets
import com.example.a1.model.AiProvider
import com.example.a1.model.AiSettings
import com.example.a1.model.HouseholdProfile
import com.example.a1.model.PriceApiSettings
import com.example.a1.model.Recipe
import com.example.a1.model.SavedProductPreference
import com.example.a1.model.UserFoodProfile
import com.example.a1.model.WeeklyDayPlan
import com.example.a1.model.WeeklyMenuSettings
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class AiSettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun load(): AiSettings {
        val presetId = prefs.getString(KEY_PRESET_ID, "gemini") ?: "gemini"
        val defaultPreset = AiPresets.findById(presetId) ?: AiPresets.ALL.first()
        val providerName = prefs.getString(KEY_PROVIDER, defaultPreset.provider.name)
        val provider = runCatching { AiProvider.valueOf(providerName ?: defaultPreset.provider.name) }
            .getOrDefault(defaultPreset.provider)

        val rawInstructions = prefs.getString(KEY_SYSTEM_INSTRUCTIONS, null)
        return AiSettings(
            presetId = presetId,
            provider = provider,
            apiKey = prefs.getString(KEY_API_KEY, "") ?: "",
            baseUrl = prefs.getString(KEY_BASE_URL, defaultPreset.baseUrl) ?: defaultPreset.baseUrl,
            model = prefs.getString(KEY_MODEL, defaultPreset.defaultModel) ?: defaultPreset.defaultModel,
            temperature = prefs.getFloat(KEY_TEMPERATURE, 0.7f).coerceIn(0f, 1.5f),
            systemInstructions = if (rawInstructions.isNullOrBlank()) {
                AiDefaultInstructions.SYSTEM_INSTRUCTIONS
            } else {
                rawInstructions
            },
            extraUserPreferences = prefs.getString(KEY_EXTRA_PREFS, "") ?: ""
        )
    }

    fun save(settings: AiSettings) {
        prefs.edit()
            .putString(KEY_PRESET_ID, settings.presetId)
            .putString(KEY_PROVIDER, settings.provider.name)
            .putString(KEY_API_KEY, settings.apiKey.trim())
            .putString(KEY_BASE_URL, settings.baseUrl.trim())
            .putString(KEY_MODEL, settings.model.trim())
            .putFloat(KEY_TEMPERATURE, settings.temperature.coerceIn(0f, 1.5f))
            .putString(KEY_SYSTEM_INSTRUCTIONS, settings.systemInstructions.trim())
            .putString(KEY_EXTRA_PREFS, settings.extraUserPreferences.trim())
            .apply()
    }

    fun loadFoodProfile(): UserFoodProfile = UserFoodProfile(
        likes = prefs.getString(KEY_PROFILE_LIKES, "") ?: "",
        dislikes = prefs.getString(KEY_PROFILE_DISLIKES, "") ?: "",
        allergies = prefs.getString(KEY_PROFILE_ALLERGIES, "") ?: "",
        budgetNote = prefs.getString(KEY_PROFILE_BUDGET, "") ?: ""
    )

    fun saveFoodProfile(profile: UserFoodProfile) {
        prefs.edit()
            .putString(KEY_PROFILE_LIKES, profile.likes.trim())
            .putString(KEY_PROFILE_DISLIKES, profile.dislikes.trim())
            .putString(KEY_PROFILE_ALLERGIES, profile.allergies.trim())
            .putString(KEY_PROFILE_BUDGET, profile.budgetNote.trim())
            .apply()
    }

    fun loadHousehold(): HouseholdProfile = HouseholdProfile(
        menCount = prefs.getInt(KEY_HOUSEHOLD_MEN, 1).coerceIn(0, 10),
        womenCount = prefs.getInt(KEY_HOUSEHOLD_WOMEN, 1).coerceIn(0, 10),
        childrenCount = prefs.getInt(KEY_HOUSEHOLD_CHILDREN, 0).coerceIn(0, 10)
    )

    fun saveHousehold(household: HouseholdProfile) {
        prefs.edit()
            .putInt(KEY_HOUSEHOLD_MEN, household.menCount.coerceIn(0, 10))
            .putInt(KEY_HOUSEHOLD_WOMEN, household.womenCount.coerceIn(0, 10))
            .putInt(KEY_HOUSEHOLD_CHILDREN, household.childrenCount.coerceIn(0, 10))
            .apply()
    }

    fun loadWeeklySettings(): WeeklyMenuSettings = WeeklyMenuSettings(
        allowRepeatingBreakfasts = prefs.getBoolean(KEY_WEEKLY_REPEAT_BREAKFAST, true),
        workLunchNoCooking = prefs.getBoolean(KEY_WEEKLY_WORK_LUNCH, true),
        lunchFromPreviousDinner = prefs.getBoolean(KEY_WEEKLY_LUNCH_FROM_DINNER, true),
        cookForTwoDays = prefs.getBoolean(KEY_WEEKLY_COOK_TWO_DAYS, false)
    )

    fun saveWeeklySettings(weekly: WeeklyMenuSettings) {
        prefs.edit()
            .putBoolean(KEY_WEEKLY_REPEAT_BREAKFAST, weekly.allowRepeatingBreakfasts)
            .putBoolean(KEY_WEEKLY_WORK_LUNCH, weekly.workLunchNoCooking)
            .putBoolean(KEY_WEEKLY_LUNCH_FROM_DINNER, weekly.lunchFromPreviousDinner)
            .putBoolean(KEY_WEEKLY_COOK_TWO_DAYS, weekly.cookForTwoDays)
            .apply()
    }

    fun loadSavedRecipes(): List<Recipe> {
        val raw = prefs.getString(KEY_SAVED_RECIPES, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<Recipe>>() {}.type
            gson.fromJson<List<Recipe>>(raw, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveRecipes(recipes: List<Recipe>) {
        // Ограничиваем до 200 последних сохранённых рецептов, чтобы не раздувать SharedPreferences
        val trimmed = recipes.take(200)
        prefs.edit().putString(KEY_SAVED_RECIPES, gson.toJson(trimmed)).apply()
    }

    fun loadFavoriteIds(): Set<String> {
        return prefs.getStringSet(KEY_FAVORITE_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun saveFavoriteIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITE_IDS, ids).apply()
    }

    fun loadProductPreferences(): Map<String, SavedProductPreference> {
        val raw = prefs.getString(KEY_PRODUCT_PREFS, null) ?: return emptyMap()
        return runCatching {
            val type = object : TypeToken<Map<String, SavedProductPreference>>() {}.type
            gson.fromJson<Map<String, SavedProductPreference>>(raw, type).orEmpty()
        }.getOrDefault(emptyMap())
    }

    fun saveProductPreferences(map: Map<String, SavedProductPreference>) {
        prefs.edit().putString(KEY_PRODUCT_PREFS, gson.toJson(map)).apply()
    }

    fun loadSingleStoreMode(): Boolean = prefs.getBoolean(KEY_SINGLE_STORE_MODE, false)

    fun saveSingleStoreMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SINGLE_STORE_MODE, enabled).apply()
    }

    fun loadSingleStoreName(): String = prefs.getString(KEY_SINGLE_STORE_NAME, "Евроопт") ?: "Евроопт"

    fun saveSingleStoreName(store: String) {
        prefs.edit().putString(KEY_SINGLE_STORE_NAME, store).apply()
    }

    fun loadPriceApiSettings(): PriceApiSettings {
        val savedUrl = prefs.getString(KEY_PRICE_API_URL, null)
        return PriceApiSettings(
            enabled = prefs.getBoolean(KEY_PRICE_API_ENABLED, true),
            baseUrl = if (savedUrl.isNullOrBlank()) PriceApiSettings.DEFAULT_SERVER_URL else savedUrl,
            apiKey = prefs.getString(KEY_PRICE_API_KEY, "") ?: ""
        )
    }

    fun savePriceApiSettings(settings: PriceApiSettings) {
        prefs.edit()
            .putBoolean(KEY_PRICE_API_ENABLED, settings.enabled)
            .putString(KEY_PRICE_API_URL, settings.baseUrl.trim())
            .putString(KEY_PRICE_API_KEY, settings.apiKey.trim())
            .apply()
    }

    fun loadWeeklyPlan(): List<WeeklyDayPlan> {
        val raw = prefs.getString(KEY_WEEKLY_PLAN_JSON, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<WeeklyDayPlan>>() {}.type
            gson.fromJson<List<WeeklyDayPlan>>(raw, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveWeeklyPlan(plan: List<WeeklyDayPlan>) {
        if (plan.isEmpty()) {
            prefs.edit().remove(KEY_WEEKLY_PLAN_JSON).apply()
        } else {
            prefs.edit().putString(KEY_WEEKLY_PLAN_JSON, gson.toJson(plan)).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "zhrachka_ai_settings"
        private const val KEY_PRESET_ID = "preset_id"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_MODEL = "model"
        private const val KEY_TEMPERATURE = "temperature"
        private const val KEY_SYSTEM_INSTRUCTIONS = "system_instructions"
        private const val KEY_EXTRA_PREFS = "extra_user_preferences"

        private const val KEY_PROFILE_LIKES = "profile_likes"
        private const val KEY_PROFILE_DISLIKES = "profile_dislikes"
        private const val KEY_PROFILE_ALLERGIES = "profile_allergies"
        private const val KEY_PROFILE_BUDGET = "profile_budget"

        private const val KEY_HOUSEHOLD_MEN = "household_men"
        private const val KEY_HOUSEHOLD_WOMEN = "household_women"
        private const val KEY_HOUSEHOLD_CHILDREN = "household_children"

        private const val KEY_WEEKLY_REPEAT_BREAKFAST = "weekly_repeat_breakfast"
        private const val KEY_WEEKLY_WORK_LUNCH = "weekly_work_lunch"
        private const val KEY_WEEKLY_LUNCH_FROM_DINNER = "weekly_lunch_from_dinner"
        private const val KEY_WEEKLY_COOK_TWO_DAYS = "weekly_cook_two_days"

        private const val KEY_SAVED_RECIPES = "saved_recipes_json"
        private const val KEY_FAVORITE_IDS = "favorite_recipe_ids"
        private const val KEY_PRODUCT_PREFS = "saved_product_preferences_json"
        private const val KEY_SINGLE_STORE_MODE = "single_store_mode"
        private const val KEY_SINGLE_STORE_NAME = "single_store_name"
        private const val KEY_PRICE_API_ENABLED = "price_api_enabled"
        private const val KEY_PRICE_API_URL = "price_api_url"
        private const val KEY_PRICE_API_KEY = "price_api_key"
        private const val KEY_WEEKLY_PLAN_JSON = "saved_weekly_plan_json"
    }
}
