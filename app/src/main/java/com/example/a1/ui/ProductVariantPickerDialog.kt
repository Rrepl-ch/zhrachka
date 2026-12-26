package com.example.a1.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.a1.model.IngredientItem
import com.example.a1.model.ProductVariant
import com.example.a1.model.SavedProductPreference
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProductVariantPickerDialog(
    ingredient: IngredientItem,
    variants: List<ProductVariant>,
    currentPreference: SavedProductPreference?,
    isLoadingAi: Boolean,
    errorMessage: String?,
    onLoadWithAi: () -> Unit,
    onSelectVariant: (ProductVariant, flavorNote: String) -> Unit,
    onClearPreference: () -> Unit,
    onDismiss: () -> Unit
) {
    var flavorNote by remember(currentPreference) {
        mutableStateOf(currentPreference?.flavorNote ?: "")
    }
    var showCustomForm by remember { mutableStateOf(false) }
    var customBrand by remember { mutableStateOf("") }
    var customPrice by remember { mutableStateOf(String.format(Locale.US, "%.2f", ingredient.estimatedPriceByn)) }

    val hasAnyFlavorGroup = variants.any { it.isFlavorGroup && it.availableFlavors.isNotEmpty() }
    val flavorOptions = remember(variants) {
        variants.flatMap { it.availableFlavors }.distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ingredient.name,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Выбери марку — запомним на будущее",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (currentPreference != null) {
                    IconButton(onClick = onClearPreference) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Сбросить предпочтение",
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
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (currentPreference != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Сохранено: ${currentPreference.variant.displayTitle}" +
                                    if (currentPreference.flavorNote.isNotBlank()) " • ${currentPreference.flavorNote}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Multi-flavor group helper (творожки, йогурты, сырки)
                if (hasAnyFlavorGroup) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Вкусы объединены по бренду",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Чтобы не листать десятки одинаковых баночек по одной цене, выбери бренд ниже и отметь любимые вкусы:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                            if (flavorOptions.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    flavorOptions.forEach { flavor ->
                                        val selected = flavorNote.contains(flavor, ignoreCase = true)
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                flavorNote = if (flavor == "Любой") {
                                                    "Любой вкус"
                                                } else if (selected) {
                                                    flavorNote.split(",")
                                                        .map { it.trim() }
                                                        .filter { it.isNotEmpty() && !it.equals(flavor, ignoreCase = true) }
                                                        .joinToString(", ")
                                                } else {
                                                    flavorNote.replace("Любой вкус", "")
                                                        .split(",")
                                                        .map { it.trim() }
                                                        .filter { it.isNotEmpty() }
                                                        .plus(flavor)
                                                        .joinToString(", ")
                                                }
                                            },
                                            label = { Text(flavor, style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = flavorNote,
                                onValueChange = { flavorNote = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Или свой вкус/заметка (например: без сахара)") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                // AI brand search button
                OutlinedButton(
                    onClick = onLoadWithAi,
                    enabled = !isLoadingAi,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isLoadingAi) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ищем производителей через ИИ...")
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Найти ещё марки через ИИ")
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Variant cards
                variants.forEach { variant ->
                    val isSelected = currentPreference?.variant?.id == variant.id ||
                        (currentPreference?.variant?.brand == variant.brand &&
                            currentPreference.variant.title == variant.title)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectVariant(variant, flavorNote) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = variant.brand,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = buildString {
                                        append(variant.title)
                                        if (variant.unit.isNotBlank()) append(" (${variant.unit})")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = buildString {
                                        append(variant.storeName)
                                        if (variant.isFlavorGroup) append(" • все вкусы по 1 цене")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${String.format(Locale.US, "%.2f", variant.priceByn)} BYN",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                HorizontalDivider()

                TextButton(onClick = { showCustomForm = !showCustomForm }) {
                    Text(if (showCustomForm) "Скрыть свой вариант" else "+ Добавить свою марку вручную")
                }

                if (showCustomForm) {
                    OutlinedTextField(
                        value = customBrand,
                        onValueChange = { customBrand = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Производитель / название") },
                        placeholder = { Text("Например: Савушкин 3.2%") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = customPrice,
                        onValueChange = { customPrice = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Цена (BYN)") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            val price = customPrice.replace(",", ".").toDoubleOrNull() ?: ingredient.estimatedPriceByn
                            val custom = ProductVariant(
                                id = "custom_${System.currentTimeMillis()}",
                                brand = customBrand.trim(),
                                title = ingredient.name,
                                priceByn = price,
                                storeName = ingredient.storeName
                            )
                            onSelectVariant(custom, flavorNote)
                        },
                        enabled = customBrand.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Сохранить и запомнить")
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
