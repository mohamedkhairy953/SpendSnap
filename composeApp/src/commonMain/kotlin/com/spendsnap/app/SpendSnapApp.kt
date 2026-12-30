package com.spendsnap.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.spendsnap.app.presentation.AppTab
import com.spendsnap.app.presentation.SpendSnapStateHolder
import com.spendsnap.app.ui.components.EditExpenseDialog
import com.spendsnap.app.ui.screens.QuickAddScreen
import com.spendsnap.app.ui.screens.ReportsScreen
import com.spendsnap.app.ui.screens.SettingsScreen
import com.spendsnap.app.ui.theme.SpendSnapTheme

@Composable
fun SpendSnapApp(
    stateHolder: SpendSnapStateHolder
) {
    val state by stateHolder.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage, state.lastDeletedExpense) {
        val message = state.statusMessage ?: return@LaunchedEffect
        val actionLabel = if (state.lastDeletedExpense != null && message.startsWith("Deleted")) {
            "Undo"
        } else {
            null
        }
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = actionLabel,
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            stateHolder.undoDelete()
        }
        stateHolder.consumeStatusMessage()
    }

    SpendSnapTheme {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.HOME,
                        onClick = { stateHolder.selectTab(AppTab.HOME) },
                        icon = { Icon(Icons.Rounded.AddCircle, contentDescription = AppTab.HOME.label) },
                        label = { Text(AppTab.HOME.label) }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.REPORTS,
                        onClick = { stateHolder.selectTab(AppTab.REPORTS) },
                        icon = { Icon(Icons.Rounded.BarChart, contentDescription = AppTab.REPORTS.label) },
                        label = { Text(AppTab.REPORTS.label) }
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SETTINGS,
                        onClick = { stateHolder.selectTab(AppTab.SETTINGS) },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = AppTab.SETTINGS.label) },
                        label = { Text(AppTab.SETTINGS.label) }
                    )
                }
            }
        ) { innerPadding ->
            when (state.activeTab) {
                AppTab.HOME -> QuickAddScreen(
                    state = state,
                    onInputChanged = stateHolder::onInputTextChanged,
                    onSaveClick = { stateHolder.saveCurrentInput() },
                    onVoiceToggle = stateHolder::toggleVoiceInput,
                    onCategoryOverride = stateHolder::onCategoryOverrideSelected,
                    onCategorySuggestionClick = stateHolder::onCategorySuggestionClicked,
                    onCreateCategory = stateHolder::createAndSelectCategory,
                    onPresetClick = stateHolder::applyQuickPreset,
                    onSortSelected = stateHolder::selectHomeSortOption,
                    onGroupSelected = stateHolder::selectHomeGroupOption,
                    onDateRangeSelected = stateHolder::setHomeDateRange,
                    onClearDateRange = stateHolder::clearHomeDateRange,
                    onExpenseClick = stateHolder::startEditing,
                    onDeleteExpense = stateHolder::deleteExpense,
                    onOpenReports = { stateHolder.selectTab(AppTab.REPORTS) },
                    onLoadSampleData = stateHolder::loadSampleData,
                    modifier = Modifier.padding(innerPadding)
                )
                AppTab.REPORTS -> ReportsScreen(
                    state = state,
                    onPeriodSelected = stateHolder::selectReportPeriod,
                    onCustomDateRangeSelected = stateHolder::setReportCustomDateRange,
                    onSortSelected = stateHolder::selectReportSortOption,
                    onGroupSelected = stateHolder::selectReportGroupOption,
                    onCategoryFilterToggle = stateHolder::toggleReportCategoryFilter,
                    onSearchChanged = stateHolder::onSearchQueryChanged,
                    onExpenseClick = stateHolder::startEditing,
                    onDeleteExpense = stateHolder::deleteExpense,
                    modifier = Modifier.padding(innerPadding)
                )
                AppTab.SETTINGS -> SettingsScreen(
                    state = state,
                    onBudgetSaved = stateHolder::updateMonthlyBudget,
                    onAutoSaveVoiceChanged = stateHolder::updateAutoSaveVoice,
                    onVoiceLocaleChanged = stateHolder::updateVoiceLocale,
                    onBackupToDrive = stateHolder::backupToDrive,
                    onRestoreFromDrive = stateHolder::restoreFromDrive,
                    onLoadSampleData = stateHolder::loadSampleData,
                    onBuildCsvExport = stateHolder::buildCsvExport,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }

        state.editingExpense?.let { expense ->
            EditExpenseDialog(
                expense = expense,
                availableCategories = state.categories,
                onDismiss = stateHolder::dismissEditing,
                onSave = stateHolder::saveEditedExpense,
                onDelete = stateHolder::deleteExpense
            )
        }
    }
}
