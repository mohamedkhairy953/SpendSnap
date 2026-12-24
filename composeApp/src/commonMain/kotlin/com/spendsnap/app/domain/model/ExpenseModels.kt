package com.spendsnap.app.domain.model

enum class ExpenseCategory(
    val id: String,
    val displayName: String,
    val shortName: String,
    val colorHex: Long
) {
    FOOD("FOOD", "Food & Drink", "Food", 0xFFF97316),
    GROCERIES("GROCERIES", "Groceries", "Groceries", 0xFF10B981),
    TRANSPORT("TRANSPORT", "Transport", "Transport", 0xFF3B82F6),
    SHOPPING("SHOPPING", "Shopping", "Shopping", 0xFF8B5CF6),
    BILLS("BILLS", "Bills & Utilities", "Bills", 0xFFEAB308),
    HEALTH("HEALTH", "Health", "Health", 0xFFEF4444),
    ENTERTAINMENT("ENTERTAINMENT", "Entertainment", "Fun", 0xFFEC4899),
    OTHER("OTHER", "Other", "Other", 0xFF64748B);

    companion object {
        fun fromId(id: String): ExpenseCategory =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: OTHER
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

enum class SupportedCurrency(
    val code: String,
    val symbol: String,
    val displayName: String
) {
    EGP("EGP", "EGP ", "Egyptian Pound"),
    USD("USD", "$", "US Dollar"),
    EUR("EUR", "€", "Euro"),
    GBP("GBP", "£", "British Pound"),
    SAR("SAR", "SAR ", "Saudi Riyal"),
    AED("AED", "AED ", "UAE Dirham");

    companion object {
        fun fromCode(code: String): SupportedCurrency =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: EGP
    }
}

data class Expense(
    val id: Long = 0L,
    val title: String,
    val amount: Double,
    val currency: String = SupportedCurrency.EGP.code,
    val category: ExpenseCategory = ExpenseCategory.OTHER,
    val rawInput: String = "",
    val inputSource: InputSource = InputSource.TEXT,
    val createdAtEpochMs: Long
)

data class UserPreferences(
    val currency: SupportedCurrency = SupportedCurrency.EGP,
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
        QuickPreset(label = "Coffee", title = "Coffee", category = ExpenseCategory.FOOD, defaultAmount = 60.0),
        QuickPreset(label = "Lunch", title = "Lunch", category = ExpenseCategory.FOOD, defaultAmount = 150.0),
        QuickPreset(label = "Ride", title = "Uber / Ride", category = ExpenseCategory.TRANSPORT, defaultAmount = 85.0),
        QuickPreset(label = "Groceries", title = "Groceries", category = ExpenseCategory.GROCERIES, defaultAmount = 250.0),
        QuickPreset(label = "Bill", title = "Utility Bill", category = ExpenseCategory.BILLS, defaultAmount = 300.0),
        QuickPreset(label = "Pharmacy", title = "Pharmacy", category = ExpenseCategory.HEALTH, defaultAmount = 120.0),
    )
}
