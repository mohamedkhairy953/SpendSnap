package com.spendsnap.app.backup

import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import com.spendsnap.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class SpendSnapBackupData(
    val version: Int = 2,
    val exportedAtEpochMs: Long,
    val preferences: UserPreferences,
    val categories: List<ExpenseCategory>,
    val expenses: List<Expense>
)

data class RestoreBackupSummary(
    val addedExpenses: Int,
    val skippedDuplicates: Int,
    val restoredCategories: Int
)

sealed interface BackupState {
    data object Idle : BackupState
    data class InProgress(val message: String) : BackupState
    data class BackupSaved(val targetName: String) : BackupState
    data class RestoreContentLoaded(val jsonContent: String, val sourceName: String) : BackupState
    data class Error(val message: String) : BackupState
}

interface DriveBackupController {
    val state: StateFlow<BackupState>
    val platformHint: String
    fun exportBackupToDrive(suggestedFileName: String, jsonContent: String)
    fun importBackupFromDrive()
    fun clearState()
}

class NoOpDriveBackupController : DriveBackupController {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    override val state: StateFlow<BackupState> = _state
    override val platformHint: String = "Drive backup is unavailable on this platform."
    override fun exportBackupToDrive(suggestedFileName: String, jsonContent: String) {
        _state.value = BackupState.Error(platformHint)
    }
    override fun importBackupFromDrive() {
        _state.value = BackupState.Error(platformHint)
    }
    override fun clearState() {
        _state.value = BackupState.Idle
    }
}

/**
 * Dependency-free, pure-KMP JSON serializer and parser for SpendSnap backups.
 * Produces clean, human-readable JSON compatible with Google Drive / iCloud Drive storage.
 */
object SpendSnapBackupSerializer {

    fun encode(data: SpendSnapBackupData): String {
        val sb = StringBuilder()
        sb.appendLine("{")
        sb.appendLine("  \"app\": \"SpendSnap\",")
        sb.appendLine("  \"version\": ${data.version},")
        sb.appendLine("  \"exportedAtEpochMs\": ${data.exportedAtEpochMs},")
        sb.appendLine("  \"preferences\": {")
        sb.appendLine("    \"monthlyBudget\": ${data.preferences.monthlyBudget},")
        sb.appendLine("    \"autoSaveVoice\": ${data.preferences.autoSaveVoice},")
        sb.appendLine("    \"voiceLocaleTag\": \"${escapeJson(data.preferences.voiceLocaleTag)}\"")
        sb.appendLine("  },")

        sb.appendLine("  \"categories\": [")
        data.categories.forEachIndexed { idx, cat ->
            val comma = if (idx < data.categories.lastIndex) "," else ""
            sb.appendLine(
                "    {\"id\": \"${escapeJson(cat.id)}\", \"displayName\": \"${escapeJson(cat.displayName)}\", \"colorHex\": ${cat.colorHex}, \"isCustom\": ${cat.isCustom}}$comma"
            )
        }
        sb.appendLine("  ],")

        sb.appendLine("  \"expenses\": [")
        data.expenses.forEachIndexed { idx, exp ->
            val comma = if (idx < data.expenses.lastIndex) "," else ""
            sb.appendLine(
                "    {\"title\": \"${escapeJson(exp.title)}\", \"amount\": ${exp.amount}, \"categoryId\": \"${escapeJson(exp.category.id)}\", \"categoryName\": \"${escapeJson(exp.category.displayName)}\", \"rawInput\": \"${escapeJson(exp.rawInput)}\", \"inputSource\": \"${escapeJson(exp.inputSource.id)}\", \"createdAtEpochMs\": ${exp.createdAtEpochMs}}$comma"
            )
        }
        sb.appendLine("  ]")
        sb.append("}")
        return sb.toString()
    }

