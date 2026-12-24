package com.spendsnap.app.domain

import com.spendsnap.app.domain.analytics.ReportPeriod
import com.spendsnap.app.domain.analytics.SpendingAnalytics
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import kotlinx.datetime.Instant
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
            category = ExpenseCategory.FOOD,
            inputSource = InputSource.VOICE,
            createdAtEpochMs = nowMs - 2 * hourMs
        ),
        Expense(
            id = 2,
            title = "Uber",
            amount = 90.0,
            category = ExpenseCategory.TRANSPORT,
            inputSource = InputSource.TEXT,
            createdAtEpochMs = nowMs - 4 * hourMs
        ),
        Expense(
            id = 3,
            title = "Groceries",
            amount = 300.0,
            category = ExpenseCategory.GROCERIES,
            inputSource = InputSource.VOICE,
            createdAtEpochMs = nowMs - dayMs
        ),
        Expense(
            id = 4,
            title = "Electricity Bill",
            amount = 500.0,
            category = ExpenseCategory.BILLS,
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
        assertEquals(ExpenseCategory.TRANSPORT, report.topCategory?.category)
        assertEquals(1, report.voiceCount)
        assertEquals(1, report.textCount)
    }

    @Test
    fun generatesMonthReportWithBudgetAndBreakdowns() {
        val report = SpendingAnalytics.generateReport(
            allExpenses = sampleExpenses,
            period = ReportPeriod.MONTH,
            monthlyBudget = 1900.0,
            nowEpochMs = nowMs,
            timeZone = tz
        )

        assertEquals(950.0, report.totalSpent)
        assertEquals(4, report.transactionCount)
        assertEquals(0.5f, report.budgetUsedFraction, 0.001f)
        assertEquals(4, report.categoryBreakdowns.size)
        assertEquals(ExpenseCategory.BILLS, report.categoryBreakdowns.first().category)
        assertEquals("Electricity Bill", report.largestExpense?.title)
        assertEquals(4, report.trendPoints.size)
    }

    @Test
    fun exportsValidCsvWithEscaping() {
        val expenses = listOf(
            Expense(
                id = 7,
                title = "Coffee, Cake",
                amount = 110.5,
                currency = "EGP",
                category = ExpenseCategory.FOOD,
                rawInput = "coffee, cake 110.5",
                inputSource = InputSource.TEXT,
                createdAtEpochMs = nowMs
            )
        )
        val csv = SpendingAnalytics.exportCsv(expenses, tz)
        assertTrue(csv.startsWith("id,date_time,title,amount,currency,category,source,raw_input"))
        assertTrue(csv.contains("\"Coffee, Cake\""))
        assertTrue(csv.contains("110.5"))
    }
}
