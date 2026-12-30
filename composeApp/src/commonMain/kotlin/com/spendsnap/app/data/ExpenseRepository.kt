package com.spendsnap.app.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.db.SqlDriver
import com.spendsnap.app.db.CategoryEntity
import com.spendsnap.app.db.ExpenseEntity
import com.spendsnap.app.db.SpendSnapDatabase
import com.spendsnap.app.domain.model.CategoryPalette
import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class SaveExpenseResult(
    val expenseId: Long,
    val assignedCategory: ExpenseCategory,
    val autoCreatedCategory: ExpenseCategory? = null
)

interface ExpenseRepository {
    fun observeAllExpenses(): Flow<List<Expense>>
    fun observeCategories(): Flow<List<ExpenseCategory>>
    fun observePreferences(): Flow<UserPreferences>
    suspend fun addExpense(expense: Expense, hasExplicitCategoryOverride: Boolean = false): SaveExpenseResult
    suspend fun getOrCreateCategory(name: String, createdAtEpochMs: Long = 0L): ExpenseCategory
    suspend fun updateExpense(expense: Expense)
    suspend fun deleteExpense(id: Long)
    suspend fun exportBackupSnapshot(exportedAtEpochMs: Long): com.spendsnap.app.backup.SpendSnapBackupData
    suspend fun restoreFromBackup(data: com.spendsnap.app.backup.SpendSnapBackupData): com.spendsnap.app.backup.RestoreBackupSummary
    suspend fun savePreferences(preferences: UserPreferences)
}

