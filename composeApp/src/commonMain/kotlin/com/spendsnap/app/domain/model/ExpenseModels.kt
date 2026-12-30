package com.spendsnap.app.domain.model

import kotlinx.datetime.LocalDate
import kotlin.math.abs

data class ExpenseCategory(
    val id: String,
    val displayName: String,
    val colorHex: Long,
    val isCustom: Boolean = false
) {
    val shortName: String
        get() = displayName.substringBefore(" &").trim()
}

object CategoryPalette {
    private val customColors: List<Long> = listOf(
        0xFF0D9488, // Teal
        0xFF6366F1, // Indigo
        0xFFEC4899, // Pink
        0xFF0EA5E9, // Sky
        0xFF84CC16, // Lime
        0xFFF59E0B, // Amber
        0xFF8B5CF6, // Violet
        0xFFD946EF, // Fuchsia
        0xFF06B6D4, // Cyan
        0xFF14B8A6, // Emerald-Teal
        0xFFFB7185, // Rose
        0xFFF97316  // Orange
    )

    fun colorForName(normalizedName: String): Long {
        val index = abs(normalizedName.hashCode()) % customColors.size
        return customColors[index]
    }
}

object DefaultCategories {
    val FOOD = ExpenseCategory("food & drink", "Food & Drink", 0xFFF97316, isCustom = false)
    val GROCERIES = ExpenseCategory("groceries", "Groceries", 0xFF10B981, isCustom = false)
    val TRANSPORT = ExpenseCategory("transport", "Transport", 0xFF3B82F6, isCustom = false)
    val SHOPPING = ExpenseCategory("shopping", "Shopping", 0xFF8B5CF6, isCustom = false)
    val BILLS = ExpenseCategory("bills & utilities", "Bills & Utilities", 0xFFEAB308, isCustom = false)
    val HEALTH = ExpenseCategory("health", "Health", 0xFFEF4444, isCustom = false)
    val ENTERTAINMENT = ExpenseCategory("entertainment", "Entertainment", 0xFFEC4899, isCustom = false)
    val OTHER = ExpenseCategory("other", "Other", 0xFF64748B, isCustom = false)

    val all: List<ExpenseCategory> = listOf(
        FOOD, GROCERIES, TRANSPORT, SHOPPING, BILLS, HEALTH, ENTERTAINMENT, OTHER
    )

    private val legacyAliases: Map<String, ExpenseCategory> = mapOf(
        "food" to FOOD,
        "food & drink" to FOOD,
        "groceries" to GROCERIES,
        "transport" to TRANSPORT,
        "shopping" to SHOPPING,
        "bills" to BILLS,
        "bills & utilities" to BILLS,
        "health" to HEALTH,
        "entertainment" to ENTERTAINMENT,
        "other" to OTHER
    )

    fun normalizeKey(name: String): String = name.trim().replace(Regex("""\s+"""), " ").lowercase()

    fun formatDisplayName(rawName: String): String {
        val cleaned = rawName.trim().replace(Regex("""\s+"""), " ")
        if (cleaned.isEmpty()) return "Other"
        return cleaned.split(" ").joinToString(" ") { word ->
            if (word.isNotEmpty() && word[0] in 'a'..'z') {
                word[0].uppercaseChar() + word.substring(1)
            } else {
                word
            }
        }
    }

    fun resolve(idOrName: String, availableCategories: List<ExpenseCategory> = all): ExpenseCategory {
        val key = normalizeKey(idOrName)
        availableCategories.firstOrNull { it.id == key || normalizeKey(it.displayName) == key }?.let { return it }
        legacyAliases[key]?.let { return it }
        if (key.isEmpty()) return OTHER
        return ExpenseCategory(
            id = key,
            displayName = formatDisplayName(idOrName),
            colorHex = CategoryPalette.colorForName(key),
            isCustom = true
        )
    }
}

enum class InputSource(val id: String, val label: String) {
    TEXT("TEXT", "Typed"),
    VOICE("VOICE", "Voice"),
    QUICK("QUICK", "Quick Tap");

    companion object {
        fun fromId(id: String): InputSource =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: TEXT
    }
}

enum class ExpenseSortOption(val label: String) {
    NEWEST("Newest"),
    OLDEST("Oldest"),
    HIGHEST_AMOUNT("Highest"),
    LOWEST_AMOUNT("Lowest"),
    NAME_AZ("Name A–Z")
}

enum class ExpenseGroupOption(val label: String) {
    DATE("Date"),
    CATEGORY("Category"),
    ITEM("Item"),
    NONE("No Grouping")
}

data class DateRangeFilter(
    val startDate: LocalDate,
    val endDate: LocalDate
)

data class Expense(
    val id: Long = 0L,
    val title: String,
    val amount: Double,
    val category: ExpenseCategory = DefaultCategories.OTHER,
    val rawInput: String = "",
    val inputSource: InputSource = InputSource.TEXT,
    val createdAtEpochMs: Long
)

data class UserPreferences(
    val monthlyBudget: Double = 10000.0,
    val autoSaveVoice: Boolean = false,
    val voiceLocaleTag: String = "en-US"
)

data class QuickPreset(
    val label: String,
    val title: String,
    val category: ExpenseCategory,
    val defaultAmount: Double? = null
)

object DefaultQuickPresets {
    val items: List<QuickPreset> = listOf(
        QuickPreset(label = "Coffee", title = "Coffee", category = DefaultCategories.FOOD, defaultAmount = 60.0),
        QuickPreset(label = "Lunch", title = "Lunch", category = DefaultCategories.FOOD, defaultAmount = 150.0),
        QuickPreset(label = "Ride", title = "Uber / Ride", category = DefaultCategories.TRANSPORT, defaultAmount = 85.0),
        QuickPreset(label = "Groceries", title = "Groceries", category = DefaultCategories.GROCERIES, defaultAmount = 250.0),
        QuickPreset(label = "Bill", title = "Utility Bill", category = DefaultCategories.BILLS, defaultAmount = 300.0),
        QuickPreset(label = "Pharmacy", title = "Pharmacy", category = DefaultCategories.HEALTH, defaultAmount = 120.0),
    )
}
