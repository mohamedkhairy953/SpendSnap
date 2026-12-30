package com.spendsnap.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.spendsnap.app.domain.analytics.FormatUtils
import com.spendsnap.app.domain.model.DateRangeFilter
import com.spendsnap.app.domain.model.ExpenseGroupOption
import com.spendsnap.app.domain.model.ExpenseSortOption

@Composable
fun SortGroupFilterBar(
    sortOption: ExpenseSortOption,
    groupOption: ExpenseGroupOption,
    onSortSelected: (ExpenseSortOption) -> Unit,
    onGroupSelected: (ExpenseGroupOption) -> Unit,
    dateRange: DateRangeFilter? = null,
    showDateRangeButton: Boolean = true,
    onOpenDateRangePicker: () -> Unit = {},
    onClearDateRange: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var groupMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box {
            FilterChip(
                selected = sortOption != ExpenseSortOption.NEWEST,
                onClick = { sortMenuExpanded = true },
                label = { Text("Sort: ${sortOption.label}") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false }
            ) {
                ExpenseSortOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = if (option == sortOption) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        onClick = {
                            onSortSelected(option)
                            sortMenuExpanded = false
                        }
                    )
                }
            }
        }

        Box {
            FilterChip(
                selected = groupOption != ExpenseGroupOption.DATE,
                onClick = { groupMenuExpanded = true },
                label = { Text("Group: ${groupOption.label}") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
            )
            DropdownMenu(
                expanded = groupMenuExpanded,
                onDismissRequest = { groupMenuExpanded = false }
            ) {
                ExpenseGroupOption.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label) },
                        trailingIcon = if (option == groupOption) {
                            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        onClick = {
                            onGroupSelected(option)
                            groupMenuExpanded = false
                        }
                    )
                }
            }
        }

        if (showDateRangeButton) {
            FilterChip(
                selected = dateRange != null,
                onClick = onOpenDateRangePicker,
                label = {
                    Text(
                        text = if (dateRange != null) {
                            FormatUtils.formatDateRange(dateRange.startDate, dateRange.endDate)
                        } else {
                            "Date Range"
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                trailingIcon = if (dateRange != null && onClearDateRange != null) {
                    {
                        IconButton(
                            onClick = onClearDateRange,
                            modifier = Modifier.size(18.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear date range",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else null
            )
        }
    }
}
