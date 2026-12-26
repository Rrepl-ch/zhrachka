package com.example.a1.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.a1.BuildConfig
import com.example.a1.model.AiDefaultInstructions
import com.example.a1.model.AiPresets
import com.example.a1.model.AiProvider
import com.example.a1.model.AiSettings
import com.example.a1.model.PriceApiSettings
import com.example.a1.model.UserFoodProfile
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsDialog(
    currentSettings: AiSettings,
    currentProfile: UserFoodProfile,
    currentPriceApi: PriceApiSettings,
    isTestingConnection: Boolean,
    isTestingPriceServer: Boolean,
    priceServerTestMessage: String?,
    priceServerTestIsSuccess: Boolean?,
    isFetchingModels: Boolean,
    fetchedModels: List<String>,
    testResultMessage: String?,
    testResultIsSuccess: Boolean?,
    isCheckingUpdate: Boolean,
    updateStatusMessage: String?,
    onCheckUpdates: () -> Unit,
    onTestConnection: (AiSettings, UserFoodProfile) -> Unit,
    onTestPriceServer: (PriceApiSettings) -> Unit,
    onFetchModels: (AiSettings) -> Unit,
    onClearTestResult: () -> Unit,
    onSave: (AiSettings, UserFoodProfile, PriceApiSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var presetId by remember(currentSettings) { mutableStateOf(currentSettings.presetId) }
    var provider by remember(currentSettings) { mutableStateOf(currentSettings.provider) }
    var apiKey by remember(currentSettings) { mutableStateOf(currentSettings.apiKey) }
    var baseUrl by remember(currentSettings) { mutableStateOf(currentSettings.baseUrl) }
    var model by remember(currentSettings) { mutableStateOf(currentSettings.model) }
    var temperature by remember(currentSettings) { mutableFloatStateOf(currentSettings.temperature) }
    var systemInstructions by remember(currentSettings) { mutableStateOf(currentSettings.systemInstructions) }
    var extraPreferences by remember(currentSettings) { mutableStateOf(currentSettings.extraUserPreferences) }

    var likes by remember(currentProfile) { mutableStateOf(currentProfile.likes) }
    var dislikes by remember(currentProfile) { mutableStateOf(currentProfile.dislikes) }
    var allergies by remember(currentProfile) { mutableStateOf(currentProfile.allergies) }
    var budgetNote by remember(currentProfile) { mutableStateOf(currentProfile.budgetNote) }

    var priceApiEnabled by remember(currentPriceApi) { mutableStateOf(currentPriceApi.enabled) }
    var priceApiUrl by remember(currentPriceApi) { mutableStateOf(currentPriceApi.baseUrl) }
    var priceApiKey by remember(currentPriceApi) { mutableStateOf(currentPriceApi.apiKey) }

    var showApiKey by remember { mutableStateOf(false) }
    var copiedBanner by remember { mutableStateOf(false) }

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    fun buildDraftSettings(): AiSettings = AiSettings(
        presetId = presetId,
        provider = provider,
        apiKey = apiKey.trim(),
        baseUrl = baseUrl.trim(),
        model = model.trim(),
        temperature = temperature,
        systemInstructions = systemInstructions.trim().ifBlank { AiDefaultInstructions.SYSTEM_INSTRUCTIONS },
        extraUserPreferences = extraPreferences.trim()
    )

    fun buildDraftProfile(): UserFoodProfile = UserFoodProfile(
        likes = likes.trim(),
        dislikes = dislikes.trim(),
        allergies = allergies.trim(),
        budgetNote = budgetNote.trim()
    )

    fun buildDraftPriceApi(): PriceApiSettings = PriceApiSettings(
        enabled = priceApiEnabled,
        baseUrl = priceApiUrl.trim(),
        apiKey = priceApiKey.trim()
    )

    val activePreset = AiPresets.findById(presetId)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp),
            shape = RoundedCornerShape(20.dp),
            tonalElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Настройки",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Нейросеть, профиль вкусов и инструкции",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Закрыть")
                    }
                }

                // 4 Tabs
                PrimaryTabRow(selectedTabIndex = selectedSection) {
                    Tab(
                        selected = selectedSection == 0,
                        onClick = { selectedSection = 0 },
                        text = { Text("API", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedSection == 1,
                        onClick = { selectedSection = 1 },
                        text = { Text("Профиль", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedSection == 2,
                        onClick = { selectedSection = 2 },
                        text = { Text("Промпт", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedSection == 3,
                        onClick = { selectedSection = 3 },
                        text = { Text("Цены", maxLines = 1) }
                    )
                }

                // Scrollable body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (selectedSection) {
                        0 -> {
                            Text(
                                text = "Быстрый выбор провайдера",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AiPresets.ALL.forEach { preset ->
                                    FilterChip(
                                        selected = presetId == preset.id,
                                        onClick = {
                                            presetId = preset.id
                                            provider = preset.provider
                                            if (preset.baseUrl.isNotEmpty() || preset.id == "custom") {
                                                baseUrl = preset.baseUrl
                                            }
                                            if (preset.defaultModel.isNotEmpty() || preset.id == "custom") {
                                                model = preset.defaultModel
                                            }
                                            onClearTestResult()
                                        },
                                        label = { Text(preset.label) }
                                    )
                                }
                            }

                            Text(
                                text = "Протокол: ${provider.displayName} — ${provider.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (presetId == "custom") {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AiProvider.entries.forEach { entry ->
                                        FilterChip(
                                            selected = provider == entry,
                                            onClick = {
                                                provider = entry
                                                onClearTestResult()
                                            },
                                            label = { Text(entry.displayName.substringBefore(" ")) }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = {
                                    apiKey = it
                                    onClearTestResult()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = {
                                    Text(
                                        if (activePreset?.requiresApiKey == false) {
                                            "API-ключ (необязательно)"
                                        } else {
                                            "API-ключ"
                                        }
                                    )
                                },
                                placeholder = { Text(activePreset?.keyHint ?: "Вставьте ваш ключ") },
                                singleLine = true,
                                visualTransformation = if (showApiKey) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showApiKey = !showApiKey }) {
                                        Icon(
                                            imageVector = if (showApiKey) {
                                                Icons.Default.VisibilityOff
                                            } else {
                                                Icons.Default.Visibility
                                            },
                                            contentDescription = if (showApiKey) "Скрыть ключ" else "Показать ключ"
                                        )
                                    }
                                }
                            )

                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    onClearTestResult()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Base URL") },
                                placeholder = { Text("https://api.openai.com/v1") },
                                singleLine = true
                            )

                            OutlinedTextField(
                                value = model,
                                onValueChange = {
                                    model = it
                                    onClearTestResult()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Модель") },
                                placeholder = { Text("deepseek-chat / gemini-3.8-flash") },
                                singleLine = true
                            )

                            val displayModels = remember(fetchedModels, activePreset) {
                                (fetchedModels + activePreset?.suggestedModels.orEmpty()).distinct()
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (fetchedModels.isNotEmpty()) "Актуальные модели с API:" else "Рекомендованные:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { onFetchModels(buildDraftSettings()) },
                                    enabled = !isFetchingModels
                                ) {
                                    if (isFetchingModels) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Загрузка...")
                                    } else {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Загрузить с API")
                                    }
                                }
                            }

                            if (displayModels.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    displayModels.forEach { suggested ->
                                        FilterChip(
                                            selected = model == suggested,
                                            onClick = {
                                                model = suggested
                                                onClearTestResult()
                                            },
                                            label = { Text(suggested, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Креативность (temperature)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = String.format(Locale.US, "%.1f", temperature),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = temperature,
                                    onValueChange = { temperature = it },
                                    valueRange = 0f..1.2f,
                                    steps = 11
                                )
                            }

                            OutlinedButton(
                                onClick = { onTestConnection(buildDraftSettings(), buildDraftProfile()) },
                                enabled = !isTestingConnection,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isTestingConnection) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Проверяем подключение...")
                                } else {
                                    Icon(Icons.Default.WifiTethering, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Проверить подключение")
                                }
                            }

                            if (!testResultMessage.isNullOrBlank()) {
                                val isOk = testResultIsSuccess == true
                                Surface(
                                    color = if (isOk) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = if (isOk) {
                                                Icons.Default.CheckCircle
                                            } else {
                                                Icons.Default.ErrorOutline
                                            },
                                            contentDescription = null,
                                            tint = if (isOk) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            },
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = testResultMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isOk) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onErrorContainer
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            // User Food Profile Tab
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Ваш профиль вкусов автоматически учитывается при каждом подборе блюд и генерации меню на неделю.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            OutlinedTextField(
                                value = likes,
                                onValueChange = { likes = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Что нравится (любимые блюда/продукты)") },
                                placeholder = { Text("Например: курица, паста, гречка, острое, сыр, грибы") },
                                minLines = 2,
                                maxLines = 4
                            )

                            OutlinedTextField(
                                value = dislikes,
                                onValueChange = { dislikes = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Что НЕ нравится (исключить)") },
                                placeholder = { Text("Например: печень, брокколи, кинза, оливки") },
                                minLines = 2,
                                maxLines = 4
                            )

                            OutlinedTextField(
                                value = allergies,
                                onValueChange = { allergies = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Аллергии и ограничения") },
                                placeholder = { Text("Например: без лактозы, без орехов, не ем свинину") },
                                minLines = 2,
                                maxLines = 3
                            )

                            OutlinedTextField(
                                value = budgetNote,
                                onValueChange = { budgetNote = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Пожелания по бюджету") },
                                placeholder = { Text("Например: до 15 BYN за ужин, недорогие продукты") },
                                singleLine = true
                            )
                        }

                        2 -> {
                            // System Instructions Tab
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Эти инструкции автоматически передаются любой подключенной нейросети (вместе с профилем вкусов и составом семьи), чтобы она понимала правила «Жрачки» и JSON-схемы.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            OutlinedTextField(
                                value = extraPreferences,
                                onValueChange = { extraPreferences = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Дополнительные инструкции (необязательно)") },
                                placeholder = { Text("Например: всегда пиши вес в граммах, предпочитай простые рецепты") },
                                minLines = 2,
                                maxLines = 4
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Системные инструкции для ИИ",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Row {
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(
                                                AnnotatedString(
                                                    buildDraftSettings().buildEffectiveSystemPrompt(buildDraftProfile())
                                                )
                                            )
                                            copiedBanner = true
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (copiedBanner) "Ок" else "Копия")
                                    }
                                    TextButton(
                                        onClick = {
                                            systemInstructions = AiDefaultInstructions.SYSTEM_INSTRUCTIONS
                                            copiedBanner = false
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Сброс")
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = systemInstructions,
                                onValueChange = {
                                    systemInstructions = it
                                    copiedBanner = false
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 200.dp),
                                textStyle = MaterialTheme.typography.bodySmall,
                                label = { Text("Промпт-инструкция (JSON-схема и правила)") }
                            )
                        }

                        3 -> {
                            // External Price API (Vercel) tab with kill switch
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Необязательное подключение своего сервера цен (например, на Vercel). Если сервер недоступен или данные неточны — просто выключи переключатель ниже, и приложение вернётся к встроенной базе.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Подтягивать цены с сервера",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = if (priceApiEnabled) "Включено" else "Выключено (локальная база + ИИ)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = priceApiEnabled,
                                    onCheckedChange = { priceApiEnabled = it }
                                )
                            }

                            OutlinedTextField(
                                value = priceApiUrl,
                                onValueChange = { priceApiUrl = it },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = priceApiEnabled,
                                label = { Text("URL сервера цен (Vercel)") },
                                placeholder = { Text("https://your-project.vercel.app") },
                                singleLine = true
                            )

                            OutlinedTextField(
                                value = priceApiKey,
                                onValueChange = { priceApiKey = it },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = priceApiEnabled,
                                label = { Text("Токен API (необязательно)") },
                                placeholder = { Text("Если задан API_KEY в Vercel") },
                                singleLine = true
                            )

                            OutlinedButton(
                                onClick = { onTestPriceServer(buildDraftPriceApi()) },
                                enabled = !isTestingPriceServer && priceApiUrl.isNotBlank(),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isTestingPriceServer) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Проверяем сервер цен...")
                                } else {
                                    Icon(Icons.Default.WifiTethering, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Проверить сервер цен")
                                }
                            }

                            if (!priceServerTestMessage.isNullOrBlank()) {
                                val isOk = priceServerTestIsSuccess == true
                                Surface(
                                    color = if (isOk) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.errorContainer
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = priceServerTestMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isOk) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        },
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Версия v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!updateStatusMessage.isNullOrBlank()) {
                            Text(
                                text = updateStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    TextButton(
                        onClick = onCheckUpdates,
                        enabled = !isCheckingUpdate
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Проверить обновления")
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Отмена")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(buildDraftSettings(), buildDraftProfile(), buildDraftPriceApi()) }
                    ) {
                        Text("Сохранить")
                    }
                }
            }
        }
    }
}