class SqlDelightExpenseRepository(
    driver: SqlDriver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ExpenseRepository {

    private val database = SpendSnapDatabase(driver)
    private val queries = database.spendSnapQueries

    init {
        seedDefaultCategories()
    }

    private fun seedDefaultCategories() {
        queries.transaction {
            DefaultCategories.all.forEach { cat ->
                queries.insertCategoryIgnore(
                    name = cat.displayName,
                    normalized_name = cat.id,
                    color_hex = cat.colorHex,
                    is_custom = 0L,
                    created_at_epoch_ms = 0L
                )
            }
        }
    }

    override fun observeCategories(): Flow<List<ExpenseCategory>> =
        queries.selectAllCategories()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows ->
                val byId = LinkedHashMap<String, ExpenseCategory>()
                DefaultCategories.all.forEach { byId[it.id] = it }
                rows.forEach { row ->
                    val cat = row.toDomain()
                    byId[cat.id] = cat
                }
                byId.values.toList()
            }

    override fun observeAllExpenses(): Flow<List<Expense>> =
        combine(
            queries.selectAllExpenses().asFlow().mapToList(ioDispatcher),
            observeCategories()
        ) { rows, categories ->
            rows.map { it.toDomain(categories) }
        }

    override fun observePreferences(): Flow<UserPreferences> =
        queries.selectAllSettings()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows ->
                val map = rows.associate { it.setting_key to it.setting_value }
                UserPreferences(
                    monthlyBudget = map[KEY_BUDGET]?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 10000.0,
                    autoSaveVoice = map[KEY_AUTO_SAVE_VOICE]?.toBooleanStrictOrNull() ?: false,
                    voiceLocaleTag = map[KEY_VOICE_LOCALE] ?: "en-US"
                )
            }

    override suspend fun getOrCreateCategory(name: String, createdAtEpochMs: Long): ExpenseCategory =
        withContext(ioDispatcher) {
            val normalized = DefaultCategories.normalizeKey(name)
            if (normalized.isEmpty()) return@withContext DefaultCategories.OTHER

            queries.transactionWithResult {
                val existing = queries.selectCategoryByNormalizedName(normalized).executeAsOneOrNull()
                if (existing != null) {
                    return@transactionWithResult existing.toDomain()
                }
                val displayName = DefaultCategories.formatDisplayName(name)
                val color = CategoryPalette.colorForName(normalized)
                queries.insertCategoryIgnore(
                    name = displayName,
                    normalized_name = normalized,
                    color_hex = color,
                    is_custom = 1L,
                    created_at_epoch_ms = createdAtEpochMs
                )
                ExpenseCategory(
                    id = normalized,
                    displayName = displayName,
                    colorHex = color,
                    isCustom = true
                )
            }
        }

    override suspend fun addExpense(
        expense: Expense,
        hasExplicitCategoryOverride: Boolean
    ): SaveExpenseResult = withContext(ioDispatcher) {
        val trimmedTitle = expense.title.trim()
        val normalizedTitle = DefaultCategories.normalizeKey(trimmedTitle)

        queries.transactionWithResult {
            var assignedCategory = expense.category
            var autoCreated: ExpenseCategory? = null

            if (!hasExplicitCategoryOverride && normalizedTitle.isNotEmpty()) {
                val existingCategory = queries.selectCategoryByNormalizedName(normalizedTitle).executeAsOneOrNull()
                if (existingCategory != null) {
                    assignedCategory = existingCategory.toDomain()
                } else {
                    val existingSameNameCount = queries.countExpensesByNormalizedTitle(normalizedTitle).executeAsOne()
                    if (existingSameNameCount > 0L) {
                        val displayName = DefaultCategories.formatDisplayName(trimmedTitle)
                        val color = CategoryPalette.colorForName(normalizedTitle)
                        queries.insertCategoryIgnore(
                            name = displayName,
                            normalized_name = normalizedTitle,
                            color_hex = color,
                            is_custom = 1L,
                            created_at_epoch_ms = expense.createdAtEpochMs
                        )
                        queries.updateCategoryForNormalizedTitle(
                            category = normalizedTitle,
                            normalized_title = normalizedTitle
                        )
                        val created = ExpenseCategory(
                            id = normalizedTitle,
                            displayName = displayName,
                            colorHex = color,
                            isCustom = true
                        )
                        assignedCategory = created
                        autoCreated = created
                    }
                }
            }

            // Ensure custom category exists in CategoryEntity
            if (assignedCategory.isCustom) {
                queries.insertCategoryIgnore(
                    name = assignedCategory.displayName,
                    normalized_name = assignedCategory.id,
                    color_hex = assignedCategory.colorHex,
                    is_custom = 1L,
                    created_at_epoch_ms = expense.createdAtEpochMs
                )
            }

            queries.insertExpense(
                title = trimmedTitle,
                normalized_title = normalizedTitle,
                amount = expense.amount,
                category = assignedCategory.id,
                raw_input = expense.rawInput.trim(),
                input_source = expense.inputSource.id,
                created_at_epoch_ms = expense.createdAtEpochMs
            )
            val rowId = queries.lastInsertRowId().executeAsOne()
            SaveExpenseResult(
                expenseId = rowId,
                assignedCategory = assignedCategory,
                autoCreatedCategory = autoCreated
            )
        }
    }

    override suspend fun updateExpense(expense: Expense): Unit = withContext(ioDispatcher) {
        val trimmedTitle = expense.title.trim()
        val normalizedTitle = DefaultCategories.normalizeKey(trimmedTitle)
        queries.transaction {
            if (expense.category.isCustom) {
                queries.insertCategoryIgnore(
                    name = expense.category.displayName,
                    normalized_name = expense.category.id,
                    color_hex = expense.category.colorHex,
                    is_custom = 1L,
                    created_at_epoch_ms = expense.createdAtEpochMs
                )
            }
            queries.updateExpense(
                title = trimmedTitle,
                normalized_title = normalizedTitle,
                amount = expense.amount,
                category = expense.category.id,
                raw_input = expense.rawInput.trim(),
                created_at_epoch_ms = expense.createdAtEpochMs,
                id = expense.id
            )
        }
    }

    override suspend fun deleteExpense(id: Long): Unit = withContext(ioDispatcher) {
        queries.deleteExpenseById(id)
    }

    override suspend fun exportBackupSnapshot(
        exportedAtEpochMs: Long
    ): com.spendsnap.app.backup.SpendSnapBackupData = withContext(ioDispatcher) {
        queries.transactionWithResult {
            val categoryRows = queries.selectAllCategories().executeAsList().map { it.toDomain() }
            val byId = LinkedHashMap<String, ExpenseCategory>()
            DefaultCategories.all.forEach { byId[it.id] = it }
            categoryRows.forEach { byId[it.id] = it }
            val allCategories = byId.values.toList()

            val expenses = queries.selectAllExpenses().executeAsList().map { it.toDomain(allCategories) }
            val settingsMap = queries.selectAllSettings().executeAsList()
                .associate { it.setting_key to it.setting_value }
            val prefs = UserPreferences(
                monthlyBudget = settingsMap[KEY_BUDGET]?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 10000.0,
                autoSaveVoice = settingsMap[KEY_AUTO_SAVE_VOICE]?.toBooleanStrictOrNull() ?: false,
                voiceLocaleTag = settingsMap[KEY_VOICE_LOCALE] ?: "en-US"
            )
            com.spendsnap.app.backup.SpendSnapBackupData(
                version = 2,
                exportedAtEpochMs = exportedAtEpochMs,
                preferences = prefs,
                categories = allCategories,
                expenses = expenses
            )
        }
    }

    override suspend fun restoreFromBackup(
        data: com.spendsnap.app.backup.SpendSnapBackupData
    ): com.spendsnap.app.backup.RestoreBackupSummary = withContext(ioDispatcher) {
        queries.transactionWithResult {
            var restoredCategories = 0
            val existingCategoryKeys = queries.selectAllCategories().executeAsList()
                .map { it.normalized_name }
                .toMutableSet()

            for (cat in data.categories) {
                val key = DefaultCategories.normalizeKey(cat.id.ifBlank { cat.displayName })
                if (key.isNotEmpty() && existingCategoryKeys.add(key)) {
                    queries.insertCategoryIgnore(
                        name = cat.displayName.ifBlank { DefaultCategories.formatDisplayName(key) },
                        normalized_name = key,
                        color_hex = cat.colorHex,
                        is_custom = if (cat.isCustom) 1L else 0L,
                        created_at_epoch_ms = data.exportedAtEpochMs
                    )
                    restoredCategories++
                }
            }

            // Build deduplication signature set from existing local rows so we NEVER delete or duplicate data
            val existingSignatures = queries.selectAllExpenses().executeAsList()
                .map { row ->
                    Triple(
                        row.created_at_epoch_ms,
                        DefaultCategories.normalizeKey(row.title),
                        kotlin.math.round(row.amount * 100.0).toLong()
                    )
                }
                .toMutableSet()

            var addedExpenses = 0
            var skippedDuplicates = 0

            for (exp in data.expenses) {
                val trimmedTitle = exp.title.trim()
                val normTitle = DefaultCategories.normalizeKey(trimmedTitle)
                val sig = Triple(
                    exp.createdAtEpochMs,
                    normTitle,
                    kotlin.math.round(exp.amount * 100.0).toLong()
                )
                if (!existingSignatures.add(sig)) {
                    skippedDuplicates++
                    continue
                }

                val catKey = DefaultCategories.normalizeKey(exp.category.id.ifBlank { exp.category.displayName })
                if (catKey.isNotEmpty() && existingCategoryKeys.add(catKey)) {
                    queries.insertCategoryIgnore(
                        name = exp.category.displayName,
                        normalized_name = catKey,
                        color_hex = exp.category.colorHex,
                        is_custom = if (exp.category.isCustom) 1L else 0L,
                        created_at_epoch_ms = exp.createdAtEpochMs
                    )
                    restoredCategories++
                }

                queries.insertExpense(
                    title = trimmedTitle,
                    normalized_title = normTitle,
                    amount = exp.amount,
                    category = catKey.ifEmpty { DefaultCategories.OTHER.id },
                    raw_input = exp.rawInput.trim(),
                    input_source = exp.inputSource.id,
                    created_at_epoch_ms = exp.createdAtEpochMs
                )
                addedExpenses++
            }

            com.spendsnap.app.backup.RestoreBackupSummary(
                addedExpenses = addedExpenses,
                skippedDuplicates = skippedDuplicates,
                restoredCategories = restoredCategories
            )
        }
    }

    override suspend fun savePreferences(preferences: UserPreferences): Unit = withContext(ioDispatcher) {
        queries.transaction {
            queries.upsertSetting(KEY_BUDGET, preferences.monthlyBudget.toString())
            queries.upsertSetting(KEY_AUTO_SAVE_VOICE, preferences.autoSaveVoice.toString())
            queries.upsertSetting(KEY_VOICE_LOCALE, preferences.voiceLocaleTag)
        }
    }

    private fun ExpenseEntity.toDomain(categories: List<ExpenseCategory>): Expense = Expense(
        id = id,
        title = title,
        amount = amount,
        category = DefaultCategories.resolve(category, categories),
        rawInput = raw_input,
        inputSource = InputSource.fromId(input_source),
        createdAtEpochMs = created_at_epoch_ms
    )

    private fun CategoryEntity.toDomain(): ExpenseCategory = ExpenseCategory(
        id = normalized_name,
        displayName = name,
        colorHex = color_hex,
        isCustom = is_custom != 0L
    )

    companion object {
        private const val KEY_BUDGET = "monthly_budget"
        private const val KEY_AUTO_SAVE_VOICE = "auto_save_voice"
        private const val KEY_VOICE_LOCALE = "voice_locale"
    }
}
