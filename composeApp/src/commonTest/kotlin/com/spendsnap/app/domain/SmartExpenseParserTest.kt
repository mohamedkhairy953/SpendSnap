package com.spendsnap.app.domain

import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.parser.SmartExpenseParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartExpenseParserTest {

    @Test
    fun parsesSimpleItemAndPriceWithoutCurrency() {
        val parsed = SmartExpenseParser.parse("coffee 45")
        assertNotNull(parsed)
        assertEquals("Coffee", parsed.title)
        assertEquals(45.0, parsed.amount)
        assertEquals(DefaultCategories.FOOD.id, parsed.category.id)
    }

    @Test
    fun stripsSpokenCurrencyWordsCleanly() {
        val parsed = SmartExpenseParser.parse("I bought iced latte for 65 egp")
        assertNotNull(parsed)
        assertEquals("Iced latte", parsed.title)
        assertEquals(65.0, parsed.amount)
        assertEquals(DefaultCategories.FOOD.id, parsed.category.id)

        val dollar = SmartExpenseParser.parse("$18.50 uber to airport")
        assertNotNull(dollar)
        assertEquals("Uber to airport", dollar.title)
        assertEquals(18.5, dollar.amount)
        assertEquals(DefaultCategories.TRANSPORT.id, dollar.category.id)
    }

    @Test
    fun parsesFormattedThousandsAndArabicNumerals() {
        val shoes = SmartExpenseParser.parse("1,250.75 running shoes")
        assertNotNull(shoes)
        assertEquals("Running shoes", shoes.title)
        assertEquals(1250.75, shoes.amount)
        assertEquals(DefaultCategories.SHOPPING.id, shoes.category.id)

        val arabic = SmartExpenseParser.parse("اشتريت قهوة ب ٤٥ جنيه")
        assertNotNull(arabic)
        assertEquals("قهوة", arabic.title)
        assertEquals(45.0, arabic.amount)
        assertEquals(DefaultCategories.FOOD.id, arabic.category.id)
    }

    @Test
    fun parsesSpokenWordNumberWhenNoDigitsPresent() {
        val parsed = SmartExpenseParser.parse("coffee fifty")
        assertNotNull(parsed)
        assertEquals("Coffee", parsed.title)
        assertEquals(50.0, parsed.amount)
    }

    @Test
    fun matchesCustomCategoryCaseInsensitively() {
        val customCoffee = ExpenseCategory("coffee", "Coffee", 0xFF0D9488, isCustom = true)
        val categories = DefaultCategories.all + customCoffee

        val parsed = SmartExpenseParser.parse("COFFEE 70", availableCategories = categories)
        assertNotNull(parsed)
        assertEquals("coffee", parsed.category.id)
        assertEquals("Coffee", parsed.category.displayName)
    }

    @Test
    fun suggestsExistingAndAutoCreateCategoriesWhileTyping() {
        val existing = listOf(
            Expense(id = 1, title = "Gym Pass", amount = 300.0, category = DefaultCategories.HEALTH, createdAtEpochMs = 1000L)
        )
        val customCoffee = ExpenseCategory("coffee", "Coffee", 0xFF0D9488, isCustom = true)
        val categories = DefaultCategories.all + customCoffee

        val coffeeSuggestions = SmartExpenseParser.suggestCategories("cof", categories, existing)
        assertTrue(coffeeSuggestions.any { it.category.id == "coffee" && !it.willAutoCreate })

        val gymSuggestions = SmartExpenseParser.suggestCategories("gym", categories, existing)
        assertTrue(gymSuggestions.any { it.category.id == "gym pass" && it.willAutoCreate })
    }

    @Test
    fun respectsManualCategoryOverrideAndRejectsInvalidInput() {
        val parsed = SmartExpenseParser.parse(
            rawText = "coffee 45",
            categoryOverride = DefaultCategories.ENTERTAINMENT
        )
        assertNotNull(parsed)
        assertEquals(DefaultCategories.ENTERTAINMENT.id, parsed.category.id)

        assertNull(SmartExpenseParser.parse(""))
        assertNull(SmartExpenseParser.parse("bought coffee"))
        assertNull(SmartExpenseParser.parse("coffee 0"))
    }
}
