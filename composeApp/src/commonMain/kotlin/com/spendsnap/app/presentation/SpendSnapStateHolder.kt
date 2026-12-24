package com.spendsnap.app.presentation

import com.spendsnap.app.data.ExpenseRepository
import com.spendsnap.app.domain.analytics.ReportPeriod
import com.spendsnap.app.domain.analytics.SpendingAnalytics
import com.spendsnap.app.domain.analytics.SpendingReport
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.QuickPreset
import com.spendsnap.app.domain.model.SupportedCurrency
import com.spendsnap.app.domain.model.UserPreferences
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
    val voiceState: VoiceState = VoiceState.Idle,
    val isVoiceAvailable: Boolean = false,
    val allExpenses: List<Expense> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val selectedPeriod: ReportPeriod = ReportPeriod.MONTH,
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
    private val nowProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) {
    private val _uiState = MutableStateFlow(
        SpendSnapUiState(isVoiceAvailable = voiceController.isAvailable)
    )
    val uiState: StateFlow<SpendSnapUiState> = _uiState.asStateFlow()

    init {
        observeDatabase()
        observeVoice()
    }

    private fun observeDatabase() {
        scope.launch {
            combine(
                repository.observeAllExpenses(),
                repository.observePreferences()
            ) { expenses, prefs ->
                expenses to prefs
            }.collect { (expenses, prefs) ->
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
                        nowEpochMs = now
                    )
                    current.copy(
                        allExpenses = expenses,
                        preferences = prefs,
                        todayTotal = todayReport.totalSpent,
                        todayCount = todayReport.transactionCount,
                        report = activeReport,
                        parsedPreview = SmartExpenseParser.parse(
                            rawText = current.inputText,
                            defaultCurrency = prefs.currency,
                            categoryOverride = current.categoryOverride
                        )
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
                                    defaultCurrency = current.preferences.currency,
                                    categoryOverride = current.categoryOverride
                                )
                            )
                        }
                    }
                    is VoiceState.Result -> {
                        val spoken = voice.text.trim()
                        val state = _uiState.value
                        val parsed = SmartExpenseParser.parse(
                            rawText = spoken,
                            defaultCurrency = state.preferences.currency,
                            categoryOverride = state.categoryOverride
                        )
                        _uiState.update {
                            it.copy(
                                voiceState = VoiceState.Idle,
                                inputText = spoken,
                                inputSource = InputSource.VOICE,
                                parsedPreview = parsed
                            )
                        }
                        voiceController.clearState()
                        if (parsed != null && state.preferences.autoSaveVoice) {
                            saveParsedExpense(parsed, InputSource.VOICE)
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
                    defaultCurrency = current.preferences.currency,
                    categoryOverride = current.categoryOverride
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
                    defaultCurrency = current.preferences.currency,
                    categoryOverride = category
                )
            )
        }
    }

    fun toggleVoiceInput() {
        val currentVoice = _uiState.value.voiceState
        if (currentVoice is VoiceState.Listening) {
            voiceController.stopListening()
        } else {
            _uiState.update { it.copy(inputText = "", parsedPreview = null, statusMessage = null) }
            voiceController.startListening(_uiState.value.preferences.voiceLocaleTag)
        }
    }

    fun applyQuickPreset(preset: QuickPreset) {
        val currentText = _uiState.value.inputText.trim()
        // If user already typed just a number (e.g. "45"), combine it with preset title & save immediately!
        val numberOnly = SmartExpenseParser.normalizeArabicNumerals(currentText).toDoubleOrNull()
        if (numberOnly != null && numberOnly > 0.0) {
            val expense = ParsedExpense(
                title = preset.title,
                amount = numberOnly,
                currency = _uiState.value.preferences.currency,
                category = preset.category,
                rawInput = "${preset.title} $currentText"
            )
            saveParsedExpense(expense, InputSource.QUICK)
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
                categoryOverride = preset.category,
                parsedPreview = SmartExpenseParser.parse(
                    rawText = prefill,
                    defaultCurrency = current.preferences.currency,
                    categoryOverride = preset.category
                )
            )
        }
    }

    fun saveCurrentInput(): Boolean {
        val state = _uiState.value
        val parsed = state.parsedPreview ?: return false
        saveParsedExpense(parsed, state.inputSource)
        return true
    }

    private fun saveParsedExpense(parsed: ParsedExpense, source: InputSource) {
        scope.launch {
            val expense = Expense(
                title = parsed.title,
                amount = parsed.amount,
                currency = parsed.currency.code,
                category = parsed.category,
                rawInput = parsed.rawInput,
                inputSource = source,
                createdAtEpochMs = nowProvider()
            )
            repository.addExpense(expense)
            _uiState.update {
                it.copy(
                    inputText = "",
                    categoryOverride = null,
                    parsedPreview = null,
                    inputSource = InputSource.TEXT,
                    statusMessage = "Saved ${parsed.title}"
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
            repository.addExpense(deleted.copy(id = 0L))
            _uiState.update {
                it.copy(
                    lastDeletedExpense = null,
                    statusMessage = "Restored ${deleted.title}"
                )
            }
        }
    }

    fun selectReportPeriod(period: ReportPeriod) {
        _uiState.update { current ->
            current.copy(
                selectedPeriod = period,
                selectedReportCategory = null,
                report = SpendingAnalytics.generateReport(
                    allExpenses = current.allExpenses,
                    period = period,
                    monthlyBudget = current.preferences.monthlyBudget,
                    nowEpochMs = nowProvider()
                )
            )
        }
    }

    fun toggleReportCategoryFilter(category: ExpenseCategory) {
        _uiState.update { current ->
            current.copy(
                selectedReportCategory = if (current.selectedReportCategory == category) null else category
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateCurrency(currency: SupportedCurrency) {
        val updated = _uiState.value.preferences.copy(currency = currency)
        scope.launch { repository.savePreferences(updated) }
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
            val currency = _uiState.value.preferences.currency.code
            val hour = 3_600_000L
            val day = 24 * hour
            val samples = listOf(
                Expense(title = "Iced Latte", amount = 65.0, currency = currency, category = ExpenseCategory.FOOD, rawInput = "Iced latte 65", inputSource = InputSource.VOICE, createdAtEpochMs = now - 2 * hour),
                Expense(title = "Uber to Office", amount = 95.0, currency = currency, category = ExpenseCategory.TRANSPORT, rawInput = "Uber to office 95", inputSource = InputSource.TEXT, createdAtEpochMs = now - 4 * hour),
                Expense(title = "Supermarket Groceries", amount = 480.0, currency = currency, category = ExpenseCategory.GROCERIES, rawInput = "Supermarket groceries 480", inputSource = InputSource.VOICE, createdAtEpochMs = now - day - 3 * hour),
                Expense(title = "Lunch with Team", amount = 220.0, currency = currency, category = ExpenseCategory.FOOD, rawInput = "Lunch with team 220", inputSource = InputSource.TEXT, createdAtEpochMs = now - day - 6 * hour),
                Expense(title = "Home Internet Bill", amount = 340.0, currency = currency, category = ExpenseCategory.BILLS, rawInput = "Home internet bill 340", inputSource = InputSource.QUICK, createdAtEpochMs = now - 2 * day),
                Expense(title = "Pharmacy Vitamins", amount = 175.0, currency = currency, category = ExpenseCategory.HEALTH, rawInput = "Pharmacy vitamins 175", inputSource = InputSource.VOICE, createdAtEpochMs = now - 3 * day),
                Expense(title = "Cinema Tickets", amount = 260.0, currency = currency, category = ExpenseCategory.ENTERTAINMENT, rawInput = "Cinema tickets 260", inputSource = InputSource.TEXT, createdAtEpochMs = now - 4 * day),
                Expense(title = "Running Shoes", amount = 1250.0, currency = currency, category = ExpenseCategory.SHOPPING, rawInput = "Running shoes 1250", inputSource = InputSource.TEXT, createdAtEpochMs = now - 5 * day),
                Expense(title = "Fuel Refill", amount = 420.0, currency = currency, category = ExpenseCategory.TRANSPORT, rawInput = "Fuel refill 420", inputSource = InputSource.QUICK, createdAtEpochMs = now - 8 * day),
                Expense(title = "Electricity Bill", amount = 590.0, currency = currency, category = ExpenseCategory.BILLS, rawInput = "Electricity bill 590", inputSource = InputSource.TEXT, createdAtEpochMs = now - 12 * day),
            )
            samples.forEach { repository.addExpense(it) }
            _uiState.update { it.copy(statusMessage = "Added 10 sample expenses") }
        }
    }

    fun clearAllExpenses() {
        scope.launch {
            repository.clearAllExpenses()
            _uiState.update {
                it.copy(
                    lastDeletedExpense = null,
                    statusMessage = "Cleared all local expenses"
                )
            }
        }
    }

    fun consumeStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun buildCsvExport(): String = SpendingAnalytics.exportCsv(_uiState.value.allExpenses)
}
