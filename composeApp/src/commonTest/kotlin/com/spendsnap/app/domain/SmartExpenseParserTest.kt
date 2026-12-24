package com.spendsnap.app.domain

import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.SupportedCurrency
import com.spendsnap.app.domain.parser.SmartExpenseParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SmartExpenseParserTest {

    @Test
    fun parsesSimpleItemAndPrice() {
        val parsed = SmartExpenseParser.parse("coffee 45", SupportedCurrency.EGP)
        assertNotNull(parsed)
        assertEquals("Coffee", parsed.title)
        assertEquals(45.0, parsed.amount)
        assertEquals(SupportedCurrency.EGP, parsed.currency)
        assertEquals(ExpenseCategory.FOOD, parsed.category)
    }

    @Test
    fun parsesNaturalEnglishSpokenSentence() {
        val parsed = SmartExpenseParser.parse("I bought iced latte for 65 egp", SupportedCurrency.USD)
        assertNotNull(parsed)
        assertEquals("Iced latte", parsed.title)
        assertEquals(65.0, parsed.amount)
        assertEquals(SupportedCurrency.EGP, parsed.currency)
        assertEquals(ExpenseCategory.FOOD, parsed.category)
    }

    @Test
    fun parsesLeadingAmountWithCurrencyAndDecimals() {
        val parsed = SmartExpenseParser.parse("$18.50 uber to airport", SupportedCurrency.EGP)
        assertNotNull(parsed)
        assertEquals("Uber to airport", parsed.title)
        assertEquals(18.5, parsed.amount)
        assertEquals(SupportedCurrency.USD, parsed.currency)
        assertEquals(ExpenseCategory.TRANSPORT, parsed.category)
    }

    @Test
    fun parsesFormattedThousandsAmount() {
        val parsed = SmartExpenseParser.parse("1,250.75 running shoes", SupportedCurrency.EGP)
        assertNotNull(parsed)
        assertEquals("Running shoes", parsed.title)
        assertEquals(1250.75, parsed.amount)
        assertEquals(ExpenseCategory.SHOPPING, parsed.category)
    }

    @Test
    fun parsesArabicInputWithEasternArabicNumerals() {
        val parsed = SmartExpenseParser.parse("اشتريت قهوة ب ٤٥ جنيه", SupportedCurrency.USD)
        assertNotNull(parsed)
        assertEquals("قهوة", parsed.title)
        assertEquals(45.0, parsed.amount)
        assertEquals(SupportedCurrency.EGP, parsed.currency)
        assertEquals(ExpenseCategory.FOOD, parsed.category)
    }

    @Test
    fun parsesArabicTransportAndBills() {
        val ride = SmartExpenseParser.parse("أوبر 85", SupportedCurrency.EGP)
        assertNotNull(ride)
        assertEquals(85.0, ride.amount)
        assertEquals(ExpenseCategory.TRANSPORT, ride.category)

        val bill = SmartExpenseParser.parse("فاتورة كهرباء 420", SupportedCurrency.EGP)
        assertNotNull(bill)
        assertEquals(420.0, bill.amount)
        assertEquals(ExpenseCategory.BILLS, bill.category)
    }

    @Test
    fun parsesSpokenWordNumberWhenNoDigitsPresent() {
        val parsed = SmartExpenseParser.parse("coffee fifty", SupportedCurrency.EGP)
        assertNotNull(parsed)
        assertEquals("Coffee", parsed.title)
        assertEquals(50.0, parsed.amount)
        assertEquals(ExpenseCategory.FOOD, parsed.category)
    }

    @Test
    fun respectsManualCategoryOverride() {
        val parsed = SmartExpenseParser.parse(
            rawText = "coffee 45",
            defaultCurrency = SupportedCurrency.EGP,
            categoryOverride = ExpenseCategory.ENTERTAINMENT
        )
        assertNotNull(parsed)
        assertEquals(ExpenseCategory.ENTERTAINMENT, parsed.category)
    }

    @Test
    fun returnsNullWhenNoValidAmountFound() {
        assertNull(SmartExpenseParser.parse("", SupportedCurrency.EGP))
        assertNull(SmartExpenseParser.parse("bought coffee", SupportedCurrency.EGP))
        assertNull(SmartExpenseParser.parse("coffee 0", SupportedCurrency.EGP))
    }
}
