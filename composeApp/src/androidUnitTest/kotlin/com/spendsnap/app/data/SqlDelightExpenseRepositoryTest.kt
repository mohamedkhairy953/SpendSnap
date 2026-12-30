package com.spendsnap.app.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.spendsnap.app.backup.BackupState
import com.spendsnap.app.backup.DriveBackupController
import com.spendsnap.app.backup.SpendSnapBackupSerializer
import com.spendsnap.app.db.SpendSnapDatabase
import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.UserPreferences
import com.spendsnap.app.presentation.SpendSnapStateHolder
import com.spendsnap.app.voice.VoiceInputController
import com.spendsnap.app.voice.VoiceState
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SqlDelightExpenseRepositoryTest {

    private fun createInMemoryRepository(dispatcher: kotlinx.coroutines.CoroutineDispatcher): SqlDelightExpenseRepository {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        SpendSnapDatabase.Schema.create(driver)
        return SqlDelightExpenseRepository(driver = driver, ioDispatcher = dispatcher)
    }

    @Test
    fun autoCreatesCategoryWhenLowercasedItemNamesMatch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = createInMemoryRepository(dispatcher)

        // First entry with "Coffee" -> uses Food & Drink, does not auto-create yet
        val first = repo.addExpense(
            Expense(
                title = "Coffee",
                amount = 50.0,
                category = DefaultCategories.FOOD,
                rawInput = "Coffee 50",
                inputSource = InputSource.TEXT,
                createdAtEpochMs = 1_735_000_000_000L
            )
        )
        assertNull(first.autoCreatedCategory)
        assertEquals(DefaultCategories.FOOD.id, first.assignedCategory.id)

        // Second entry with same lowercased name "coffee" -> auto-creates "Coffee" category & updates BOTH!
        val second = repo.addExpense(
            Expense(
                title = "coffee",
                amount = 65.0,
                category = DefaultCategories.FOOD,
                rawInput = "coffee 65",
                inputSource = InputSource.TEXT,
                createdAtEpochMs = 1_735_000_100_000L
            )
        )
        assertNotNull(second.autoCreatedCategory)
        assertEquals("coffee", second.autoCreatedCategory.id)
        assertEquals("Coffee", second.autoCreatedCategory.displayName)

        // Third entry "COFFEE" -> reuses existing "Coffee" category without creating duplicates
        val third = repo.addExpense(
            Expense(
                title = "COFFEE",
                amount = 70.0,
                category = DefaultCategories.FOOD,
                rawInput = "COFFEE 70",
                inputSource = InputSource.TEXT,
                createdAtEpochMs = 1_735_000_200_000L
            )
        )
        assertNull(third.autoCreatedCategory)
        assertEquals("coffee", third.assignedCategory.id)

        val allExpenses = repo.observeAllExpenses().first()
        assertEquals(3, allExpenses.size)
        assertTrue(allExpenses.all { it.category.id == "coffee" })

        val categories = repo.observeCategories().first()
        assertEquals(1, categories.count { it.id == "coffee" })
    }

    @Test
    fun v1ToV2MigrationPreservesAllExistingExpensesWithoutClearingData() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)

        // Simulate a v1 database with the legacy `currency` column and existing user data
        driver.execute(
            null,
            """
            CREATE TABLE ExpenseEntity (
                id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                amount REAL NOT NULL,
                currency TEXT NOT NULL DEFAULT 'EGP',
                category TEXT NOT NULL,
                raw_input TEXT NOT NULL DEFAULT '',
                input_source TEXT NOT NULL DEFAULT 'TEXT',
                created_at_epoch_ms INTEGER NOT NULL
            );
            """.trimIndent(),
            0
        )
        driver.execute(
            null,
            """
            CREATE TABLE AppSettingEntity (
                setting_key TEXT NOT NULL PRIMARY KEY,
                setting_value TEXT NOT NULL
            );
            """.trimIndent(),
            0
        )
        driver.execute(
            null,
            """
            INSERT INTO ExpenseEntity(title, amount, currency, category, raw_input, input_source, created_at_epoch_ms)
            VALUES ('Morning Coffee', 65.0, 'EGP', 'FOOD', 'Morning coffee 65', 'VOICE', 1735000000000),
                   ('Airport Uber', 180.0, 'USD', 'TRANSPORT', 'Airport uber 180', 'TEXT', 1735003600000);
            """.trimIndent(),
            0
        )

        // Run real SQLDelight v1 -> v2 migration
        SpendSnapDatabase.Schema.migrate(driver, 1, 2)

        val repo = SqlDelightExpenseRepository(driver = driver, ioDispatcher = dispatcher)
        val migrated = repo.observeAllExpenses().first()
        assertEquals(2, migrated.size)
        assertEquals("Airport Uber", migrated[0].title)
        assertEquals(DefaultCategories.TRANSPORT.id, migrated[0].category.id)
        assertEquals("Morning Coffee", migrated[1].title)
        assertEquals(DefaultCategories.FOOD.id, migrated[1].category.id)
    }

    @Test
    fun driveBackupExportAndSafeMergeRestoreNeverDeletesOrDuplicates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val sourceRepo = createInMemoryRepository(dispatcher)

        sourceRepo.addExpense(
            Expense(title = "Coffee", amount = 50.0, category = DefaultCategories.FOOD, createdAtEpochMs = 1_000_000L)
        )
        sourceRepo.addExpense(
            Expense(title = "coffee", amount = 60.0, category = DefaultCategories.FOOD, createdAtEpochMs = 2_000_000L)
        )
        sourceRepo.savePreferences(UserPreferences(monthlyBudget = 8500.0, autoSaveVoice = true, voiceLocaleTag = "ar-EG"))

        val snapshot = sourceRepo.exportBackupSnapshot(exportedAtEpochMs = 3_000_000L)
        val encodedJson = SpendSnapBackupSerializer.encode(snapshot)
        val decoded = SpendSnapBackupSerializer.decode(encodedJson)

        assertEquals(2, decoded.expenses.size)
        assertEquals(8500.0, decoded.preferences.monthlyBudget)

        // Restore into a target device that ALREADY has 1 overlapping row + 1 brand-new row
        val targetRepo = createInMemoryRepository(dispatcher)
        targetRepo.addExpense(
            Expense(title = "Coffee", amount = 50.0, category = DefaultCategories.FOOD, createdAtEpochMs = 1_000_000L)
        )
        targetRepo.addExpense(
            Expense(title = "New Local Lunch", amount = 140.0, category = DefaultCategories.FOOD, createdAtEpochMs = 4_000_000L)
        )

        val summary = targetRepo.restoreFromBackup(decoded)
        assertEquals(1, summary.addedExpenses)
        assertEquals(1, summary.skippedDuplicates)

        val merged = targetRepo.observeAllExpenses().first()
        assertEquals(3, merged.size)
        assertTrue(merged.any { it.title == "New Local Lunch" })
        assertTrue(merged.any { it.title == "coffee" && it.amount == 60.0 })
    }

    @Test
    fun stateHolderSupportsSuggestionsAutoCategoryDriveBackupAndUndo() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repo = createInMemoryRepository(dispatcher)
        val fakeVoice = FakeVoiceInputController()
        val fakeDrive = FakeDriveBackupController()
        var currentNow = 1_735_050_000_000L
        var caughtError: Throwable? = null
        val holderScope = CoroutineScope(
            dispatcher + SupervisorJob() + CoroutineExceptionHandler { _, e -> caughtError = e }
        )

        val holder = SpendSnapStateHolder(
            repository = repo,
            voiceController = fakeVoice,
            driveBackupController = fakeDrive,
            scope = holderScope,
            nowProvider = { currentNow }
        )
        advanceUntilIdle()

        // First "Gym" entry
        holder.onInputTextChanged("Gym 250")
        assertTrue(holder.saveCurrentInput())
        advanceUntilIdle()
        assertEquals(1, holder.uiState.value.allExpenses.size)

        // Typing "gy" shows auto-create suggestion for "Gym"
        holder.onInputTextChanged("gy")
        assertTrue(holder.uiState.value.categorySuggestions.any { it.category.id == "gym" && it.willAutoCreate })

        // Saving second "gym 300" auto-creates "Gym" category
        currentNow += 60_000L
        holder.onInputTextChanged("gym 300")
        assertTrue(holder.saveCurrentInput())
        advanceUntilIdle()
        assertEquals(2, holder.uiState.value.allExpenses.size)
        assertTrue(holder.uiState.value.allExpenses.all { it.category.id == "gym" })
        assertTrue(holder.uiState.value.statusMessage?.contains("Auto-created") == true)

        // Backup to Drive
        holder.backupToDrive()
        advanceUntilIdle()
        assertNotNull(fakeDrive.lastExportedJson)
        assertTrue(fakeDrive.lastExportedJson!!.contains("Gym"))

        // Delete & Undo
        val toDelete = holder.uiState.value.allExpenses.first()
        holder.deleteExpense(toDelete)
        advanceUntilIdle()
        assertEquals(1, holder.uiState.value.allExpenses.size)
        holder.undoDelete()
        advanceUntilIdle()
        assertEquals(2, holder.uiState.value.allExpenses.size)

        if (caughtError != null) throw AssertionError("Uncaught coroutine error", caughtError)
        holderScope.coroutineContext[Job]?.cancel()
    }

    private class FakeVoiceInputController : VoiceInputController {
        private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
        override val state: StateFlow<VoiceState> = _state
        override val isAvailable: Boolean = true
        override fun startListening(localeTag: String) { _state.value = VoiceState.Listening("") }
        override fun stopListening() { _state.value = VoiceState.Idle }
        override fun clearState() { _state.value = VoiceState.Idle }
    }

    private class FakeDriveBackupController : DriveBackupController {
        private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
        override val state: StateFlow<BackupState> = _state
        override val platformHint: String = "Test Drive"
        var lastExportedJson: String? = null

        override fun exportBackupToDrive(suggestedFileName: String, jsonContent: String) {
            lastExportedJson = jsonContent
            _state.value = BackupState.BackupSaved(suggestedFileName)
        }

        override fun importBackupFromDrive() {
            val json = lastExportedJson ?: return
            _state.value = BackupState.RestoreContentLoaded(json, "test-backup.json")
        }

        override fun clearState() {
            _state.value = BackupState.Idle
        }
    }
}
