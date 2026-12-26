package com.example.a1.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.a1.BuildConfig
import com.example.a1.model.AppTab
import com.example.a1.model.CatalogFilterTab
import com.example.a1.model.CombinationMode
import com.example.a1.model.HouseholdProfile
import com.example.a1.model.MealSlot
import com.example.a1.model.Recipe
import com.example.a1.model.RecipeCategory
import com.example.a1.model.WeeklyMenuSettings
import com.example.a1.service.AppUpdateInfo
import com.example.a1.util.ShareExportHelper
import java.util.Locale

private fun formatByn(amount: Double): String = String.format(Locale.US, "%.2f", amount)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodAppScreen(viewModel: FoodViewModel) {
    val isAiReady = viewModel.aiSettings.isConfigured
    val context = LocalContext.current

    val exportMenuLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = ShareExportHelper.encodeWeeklyMenu(viewModel.weeklyPlan, viewModel.household)
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(json.toByteArray(Charsets.UTF_8))
                }
            }
        }
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            }.getOrNull().orEmpty()
            viewModel.previewImportFromRawText(content)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Жрачка 🍳",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.openSettings() }) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Настройки"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = viewModel.selectedTab == tab,
                        onClick = { viewModel.selectedTab = tab },
                        icon = {
                            Icon(
                                imageVector = when (tab) {
                                    AppTab.FINDER -> Icons.Default.AutoAwesome
                                    AppTab.CATALOG -> Icons.AutoMirrored.Filled.MenuBook
                                    AppTab.WEEKLY_PLAN -> Icons.Default.DateRange
                                    AppTab.SHOPPING_LIST -> Icons.Default.ShoppingCart
                                },
                                contentDescription = tab.title
                            )
                        },
                        label = {
                            Text(
                                text = tab.title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
        ) {
            viewModel.aiStatusMessage?.let { message ->
                LaunchedEffect(message, viewModel.aiStatusIsError) {
                    delay(if (viewModel.aiStatusIsError) 7000L else 4500L)
                    viewModel.dismissStatusMessage()
                }
                StatusBanner(
                    message = message,
                    isError = viewModel.aiStatusIsError,
                    showSettingsAction = viewModel.aiStatusIsError,
                    onOpenSettings = { viewModel.openSettings() },
                    onDismiss = { viewModel.dismissStatusMessage() }
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when (viewModel.selectedTab) {
                    AppTab.FINDER -> FinderTabContent(viewModel = viewModel)
                    AppTab.CATALOG -> CatalogTabContent(viewModel = viewModel)
                    AppTab.WEEKLY_PLAN -> WeeklyPlanTabContent(
                        viewModel = viewModel,
                        onShareMenu = {
                            val text = ShareExportHelper.buildShareTextForMenu(
                                viewModel.weeklyPlan,
                                viewModel.household
                            )
                            ShareExportHelper.sharePlainText(context, "Меню на неделю — Жрачка", text)
                        },
                        onExportMenuFile = {
                            exportMenuLauncher.launch("zhrachka_menu.json")
                        },
                        onOpenImport = {
                            viewModel.openImportDialog()
                        }
                    )
                    AppTab.SHOPPING_LIST -> ShoppingListTabContent(viewModel = viewModel)
                }
            }
        }
    }

    viewModel.selectedRecipeDetail?.let { recipe ->
        RecipeDetailDialog(
            recipe = recipe,
            isFavorite = viewModel.isFavorite(recipe.id),
            onToggleFavorite = { viewModel.toggleFavorite(recipe.id) },
            onShareRecipe = {
                val text = ShareExportHelper.buildShareTextForRecipe(recipe)
                ShareExportHelper.sharePlainText(context, "Рецепт: ${recipe.title}", text)
            },
            onAddToMenu = {
                viewModel.selectedRecipeDetail = null
                viewModel.requestAddToMenu(recipe)
            },
            onDismiss = { viewModel.selectedRecipeDetail = null }
        )
    }

    if (viewModel.isImportDialogOpen) {
        ImportMenuOrRecipeDialog(
            errorMessage = viewModel.importErrorMessage,
            onPickJsonFile = {
                importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onPreviewText = { raw -> viewModel.previewImportFromRawText(raw) },
            onDismiss = { viewModel.closeImportDialog() }
        )
    }

    viewModel.pendingImportPreview?.let { payload ->
        ImportPreviewDialog(
            payload = payload,
            onConfirmApply = { saveToCatalog -> viewModel.applyPendingImport(saveToCatalog) },
            onDismiss = { viewModel.cancelPendingImport() }
        )
    }

    viewModel.ingredientBeingPicked?.let { ingredient ->
        ProductVariantPickerDialog(
            ingredient = ingredient,
            variants = viewModel.activeVariants,
            currentPreference = viewModel.getPreferenceFor(ingredient.name),
            isLoadingAi = viewModel.isLoadingVariants,
            errorMessage = viewModel.variantErrorMessage,
            onLoadWithAi = { viewModel.loadVariantsWithAi() },
            onSelectVariant = { variant, flavor ->
                viewModel.selectProductVariant(ingredient, variant, flavor)
            },
            onClearPreference = { viewModel.clearProductPreference(ingredient) },
            onDismiss = { viewModel.closeVariantPicker() }
        )
    }

    viewModel.recipePendingMenuAdd?.let { recipe ->
        val dayNames = if (viewModel.weeklyPlan.isNotEmpty()) {
            viewModel.weeklyPlan.map { it.dayName }
        } else {
            listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")
        }
        DayAndMealPickerDialog(
            recipeTitle = recipe.title,
            days = dayNames,
            onSelect = { day, slot ->
                viewModel.setMeal(day, slot, recipe)
            },
            onDismiss = { viewModel.recipePendingMenuAdd = null }
        )
    }

    viewModel.mealSlotBeingEdited?.let { (dayName, slot) ->
        val currentRecipe = viewModel.weeklyPlan.find { it.dayName == dayName }?.mealFor(slot)
        MealSlotEditorDialog(
            dayName = dayName,
            slot = slot,
            currentRecipe = currentRecipe,
            catalogRecipes = viewModel.catalogRecipes,
            onPickRecipe = { recipe ->
                viewModel.setMeal(dayName, slot, recipe)
            },
            onClearMeal = {
                viewModel.setMeal(dayName, slot, null)
            },
            onDismiss = { viewModel.mealSlotBeingEdited = null }
        )
    }

    if (viewModel.isWeeklySettingsOpen) {
        WeeklyMenuSettingsDialog(
            weeklySettings = viewModel.weeklySettings,
            household = viewModel.household,
            onUpdateWeekly = { viewModel.updateWeeklySettings(it) },
            onUpdateHousehold = { viewModel.updateHousehold(it) },
            onRegenerateLocal = {
                viewModel.regenerateLocalWeeklyPlan()
                viewModel.isWeeklySettingsOpen = false
            },
            onDismiss = { viewModel.isWeeklySettingsOpen = false }
        )
    }

    if (viewModel.isSettingsDialogOpen) {
        AiSettingsDialog(
            currentSettings = viewModel.aiSettings,
            currentProfile = viewModel.foodProfile,
            currentPriceApi = viewModel.priceApiSettings,
            isTestingConnection = viewModel.isTestingConnection,
            isTestingPriceServer = viewModel.isTestingPriceServer,
            priceServerTestMessage = viewModel.priceServerTestMessage,
            priceServerTestIsSuccess = viewModel.priceServerTestIsSuccess,
            isFetchingModels = viewModel.isFetchingModels,
            fetchedModels = viewModel.fetchedModels,
            testResultMessage = viewModel.testResultMessage,
            testResultIsSuccess = viewModel.testResultIsSuccess,
            isCheckingUpdate = viewModel.isCheckingUpdate,
            updateStatusMessage = viewModel.updateStatusMessage,
            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
            onTestConnection = { s, p -> viewModel.testAiConnection(s, p) },
            onTestPriceServer = { viewModel.testPriceServer(it) },
            onFetchModels = { viewModel.fetchAvailableModels(it) },
            onClearTestResult = { viewModel.clearTestResult() },
            onSave = { s, p, priceApi -> viewModel.saveAllSettings(s, p, priceApi) },
            onDismiss = { viewModel.closeSettings() }
        )
    }

    viewModel.availableUpdate?.let { update ->
        AppUpdateDialog(
            update = update,
            isDownloading = viewModel.isDownloadingUpdate,
            progress = viewModel.updateDownloadProgress,
            hasDownloadedFile = viewModel.downloadedUpdateFile != null,
            onAction = { viewModel.downloadAndInstallUpdate(context) },
            onDismiss = { viewModel.dismissUpdateDialog() }
        )
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isError: Boolean,
    showSettingsAction: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (isError) Icons.Default.ErrorOutline else Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showSettingsAction) {
                    TextButton(onClick = onOpenSettings) {
                        Text("Настроить", color = contentColor, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Закрыть", color = contentColor)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinderTabContent(viewModel: FoodViewModel) {
    val isAiReady = viewModel.aiSettings.isConfigured

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Free-text AI query / available ingredients card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Запрос или продукты в холодильнике:",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                OutlinedTextField(
                    value = viewModel.finderCustomQuery,
                    onValueChange = { viewModel.finderCustomQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text("Например: курица с овощами и соусом; или есть картошка, фарш, сыр")
                    },
                    minLines = 2,
                    maxLines = 4
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Сколько рецептов выдать:",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${viewModel.requestedRecipeCount} шт",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 5, 6, 8, 10).forEach { count ->
                        FilterChip(
                            selected = viewModel.requestedRecipeCount == count,
                            onClick = { viewModel.requestedRecipeCount = count },
                            label = { Text("$count") }
                        )
                    }
                }
            }
        }

        // Household / portions card
        HouseholdCard(
            household = viewModel.household,
            onChange = { viewModel.updateHousehold(it) }
        )

        // Stores card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storefront, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Магазины в моем городе:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    viewModel.availableStores.forEach { store ->
                        FilterChip(
                            selected = viewModel.selectedStores.contains(store),
                            onClick = { viewModel.toggleStore(store) },
                            label = { Text(store) }
                        )
                    }
                }
            }
        }

        // Time card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Сколько времени есть? (${viewModel.maxTimeMinutes} мин)",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(15, 25, 30, 45, 60).forEach { time ->
                        FilterChip(
                            selected = viewModel.maxTimeMinutes == time,
                            onClick = { viewModel.updateFinderFilters(maxTime = time) },
                            label = { Text("$time мин") }
                        )
                    }
                }
            }
        }

        // Multi-select categories card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Чего хочется? (можно несколько)",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = viewModel.selectedCategories.isEmpty(),
                        onClick = { viewModel.clearFinderCategories() },
                        label = { Text("Любое ⏱") }
                    )
                    RecipeCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = viewModel.selectedCategories.contains(cat),
                            onClick = { viewModel.toggleFinderCategory(cat) },
                            label = { Text("${cat.emoji} ${cat.displayName}") }
                        )
                    }
                }
            }
        }

        // Serving mode + 2 days toggle
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    text = "Способ подачи и режим:",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateFinderFilters(mode = CombinationMode.SINGLE_DISH) }
                ) {
                    RadioButton(
                        selected = viewModel.combinationMode == CombinationMode.SINGLE_DISH,
                        onClick = { viewModel.updateFinderFilters(mode = CombinationMode.SINGLE_DISH) }
                    )
                    Text("Единое готовое блюдо")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateFinderFilters(mode = CombinationMode.HOT_PLUS_SIDE) }
                ) {
                    RadioButton(
                        selected = viewModel.combinationMode == CombinationMode.HOT_PLUS_SIDE,
                        onClick = { viewModel.updateFinderFilters(mode = CombinationMode.HOT_PLUS_SIDE) }
                    )
                    Text("Сборный ужин (Горячее + Гарнир)")
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Готовить на 2 дня",
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Удваивает количество продуктов и цену",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = viewModel.finderForTwoDays,
                        onCheckedChange = { viewModel.updateFinderFilters(forTwoDays = it) }
                    )
                }
            }
        }

        // Action button (always searches real recipes from povar.ru; AI only plans search queries!)
        Button(
            onClick = {
                viewModel.finderUseWebsiteSearch = true
                viewModel.runFinderSearch()
            },
            enabled = !viewModel.isAiGenerating,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            if (viewModel.isAiGenerating) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (isAiReady) "Подбираем рецепты..." else "Ищем рецепты..."
                )
            } else {
                Icon(Icons.Default.AutoAwesome, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Найти ${viewModel.requestedRecipeCount} реальных рецептов",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Results list
        if (viewModel.recommendedRecipes.isNotEmpty()) {
            Text(
                text = "Найденные рецепты (${viewModel.recommendedRecipes.size}):",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            viewModel.recommendedRecipes.forEach { recipe ->
                RecipeCardItem(
                    recipe = recipe,
                    isFavorite = viewModel.isFavorite(recipe.id),
                    onToggleFavorite = { viewModel.toggleFavorite(recipe.id) },
                    onCardClick = { viewModel.selectedRecipeDetail = recipe },
                    onAddToPlanClick = { viewModel.requestAddToMenu(recipe) }
                )
            }

            // "Ещё" button — appends more unique recipes without removing existing ones!
            OutlinedButton(
                onClick = { viewModel.loadMoreRecommendations() },
                enabled = !viewModel.isLoadingMoreRecipes && !viewModel.isAiGenerating,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (viewModel.isLoadingMoreRecipes) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ищем ещё рецепты...")
                } else {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Ещё (+${viewModel.requestedRecipeCount})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun HouseholdCard(
    household: HouseholdProfile,
    onChange: (HouseholdProfile) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "На кого готовим?",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${household.totalPeople} чел (×${String.format(Locale.US, "%.1f", household.portionMultiplier)})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CompactStepper(
                    label = "Мужчины",
                    value = household.menCount,
                    onDecrement = {
                        if (household.menCount > 0 && household.totalPeople > 1) {
                            onChange(household.copy(menCount = household.menCount - 1))
                        }
                    },
                    onIncrement = {
                        onChange(household.copy(menCount = (household.menCount + 1).coerceAtMost(10)))
                    }
                )
                CompactStepper(
                    label = "Женщины",
                    value = household.womenCount,
                    onDecrement = {
                        if (household.womenCount > 0 && household.totalPeople > 1) {
                            onChange(household.copy(womenCount = household.womenCount - 1))
                        }
                    },
                    onIncrement = {
                        onChange(household.copy(womenCount = (household.womenCount + 1).coerceAtMost(10)))
                    }
                )
                CompactStepper(
                    label = "Дети",
                    value = household.childrenCount,
                    onDecrement = {
                        if (household.childrenCount > 0 && household.totalPeople > 1) {
                            onChange(household.copy(childrenCount = household.childrenCount - 1))
                        }
                    },
                    onIncrement = {
                        onChange(household.copy(childrenCount = (household.childrenCount + 1).coerceAtMost(10)))
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactStepper(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Remove, contentDescription = "Уменьшить $label", modifier = Modifier.size(16.dp))
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onIncrement, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Add, contentDescription = "Увеличить $label", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatalogTabContent(viewModel: FoodViewModel) {
    var importUrl by remember { mutableStateOf("") }
    var showUrlImporter by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }

    val activeFilterCount = viewModel.catalogFilterCategories.size +
        (if (viewModel.catalogMaxTimeMinutes != null) 1 else 0)
    val filteredRecipes = viewModel.getFilteredCatalog()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "catalog_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Каталог рецептов (${filteredRecipes.size})",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Поиск по названию, фильтрам или импорт по ссылке",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = { showUrlImporter = !showUrlImporter }) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("URL")
                }
            }
        }

        item(key = "catalog_subtabs") {
            PrimaryTabRow(selectedTabIndex = viewModel.catalogSubTab.ordinal) {
                CatalogFilterTab.entries.forEach { tab ->
                    Tab(
                        selected = viewModel.catalogSubTab == tab,
                        onClick = { viewModel.catalogSubTab = tab },
                        text = { Text(tab.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        if (showUrlImporter) {
            item(key = "catalog_url_importer") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Импорт рецепта с сайта (JSON-LD)",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Вставьте ссылку на страницу рецепта (povar.ru, eda.ru, 1000.menu и др.):",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = importUrl,
                            onValueChange = { importUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("https://...") },
                            singleLine = true
                        )
                        Button(
                            onClick = { viewModel.importRecipeFromUrl(importUrl) },
                            enabled = !viewModel.isImportingUrl && importUrl.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (viewModel.isImportingUrl) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Загружаем рецепт...")
                            } else {
                                Text("Распарсить и добавить в каталог")
                            }
                        }
                        viewModel.urlImportMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (viewModel.urlImportIsError) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }
        }

        item(key = "catalog_search_and_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = viewModel.catalogSearchQuery,
                        onValueChange = { viewModel.catalogSearchQuery = it },
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        placeholder = { Text("Поиск рецептов") },
                        singleLine = true
                    )
                    FilterChip(
                        selected = showFilters || activeFilterCount > 0,
                        onClick = { showFilters = !showFilters },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (activeFilterCount > 0) "Фильтры ($activeFilterCount)" else "Фильтры",
                                maxLines = 1
                            )
                        }
                    )
                }

                if (showFilters) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Категории:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (activeFilterCount > 0) {
                                    TextButton(
                                        onClick = {
                                            viewModel.catalogFilterCategories = emptySet()
                                            viewModel.catalogMaxTimeMinutes = null
                                        }
                                    ) {
                                        Text("Сбросить", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FilterChip(
                                    selected = viewModel.catalogFilterCategories.isEmpty(),
                                    onClick = { viewModel.catalogFilterCategories = emptySet() },
                                    label = { Text("Все") }
                                )
                                RecipeCategory.entries.forEach { cat ->
                                    FilterChip(
                                        selected = viewModel.catalogFilterCategories.contains(cat),
                                        onClick = { viewModel.toggleCatalogCategory(cat) },
                                        label = { Text("${cat.emoji} ${cat.displayName}") }
                                    )
                                }
                            }
                            Text(
                                text = "Время:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(null to "Любое", 20 to "≤ 20 мин", 30 to "≤ 30 мин", 45 to "≤ 45 мин").forEach { (limit, label) ->
                                    FilterChip(
                                        selected = viewModel.catalogMaxTimeMinutes == limit,
                                        onClick = { viewModel.catalogMaxTimeMinutes = limit },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (filteredRecipes.isEmpty()) {
            item(key = "catalog_empty") {
                Text(
                    text = "По таким фильтрам ничего не найдено.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        } else {
            items(items = filteredRecipes, key = { it.id }) { recipe ->
                RecipeCardItem(
                    recipe = recipe,
                    isFavorite = viewModel.isFavorite(recipe.id),
                    onToggleFavorite = { viewModel.toggleFavorite(recipe.id) },
                    onCardClick = { viewModel.selectedRecipeDetail = recipe },
                    onAddToPlanClick = { viewModel.requestAddToMenu(recipe) }
                )
            }
        }
    }
}

@Composable
fun WeeklyPlanTabContent(
    viewModel: FoodViewModel,
    onShareMenu: () -> Unit,
    onExportMenuFile: () -> Unit,
    onOpenImport: () -> Unit
) {
    val weekly = viewModel.weeklySettings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Меню на неделю 📅",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = buildString {
                        append("Семья: ${viewModel.household.summaryText}")
                        if (weekly.allowRepeatingBreakfasts) append(" • простые завтраки")
                        if (weekly.workLunchNoCooking) append(" • обед без готовки")
                        if (weekly.cookForTwoDays) append(" • ужин на 2 дня")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.isWeeklySettingsOpen = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Настройки")
                    }
                    Button(
                        onClick = { viewModel.generateAiWeeklyPlan() },
                        enabled = !viewModel.isAiGenerating,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (viewModel.isAiGenerating) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Генерация...")
                        } else {
                            Text("🤖 ИИ Меню")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onShareMenu,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Поделиться", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onExportMenuFile,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Экспорт", fontSize = 11.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenImport,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Импорт", fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }

        if (viewModel.weeklyPlan.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DateRange,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Меню пока пустое",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Нажмите кнопку ниже, чтобы сгенерировать новое разнообразное меню на всю неделю (завтрак, обед и ужин).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = { viewModel.generateAiWeeklyPlan() },
                        enabled = !viewModel.isAiGenerating,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (viewModel.isAiGenerating) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Генерируем меню...")
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Сгенерировать меню на неделю")
                        }
                    }
                }
            }
        } else {
            viewModel.weeklyPlan.forEach { dayPlan ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dayPlan.dayName,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Итого: ${formatByn(dayPlan.totalPriceByn)} BYN",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        MealSlot.entries.forEach { slot ->
                            val recipe = dayPlan.mealFor(slot)
                            MealRowItem(
                                label = slot.displayName,
                                recipe = recipe,
                                onClick = { recipe?.let { viewModel.selectedRecipeDetail = it } },
                                onEditClick = { viewModel.mealSlotBeingEdited = dayPlan.dayName to slot }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MealRowItem(
    label: String,
    recipe: Recipe?,
    onClick: () -> Unit,
    onEditClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = recipe != null, onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = recipe?.title ?: "Не выбрано",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (recipe != null) FontWeight.Medium else FontWeight.Normal,
                color = if (recipe != null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (recipe != null) {
                Text(
                    text = if (recipe.cookingTimeMinutes == 0) "без готовки" else "${recipe.cookingTimeMinutes} мин",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onEditClick, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Изменить $label",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

/**
 * ЕДИНЫЙ прокручиваемый LazyColumn — теперь листается вся страница целиком!
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShoppingListTabContent(viewModel: FoodViewModel) {
    val totalWeeklyPrice by remember {
        derivedStateOf { viewModel.getTotalWeeklyPriceByn() }
    }
    val storeTotals by remember {
        derivedStateOf { viewModel.getStorePriceSummary() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "shop_summary") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Сводная корзина на неделю 🛒",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Text(
                        text = "Семья: ${viewModel.household.summaryText} • магазины вашего города",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Итоговая сумма: ${formatByn(totalWeeklyPrice)} BYN",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    if (viewModel.priceApiSettings.isReady) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { viewModel.syncPricesFromServer() },
                            enabled = !viewModel.isSyncingPrices,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (viewModel.isSyncingPrices) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Обновляем цены с сервера...")
                            } else {
                                Text("Обновить цены с сервера")
                            }
                        }
                    }
                }
            }
        }

        item(key = "shop_stores") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Single-store toggle card ("Всё в одном магазине")
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Всё в одном магазине",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (viewModel.singleStoreMode) {
                                        "Все продукты покупаем в «${viewModel.singleStoreName}»"
                                    } else {
                                        "Раскидывать продукты по разным сетям"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = viewModel.singleStoreMode,
                                onCheckedChange = { viewModel.toggleSingleStoreMode(it) }
                            )
                        }

                        if (viewModel.singleStoreMode) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                viewModel.availableStores.forEach { store ->
                                    FilterChip(
                                        selected = viewModel.singleStoreName == store,
                                        onClick = { viewModel.selectSingleStore(store) },
                                        label = { Text(store) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (!viewModel.singleStoreMode) {
                    Text("Магазины в вашем городе:", fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        viewModel.availableStores.forEach { store ->
                            FilterChip(
                                selected = viewModel.selectedStores.contains(store),
                                onClick = { viewModel.toggleStore(store) },
                                label = { Text(store) }
                            )
                        }
                    }
                }
            }
        }

        if (storeTotals.isNotEmpty()) {
            item(key = "shop_totals") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (viewModel.singleStoreMode) {
                            "Сравнение всей корзины (ориентировочно):"
                        } else {
                            "Цены по магазинам:"
                        },
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val minPrice = storeTotals.values.minOrNull()
                        storeTotals.forEach { (store, price) ->
                            val isSelectedSingle = viewModel.singleStoreMode && viewModel.singleStoreName == store
                            val isCheapest = viewModel.singleStoreMode && price == minPrice
                            Surface(
                                color = if (isSelectedSingle) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                shape = RoundedCornerShape(8.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier.clickable(enabled = viewModel.singleStoreMode) {
                                    viewModel.selectSingleStore(store)
                                }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (isCheapest) "★ $store" else store,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelectedSingle) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    Text(
                                        text = "${formatByn(price)} BYN",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelectedSingle) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "shop_ingredients_header") {
            Text(
                text = "Ингредиенты для покупки (${viewModel.shoppingList.size}):",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (viewModel.shoppingList.isEmpty()) {
            item(key = "shop_empty") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Список покупок пока пуст",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Сгенерируйте меню на вкладке «Меню недели», чтобы здесь появились продукты.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(onClick = { viewModel.selectedTab = AppTab.WEEKLY_PLAN }) {
                            Text("Перейти к меню недели")
                        }
                    }
                }
            }
        } else {
            items(items = viewModel.shoppingList, key = { it.id }) { item ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openVariantPicker(item) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = item.isBought,
                        onCheckedChange = { viewModel.toggleBoughtStatus(item.id) }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.isPreferred) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "Любимая марка",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = item.name,
                                fontWeight = FontWeight.Medium,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (item.selectedBrandLabel.isNotBlank()) {
                            Text(
                                text = buildString {
                                    append(item.selectedBrandLabel)
                                    if (item.flavorNote.isNotBlank()) append(" • ${item.flavorNote}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "${item.storeName} | ${item.amount} • нажми для выбора марки",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${formatByn(item.estimatedPriceByn)} BYN",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun AppUpdateDialog(
    update: AppUpdateInfo,
    isDownloading: Boolean,
    progress: Float,
    hasDownloadedFile: Boolean,
    onAction: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Доступно обновление v${update.versionName}",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Текущая версия: v${BuildConfig.VERSION_NAME}" +
                        if (update.sizeMbText.isNotBlank()) " • Размер: ${update.sizeMbText}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (update.releaseNotes.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = update.releaseNotes,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp)
                        )
                    }
                }
                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "Загрузка: ${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAction,
                enabled = !isDownloading
            ) {
                Text(
                    when {
                        isDownloading -> "Загрузка..."
                        hasDownloadedFile -> "Установить"
                        else -> "Обновить"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDownloading) {
                Text("Позже")
            }
        }
    )
}

@Composable
fun RecipeCardItem(
    recipe: Recipe,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onCardClick: () -> Unit,
    onAddToPlanClick: () -> Unit
) {
    val totalPrice = remember(recipe.ingredients) {
        recipe.ingredients.sumOf { it.estimatedPriceByn }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick() }
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            if (recipe.imageUrl.isNotBlank()) {
                RemoteRecipeImage(
                    url = recipe.imageUrl,
                    contentDescription = recipe.title,
                    height = 150.dp
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = recipe.title,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (onToggleFavorite != null) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "В любимые",
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (recipe.cookingTimeMinutes == 0) "без готовки" else "⏱ ${recipe.cookingTimeMinutes} мин",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = recipe.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${recipe.category.emoji} ${recipe.category.displayName}" +
                            if (recipe.isForTwoDays) " • на 2 дня" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Ингр.: ${recipe.ingredients.size} шт (~${formatByn(totalPrice)} BYN)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onAddToPlanClick,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("В меню", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun RecipeDetailDialog(
    recipe: Recipe,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onShareRecipe: () -> Unit,
    onAddToMenu: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(recipe.title, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${recipe.cookingTimeMinutes} мин | ~${recipe.calories} ккал | ${recipe.servings} порц." +
                            if (recipe.isForTwoDays) " (на 2 дня)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onShareRecipe, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Поделиться рецептом",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "В любимые",
                        tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (recipe.imageUrl.isNotBlank()) {
                    RemoteRecipeImage(
                        url = recipe.imageUrl,
                        contentDescription = recipe.title,
                        height = 170.dp
                    )
                }
                Text(recipe.description, style = MaterialTheme.typography.bodyMedium)

                if (!recipe.hotComponentTitle.isNullOrBlank() || !recipe.sideComponentTitle.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            recipe.hotComponentTitle?.let {
                                Text("Горячее: $it", style = MaterialTheme.typography.bodySmall)
                            }
                            recipe.sideComponentTitle?.let {
                                Text("Гарнир: $it", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                if (recipe.ingredients.isNotEmpty()) {
                    Text("🛒 Необходимые продукты:", fontWeight = FontWeight.Bold)
                    recipe.ingredients.forEach { ing ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "• ${ing.name} (${ing.amount})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${formatByn(ing.estimatedPriceByn)} BYN",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                if (recipe.steps.isNotEmpty()) {
                    Text("👨‍🍳 Шаги приготовления:", fontWeight = FontWeight.Bold)
                    recipe.steps.forEachIndexed { index, step ->
                        Text("${index + 1}. $step", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Закрыть")
            }
        },
        dismissButton = {
            TextButton(onClick = onAddToMenu) {
                Text("В меню")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayAndMealPickerDialog(
    recipeTitle: String,
    days: List<String>,
    onSelect: (String, MealSlot) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSlot by remember { mutableStateOf(MealSlot.DINNER) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить в меню") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "«$recipeTitle»",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealSlot.entries.forEach { slot ->
                        FilterChip(
                            selected = selectedSlot == slot,
                            onClick = { selectedSlot = slot },
                            label = { Text("${slot.emoji} ${slot.displayName}") }
                        )
                    }
                }
                HorizontalDivider()
                days.forEach { day ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(day, selectedSlot) }
                    ) {
                        Text(
                            text = day,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun MealSlotEditorDialog(
    dayName: String,
    slot: MealSlot,
    currentRecipe: Recipe?,
    catalogRecipes: List<Recipe>,
    onPickRecipe: (Recipe) -> Unit,
    onClearMeal: () -> Unit,
    onDismiss: () -> Unit
) {
    var customTitle by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${slot.emoji} ${slot.displayName} • $dayName", style = MaterialTheme.typography.titleMedium)
                if (currentRecipe != null) {
                    IconButton(onClick = onClearMeal) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Убрать блюдо",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Своё блюдо (вручную):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Например: творожок и банан") },
                        singleLine = true
                    )
                    Button(
                        enabled = customTitle.isNotBlank(),
                        onClick = {
                            onPickRecipe(
                                Recipe(
                                    title = customTitle.trim(),
                                    description = "Добавлено вручную в меню",
                                    cookingTimeMinutes = 0,
                                    category = RecipeCategory.FAST
                                )
                            )
                        }
                    ) {
                        Text("ОК")
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Или выберите из каталога:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                catalogRecipes.forEach { recipe ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPickRecipe(recipe) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(recipe.title, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${recipe.category.emoji} ${recipe.cookingTimeMinutes} мин • ~${formatByn(recipe.totalPriceByn)} BYN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
private fun WeeklyMenuSettingsDialog(
    weeklySettings: WeeklyMenuSettings,
    household: HouseholdProfile,
    onUpdateWeekly: (WeeklyMenuSettings) -> Unit,
    onUpdateHousehold: (HouseholdProfile) -> Unit,
    onRegenerateLocal: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки меню недели") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HouseholdCard(
                    household = household,
                    onChange = onUpdateHousehold
                )
                ToggleSettingRow(
                    title = "Повторять завтраки",
                    subtitle = "Простые и быстрые завтраки утром (овсянка, творог, тосты)",
                    checked = weeklySettings.allowRepeatingBreakfasts,
                    onCheckedChange = {
                        onUpdateWeekly(weeklySettings.copy(allowRepeatingBreakfasts = it))
                    }
                )
                ToggleSettingRow(
                    title = "Обед на работе (без готовки)",
                    subtitle = "Творожок, йогурт, сэндвич или готовый перекус",
                    checked = weeklySettings.workLunchNoCooking,
                    onCheckedChange = {
                        onUpdateWeekly(weeklySettings.copy(workLunchNoCooking = it))
                    }
                )
                ToggleSettingRow(
                    title = "Брать вчерашний ужин на обед",
                    subtitle = "Экономия времени и денег (еда в контейнере)",
                    checked = weeklySettings.lunchFromPreviousDinner,
                    onCheckedChange = {
                        onUpdateWeekly(weeklySettings.copy(lunchFromPreviousDinner = it))
                    }
                )
                ToggleSettingRow(
                    title = "Готовить ужин на 2 дня",
                    subtitle = "Один раз готовишь — ешь два дня подряд",
                    checked = weeklySettings.cookForTwoDays,
                    onCheckedChange = {
                        onUpdateWeekly(weeklySettings.copy(cookForTwoDays = it))
                    }
                )
            }
        },
        confirmButton = {
            Button(onClick = onRegenerateLocal) {
                Text("Пересобрать меню")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Готово")
            }
        }
    )
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
