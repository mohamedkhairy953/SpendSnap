package com.spendsnap.app.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spendsnap.app.domain.analytics.CategoryBreakdown
import com.spendsnap.app.domain.analytics.FormatUtils
import com.spendsnap.app.domain.analytics.ReportPeriod
import com.spendsnap.app.domain.analytics.SpendingAnalytics
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.ExpenseGroupOption
import com.spendsnap.app.domain.model.ExpenseSortOption
import com.spendsnap.app.presentation.SpendSnapUiState
import com.spendsnap.app.ui.components.BudgetProgressCard
import com.spendsnap.app.ui.components.CategoryDonutChart
import com.spendsnap.app.ui.components.DateRangePickerModal
import com.spendsnap.app.ui.components.SortGroupFilterBar
import com.spendsnap.app.ui.components.SpendingBarChart
import com.spendsnap.app.ui.theme.SpendSnapColors
import com.spendsnap.app.ui.theme.color
import com.spendsnap.app.ui.theme.icon
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReportsScreen(
    state: SpendSnapUiState,
    onPeriodSelected: (ReportPeriod) -> Unit,
    onCustomDateRangeSelected: (LocalDate, LocalDate) -> Unit,
    onSortSelected: (ExpenseSortOption) -> Unit,
    onGroupSelected: (ExpenseGroupOption) -> Unit,
    onCategoryFilterToggle: (ExpenseCategory) -> Unit,
    onSearchChanged: (String) -> Unit,
    onExpenseClick: (Expense) -> Unit,
    onDeleteExpense: (Expense) -> Unit,
    modifier: Modifier = Modifier
) {
    val report = state.report
    var showDatePicker by remember { mutableStateOf(false) }

    val displayedExpenses = remember(report.expenses, state.selectedReportCategory, state.searchQuery) {
        report.expenses.filter { exp ->
            val matchesCat = state.selectedReportCategory == null || exp.category.id == state.selectedReportCategory.id
            val q = state.searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                exp.title.contains(q, ignoreCase = true) ||
                exp.category.displayName.contains(q, ignoreCase = true) ||
                exp.rawInput.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    val groupedDisplayed = remember(displayedExpenses, state.reportGroupOption, state.reportSortOption) {
        SpendingAnalytics.groupExpenses(
            expenses = displayedExpenses,
            groupOption = state.reportGroupOption,
            sortOption = state.reportSortOption
        )
    }

    val periodDisplayLabel = if (report.period == ReportPeriod.CUSTOM && report.customDateRange != null) {
        FormatUtils.formatDateRange(report.customDateRange.startDate, report.customDateRange.endDate)
    } else {
        report.period.label
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "title_and_periods") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Spending Report",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReportPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = state.selectedPeriod == period,
                            onClick = {
                                if (period == ReportPeriod.CUSTOM) {
                                    showDatePicker = true
                                } else {
                                    onPeriodSelected(period)
                                }
                            },
                            leadingIcon = if (period == ReportPeriod.CUSTOM) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = { Text(period.label, maxLines = 1) }
                        )
                    }
                }

                if (state.selectedPeriod == ReportPeriod.CUSTOM && state.customDateRange != null) {
                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = FormatUtils.formatDateRange(
                                        state.customDateRange.startDate,
                                        state.customDateRange.endDate
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        item(key = "hero_kpi") {
            ReportHeroCard(
                periodLabel = periodDisplayLabel,
                totalSpent = report.totalSpent,
                deltaPercent = report.deltaPercent,
                dailyAverage = report.dailyAverage,
                averagePerTransaction = report.averagePerTransaction,
                transactionCount = report.transactionCount
            )
        }

        item(key = "budget_card") {
            BudgetProgressCard(
                monthlySpent = report.monthlyTotalForBudget,
                budgetLimit = report.budgetLimit,
                usedFraction = report.budgetUsedFraction
            )
        }

        item(key = "trend_chart") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Spending Trend",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SpendingBarChart(points = report.trendPoints)
                }
            }
        }

        item(key = "category_breakdown") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "By Category",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.selectedReportCategory != null) {
                            Text(
                                text = "Clear filter",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable {
                                    onCategoryFilterToggle(state.selectedReportCategory)
                                }
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryDonutChart(
                            breakdowns = report.categoryBreakdowns,
                            totalSpent = report.totalSpent,
                            transactionCount = report.transactionCount
                        )
                    }

                    if (report.categoryBreakdowns.isEmpty()) {
                        Text(
                            text = "Add expenses to see your category breakdown.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            report.categoryBreakdowns.forEach { breakdown ->
                                CategoryBreakdownRow(
                                    breakdown = breakdown,
                                    isSelected = state.selectedReportCategory?.id == breakdown.category.id,
                                    onClick = { onCategoryFilterToggle(breakdown.category) }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (report.transactionCount > 0) {
            item(key = "insights") {
                InsightsGrid(
                    topCategory = report.topCategory?.category?.displayName ?: "-",
                    topCategoryAmount = report.topCategory?.total ?: 0.0,
                    largestExpenseTitle = report.largestExpense?.title ?: "-",
                    largestExpenseAmount = report.largestExpense?.amount ?: 0.0,
                    highestDayLabel = report.highestDayLabel ?: "-",
                    highestDayTotal = report.highestDayTotal,
                    voiceCount = report.voiceCount,
                    textCount = report.textCount + report.quickCount
                )
            }
        }

        item(key = "history_search_sort_group") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = buildString {
                        append("Entries (${displayedExpenses.size})")
                        state.selectedReportCategory?.let { append(" • ${it.shortName}") }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChanged,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search spending...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChanged("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    }
                )
                SortGroupFilterBar(
                    sortOption = state.reportSortOption,
                    groupOption = state.reportGroupOption,
                    onSortSelected = onSortSelected,
                    onGroupSelected = onGroupSelected,
                    showDateRangeButton = false
                )
            }
        }

        groupedDisplayed.forEach { group ->
            if (state.reportGroupOption != ExpenseGroupOption.NONE) {
                item(key = "rep_grp_${group.key}") {
                    ExpenseGroupHeaderRow(
                        title = group.title,
                        subtitle = group.subtitle,
                        totalAmount = group.totalAmount,
                        accentColorHex = group.accentColorHex
                    )
                }
            }

            items(items = group.expenses, key = { "rep_${group.key}_${it.id}" }) { expense ->
                ExpenseRowCard(
                    expense = expense,
                    onClick = { onExpenseClick(expense) },
                    onDelete = { onDeleteExpense(expense) }
                )
            }
        }

        item(key = "report_bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        DateRangePickerModal(
            initialRange = state.customDateRange,
            onDismiss = { showDatePicker = false },
            onRangeSelected = { start, end ->
                showDatePicker = false
                onCustomDateRangeSelected(start, end)
            }
        )
    }
}

@Composable
private fun ReportHeroCard(
    periodLabel: String,
    totalSpent: Double,
    deltaPercent: Double?,
    dailyAverage: Double,
    averagePerTransaction: Double,
    transactionCount: Int
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Total ($periodLabel)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = FormatUtils.formatAmount(totalSpent),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (deltaPercent != null) {
                    val isUp = deltaPercent > 0
                    val badgeColor = if (isUp) SpendSnapColors.DangerRed else SpendSnapColors.SuccessGreen
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = badgeColor.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isUp) Icons.AutoMirrored.Rounded.TrendingUp else Icons.AutoMirrored.Rounded.TrendingDown,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${abs(deltaPercent).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MiniStatTile(
                    label = "Daily Avg",
                    value = FormatUtils.formatCompactAmount(dailyAverage),
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Avg / Item",
                    value = FormatUtils.formatCompactAmount(averagePerTransaction),
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Entries",
                    value = transactionCount.toString(),
                    modifier = Modifier.weight(0.75f)
                )
            }
        }
    }
}