    fun decode(json: String): SpendSnapBackupData {
        val trimmed = json.trim()
        require(trimmed.startsWith("{") && trimmed.endsWith("}")) { "Invalid backup file format." }

        val version = extractNumberField(trimmed, "version")?.toInt() ?: 1
        val exportedAt = extractNumberField(trimmed, "exportedAtEpochMs")?.toLong() ?: 0L

        val prefsBlock = extractObjectBlock(trimmed, "preferences")
        val preferences = if (prefsBlock != null) {
            UserPreferences(
                monthlyBudget = extractNumberField(prefsBlock, "monthlyBudget")?.takeIf { it > 0.0 } ?: 10000.0,
                autoSaveVoice = extractBooleanField(prefsBlock, "autoSaveVoice") ?: false,
                voiceLocaleTag = extractStringField(prefsBlock, "voiceLocaleTag") ?: "en-US"
            )
        } else {
            UserPreferences()
        }

        val categories = extractArrayObjects(trimmed, "categories").mapNotNull { obj ->
            val name = extractStringField(obj, "displayName") ?: return@mapNotNull null
            val id = extractStringField(obj, "id") ?: DefaultCategories.normalizeKey(name)
            val color = extractNumberField(obj, "colorHex")?.toLong() ?: DefaultCategories.resolve(name).colorHex
            val isCustom = extractBooleanField(obj, "isCustom") ?: true
            ExpenseCategory(
                id = DefaultCategories.normalizeKey(id),
                displayName = name,
                colorHex = color,
                isCustom = isCustom
            )
        }

        val allCategories = (DefaultCategories.all + categories).associateBy { it.id }.values.toList()

        val expenses = extractArrayObjects(trimmed, "expenses").mapNotNull { obj ->
            val title = extractStringField(obj, "title")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val amount = extractNumberField(obj, "amount")?.takeIf { it > 0.0 } ?: return@mapNotNull null
            val createdAt = extractNumberField(obj, "createdAtEpochMs")?.toLong() ?: return@mapNotNull null
            val categoryKey = extractStringField(obj, "categoryId")
                ?: extractStringField(obj, "categoryName")
                ?: DefaultCategories.OTHER.id
            val rawInput = extractStringField(obj, "rawInput") ?: ""
            val source = InputSource.fromId(extractStringField(obj, "inputSource") ?: InputSource.TEXT.id)

            Expense(
                id = 0L,
                title = title,
                amount = amount,
                category = DefaultCategories.resolve(categoryKey, allCategories),
                rawInput = rawInput,
                inputSource = source,
                createdAtEpochMs = createdAt
            )
        }

        return SpendSnapBackupData(
            version = version,
            exportedAtEpochMs = exportedAt,
            preferences = preferences,
            categories = categories,
            expenses = expenses
        )
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun unescapeJson(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> sb.append('\\')
                    '"' -> sb.append('"')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    else -> sb.append(value[i + 1])
                }
                i += 2
            } else {
                sb.append(ch)
                i += 1
            }
        }
        return sb.toString()
    }

    private fun extractStringField(obj: String, key: String): String? {
        val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
        val match = regex.find(obj) ?: return null
        return unescapeJson(match.groupValues[1])
    }

    private fun extractNumberField(obj: String, key: String): Double? {
        val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
        return regex.find(obj)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun extractBooleanField(obj: String, key: String): Boolean? {
        val regex = Regex("\"${Regex.escape(key)}\"\\s*:\\s*(true|false)")
        return regex.find(obj)?.groupValues?.get(1)?.toBooleanStrictOrNull()
    }

    private fun extractObjectBlock(json: String, key: String): String? {
        val keyIndex = json.indexOf("\"$key\"")
        if (keyIndex < 0) return null
        val start = json.indexOf('{', keyIndex)
        if (start < 0) return null
        val end = findMatchingBracket(json, start, '{', '}') ?: return null
        return json.substring(start, end + 1)
    }

    private fun extractArrayObjects(json: String, key: String): List<String> {
        val keyIndex = json.indexOf("\"$key\"")
        if (keyIndex < 0) return emptyList()
        val arrayStart = json.indexOf('[', keyIndex)
        if (arrayStart < 0) return emptyList()
        val arrayEnd = findMatchingBracket(json, arrayStart, '[', ']') ?: return emptyList()
        val content = json.substring(arrayStart + 1, arrayEnd)

        val result = mutableListOf<String>()
        var i = 0
        var inString = false
        var escaped = false
        while (i < content.length) {
            val ch = content[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                i++
                continue
            }
            if (ch == '"') {
                inString = true
                i++
            } else if (ch == '{') {
                val end = findMatchingBracket(content, i, '{', '}') ?: break
                result.add(content.substring(i, end + 1))
                i = end + 1
            } else {
                i++
            }
        }
        return result
    }

    private fun findMatchingBracket(s: String, start: Int, open: Char, close: Char): Int? {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until s.length) {
            val ch = s[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                open -> depth++
                close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }
}
