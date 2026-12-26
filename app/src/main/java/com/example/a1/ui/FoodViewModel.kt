package com.example.a1.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.a1.data.AiSettingsStore
import com.example.a1.model.AiSettings
import com.example.a1.model.AppTab
import com.example.a1.model.CatalogFilterTab
import com.example.a1.model.CombinationMode
import com.example.a1.model.HouseholdProfile
import com.example.a1.model.IngredientItem
import com.example.a1.model.MealSlot
import com.example.a1.model.PriceApiSettings
import com.example.a1.model.ProductVariant
import com.example.a1.model.ProductVariantCatalog
import com.example.a1.model.Recipe
import com.example.a1.model.RecipeCategory
import com.example.a1.model.SavedProductPreference
import com.example.a1.model.StoreConstants
import com.example.a1.model.UserFoodProfile
import com.example.a1.model.WeeklyDayPlan
import com.example.a1.model.WeeklyMenuSettings
import com.example.a1.repository.RecipeRepository
import com.example.a1.service.AppUpdateInfo
import com.example.a1.service.AppUpdater
import com.example.a1.service.PriceApiClient
import com.example.a1.util.ShareExportHelper
import com.example.a1.util.SharePayload
import com.example.a1.util.SharePayloadType
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

class FoodViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = AiSettingsStore(application)
    private val repository = RecipeRepository()
    private val priceApiClient = PriceApiClient()
    private val appUpdater = AppUpdater()

    private var activeAiJob: Job? = null
    private var testConnectionJob: Job? = null
    private var testPriceServerJob: Job? = null
    private var syncPricesJob: Job? = null
    private var fetchModelsJob: Job? = null
    private var urlImportJob: Job? = null
    private var fetchVariantsJob: Job? = null
    private var updateJob: Job? = null
    private val boughtItemNames = mutableSetOf<String>()

    var aiSettings by mutableStateOf(settingsStore.load())
        private set

    var foodProfile by mutableStateOf(settingsStore.loadFoodProfile())
        private set

    var household by mutableStateOf(settingsStore.loadHousehold())
        private set

    var weeklySettings by mutableStateOf(settingsStore.loadWeeklySettings())
        private set

    var priceApiSettings by mutableStateOf(settingsStore.loadPriceApiSettings())
        private set

    var isTestingPriceServer by mutableStateOf(false)
        private set

    var priceServerTestMessage by mutableStateOf<String?>(null)
        private set

    var priceServerTestIsSuccess by mutableStateOf<Boolean?>(null)
        private set

    var isSyncingPrices by mutableStateOf(false)
        private set

    var isSettingsDialogOpen by mutableStateOf(false)
    var isWeeklySettingsOpen by mutableStateOf(false)

    var isTestingConnection by mutableStateOf(false)
        private set

    var isFetchingModels by mutableStateOf(false)
        private set

    var fetchedModels by mutableStateOf<List<String>>(emptyList())
        private set

    var testResultMessage by mutableStateOf<String?>(null)
        private set

    var testResultIsSuccess by mutableStateOf<Boolean?>(null)
        private set

    var selectedTab by mutableStateOf(AppTab.FINDER)

    // Фильтры подбора
    var maxTimeMinutes by mutableIntStateOf(30)
    var selectedCategories by mutableStateOf<Set<RecipeCategory>>(emptySet())
    var combinationMode by mutableStateOf(CombinationMode.SINGLE_DISH)
    var finderForTwoDays by mutableStateOf(false)
    var requestedRecipeCount by mutableIntStateOf(5)
    var finderCustomQuery by mutableStateOf("")
    var finderUseWebsiteSearch by mutableStateOf(true)
    private var currentSiteSearchPage by mutableIntStateOf(1)

    // Рекомендации
    var recommendedRecipes by mutableStateOf<List<Recipe>>(emptyList())
        private set

    var isRecommendedFromAi by mutableStateOf(false)
        private set

    var isRecommendedFromSite by mutableStateOf(false)
        private set

    var isAiGenerating by mutableStateOf(false)
        private set

    var isLoadingMoreRecipes by mutableStateOf(false)
        private set

    var aiStatusMessage by mutableStateOf<String?>(null)
        private set

    var aiStatusIsError by mutableStateOf(false)
        private set

    // Каталог с поиском, фильтрами, вкладками (Все / Любимые / Новые от ИИ) и парсингом по ссылке
    val catalogRecipes = mutableStateListOf<Recipe>()
    var favoriteRecipeIds by mutableStateOf(settingsStore.loadFavoriteIds())
        private set
    var catalogSubTab by mutableStateOf(CatalogFilterTab.ALL)
    var catalogSearchQuery by mutableStateOf("")
    var catalogFilterCategories by mutableStateOf<Set<RecipeCategory>>(emptySet())
    var catalogMaxTimeMinutes by mutableStateOf<Int?>(null)
    var isImportingUrl by mutableStateOf(false)
        private set
    var urlImportMessage by mutableStateOf<String?>(null)
        private set
    var urlImportIsError by mutableStateOf(false)
        private set

    // Диалоги
    var selectedRecipeDetail by mutableStateOf<Recipe?>(null)
    var recipePendingMenuAdd by mutableStateOf<Recipe?>(null)
    var mealSlotBeingEdited by mutableStateOf<Pair<String, MealSlot>?>(null)

    // Экспорт / Импорт / Предпросмотр
    var isImportDialogOpen by mutableStateOf(false)
    var pendingImportPreview by mutableStateOf<SharePayload?>(null)
        private set
    var importErrorMessage by mutableStateOf<String?>(null)
        private set

    // Корзина: «Всё в одном магазине» и предпочтения марок/вкусов
    var singleStoreMode by mutableStateOf(settingsStore.loadSingleStoreMode())
        private set
    var singleStoreName by mutableStateOf(settingsStore.loadSingleStoreName())
        private set
    var productPreferences by mutableStateOf(settingsStore.loadProductPreferences())
        private set
    var ingredientBeingPicked by mutableStateOf<IngredientItem?>(null)
        private set
    var activeVariants by mutableStateOf<List<ProductVariant>>(emptyList())
        private set
    var isLoadingVariants by mutableStateOf(false)
        private set
    var variantErrorMessage by mutableStateOf<String?>(null)
        private set

    // Автообновление через GitHub Releases
    var availableUpdate by mutableStateOf<AppUpdateInfo?>(null)
        private set
    var isCheckingUpdate by mutableStateOf(false)
        private set
    var isDownloadingUpdate by mutableStateOf(false)
        private set
    var updateDownloadProgress by mutableStateOf(0f)
        private set
    var updateStatusMessage by mutableStateOf<String?>(null)
        private set
    var downloadedUpdateFile by mutableStateOf<File?>(null)
        private set

    val availableStores = StoreConstants.ALL_BELARUS_STORES

    val selectedStores = mutableStateListOf<String>().apply {
        addAll(listOf("Евроопт", "Соседи", "Гиппо"))
    }

    // По умолчанию меню ПУСТОЕ — никакого шаблона до нажатия «Сгенерировать»
    val weeklyPlan = mutableStateListOf<WeeklyDayPlan>().apply {
        addAll(settingsStore.loadWeeklyPlan())
    }

    val shoppingList = mutableStateListOf<IngredientItem>()

    init {
        val saved = settingsStore.loadSavedRecipes()
        val defaults = repository.getAllRecipes()
        val merged = (saved + defaults).distinctBy { it.title.trim().lowercase() }
        catalogRecipes.addAll(merged)

        recommendedRecipes = emptyList()
        refreshShoppingList()
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        if (isCheckingUpdate) return
        updateJob?.cancel()
        isCheckingUpdate = true
        if (manual) {
            updateStatusMessage = "Проверяем обновления на GitHub..."
        }
        updateJob = viewModelScope.launch {
            val result = appUpdater.checkForUpdate()
            result.fold(
                onSuccess = { info ->
                    if (info != null) {
                        availableUpdate = info
                        downloadedUpdateFile = null
                        updateDownloadProgress = 0f
                        updateStatusMessage = "Доступна новая версия v${info.versionName}!"
                    } else if (manual) {
                        updateStatusMessage = "У вас установлена последняя версия."
                    }
                },
                onFailure = { err ->
                    if (manual) {
                        updateStatusMessage = err.localizedMessage ?: "Не удалось проверить обновления."
                    }
                }
            )
            isCheckingUpdate = false
        }
    }

    fun downloadAndInstallUpdate(context: android.content.Context) {
        val info = availableUpdate ?: return
        val existingFile = downloadedUpdateFile
        if (existingFile != null && existingFile.exists()) {
            val opened = appUpdater.launchInstaller(context, existingFile)
            if (!opened) {
                aiStatusMessage = "Разрешите установку из этого источника и нажмите «Установить» снова."
                aiStatusIsError = false
            }
            return
        }
        if (isDownloadingUpdate) return
        updateJob?.cancel()
        isDownloadingUpdate = true
        updateDownloadProgress = 0f
        updateStatusMessage = "Скачиваем обновление..."
        updateJob = viewModelScope.launch {
            val result = appUpdater.downloadApk(context, info) { progress ->
                updateDownloadProgress = progress
            }
            result.fold(
                onSuccess = { file ->
                    downloadedUpdateFile = file
                    updateStatusMessage = "Загружено! Запускаем установщик..."
                    val opened = appUpdater.launchInstaller(context, file)
                    if (!opened) {
                        aiStatusMessage = "Разрешите установку из этого источника и нажмите «Установить» снова."
                        aiStatusIsError = false
                    }
                },
                onFailure = { err ->
                    updateStatusMessage = err.localizedMessage ?: "Ошибка загрузки обновления."
                    aiStatusMessage = updateStatusMessage
                    aiStatusIsError = true
                }
            )
            isDownloadingUpdate = false
        }
    }

    fun dismissUpdateDialog() {
        if (!isDownloadingUpdate) {
            availableUpdate = null
        }
    }

    fun openSettings() {
        clearTestResult()
        isSettingsDialogOpen = true
    }

    fun closeSettings() {
        testConnectionJob?.cancel()
        testPriceServerJob?.cancel()
        fetchModelsJob?.cancel()
        isTestingConnection = false
        isTestingPriceServer = false
        isFetchingModels = false
        isSettingsDialogOpen = false
    }

    fun saveAllSettings(
        newAi: AiSettings,
        newProfile: UserFoodProfile,
        newPriceApi: PriceApiSettings
    ) {
        aiSettings = newAi
        foodProfile = newProfile
        priceApiSettings = newPriceApi
        settingsStore.save(newAi)
        settingsStore.saveFoodProfile(newProfile)
        settingsStore.savePriceApiSettings(newPriceApi)
        aiStatusMessage = if (newAi.isConfigured) {
            "Сохранено! Модель: ${newAi.shortBadgeLabel}"
        } else {
            "Настройки сохранены (офлайн-каталог)."
        }
        aiStatusIsError = false
        closeSettings()
    }

    fun testPriceServer(draftPriceApi: PriceApiSettings) {
        testPriceServerJob?.cancel()
        isTestingPriceServer = true
        priceServerTestMessage = null
        priceServerTestIsSuccess = null
        testPriceServerJob = viewModelScope.launch {
            val result = priceApiClient.checkHealth(draftPriceApi)
            result.fold(
                onSuccess = { msg ->
                    priceServerTestIsSuccess = true
                    priceServerTestMessage = msg
                },
                onFailure = { err ->
                    priceServerTestIsSuccess = false
                    priceServerTestMessage = err.localizedMessage ?: "Сервер цен недоступен."
                }
            )
            isTestingPriceServer = false
        }
    }

    fun syncPricesFromServer() {
        if (!priceApiSettings.isReady || isSyncingPrices) return
        syncPricesJob?.cancel()
        isSyncingPrices = true
        aiStatusMessage = null
        aiStatusIsError = false
        val snapshot = shoppingList.toList()
        val stores = if (singleStoreMode) listOf(singleStoreName) else selectedStores.toList()

        syncPricesJob = viewModelScope.launch {
            var updatedCount = 0
            var failedOnce = false
            for (item in snapshot) {
                val res = priceApiClient.fetchVariants(priceApiSettings, item.name, stores)
                val first = res.getOrNull()?.firstOrNull()
                if (first != null) {
                    val idx = shoppingList.indexOfFirst { it.id == item.id }
                    if (idx != -1) {
                        val old = shoppingList[idx]
                        shoppingList[idx] = old.copy(
                            estimatedPriceByn = first.priceByn,
                            selectedBrandLabel = old.selectedBrandLabel.ifBlank { first.displayTitle },
                            storeName = if (singleStoreMode) singleStoreName else first.storeName
                        )
                        updatedCount++
                    }
                } else if (res.isFailure) {
                    failedOnce = true
                }
            }
            if (updatedCount > 0) {
                aiStatusMessage = "Обновлены цены с сервера для $updatedCount поз."
                aiStatusIsError = false
            } else {
                aiStatusMessage = if (failedOnce) {
                    "Не удалось получить цены с сервера. Можно отключить его в Настройки → Цены."
                } else {
                    "Сервер ответил, но подходящих совпадений не нашлось."
                }
                aiStatusIsError = failedOnce
            }
            isSyncingPrices = false
        }
    }

    fun updateHousehold(newHousehold: HouseholdProfile) {
        if (newHousehold.totalPeople <= 0) return
        household = newHousehold
        settingsStore.saveHousehold(newHousehold)
    }

    fun updateWeeklySettings(newSettings: WeeklyMenuSettings) {
        weeklySettings = newSettings
        settingsStore.saveWeeklySettings(newSettings)
    }

    fun testAiConnection(draftSettings: AiSettings, draftProfile: UserFoodProfile) {
        testConnectionJob?.cancel()
        isTestingConnection = true
        testResultMessage = null
        testResultIsSuccess = null
        testConnectionJob = viewModelScope.launch {
            val result = repository.testAiConnection(draftSettings, draftProfile)
            result.fold(
                onSuccess = { reply ->
                    testResultIsSuccess = true
                    testResultMessage = "Успешно! Ответ модели: $reply"
                },
                onFailure = { error ->
                    testResultIsSuccess = false
                    testResultMessage = error.localizedMessage ?: "Не удалось подключиться."
                }
            )
            isTestingConnection = false
        }
    }

    fun fetchAvailableModels(draftSettings: AiSettings) {
        fetchModelsJob?.cancel()
        isFetchingModels = true
        testResultMessage = null
        testResultIsSuccess = null
        fetchModelsJob = viewModelScope.launch {
            val result = repository.fetchAvailableModels(draftSettings)
            result.fold(
                onSuccess = { models ->
                    fetchedModels = models
                    testResultIsSuccess = true
                    testResultMessage = "Загружено актуальных моделей: ${models.size}. Нажмите на нужную выше."
                },
                onFailure = { error ->
                    testResultIsSuccess = false
                    testResultMessage = error.localizedMessage ?: "Не удалось загрузить список моделей."
                }
            )
            isFetchingModels = false
        }
    }

    fun clearTestResult() {
        testResultMessage = null
        testResultIsSuccess = null
    }

    fun dismissStatusMessage() {
        aiStatusMessage = null
        aiStatusIsError = false
    }

    fun toggleStore(storeName: String) {
        if (selectedStores.contains(storeName)) {
            if (selectedStores.size > 1) {
                selectedStores.remove(storeName)
            }
        } else {
            selectedStores.add(storeName)
        }
        refreshShoppingList()
    }

    fun toggleFinderCategory(category: RecipeCategory) {
        selectedCategories = if (selectedCategories.contains(category)) {
            selectedCategories - category
        } else {
            selectedCategories + category
        }
        previewLocalRecommendations()
    }

    fun clearFinderCategories() {
        selectedCategories = emptySet()
        previewLocalRecommendations()
    }

    fun updateFinderFilters(
        maxTime: Int = maxTimeMinutes,
        mode: CombinationMode = combinationMode,
        forTwoDays: Boolean = finderForTwoDays
    ) {
        maxTimeMinutes = maxTime
        combinationMode = mode
        finderForTwoDays = forTwoDays
        previewLocalRecommendations()
    }

    private fun persistCatalog() {
        val defaultIds = repository.getAllRecipes().map { it.id }.toSet()
        val toSave = catalogRecipes.filter { !defaultIds.contains(it.id) }
        settingsStore.saveRecipes(toSave)
    }

    private fun addRecipesToCatalog(recipes: List<Recipe>) {
        var addedAny = false
        recipes.asReversed().forEach { r ->
            if (catalogRecipes.none { it.title.equals(r.title, ignoreCase = true) }) {
                catalogRecipes.add(0, r)
                addedAny = true
            }
        }
        if (addedAny) {
            persistCatalog()
        }
    }

    fun toggleFavorite(recipeId: String) {
        favoriteRecipeIds = if (favoriteRecipeIds.contains(recipeId)) {
            favoriteRecipeIds - recipeId
        } else {
            favoriteRecipeIds + recipeId
        }
        settingsStore.saveFavoriteIds(favoriteRecipeIds)
    }

    fun isFavorite(recipeId: String): Boolean = favoriteRecipeIds.contains(recipeId)

    private fun previewLocalRecommendations() {
        recommendedRecipes = repository.recommendLocalRecipes(
            maxTimeMinutes = maxTimeMinutes,
            categories = selectedCategories,
            mode = combinationMode,
            household = household,
            forTwoDays = finderForTwoDays,
            count = requestedRecipeCount
        )
        isRecommendedFromAi = false
    }

    private fun buildSiteSearchQuery(): String {
        val custom = finderCustomQuery.trim()
        if (custom.isNotEmpty()) return custom
        if (selectedCategories.isNotEmpty()) {
            return selectedCategories.joinToString(" ") {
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
        }
        return "ужин"
    }

    fun runFinderSearch() {
        if (finderUseWebsiteSearch) {
            runSiteRecipeSearch(append = false)
        } else {
            runAiRecommendation()
        }
    }

    private fun runSiteRecipeSearch(append: Boolean) {
        activeAiJob?.cancel()
        val nextPage = if (append) currentSiteSearchPage + 1 else 1
        if (append) {
            isLoadingMoreRecipes = true
        } else {
            isAiGenerating = true
        }
        aiStatusMessage = null
        aiStatusIsError = false

        val baseUrl = priceApiSettings.baseUrl.ifBlank {
            com.example.a1.service.RecipeSearchClient.DEFAULT_VERCEL_URL
        }
        val defaultStore = if (singleStoreMode) singleStoreName else selectedStores.firstOrNull() ?: "Евроопт"
        val excludeTitles = if (append) recommendedRecipes.map { it.title } else emptyList()

        activeAiJob = viewModelScope.launch {
            val outcome = repository.recommendRealRecipesSmart(
                baseUrl = baseUrl,
                settings = aiSettings,
                foodProfile = foodProfile,
                household = household,
                maxTimeMinutes = maxTimeMinutes,
                categories = selectedCategories,
                mode = combinationMode,
                forTwoDays = finderForTwoDays,
                count = requestedRecipeCount,
                customQuery = finderCustomQuery,
                defaultStore = defaultStore,
                page = nextPage,
                excludeTitles = excludeTitles
            )
            if (outcome.data.isNotEmpty()) {
                currentSiteSearchPage = nextPage
                isRecommendedFromAi = outcome.isFromAi
                isRecommendedFromSite = true
                if (append) {
                    val existingIds = recommendedRecipes.map { it.id }.toSet()
                    val unique = outcome.data.filter { !existingIds.contains(it.id) }
                    if (unique.isNotEmpty()) {
                        recommendedRecipes = recommendedRecipes + unique
                        addRecipesToCatalog(unique)
                    } else {
                        aiStatusMessage = "Новых рецептов по этим параметрам больше не нашлось."
                        aiStatusIsError = false
                    }
                } else {
                    recommendedRecipes = outcome.data
                    addRecipesToCatalog(outcome.data)
                }
            } else {
                aiStatusMessage = outcome.errorMessage ?: "На сайте ничего не нашлось. Попробуйте уточнить запрос."
                aiStatusIsError = outcome.errorMessage != null
            }
            isAiGenerating = false
            isLoadingMoreRecipes = false
        }
    }

    fun runAiRecommendation() {
        activeAiJob?.cancel()
        if (!aiSettings.isConfigured) {
            previewLocalRecommendations()
            aiStatusMessage = "Нейросеть не подключена. Показаны ${recommendedRecipes.size} рецептов из локального каталога."
            aiStatusIsError = false
            return
        }

        isAiGenerating = true
        isLoadingMoreRecipes = false
        aiStatusMessage = null
        aiStatusIsError = false
        activeAiJob = viewModelScope.launch {
            val outcome = repository.recommendRecipesWithAi(
                settings = aiSettings,
                foodProfile = foodProfile,
                household = household,
                maxTimeMinutes = maxTimeMinutes,
                categories = selectedCategories,
                mode = combinationMode,
                selectedStores = selectedStores.toList(),
                forTwoDays = finderForTwoDays,
                count = requestedRecipeCount,
                customQuery = finderCustomQuery
            )
            recommendedRecipes = outcome.data
            isRecommendedFromAi = outcome.isFromAi
            if (outcome.isFromAi) {
                addRecipesToCatalog(outcome.data)
            } else if (outcome.errorMessage != null) {
                aiStatusMessage = "${outcome.errorMessage} Показаны рецепты из локального каталога."
                aiStatusIsError = true
            }
            isAiGenerating = false
        }
    }

    fun loadMoreRecommendations() {
        if (isLoadingMoreRecipes || isAiGenerating) return
        if (finderUseWebsiteSearch) {
            runSiteRecipeSearch(append = true)
            return
        }
        val existingTitles = recommendedRecipes.map { it.title }
        if (!aiSettings.isConfigured) {
            val more = repository.recommendLocalRecipes(
                maxTimeMinutes = maxTimeMinutes,
                categories = selectedCategories,
                mode = combinationMode,
                household = household,
                forTwoDays = finderForTwoDays,
                count = requestedRecipeCount
            ).filter { candidate -> existingTitles.none { it.equals(candidate.title, ignoreCase = true) } }
            recommendedRecipes = recommendedRecipes + more
            if (more.isEmpty()) {
                aiStatusMessage = "В локальном каталоге закончились новые блюда — подключите нейросеть (⚙)."
                aiStatusIsError = false
            }
            return
        }

        isLoadingMoreRecipes = true
        aiStatusMessage = null
        aiStatusIsError = false
        activeAiJob = viewModelScope.launch {
            val outcome = repository.recommendRecipesWithAi(
                settings = aiSettings,
                foodProfile = foodProfile,
                household = household,
                maxTimeMinutes = maxTimeMinutes,
                categories = selectedCategories,
                mode = combinationMode,
                selectedStores = selectedStores.toList(),
                forTwoDays = finderForTwoDays,
                count = requestedRecipeCount,
                customQuery = finderCustomQuery,
                excludeTitles = existingTitles
            )
            if (outcome.isFromAi) {
                val uniqueNew = outcome.data.filter { candidate ->
                    existingTitles.none { it.equals(candidate.title, ignoreCase = true) }
                }
                if (uniqueNew.isNotEmpty()) {
                    recommendedRecipes = recommendedRecipes + uniqueNew
                    addRecipesToCatalog(uniqueNew)
                } else {
                    aiStatusMessage = "Нейросеть не предложила новых уникальных блюд. Попробуйте уточнить запрос."
                    aiStatusIsError = false
                }
            } else if (outcome.errorMessage != null) {
                aiStatusMessage = outcome.errorMessage
                aiStatusIsError = true
            }
            isLoadingMoreRecipes = false
        }
    }

    fun generateAiWeeklyPlan() {
        activeAiJob?.cancel()
        isAiGenerating = true
        aiStatusMessage = null
        aiStatusIsError = false
        val baseUrl = priceApiSettings.baseUrl.ifBlank {
            com.example.a1.service.RecipeSearchClient.DEFAULT_VERCEL_URL
        }
        val defaultStore = if (singleStoreMode) singleStoreName else selectedStores.firstOrNull() ?: "Евроопт"
        val previousTitles = weeklyPlan
            .flatMap { listOfNotNull(it.breakfast?.title, it.lunch?.title, it.dinner?.title) }
            .map { it.removePrefix("С собой: ").trim() }
            .filter { it.isNotBlank() }
            .distinct()

        activeAiJob = viewModelScope.launch {
            val outcome = repository.generateRealWeeklyMenuSmart(
                baseUrl = baseUrl,
                settings = aiSettings,
                foodProfile = foodProfile,
                household = household,
                weeklySettings = weeklySettings,
                defaultStore = defaultStore,
                excludeTitles = previousTitles
            )
            if (outcome.data.isNotEmpty()) {
                weeklyPlan.clear()
                weeklyPlan.addAll(outcome.data)
                settingsStore.saveWeeklyPlan(weeklyPlan.toList())
                val allMeals = outcome.data.flatMap { listOfNotNull(it.breakfast, it.lunch, it.dinner) }
                    .filter { !it.title.startsWith("С собой:") }
                addRecipesToCatalog(allMeals)
                refreshShoppingList()
                aiStatusMessage = if (outcome.isFromAi) {
                    "Новое меню на неделю собрано!"
                } else {
                    "Меню на неделю обновлено!"
                }
                aiStatusIsError = false
            } else {
                aiStatusMessage = outcome.errorMessage ?: "Не удалось загрузить меню с сайта."
                aiStatusIsError = true
            }
            isAiGenerating = false
        }
    }

    fun clearWeeklyPlan() {
        weeklyPlan.clear()
        settingsStore.saveWeeklyPlan(emptyList())
        refreshShoppingList()
        aiStatusMessage = "Меню очищено."
        aiStatusIsError = false
    }

    fun regenerateLocalWeeklyPlan() {
        generateAiWeeklyPlan()
    }

    fun requestAddToMenu(recipe: Recipe) {
        recipePendingMenuAdd = recipe
    }

    fun setMeal(dayName: String, slot: MealSlot, recipe: Recipe?) {
        if (weeklyPlan.isEmpty()) {
            val days = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
            weeklyPlan.addAll(days.map { WeeklyDayPlan(dayName = it) })
        }
        val index = weeklyPlan.indexOfFirst { it.dayName == dayName }
        if (index != -1) {
            weeklyPlan[index] = weeklyPlan[index].withMeal(slot, recipe)
            settingsStore.saveWeeklyPlan(weeklyPlan.toList())
            refreshShoppingList()
            if (recipe != null) {
                aiStatusMessage = "«${recipe.title}» добавлено в ${slot.displayName.lowercase()} ($dayName)."
                aiStatusIsError = false
            }
        }
        recipePendingMenuAdd = null
        mealSlotBeingEdited = null
    }

    fun toggleCatalogCategory(category: RecipeCategory) {
        catalogFilterCategories = if (catalogFilterCategories.contains(category)) {
            catalogFilterCategories - category
        } else {
            catalogFilterCategories + category
        }
    }

    fun getFilteredCatalog(): List<Recipe> {
        val query = catalogSearchQuery.trim().lowercase()
        val byTab = when (catalogSubTab) {
            CatalogFilterTab.ALL -> catalogRecipes.toList()
            CatalogFilterTab.FAVORITES -> catalogRecipes.filter { favoriteRecipeIds.contains(it.id) }
            CatalogFilterTab.NEW_AI -> catalogRecipes
                .filter { it.isFromAi }
                .sortedByDescending { it.createdAtMillis }
        }
        return byTab.filter { recipe ->
            val matchesQuery = query.isEmpty() ||
                recipe.title.lowercase().contains(query) ||
                recipe.description.lowercase().contains(query) ||
                recipe.ingredients.any { it.name.lowercase().contains(query) }
            val matchesCat = catalogFilterCategories.isEmpty() ||
                catalogFilterCategories.contains(recipe.category)
            val matchesTime = catalogMaxTimeMinutes == null ||
                recipe.cookingTimeMinutes <= catalogMaxTimeMinutes!!
            matchesQuery && matchesCat && matchesTime
        }
    }

    fun importRecipeFromUrl(url: String) {
        urlImportJob?.cancel()
        isImportingUrl = true
        urlImportMessage = null
        urlImportIsError = false
        val defaultStore = selectedStores.firstOrNull() ?: "Евроопт"
        urlImportJob = viewModelScope.launch {
            val result = repository.importRecipeFromUrl(url, defaultStore)
            result.fold(
                onSuccess = { recipe ->
                    catalogRecipes.add(0, recipe)
                    persistCatalog()
                    urlImportIsError = false
                    val photoText = if (recipe.imageUrl.isNotBlank()) " • фото загружено" else ""
                    urlImportMessage = "Добавлен рецепт: «${recipe.title}» (${recipe.ingredients.size} ингр.$photoText)"
                },
                onFailure = { err ->
                    urlImportIsError = true
                    urlImportMessage = err.localizedMessage ?: "Не удалось распарсить ссылку."
                }
            )
            isImportingUrl = false
        }
    }

    fun openImportDialog() {
        importErrorMessage = null
        isImportDialogOpen = true
    }

    fun closeImportDialog() {
        importErrorMessage = null
        isImportDialogOpen = false
    }

    fun previewImportFromRawText(rawText: String) {
        val result = ShareExportHelper.parseSharePayload(rawText)
        result.fold(
            onSuccess = { payload ->
                importErrorMessage = null
                isImportDialogOpen = false
                pendingImportPreview = payload
            },
            onFailure = { error ->
                importErrorMessage = error.localizedMessage ?: "Не удалось распознать данные импорта."
            }
        )
    }

    fun cancelPendingImport() {
        pendingImportPreview = null
    }

    fun applyPendingImport(alsoSaveRecipesToCatalog: Boolean = true) {
        val payload = pendingImportPreview ?: return
        when (payload.type) {
            SharePayloadType.WEEKLY_MENU -> {
                val plan = payload.weeklyPlan.orEmpty()
                if (plan.isNotEmpty()) {
                    weeklyPlan.clear()
                    weeklyPlan.addAll(plan)
                    settingsStore.saveWeeklyPlan(weeklyPlan.toList())
                    payload.household?.let { updateHousehold(it) }
                    if (alsoSaveRecipesToCatalog) {
                        val allMeals = plan.flatMap { listOfNotNull(it.breakfast, it.lunch, it.dinner) }
                        addRecipesToCatalog(allMeals)
                    }
                    refreshShoppingList()
                    selectedTab = AppTab.WEEKLY_PLAN
                    aiStatusMessage = "Импортировано меню на неделю (${plan.size} дн.)."
                    aiStatusIsError = false
                }
            }
            SharePayloadType.RECIPE -> {
                payload.recipe?.let { recipe ->
                    addRecipesToCatalog(listOf(recipe))
                    selectedRecipeDetail = recipe
                    selectedTab = AppTab.CATALOG
                    aiStatusMessage = "Рецепт «${recipe.title}» добавлен в каталог!"
                    aiStatusIsError = false
                }
            }
        }
        pendingImportPreview = null
    }

    fun toggleSingleStoreMode(enabled: Boolean) {
        singleStoreMode = enabled
        settingsStore.saveSingleStoreMode(enabled)
        if (enabled && !selectedStores.contains(singleStoreName)) {
            singleStoreName = selectedStores.firstOrNull() ?: "Евроопт"
            settingsStore.saveSingleStoreName(singleStoreName)
        }
        refreshShoppingList()
    }

    fun selectSingleStore(store: String) {
        singleStoreName = store
        settingsStore.saveSingleStoreName(store)
        refreshShoppingList()
    }

    fun openVariantPicker(item: IngredientItem) {
        ingredientBeingPicked = item
        variantErrorMessage = null
        val localDefaults = ProductVariantCatalog.getDefaultVariants(
            ingredientName = item.name,
            fallbackPrice = item.estimatedPriceByn,
            fallbackStore = item.storeName
        )
        activeVariants = localDefaults

        if (priceApiSettings.isReady) {
            fetchVariantsJob?.cancel()
            isLoadingVariants = true
            val stores = if (singleStoreMode) listOf(singleStoreName) else selectedStores.toList()
            fetchVariantsJob = viewModelScope.launch {
                val res = priceApiClient.fetchVariants(priceApiSettings, item.name, stores)
                res.fold(
                    onSuccess = { remote ->
                        if (remote.isNotEmpty()) {
                            activeVariants = (remote + localDefaults).distinctBy {
                                "${it.brand.lowercase()}|${it.title.lowercase()}"
                            }
                        }
                    },
                    onFailure = { err ->
                        variantErrorMessage = "${err.localizedMessage ?: "Ошибка сервера цен"} (показана локальная база)"
                    }
                )
                isLoadingVariants = false
            }
        }
    }

    fun closeVariantPicker() {
        fetchVariantsJob?.cancel()
        isLoadingVariants = false
        variantErrorMessage = null
        ingredientBeingPicked = null
    }

    fun loadVariantsWithAi() {
        val item = ingredientBeingPicked ?: return
        fetchVariantsJob?.cancel()
        isLoadingVariants = true
        variantErrorMessage = null
        fetchVariantsJob = viewModelScope.launch {
            val result = repository.fetchProductVariantsWithAi(
                settings = aiSettings,
                ingredientName = item.name,
                selectedStores = selectedStores.toList()
            )
            result.fold(
                onSuccess = { list ->
                    activeVariants = list
                },
                onFailure = { error ->
                    variantErrorMessage = error.localizedMessage ?: "Не удалось загрузить варианты."
                }
            )
            isLoadingVariants = false
        }
    }

    fun selectProductVariant(item: IngredientItem, variant: ProductVariant, flavorNote: String) {
        val key = ProductVariantCatalog.normalizeKey(item.name)
        val pref = SavedProductPreference(
            normalizedKey = key,
            variant = variant,
            flavorNote = flavorNote.trim()
        )
        val updated = productPreferences.toMutableMap().apply {
            put(key, pref)
        }
        productPreferences = updated
        settingsStore.saveProductPreferences(updated)
        refreshShoppingList()
        closeVariantPicker()
        aiStatusMessage = "Запомнили выбор для «${item.name}»: ${variant.brand}"
        aiStatusIsError = false
    }

    fun clearProductPreference(item: IngredientItem) {
        val key = ProductVariantCatalog.normalizeKey(item.name)
        if (productPreferences.containsKey(key)) {
            val updated = productPreferences.toMutableMap().apply { remove(key) }
            productPreferences = updated
            settingsStore.saveProductPreferences(updated)
            refreshShoppingList()
        }
        closeVariantPicker()
    }

    fun getPreferenceFor(ingredientName: String): SavedProductPreference? {
        return productPreferences[ProductVariantCatalog.normalizeKey(ingredientName)]
    }

    fun refreshShoppingList() {
        val items = mutableListOf<IngredientItem>()
        for (day in weeklyPlan) {
            day.breakfast?.ingredients?.let { items.addAll(it) }
            day.lunch?.ingredients?.let { items.addAll(it) }
            day.dinner?.ingredients?.let { items.addAll(it) }
        }
        val filtered = items
            .filter { item ->
                singleStoreMode || selectedStores.contains(item.storeName) || selectedStores.isEmpty()
            }
            .distinctBy { ProductVariantCatalog.normalizeKey(it.name) }
            .map { item ->
                val normalized = ProductVariantCatalog.normalizeKey(item.name)
                val pref = productPreferences[normalized]
                val basePrice = pref?.variant?.priceByn ?: item.estimatedPriceByn
                val effectiveStore = if (singleStoreMode) {
                    singleStoreName
                } else {
                    pref?.variant?.storeName ?: item.storeName
                }
                val adjustedPrice = if (singleStoreMode) {
                    val sourceStore = pref?.variant?.storeName ?: item.storeName
                    val factor = StoreConstants.multiplierFor(effectiveStore) /
                        StoreConstants.multiplierFor(sourceStore)
                    ((basePrice * factor) * 100).toInt() / 100.0
                } else {
                    basePrice
                }
                item.copy(
                    storeName = effectiveStore,
                    estimatedPriceByn = adjustedPrice,
                    selectedBrandLabel = pref?.variant?.displayTitle.orEmpty(),
                    flavorNote = pref?.flavorNote.orEmpty(),
                    isPreferred = pref != null,
                    isBought = boughtItemNames.contains(normalized)
                )
            }

        shoppingList.clear()
        shoppingList.addAll(filtered)
    }

    fun toggleBoughtStatus(ingredientId: String) {
        val index = shoppingList.indexOfFirst { it.id == ingredientId }
        if (index != -1) {
            val old = shoppingList[index]
            val newBought = !old.isBought
            val key = ProductVariantCatalog.normalizeKey(old.name)
            if (newBought) {
                boughtItemNames.add(key)
            } else {
                boughtItemNames.remove(key)
            }
            shoppingList[index] = old.copy(isBought = newBought)
        }
    }

    fun getTotalWeeklyPriceByn(): Double = shoppingList.sumOf { it.estimatedPriceByn }

    fun getStorePriceSummary(): Map<String, Double> {
        if (singleStoreMode) {
            val baseTotal = shoppingList.sumOf { item ->
                item.estimatedPriceByn / StoreConstants.multiplierFor(item.storeName)
            }
            return availableStores.associateWith { store ->
                ((baseTotal * StoreConstants.multiplierFor(store)) * 100).toInt() / 100.0
            }.entries.sortedBy { it.value }.associate { it.key to it.value }
        }
        val map = linkedMapOf<String, Double>()
        for (item in shoppingList) {
            if (selectedStores.contains(item.storeName)) {
                map[item.storeName] = (map[item.storeName] ?: 0.0) + item.estimatedPriceByn
            }
        }
        return map
    }
}