@Composable
private fun MiniStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    breakdown: CategoryBreakdown,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val pct = (breakdown.percentage * 100f).roundToInt()
    val catColor = breakdown.category.color()

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) catColor.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = if (isSelected) BorderStroke(1.5.dp, catColor) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(catColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = breakdown.category.icon(),
                            contentDescription = null,
                            tint = catColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Column {
                        Text(
                            text = breakdown.category.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${breakdown.count} ${if (breakdown.count == 1) "item" else "items"} • $pct%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = FormatUtils.formatAmount(breakdown.total),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            LinearProgressIndicator(
                progress = { breakdown.percentage.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = catColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

@Composable
private fun InsightsGrid(
    topCategory: String,
    topCategoryAmount: Double,
    largestExpenseTitle: String,
    largestExpenseAmount: Double,
    highestDayLabel: String,
    highestDayTotal: Double,
    voiceCount: Int,
    textCount: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Key Insights",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InsightCard(
                label = "Top Category",
                headline = topCategory,
                subtext = FormatUtils.formatAmount(topCategoryAmount),
                modifier = Modifier.weight(1f)
            )
            InsightCard(
                label = "Biggest Purchase",
                headline = largestExpenseTitle,
                subtext = FormatUtils.formatAmount(largestExpenseAmount),
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InsightCard(
                label = "Peak Day",
                headline = highestDayLabel,
                subtext = FormatUtils.formatAmount(highestDayTotal),
                modifier = Modifier.weight(1f)
            )
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Input Style",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("$voiceCount voice", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Keyboard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("$textCount typed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightCard(
    label: String,
    headline: String,
    subtext: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = headline,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
