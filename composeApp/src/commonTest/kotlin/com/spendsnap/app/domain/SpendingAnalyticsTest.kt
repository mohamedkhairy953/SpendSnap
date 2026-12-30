package com.spendsnap.app.domain

import com.spendsnap.app.domain.analytics.ReportPeriod
import com.spendsnap.app.domain.analytics.SpendingAnalytics
import com.spendsnap.app.domain.model.DateRangeFilter
import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseGroupOption
import com.spendsnap.app.domain.model.ExpenseSortOption
import com.spendsnap.app.domain.model.InputSource
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SpendingAnalyticsTest {

    private val tz = TimeZone.UTC
    private val nowMs = Instant.parse("2026-12-24T15:00:00Z").toEpochMilliseconds()
    private val hourMs = 3_600_000L
    private val dayMs = 24 * hourMs

    private val sampleExpenses = listOf(
        Expense(
            id = 1,
            title = "Coffee",
            amount = 60.0,
            category = DefaultCategories.FOOD,
            inputSource = InputSource.VOICE,
            createdAtEpochMs = nowMs - 2 * hourMs
        ),
        Expense(
            id = 2,
            title = "Uber",
            amount = 90.0,
            category = DefaultCategories.TRANSPORT,
            inputSource = InputSource.TEXT,
            createdAtEpochMs = nowMs - 4 * hourMs
        ),
        Expense(
            id = 3,
            title = "coffee",
            amount = 300.0,
            category = DefaultCategories.GROCERIES,
            inputSource = InputSource.VOICE,
            createdAtEpochMs = nowMs - dayMs
        ),
        Expense(
            id = 4,
            title = "Electricity Bill",
            amount = 500.0,
            category = DefaultCategories.BILLS,
            inputSource = InputSource.QUICK,
            createdAtEpochMs = nowMs - 10 * dayMs
        )
    )

    @Test
    fun generatesTodayReportWithDeltaVsYesterday() {
        val report = SpendingAnalytics.generateReport(
            allExpenses = sampleExpenses,
            period = ReportPeriod.TODAY,
            monthlyBudget = 1000.0,
            nowEpochMs = nowMs,
            timeZone = tz
        )

        assertEquals(150.0, report.totalSpent)
        assertEquals(2, report.transactionCount)
        assertEquals(75.0, report.averagePerTransaction)
        assertEquals(300.0, report.previousPeriodTotal)
        assertNotNull(report.deltaPercent)
        assertEquals(-50.0, report.deltaPercent)
        assertEquals(DefaultCategories.TRANSPORT.id, report.topCategory?.category?.id)
        assertEquals(1, report.voiceCount)
        assertEquals(1, report.textCount)
    }

    @Test
    fun filtersCustomDateRangeAccurately() {
        val range = DateRangeFilter(
            startDate = LocalDate(2026, 12, 23),
            endDate = LocalDate(2026, 12, 24)
        )
        val report = SpendingAnalytics.generateReport(
            allExpenses = sampleExpenses,
            period = ReportPeriod.CUSTOM,
            monthlyBudget = 1000.0,
            customDateRange = range,
            nowEpochMs = nowMs,
            timeZone = tz
        )

        assertEquals(450.0, report.totalSpent)
        assertEquals(3, report.transactionCount)
        assertEquals(2, report.trendPoints.size)
    }

    @Test
    fun sortsAndGroupsExpensesCorrectly() {
        val highestFirst = SpendingAnalytics.sortExpenses(sampleExpenses, ExpenseSortOption.HIGHEST_AMOUNT)
        assertEquals(500.0, highestFirst.first().amount)
        assertEquals(60.0, highestFirst.last().amount)

        val lowestFirst = SpendingAnalytics.sortExpenses(sampleExpenses, ExpenseSortOption.LOWEST_AMOUNT)
        assertEquals(60.0, lowestFirst.first().amount)

        val nameAz = SpendingAnalytics.sortExpenses(sampleExpenses, ExpenseSortOption.NAME_AZ)
        assertEquals("coffee", nameAz.first().title.lowercase())
        assertEquals("Uber", nameAz.last().title)

        // Group by ITEM merges "Coffee" and "coffee" (lowercased) into one group!
        val byItem = SpendingAnalytics.groupExpenses(
            expenses = sampleExpenses,
            groupOption = ExpenseGroupOption.ITEM,
            sortOption = ExpenseSortOption.HIGHEST_AMOUNT,
            today = LocalDate(2026, 12, 24),
            timeZone = tz
        )
        assertEquals(3, byItem.size)
        val coffeeGroup = byItem.first { it.key == "item_coffee" }
        assertEquals(2, coffeeGroup.expenses.size)
        assertEquals(360.0, coffeeGroup.totalAmount)

        // Group by CATEGORY
        val byCategory = SpendingAnalytics.groupExpenses(
            expenses = sampleExpenses,
            groupOption = ExpenseGroupOption.CATEGORY,
            sortOption = ExpenseSortOption.NEWEST,
            today = LocalDate(2026, 12, 24),
            timeZone = tz
        )
        assertEquals(4, byCategory.size)
        assertEquals("Bills & Utilities", byCategory.first().title)
    }

    @Test
    fun exportsCurrencyFreeCsvWithEscaping() {
        val expenses = listOf(
            Expense(
                id = 7,
                title = "Coffee, Cake",
                amount = 110.5,
                category = DefaultCategories.FOOD,
                rawInput = "coffee, cake 110.5",
                inputSource = InputSource.TEXT,
                createdAtEpochMs = nowMs
            )
        )
        val csv = SpendingAnalytics.exportCsv(expenses, tz)
        assertTrue(csv.startsWith("id,date_time,title,amount,category,source,raw_input"))
        assertTrue(csv.contains("\"Coffee, Cake\""))
        assertTrue(csv.contains("110.5"))
    }
}
