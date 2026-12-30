package com.spendsnap.app.presentation

import com.spendsnap.app.backup.BackupState
import com.spendsnap.app.backup.DriveBackupController
import com.spendsnap.app.backup.NoOpDriveBackupController
import com.spendsnap.app.backup.SpendSnapBackupSerializer
import com.spendsnap.app.data.ExpenseRepository
import com.spendsnap.app.domain.analytics.FormatUtils
import com.spendsnap.app.domain.analytics.ReportPeriod
import com.spendsnap.app.domain.analytics.SpendingAnalytics
import com.spendsnap.app.domain.analytics.SpendingReport
import com.spendsnap.app.domain.model.DateRangeFilter
import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.ExpenseGroupOption
import com.spendsnap.app.domain.model.ExpenseSortOption
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.QuickPreset
import com.spendsnap.app.domain.model.UserPreferences
import com.spendsnap.app.domain.parser.CategorySuggestion
import com.spendsnap.app.domain.parser.ParsedExpense
import com.spendsnap.app.domain.parser.SmartExpenseParser
import com.spendsnap.app.voice.VoiceInputController
import com.spendsnap.app.voice.VoiceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

enum class AppTab(val label: String) {
    HOME("Quick Add"),
    REPORTS("Reports"),
    SETTINGS("Settings")
}

data class SpendSnapUiState(
    val activeTab: AppTab = AppTab.HOME,
    val inputText: String = "",
    val inputSource: InputSource = InputSource.TEXT,
    val categoryOverride: ExpenseCategory? = null,
    val parsedPreview: ParsedExpense? = null,
    val categorySuggestions: List<CategorySuggestion> = emptyList(),
    val voiceState: VoiceState = VoiceState.Idle,
    val isVoiceAvailable: Boolean = false,
    val backupState: BackupState = BackupState.Idle,
    val driveBackupHint: String = "",
    val allExpenses: List<Expense> = emptyList(),
    val categories: List<ExpenseCategory> = DefaultCategories.all,
    val preferences: UserPreferences = UserPreferences(),
    val homeSortOption: ExpenseSortOption = ExpenseSortOption.NEWEST,
    val homeGroupOption: ExpenseGroupOption = ExpenseGroupOption.DATE,
    val homeDateRange: DateRangeFilter? = null,
    val selectedPeriod: ReportPeriod = ReportPeriod.MONTH,
    val customDateRange: DateRangeFilter? = null,
    val reportSortOption: ExpenseSortOption = ExpenseSortOption.NEWEST,
    val reportGroupOption: ExpenseGroupOption = ExpenseGroupOption.DATE,
    val selectedReportCategory: ExpenseCategory? = null,
    val searchQuery: String = "",
    val report: SpendingReport = SpendingAnalytics.generateReport(emptyList(), ReportPeriod.MONTH, 10000.0),
    val todayTotal: Double = 0.0,
    val todayCount: Int = 0,
    val editingExpense: Expense? = null,
    val lastDeletedExpense: Expense? = null,
    val statusMessage: String? = null
)

