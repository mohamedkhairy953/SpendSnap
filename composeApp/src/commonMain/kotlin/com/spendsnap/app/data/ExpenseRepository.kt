package com.spendsnap.app.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.db.SqlDriver
import com.spendsnap.app.db.ExpenseEntity
import com.spendsnap.app.db.SpendSnapDatabase
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.SupportedCurrency
import com.spendsnap.app.domain.model.UserPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

interface ExpenseRepository {
    fun observeAllExpenses(): Flow<List<Expense>>
    fun observePreferences(): Flow<UserPreferences>
    suspend fun addExpense(expense: Expense): Long
    suspend fun updateExpense(expense: Expense)
    suspend fun deleteExpense(id: Long)
    suspend fun clearAllExpenses()
    suspend fun savePreferences(preferences: UserPreferences)
}

class SqlDelightExpenseRepository(
    driver: SqlDriver,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ExpenseRepository {

    private val database = SpendSnapDatabase(driver)
    private val queries = database.spendSnapQueries

    override fun observeAllExpenses(): Flow<List<Expense>> =
        queries.selectAllExpenses()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows -> rows.map { it.toDomain() } }

    override fun observePreferences(): Flow<UserPreferences> =
        queries.selectAllSettings()
            .asFlow()
            .mapToList(ioDispatcher)
            .map { rows ->
                val map = rows.associate { it.setting_key to it.setting_value }
                UserPreferences(
                    currency = SupportedCurrency.fromCode(map[KEY_CURRENCY] ?: SupportedCurrency.EGP.code),
                    monthlyBudget = map[KEY_BUDGET]?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 10000.0,
                    autoSaveVoice = map[KEY_AUTO_SAVE_VOICE]?.toBooleanStrictOrNull() ?: false,
                    voiceLocaleTag = map[KEY_VOICE_LOCALE] ?: "en-US"
                )
            }

    override suspend fun addExpense(expense: Expense): Long = withContext(ioDispatcher) {
        queries.transactionWithResult {
            queries.insertExpense(
                title = expense.title.trim(),
                amount = expense.amount,
                currency = expense.currency,
                category = expense.category.id,
                raw_input = expense.rawInput.trim(),
                input_source = expense.inputSource.id,
                created_at_epoch_ms = expense.createdAtEpochMs
            )
            queries.lastInsertRowId().executeAsOne()
        }
    }

    override suspend fun updateExpense(expense: Expense): Unit = withContext(ioDispatcher) {
        queries.updateExpense(
            title = expense.title.trim(),
            amount = expense.amount,
            currency = expense.currency,
            category = expense.category.id,
            raw_input = expense.rawInput.trim(),
            created_at_epoch_ms = expense.createdAtEpochMs,
            id = expense.id
        )
    }

    override suspend fun deleteExpense(id: Long): Unit = withContext(ioDispatcher) {
        queries.deleteExpenseById(id)
    }

    override suspend fun clearAllExpenses(): Unit = withContext(ioDispatcher) {
        queries.deleteAllExpenses()
    }

    override suspend fun savePreferences(preferences: UserPreferences): Unit = withContext(ioDispatcher) {
        queries.transaction {
            queries.upsertSetting(KEY_CURRENCY, preferences.currency.code)
            queries.upsertSetting(KEY_BUDGET, preferences.monthlyBudget.toString())
            queries.upsertSetting(KEY_AUTO_SAVE_VOICE, preferences.autoSaveVoice.toString())
            queries.upsertSetting(KEY_VOICE_LOCALE, preferences.voiceLocaleTag)
        }
    }

    private fun ExpenseEntity.toDomain(): Expense = Expense(
        id = id,
        title = title,
        amount = amount,
        currency = currency,
        category = ExpenseCategory.fromId(category),
        rawInput = raw_input,
        inputSource = InputSource.fromId(input_source),
        createdAtEpochMs = created_at_epoch_ms
    )

    companion object {
        private const val KEY_CURRENCY = "currency"
        private const val KEY_BUDGET = "monthly_budget"
        private const val KEY_AUTO_SAVE_VOICE = "auto_save_voice"
        private const val KEY_VOICE_LOCALE = "voice_locale"
    }
}
