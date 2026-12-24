package com.spendsnap.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.spendsnap.app.db.SpendSnapDatabase
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.SupportedCurrency
import com.spendsnap.app.domain.model.UserPreferences
import com.spendsnap.app.presentation.SpendSnapStateHolder
import com.spendsnap.app.voice.VoiceInputController
import com.spendsnap.app.voice.VoiceState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SqlDelightExpenseRepositoryTest {

    private fun createInMemoryRepository(dispatcher: kotlinx.coroutines.CoroutineDispatcher): SqlDelightExpenseRepository {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SpendSnapDatabase.Schema.create(driver)
        return SqlDelightExpenseRepository(driver = driver, ioDispatcher = dispatcher)
    }

    @Test
    fun crudAndPreferencesPersistLocallyInSqlite() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = createInMemoryRepository(dispatcher)

        val id = repo.addExpense(
            Expense(
                title = "Iced Latte",
                amount = 65.0,
                currency = "EGP",
                category = ExpenseCategory.FOOD,
                rawInput = "Iced Latte 65",
                inputSource = InputSource.TEXT,
                createdAtEpochMs = 1_735_000_000_000L
            )
        )
        assertTrue(id > 0L)

        val loaded = repo.observeAllExpenses().first()
        assertEquals(1, loaded.size)
        assertEquals("Iced Latte", loaded.first().title)
        assertEquals(65.0, loaded.first().amount)

        repo.updateExpense(loaded.first().copy(title = "Double Latte", amount = 80.0))
        val updated = repo.observeAllExpenses().first()
        assertEquals("Double Latte", updated.first().title)
        assertEquals(80.0, updated.first().amount)

        repo.savePreferences(
            UserPreferences(
                currency = SupportedCurrency.USD,
                monthlyBudget = 2500.0,
                autoSaveVoice = true,
                voiceLocaleTag = "ar-EG"
            )
        )
        val prefs = repo.observePreferences().first()
        assertEquals(SupportedCurrency.USD, prefs.currency)
        assertEquals(2500.0, prefs.monthlyBudget)
        assertEquals(true, prefs.autoSaveVoice)
        assertEquals("ar-EG", prefs.voiceLocaleTag)

        repo.deleteExpense(id)
        assertTrue(repo.observeAllExpenses().first().isEmpty())
    }

    @Test
    fun stateHolderSavesTypedAndVoiceExpensesAndSupportsUndo() = runTest {
        val dispatcher = kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)
        val repo = createInMemoryRepository(dispatcher)
        val fakeVoice = FakeVoiceInputController()
        val fixedNow = 1_735_050_000_000L
        var caughtError: Throwable? = null
        val holderScope = kotlinx.coroutines.CoroutineScope(
            dispatcher + kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.CoroutineExceptionHandler { _, e ->
                caughtError = e
            }
        )

        val holder = SpendSnapStateHolder(
            repository = repo,
            voiceController = fakeVoice,
            scope = holderScope,
            nowProvider = { fixedNow }
        )
        advanceUntilIdle()

        // Type & save
        holder.onInputTextChanged("Uber to work 95")
        assertEquals("Uber to work", holder.uiState.value.parsedPreview?.title)
        assertEquals(95.0, holder.uiState.value.parsedPreview?.amount)
        assertTrue(holder.saveCurrentInput())
        advanceUntilIdle()

        if (caughtError != null) throw AssertionError("Uncaught coroutine error", caughtError)
        assertEquals(1, repo.observeAllExpenses().first().size, "Expected 1 row persisted in SQLite; status=${holder.uiState.value.statusMessage}")
        assertEquals(1, holder.uiState.value.allExpenses.size, "Expected reactive state holder to reflect SQLite row; status=${holder.uiState.value.statusMessage}")
        assertEquals(fixedNow, holder.uiState.value.allExpenses.first().createdAtEpochMs)

        // Enable voice auto-save and emit voice result
        holder.updateAutoSaveVoice(true)
        advanceUntilIdle()
        fakeVoice.emitResult("Bought coffee for 55")
        advanceUntilIdle()

        assertEquals(2, holder.uiState.value.allExpenses.size)
        assertEquals(InputSource.VOICE, holder.uiState.value.allExpenses.first { it.title == "Coffee" }.inputSource)

        // Delete & undo
        val toDelete = holder.uiState.value.allExpenses.first()
        holder.deleteExpense(toDelete)
        advanceUntilIdle()
        assertEquals(1, holder.uiState.value.allExpenses.size)

        holder.undoDelete()
        advanceUntilIdle()
        assertEquals(2, holder.uiState.value.allExpenses.size)
        holderScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
    }

    private class FakeVoiceInputController : VoiceInputController {
        private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
        override val state: StateFlow<VoiceState> = _state
        override val isAvailable: Boolean = true
        override fun startListening(localeTag: String) {
            _state.value = VoiceState.Listening("")
        }
        override fun stopListening() {
            _state.value = VoiceState.Idle
        }
        override fun clearState() {
            _state.value = VoiceState.Idle
        }
        fun emitResult(text: String) {
            _state.value = VoiceState.Result(text)
        }
    }
}
