package com.example.a1.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.a1.util.SharePayload
import com.example.a1.util.SharePayloadType
import java.util.Locale

@Composable
fun ImportMenuOrRecipeDialog(
    errorMessage: String?,
    onPickJsonFile: () -> Unit,
    onPreviewText: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pastedText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Импорт меню или рецепта") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ничего не применится автоматически — сначала откроется предпросмотр содержимого.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                OutlinedButton(
                    onClick = onPickJsonFile,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Выбрать .json файл")
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = pastedText,
                    onValueChange = { pastedText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 110.dp, max = 200.dp),
                    label = { Text("Или вставьте сообщение от друга / JSON") },
                    placeholder = { Text("Вставьте скопированное сообщение из Telegram/WhatsApp...") },
                    textStyle = MaterialTheme.typography.bodySmall
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPreviewText(pastedText) },
                enabled = pastedText.isNotBlank()
            ) {
                Icon(Icons.Default.Preview, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Предпросмотр")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}

@Composable
fun ImportPreviewDialog(
    payload: SharePayload,
    onConfirmApply: (alsoSaveRecipesToCatalog: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var saveToCatalog by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when (payload.type) {
                    SharePayloadType.WEEKLY_MENU -> "Предпросмотр меню недели"
                    SharePayloadType.RECIPE -> "Предпросмотр рецепта"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (payload.type) {
                    SharePayloadType.WEEKLY_MENU -> {
                        val plan = payload.weeklyPlan.orEmpty()
                        val totalByn = plan.sumOf { it.totalPriceByn }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Дней: ${plan.size} • ~${String.format(Locale.US, "%.2f", totalByn)} BYN",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                payload.household?.let {
                                    Text(
                                        text = "Состав семьи: ${it.summaryText}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }

                        plan.forEach { day ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = day.dayName,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    day.breakfast?.let {
                                        Text("• Завтрак: ${it.title}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    day.lunch?.let {
                                        Text("• Обед: ${it.title}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    day.dinner?.let {
                                        Text("• Ужин: ${it.title}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = saveToCatalog,
                                onCheckedChange = { saveToCatalog = it }
                            )
                            Text(
                                text = "Сохранить блюда из меню в каталог",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    SharePayloadType.RECIPE -> {
                        val recipe = payload.recipe
                        if (recipe != null) {
                            if (recipe.imageUrl.isNotBlank()) {
                                RemoteRecipeImage(
                                    url = recipe.imageUrl,
                                    contentDescription = recipe.title,
                                    height = 140.dp
                                )
                            }
                            Text(
                                text = recipe.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${recipe.category.emoji} ${recipe.category.displayName} • ${recipe.cookingTimeMinutes} мин • ~${String.format(Locale.US, "%.2f", recipe.totalPriceByn)} BYN",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = recipe.description,
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (recipe.ingredients.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Ингредиенты (${recipe.ingredients.size}):",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium
                                )
                                recipe.ingredients.forEach { ing ->
                                    Text(
                                        text = "• ${ing.name} (${ing.amount})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirmApply(saveToCatalog) }) {
                Text(
                    when (payload.type) {
                        SharePayloadType.WEEKLY_MENU -> "Применить меню"
                        SharePayloadType.RECIPE -> "Добавить в каталог"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}