class SpendSnapStateHolder(
    private val repository: ExpenseRepository,
    private val voiceController: VoiceInputController,
    private val scope: CoroutineScope,
    private val driveBackupController: DriveBackupController = NoOpDriveBackupController(),
    private val nowProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) {
    private val _uiState = MutableStateFlow(
        SpendSnapUiState(
            isVoiceAvailable = voiceController.isAvailable,
            driveBackupHint = driveBackupController.platformHint
        )
    )
    val uiState: StateFlow<SpendSnapUiState> = _uiState.asStateFlow()

    init {
        observeDatabase()
        observeVoice()
        observeBackup()
    }

    private fun observeDatabase() {
        scope.launch {
            combine(
                repository.observeAllExpenses(),
                repository.observeCategories(),
                repository.observePreferences()
            ) { expenses, categories, prefs ->
                Triple(expenses, categories, prefs)
            }.collect { (expenses, categories, prefs) ->
                _uiState.update { current ->
                    val now = nowProvider()
                    val todayReport = SpendingAnalytics.generateReport(
                        allExpenses = expenses,
                        period = ReportPeriod.TODAY,
                        monthlyBudget = prefs.monthlyBudget,
                        nowEpochMs = now
                    )
                    val activeReport = SpendingAnalytics.generateReport(
                        allExpenses = expenses,
                        period = current.selectedPeriod,
                        monthlyBudget = prefs.monthlyBudget,
                        customDateRange = current.customDateRange,
                        nowEpochMs = now
                    )
                    val parsed = SmartExpenseParser.parse(
                        rawText = current.inputText,
                        availableCategories = categories,
                        existingExpenses = expenses,
                        categoryOverride = current.categoryOverride
                    )
                    val suggestions = SmartExpenseParser.suggestCategories(
                        rawInput = current.inputText,
                        availableCategories = categories,
                        existingExpenses = expenses
                    )
                    current.copy(
                        allExpenses = expenses,
                        categories = categories,
                        preferences = prefs,
                        todayTotal = todayReport.totalSpent,
                        todayCount = todayReport.transactionCount,
                        report = activeReport,
                        parsedPreview = parsed,
                        categorySuggestions = suggestions
                    )
                }
            }
        }
    }

    private fun observeVoice() {
        scope.launch {
            voiceController.state.collect { voice ->
                when (voice) {
                    is VoiceState.Listening -> {
                        _uiState.update { current ->
                            val text = voice.partialText.ifBlank { current.inputText }
                            current.copy(
                                voiceState = voice,
                                inputText = text,
                                inputSource = InputSource.VOICE,
                                parsedPreview = SmartExpenseParser.parse(
                                    rawText = text,
                                    availableCategories = current.categories,
                                    existingExpenses = current.allExpenses,
                                    categoryOverride = current.categoryOverride
                                ),
                                categorySuggestions = SmartExpenseParser.suggestCategories(
                                    rawInput = text,
                                    availableCategories = current.categories,
                                    existingExpenses = current.allExpenses
                                )
                            )
                        }
                    }
                    is VoiceState.Result -> {
                        val spoken = voice.text.trim()
                        val state = _uiState.value
                        val parsed = SmartExpenseParser.parse(
                            rawText = spoken,
                            availableCategories = state.categories,
                            existingExpenses = state.allExpenses,
                            categoryOverride = state.categoryOverride
                        )
                        _uiState.update {
                            it.copy(
                                voiceState = VoiceState.Idle,
                                inputText = spoken,
                                inputSource = InputSource.VOICE,
                                parsedPreview = parsed,
                                categorySuggestions = SmartExpenseParser.suggestCategories(
                                    rawInput = spoken,
                                    availableCategories = state.categories,
                                    existingExpenses = state.allExpenses
                                )
                            )
                        }
                        voiceController.clearState()
                        if (parsed != null && state.preferences.autoSaveVoice) {
                            saveParsedExpense(
                                parsed = parsed,
                                source = InputSource.VOICE,
                                hasExplicitOverride = state.categoryOverride != null
                            )
                        }
                    }
                    is VoiceState.Error -> {
                        _uiState.update {
                            it.copy(
                                voiceState = voice,
                                statusMessage = voice.message
                            )
                        }
                    }
                    VoiceState.Idle -> {
                        _uiState.update { it.copy(voiceState = VoiceState.Idle) }
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onInputTextChanged(newText: String) {
        _uiState.update { current ->
            current.copy(
                inputText = newText,
                inputSource = if (current.voiceState is VoiceState.Listening) InputSource.VOICE else InputSource.TEXT,
                parsedPreview = SmartExpenseParser.parse(
                    rawText = newText,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses,
                    categoryOverride = current.categoryOverride
                ),
                categorySuggestions = SmartExpenseParser.suggestCategories(
                    rawInput = newText,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses
                )
            )
        }
    }

    fun onCategoryOverrideSelected(category: ExpenseCategory?) {
        _uiState.update { current ->
            current.copy(
                categoryOverride = category,
                parsedPreview = SmartExpenseParser.parse(
                    rawText = current.inputText,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses,
                    categoryOverride = category
                )
            )
        }
    }

    fun onCategorySuggestionClicked(suggestion: CategorySuggestion) {
        _uiState.update { current ->
            val currentText = current.inputText.trim()
            val query = SmartExpenseParser.extractQueryFragment(currentText)
            val suggestedName = suggestion.category.displayName

            // If user typed a partial prefix of the suggested category/item without an amount yet, complete it cleanly
            val updatedText = if (
                current.parsedPreview == null &&
                query.isNotEmpty() &&
                suggestedName.lowercase().startsWith(query) &&
                suggestedName.lowercase() != query
            ) {
                "$suggestedName "
            } else {
                current.inputText
            }

            val overrideCat = if (suggestion.willAutoCreate) null else suggestion.category

            current.copy(
                inputText = updatedText,
                categoryOverride = overrideCat,
                parsedPreview = SmartExpenseParser.parse(
                    rawText = updatedText,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses,
                    categoryOverride = overrideCat
                ),
                categorySuggestions = SmartExpenseParser.suggestCategories(
                    rawInput = updatedText,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses
                )
            )
        }
    }

    fun createAndSelectCategory(rawName: String) {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return
        scope.launch {
            val category = repository.getOrCreateCategory(trimmed, nowProvider())
            onCategoryOverrideSelected(category)
            _uiState.update { it.copy(statusMessage = "Category '${category.displayName}' ready") }
        }
    }

    fun toggleVoiceInput() {
        val currentVoice = _uiState.value.voiceState
        if (currentVoice is VoiceState.Listening) {
            voiceController.stopListening()
        } else {
            _uiState.update {
                it.copy(
                    inputText = "",
                    parsedPreview = null,
                    categorySuggestions = emptyList(),
                    statusMessage = null
                )
            }
            voiceController.startListening(_uiState.value.preferences.voiceLocaleTag)
        }
    }

    fun applyQuickPreset(preset: QuickPreset) {
        val currentText = _uiState.value.inputText.trim()
        val numberOnly = SmartExpenseParser.normalizeArabicNumerals(currentText).toDoubleOrNull()
        if (numberOnly != null && numberOnly > 0.0) {
            val expense = ParsedExpense(
                title = preset.title,
                amount = numberOnly,
                category = preset.category,
                rawInput = "${preset.title} $currentText"
            )
            saveParsedExpense(expense, InputSource.QUICK, hasExplicitOverride = false)
            return
        }

        val prefill = if (preset.defaultAmount != null) {
            val amt = if (preset.defaultAmount % 1.0 == 0.0) {
                preset.defaultAmount.toLong().toString()
            } else {
                preset.defaultAmount.toString()
            }
            "${preset.title} $amt"
        } else {
            "${preset.title} "
        }
        _uiState.update { current ->
            current.copy(
                inputText = prefill,
                inputSource = InputSource.QUICK,
                categoryOverride = null,
                parsedPreview = SmartExpenseParser.parse(
                    rawText = prefill,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses,
                    categoryOverride = null
                ),
                categorySuggestions = SmartExpenseParser.suggestCategories(
                    rawInput = prefill,
                    availableCategories = current.categories,
                    existingExpenses = current.allExpenses
                )
            )
        }
    }

    fun saveCurrentInput(): Boolean {
        val state = _uiState.value
        val parsed = state.parsedPreview ?: return false
        saveParsedExpense(
            parsed = parsed,
            source = state.inputSource,
            hasExplicitOverride = state.categoryOverride != null
        )
        return true
    }

    private fun saveParsedExpense(
        parsed: ParsedExpense,
        source: InputSource,
        hasExplicitOverride: Boolean
    ) {
        scope.launch {
            val expense = Expense(
                title = parsed.title,
                amount = parsed.amount,
                category = parsed.category,
                rawInput = parsed.rawInput,
                inputSource = source,
                createdAtEpochMs = nowProvider()
            )
            val result = repository.addExpense(expense, hasExplicitCategoryOverride = hasExplicitOverride)
            val message = if (result.autoCreatedCategory != null) {
                "Saved ${parsed.title} • Auto-created '${result.autoCreatedCategory.displayName}' category"
            } else {
                "Saved ${parsed.title}"
            }
            _uiState.update {
                it.copy(
                    inputText = "",
                    categoryOverride = null,
                    parsedPreview = null,
                    categorySuggestions = emptyList(),
                    inputSource = InputSource.TEXT,
                    statusMessage = message
                )
            }
        }
    }

    fun startEditing(expense: Expense) {
        _uiState.update { it.copy(editingExpense = expense) }
    }

    fun dismissEditing() {
        _uiState.update { it.copy(editingExpense = null) }
    }

    fun saveEditedExpense(updated: Expense) {
        scope.launch {
            repository.updateExpense(updated)
            _uiState.update {
                it.copy(
                    editingExpense = null,
                    statusMessage = "Updated ${updated.title}"
                )
            }
        }
    }

    fun deleteExpense(expense: Expense) {
        scope.launch {
            repository.deleteExpense(expense.id)
            _uiState.update {
                it.copy(
                    lastDeletedExpense = expense,
                    statusMessage = "Deleted ${expense.title}"
                )
            }
        }
    }

    fun undoDelete() {
        val deleted = _uiState.value.lastDeletedExpense ?: return
        scope.launch {
            repository.addExpense(deleted.copy(id = 0L), hasExplicitCategoryOverride = true)
            _uiState.update {
                it.copy(
                    lastDeletedExpense = null,
                    statusMessage = "Restored ${deleted.title}"
                )
            }
        }
    }

    fun selectHomeSortOption(option: ExpenseSortOption) {
        _uiState.update { it.copy(homeSortOption = option) }
    }

    fun selectHomeGroupOption(option: ExpenseGroupOption) {
        _uiState.update { it.copy(homeGroupOption = option) }
    }

    fun setHomeDateRange(startDate: LocalDate, endDate: LocalDate) {
        val normalized = if (startDate <= endDate) {
            DateRangeFilter(startDate, endDate)
        } else {
            DateRangeFilter(endDate, startDate)
        }
        _uiState.update { it.copy(homeDateRange = normalized) }
    }

    fun clearHomeDateRange() {
        _uiState.update { it.copy(homeDateRange = null) }
    }

    fun selectReportPeriod(period: ReportPeriod) {
        _uiState.update { current ->
            val now = nowProvider()
            val today = FormatUtils.toLocalDate(now)
            val range = if (period == ReportPeriod.CUSTOM) {
                current.customDateRange ?: DateRangeFilter(today.minus(DatePeriod(days = 6)), today)
            } else {
                current.customDateRange
            }
            current.copy(
                selectedPeriod = period,
                customDateRange = range,
                selectedReportCategory = null,
                report = SpendingAnalytics.generateReport(
                    allExpenses = current.allExpenses,
                    period = period,
                    monthlyBudget = current.preferences.monthlyBudget,
                    customDateRange = range,
                    nowEpochMs = now
                )
            )
        }
    }

    fun setReportCustomDateRange(startDate: LocalDate, endDate: LocalDate) {
        val normalized = if (startDate <= endDate) {
            DateRangeFilter(startDate, endDate)
        } else {
            DateRangeFilter(endDate, startDate)
        }
        _uiState.update { current ->
            current.copy(
                selectedPeriod = ReportPeriod.CUSTOM,
                customDateRange = normalized,
                selectedReportCategory = null,
                report = SpendingAnalytics.generateReport(
                    allExpenses = current.allExpenses,
                    period = ReportPeriod.CUSTOM,
                    monthlyBudget = current.preferences.monthlyBudget,
                    customDateRange = normalized,
                    nowEpochMs = nowProvider()
                )
            )
        }
    }

    fun selectReportSortOption(option: ExpenseSortOption) {
        _uiState.update { it.copy(reportSortOption = option) }
    }

    fun selectReportGroupOption(option: ExpenseGroupOption) {
        _uiState.update { it.copy(reportGroupOption = option) }
    }

    fun toggleReportCategoryFilter(category: ExpenseCategory) {
        _uiState.update { current ->
            current.copy(
                selectedReportCategory = if (current.selectedReportCategory?.id == category.id) null else category
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateMonthlyBudget(budget: Double) {
        if (budget <= 0.0) return
        val updated = _uiState.value.preferences.copy(monthlyBudget = budget)
        scope.launch { repository.savePreferences(updated) }
    }

    fun updateAutoSaveVoice(enabled: Boolean) {
        val updated = _uiState.value.preferences.copy(autoSaveVoice = enabled)
        scope.launch { repository.savePreferences(updated) }
    }

    fun updateVoiceLocale(localeTag: String) {
        val updated = _uiState.value.preferences.copy(voiceLocaleTag = localeTag)
        scope.launch { repository.savePreferences(updated) }
    }

    fun loadSampleData() {
        scope.launch {
            val now = nowProvider()
            val hour = 3_600_000L
            val day = 24 * hour
            val samples = listOf(
                Expense(title = "Coffee", amount = 65.0, category = DefaultCategories.FOOD, rawInput = "Coffee 65", inputSource = InputSource.VOICE, createdAtEpochMs = now - 2 * hour),
                Expense(title = "Uber to Office", amount = 95.0, category = DefaultCategories.TRANSPORT, rawInput = "Uber to office 95", inputSource = InputSource.TEXT, createdAtEpochMs = now - 4 * hour),
                Expense(title = "coffee", amount = 70.0, category = DefaultCategories.FOOD, rawInput = "coffee 70", inputSource = InputSource.TEXT, createdAtEpochMs = now - day - 2 * hour),
                Expense(title = "Supermarket Groceries", amount = 480.0, category = DefaultCategories.GROCERIES, rawInput = "Supermarket groceries 480", inputSource = InputSource.VOICE, createdAtEpochMs = now - day - 4 * hour),
                Expense(title = "Lunch with Team", amount = 220.0, category = DefaultCategories.FOOD, rawInput = "Lunch with team 220", inputSource = InputSource.TEXT, createdAtEpochMs = now - day - 6 * hour),
                Expense(title = "Home Internet Bill", amount = 340.0, category = DefaultCategories.BILLS, rawInput = "Home internet bill 340", inputSource = InputSource.QUICK, createdAtEpochMs = now - 2 * day),
                Expense(title = "Pharmacy Vitamins", amount = 175.0, category = DefaultCategories.HEALTH, rawInput = "Pharmacy vitamins 175", inputSource = InputSource.VOICE, createdAtEpochMs = now - 3 * day),
                Expense(title = "Cinema Tickets", amount = 260.0, category = DefaultCategories.ENTERTAINMENT, rawInput = "Cinema tickets 260", inputSource = InputSource.TEXT, createdAtEpochMs = now - 4 * day),
                Expense(title = "Running Shoes", amount = 1250.0, category = DefaultCategories.SHOPPING, rawInput = "Running shoes 1250", inputSource = InputSource.TEXT, createdAtEpochMs = now - 5 * day),
                Expense(title = "Electricity Bill", amount = 590.0, category = DefaultCategories.BILLS, rawInput = "Electricity bill 590", inputSource = InputSource.TEXT, createdAtEpochMs = now - 12 * day),
            )
            samples.forEach { repository.addExpense(it, hasExplicitCategoryOverride = false) }
            _uiState.update { it.copy(statusMessage = "Added 10 sample expenses") }
        }
    }

    private fun observeBackup() {
        scope.launch {
            driveBackupController.state.collect { backup ->
                when (backup) {
                    is BackupState.Idle -> _uiState.update { it.copy(backupState = backup) }
                    is BackupState.InProgress -> _uiState.update { it.copy(backupState = backup) }
                    is BackupState.BackupSaved -> {
                        _uiState.update {
                            it.copy(
                                backupState = BackupState.Idle,
                                statusMessage = "Backed up safely to ${backup.targetName}"
                            )
                        }
                        driveBackupController.clearState()
                    }
                    is BackupState.RestoreContentLoaded -> {
                        restoreFromJsonString(backup.jsonContent, backup.sourceName)
                        driveBackupController.clearState()
                    }
                    is BackupState.Error -> {
                        _uiState.update {
                            it.copy(
                                backupState = BackupState.Idle,
                                statusMessage = backup.message
                            )
                        }
                        driveBackupController.clearState()
                    }
                }
            }
        }
    }

    fun backupToDrive() {
        scope.launch {
            val now = nowProvider()
            val snapshot = repository.exportBackupSnapshot(now)
            val json = SpendSnapBackupSerializer.encode(snapshot)
            val dateStr = FormatUtils.toLocalDate(now).toString()
            driveBackupController.exportBackupToDrive(
                suggestedFileName = "spendsnap-backup-$dateStr.json",
                jsonContent = json
            )
        }
    }

    fun restoreFromDrive() {
        driveBackupController.importBackupFromDrive()
    }

    fun restoreFromJsonString(json: String, sourceLabel: String = "backup") {
        scope.launch {
            try {
                val parsed = SpendSnapBackupSerializer.decode(json)
                val summary = repository.restoreFromBackup(parsed)
                val msg = buildString {
                    append("Restored ${summary.addedExpenses} ")
                    append(if (summary.addedExpenses == 1) "entry" else "entries")
                    if (summary.restoredCategories > 0) {
                        append(", ${summary.restoredCategories} categories")
                    }
                    if (summary.skippedDuplicates > 0) {
                        append(" (${summary.skippedDuplicates} already saved)")
                    }
                }
                _uiState.update {
                    it.copy(
                        backupState = BackupState.Idle,
                        statusMessage = msg
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        backupState = BackupState.Idle,
                        statusMessage = "Could not restore $sourceLabel: ${e.message ?: "invalid backup"}"
                    )
                }
            }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun buildCsvExport(): String = SpendingAnalytics.exportCsv(_uiState.value.allExpenses)
}
