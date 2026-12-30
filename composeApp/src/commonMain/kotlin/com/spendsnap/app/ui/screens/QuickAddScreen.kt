package com.spendsnap.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendsnap.app.domain.analytics.FormatUtils
import com.spendsnap.app.domain.analytics.SpendingAnalytics
import com.spendsnap.app.domain.model.DefaultQuickPresets
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.ExpenseGroupOption
import com.spendsnap.app.domain.model.ExpenseSortOption
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.QuickPreset
import com.spendsnap.app.domain.parser.CategorySuggestion
import com.spendsnap.app.presentation.SpendSnapUiState
import com.spendsnap.app.ui.components.DateRangePickerModal
import com.spendsnap.app.ui.components.SortGroupFilterBar
import com.spendsnap.app.ui.theme.SpendSnapColors
import com.spendsnap.app.ui.theme.color
import com.spendsnap.app.ui.theme.icon
import com.spendsnap.app.voice.VoiceState
import kotlinx.datetime.LocalDate

@Composable
fun QuickAddScreen(
    state: SpendSnapUiState,
    onInputChanged: (String) -> Unit,
    onSaveClick: () -> Unit,
    onVoiceToggle: () -> Unit,
    onCategoryOverride: (ExpenseCategory?) -> Unit,
    onCategorySuggestionClick: (CategorySuggestion) -> Unit,
    onCreateCategory: (String) -> Unit,
    onPresetClick: (QuickPreset) -> Unit,
    onSortSelected: (ExpenseSortOption) -> Unit,
    onGroupSelected: (ExpenseGroupOption) -> Unit,
    onDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onClearDateRange: () -> Unit,
    onExpenseClick: (Expense) -> Unit,
    onDeleteExpense: (Expense) -> Unit,
    onOpenReports: () -> Unit,
    onLoadSampleData: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }

    val filteredExpenses = remember(state.allExpenses, state.homeDateRange) {
        val range = state.homeDateRange
        if (range == null) {
            state.allExpenses
        } else {
            state.allExpenses.filter { exp ->
                val date = FormatUtils.toLocalDate(exp.createdAtEpochMs)
                date in range.startDate..range.endDate
            }
        }
    }

    val groupedExpenses = remember(filteredExpenses, state.homeGroupOption, state.homeSortOption) {
        SpendingAnalytics.groupExpenses(
            expenses = filteredExpenses,
            groupOption = state.homeGroupOption,
            sortOption = state.homeSortOption
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            TodaySummaryHeader(
                todayTotal = state.todayTotal,
                todayCount = state.todayCount,
                onOpenReports = onOpenReports
            )
        }

        item(key = "quick_entry_card") {
            SmartEntryCard(
                state = state,
                onInputChanged = onInputChanged,
                onSaveClick = onSaveClick,
                onVoiceToggle = onVoiceToggle,
                onCategoryOverride = onCategoryOverride,
                onCategorySuggestionClick = onCategorySuggestionClick,
                onCreateCategory = onCreateCategory
            )
        }

        item(key = "quick_presets") {
            QuickPresetsSection(onPresetClick = onPresetClick)
        }

        if (state.allExpenses.isEmpty()) {
            item(key = "empty_state") {
                EmptySpendingCard(onLoadSampleData = onLoadSampleData)
            }
        } else {
            item(key = "recent_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Spending History",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${filteredExpenses.size} of ${state.allExpenses.size} saved",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    SortGroupFilterBar(
                        sortOption = state.homeSortOption,
                        groupOption = state.homeGroupOption,
                        onSortSelected = onSortSelected,
                        onGroupSelected = onGroupSelected,
                        dateRange = state.homeDateRange,
                        showDateRangeButton = true,
                        onOpenDateRangePicker = { showDatePicker = true },
                        onClearDateRange = onClearDateRange
                    )
                }
            }

            if (groupedExpenses.isEmpty()) {
                item(key = "empty_filtered") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No entries in this date range",
                                style = MaterialTheme.typography.titleSmall
                            )
                            OutlinedButton(onClick = onClearDateRange) {
                                Text("Clear Date Filter")
                            }
                        }
                    }
                }
            } else {
                groupedExpenses.forEach { group ->
                    item(key = "home_grp_${group.key}") {
                        ExpenseGroupHeaderRow(
                            title = group.title,
                            subtitle = group.subtitle,
                            totalAmount = group.totalAmount,
                            accentColorHex = group.accentColorHex
                        )
                    }

                    items(items = group.expenses, key = { "home_${group.key}_${it.id}" }) { expense ->
                        ExpenseRowCard(
                            expense = expense,
                            onClick = { onExpenseClick(expense) },
                            onDelete = { onDeleteExpense(expense) }
                        )
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        DateRangePickerModal(
            initialRange = state.homeDateRange,
            onDismiss = { showDatePicker = false },
            onRangeSelected = { start, end ->
                showDatePicker = false
                onDateRangeSelected(start, end)
            }
        )
    }
}

@Composable
fun ExpenseGroupHeaderRow(
    title: String,
    subtitle: String?,
    totalAmount: Double,
    accentColorHex: Long? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (accentColorHex != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(accentColorHex))
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Text(
            text = FormatUtils.formatAmount(totalAmount),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun TodaySummaryHeader(
    todayTotal: Double,
    todayCount: Int,
    onOpenReports: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Spent Today",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = FormatUtils.formatAmount(todayTotal),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (todayCount == 0) {
                        "No entries yet today"
                    } else {
                        "$todayCount ${if (todayCount == 1) "purchase" else "purchases"} saved"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                )
            }

            Surface(
                onClick = onOpenReports,
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = "View Reports",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Reports",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun SmartEntryCard(
    state: SpendSnapUiState,
    onInputChanged: (String) -> Unit,
    onSaveClick: () -> Unit,
    onVoiceToggle: () -> Unit,
    onCategoryOverride: (ExpenseCategory?) -> Unit,
    onCategorySuggestionClick: (CategorySuggestion) -> Unit,
    onCreateCategory: (String) -> Unit
) {
    val isListening = state.voiceState is VoiceState.Listening
    var showCategoryPicker by remember { mutableStateOf(false) }
    var customCatDraft by remember { mutableStateOf("") }

    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.14f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 600),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "What did you buy?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Auto-timestamped",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = state.inputText,
                    onValueChange = onInputChanged,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            text = "e.g. Coffee 65 or Uber 90",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        if (state.inputText.isNotEmpty()) {
                            IconButton(onClick = { onInputChanged("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSaveClick() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                    )
                )

                FilledIconButton(
                    onClick = onVoiceToggle,
                    modifier = Modifier
                        .size(54.dp)
                        .scale(if (isListening) pulseScale else 1f),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) SpendSnapColors.DangerRed else MaterialTheme.colorScheme.secondary,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak expense",
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Live Category Suggestions while typing
            AnimatedVisibility(visible = state.categorySuggestions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Category suggestions",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.categorySuggestions.forEach { suggestion ->
                            val isSelected = state.categoryOverride?.id == suggestion.category.id ||
                                state.parsedPreview?.category?.id == suggestion.category.id
                            SuggestionChip(
                                onClick = { onCategorySuggestionClick(suggestion) },
                                label = {
                                    Text(
                                        text = if (suggestion.willAutoCreate) {
                                            "${suggestion.category.displayName} • auto"
                                        } else {
                                            suggestion.category.displayName
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (suggestion.willAutoCreate) {
                                            Icons.Rounded.AutoAwesome
                                        } else {
                                            suggestion.category.icon()
                                        },
                                        contentDescription = null,
                                        tint = suggestion.category.color(),
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.5.dp, suggestion.category.color())
                                } else {
                                    null
                                }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isListening) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpendSnapColors.DangerRed.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = SpendSnapColors.DangerRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = (state.voiceState as? VoiceState.Listening)?.partialText?.ifBlank {
                                "Listening... Say what you bought & price"
                            } ?: "Listening...",
                            style = MaterialTheme.typography.bodySmall,
                            color = SpendSnapColors.DangerRed
                        )
                    }
                }
            }

            val preview = state.parsedPreview
            AnimatedVisibility(visible = preview != null) {
                if (preview != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(preview.category.color().copy(alpha = 0.16f))
                                            .clickable { showCategoryPicker = !showCategoryPicker },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = preview.category.icon(),
                                            contentDescription = null,
                                            tint = preview.category.color(),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = preview.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${preview.category.displayName} • Tap icon to change",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = FormatUtils.formatAmount(preview.amount),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            AnimatedVisibility(visible = showCategoryPicker) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        state.categories.forEach { cat ->
                                            FilterChip(
                                                selected = preview.category.id == cat.id,
                                                onClick = {
                                                    onCategoryOverride(cat)
                                                    showCategoryPicker = false
                                                },
                                                label = { Text(cat.shortName, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = customCatDraft,
                                            onValueChange = { customCatDraft = it },
                                            placeholder = { Text("New category name") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        OutlinedButton(
                                            enabled = customCatDraft.isNotBlank(),
                                            onClick = {
                                                onCreateCategory(customCatDraft)
                                                customCatDraft = ""
                                                showCategoryPicker = false
                                            }
                                        ) {
                                            Text("Add")
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    showCategoryPicker = false
                                    onSaveClick()
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Save Spending")
                            }
                        }
                    }
                }
            }

            if (preview == null && state.inputText.isNotBlank() && !isListening) {
                Text(
                    text = "Tip: include the price anywhere, e.g. \"${state.inputText.trim()} 50\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun QuickPresetsSection(
    onPresetClick: (QuickPreset) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Quick Tap (type amount first for 1-tap save)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DefaultQuickPresets.items.forEach { preset ->
                AssistChip(
                    onClick = { onPresetClick(preset) },
                    label = { Text(preset.label) },
                    leadingIcon = {
                        Icon(
                            imageVector = preset.category.icon(),
                            contentDescription = null,
                            tint = preset.category.color(),
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    }
}

@Composable
fun ExpenseRowCard(
    expense: Expense,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(expense.category.color().copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = expense.category.icon(),
                    contentDescription = expense.category.displayName,
                    tint = expense.category.color(),
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = expense.category.shortName,
                        style = MaterialTheme.typography.bodySmall,
                        color = expense.category.color()
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = FormatUtils.formatTime(expense.createdAtEpochMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = when (expense.inputSource) {
                            InputSource.VOICE -> Icons.Rounded.Mic
                            InputSource.QUICK -> Icons.Rounded.Add
                            InputSource.TEXT -> Icons.Rounded.Keyboard
                        },
                        contentDescription = expense.inputSource.label,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = FormatUtils.formatAmount(expense.amount),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete expense",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptySpendingCard(
    onLoadSampleData: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Start tracking in 2 seconds",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Type something like \"Coffee 65\" or tap the orange mic button. Repeated item names automatically create their own category, and everything stays safely saved on your device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = onLoadSampleData,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors()
            ) {
                Text("Load Sample Data to Preview Reports")
            }
        }
    }
}
