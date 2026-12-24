package com.spendsnap.app.domain.analytics

import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.InputSource
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.max

enum class ReportPeriod(val label: String) {
    TODAY("Today"),
    WEEK("7 Days"),
    MONTH("Month"),
    ALL_TIME("All Time")
}

data class CategoryBreakdown(
    val category: ExpenseCategory,
    val total: Double,
    val percentage: Float,
    val count: Int
)

data class TrendPoint(
    val label: String,
    val fullLabel: String,
    val total: Double,
    val count: Int
)

data class SpendingReport(
    val period: ReportPeriod,
    val totalSpent: Double,
    val previousPeriodTotal: Double?,
    val deltaPercent: Double?,
    val transactionCount: Int,
    val averagePerTransaction: Double,
    val dailyAverage: Double,
    val monthlyTotalForBudget: Double,
    val budgetLimit: Double,
    val budgetUsedFraction: Float,
    val categoryBreakdowns: List<CategoryBreakdown>,
    val trendPoints: List<TrendPoint>,
    val topCategory: CategoryBreakdown?,
    val largestExpense: Expense?,
    val highestDayLabel: String?,
    val highestDayTotal: Double,
    val voiceCount: Int,
    val textCount: Int,
    val quickCount: Int,
    val expenses: List<Expense>
)

object SpendingAnalytics {

    fun generateReport(
        allExpenses: List<Expense>,
        period: ReportPeriod,
        monthlyBudget: Double,
        nowEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): SpendingReport {
        val nowDate = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).date

        val currentRange = periodRange(period, nowDate, timeZone)
        val previousRange = previousPeriodRange(period, nowDate, timeZone)

        val currentExpenses = if (currentRange == null) {
            allExpenses
        } else {
            allExpenses.filter { it.createdAtEpochMs in currentRange.first until currentRange.second }
        }

        val previousTotal = previousRange?.let { range ->
            allExpenses
                .filter { it.createdAtEpochMs in range.first until range.second }
                .sumOf { it.amount }
        }

        val totalSpent = currentExpenses.sumOf { it.amount }
        val deltaPercent = if (previousTotal != null && previousTotal > 0.0) {
            ((totalSpent - previousTotal) / previousTotal) * 100.0
        } else {
            null
        }

        val txCount = currentExpenses.size
        val averagePerTx = if (txCount > 0) totalSpent / txCount else 0.0

        val daysSpan = when (period) {
            ReportPeriod.TODAY -> 1
            ReportPeriod.WEEK -> 7
            ReportPeriod.MONTH -> max(1, nowDate.dayOfMonth)
            ReportPeriod.ALL_TIME -> {
                val uniqueDays = currentExpenses.map { FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) }.distinct().size
                max(1, uniqueDays)
            }
        }
        val dailyAverage = totalSpent / daysSpan

        // Always compute current calendar month total for budget progress
        val monthStart = LocalDate(nowDate.year, nowDate.month, 1).atStartOfDayIn(timeZone).toEpochMilliseconds()
        val nextMonthStart = LocalDate(nowDate.year, nowDate.month, 1)
            .plus(DatePeriod(months = 1))
            .atStartOfDayIn(timeZone)
            .toEpochMilliseconds()
        val monthlyTotal = allExpenses
            .filter { it.createdAtEpochMs in monthStart until nextMonthStart }
            .sumOf { it.amount }
        val budgetFraction = if (monthlyBudget > 0.0) {
            (monthlyTotal / monthlyBudget).toFloat().coerceAtLeast(0f)
        } else {
            0f
        }

        val breakdowns = currentExpenses
            .groupBy { it.category }
            .map { (cat, list) ->
                val catTotal = list.sumOf { it.amount }
                CategoryBreakdown(
                    category = cat,
                    total = catTotal,
                    percentage = if (totalSpent > 0.0) (catTotal / totalSpent).toFloat() else 0f,
                    count = list.size
                )
            }
            .sortedByDescending { it.total }

        val trendPoints = buildTrendPoints(currentExpenses, period, nowDate, timeZone)

        val byDay = currentExpenses.groupBy { FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) }
        val highestDayEntry = byDay.maxByOrNull { (_, list) -> list.sumOf { it.amount } }
        val highestDayLabel = highestDayEntry?.key?.let { FormatUtils.formatDayHeader(it, nowDate) }
        val highestDayTotal = highestDayEntry?.value?.sumOf { it.amount } ?: 0.0

        return SpendingReport(
            period = period,
            totalSpent = totalSpent,
            previousPeriodTotal = previousTotal,
            deltaPercent = deltaPercent,
            transactionCount = txCount,
            averagePerTransaction = averagePerTx,
            dailyAverage = dailyAverage,
            monthlyTotalForBudget = monthlyTotal,
            budgetLimit = monthlyBudget,
            budgetUsedFraction = budgetFraction,
            categoryBreakdowns = breakdowns,
            trendPoints = trendPoints,
            topCategory = breakdowns.firstOrNull(),
            largestExpense = currentExpenses.maxByOrNull { it.amount },
            highestDayLabel = highestDayLabel,
            highestDayTotal = highestDayTotal,
            voiceCount = currentExpenses.count { it.inputSource == InputSource.VOICE },
            textCount = currentExpenses.count { it.inputSource == InputSource.TEXT },
            quickCount = currentExpenses.count { it.inputSource == InputSource.QUICK },
            expenses = currentExpenses
        )
    }

    fun exportCsv(expenses: List<Expense>, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val sb = StringBuilder()
        sb.appendLine("id,date_time,title,amount,currency,category,source,raw_input")
        for (e in expenses) {
            val dt = FormatUtils.toLocalDateTime(e.createdAtEpochMs, timeZone).toString()
            val safeTitle = escapeCsv(e.title)
            val safeRaw = escapeCsv(e.rawInput)
            sb.appendLine("${e.id},$dt,$safeTitle,${e.amount},${e.currency},${e.category.displayName},${e.inputSource.id},$safeRaw")
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun periodRange(
        period: ReportPeriod,
        today: LocalDate,
        timeZone: TimeZone
    ): Pair<Long, Long>? {
        val tomorrowStart = today.plus(DatePeriod(days = 1)).atStartOfDayIn(timeZone).toEpochMilliseconds()
        return when (period) {
            ReportPeriod.TODAY -> {
                val start = today.atStartOfDayIn(timeZone).toEpochMilliseconds()
                start to tomorrowStart
            }
            ReportPeriod.WEEK -> {
                val start = today.minus(DatePeriod(days = 6)).atStartOfDayIn(timeZone).toEpochMilliseconds()
                start to tomorrowStart
            }
            ReportPeriod.MONTH -> {
                val start = LocalDate(today.year, today.month, 1).atStartOfDayIn(timeZone).toEpochMilliseconds()
                val nextMonth = LocalDate(today.year, today.month, 1)
                    .plus(DatePeriod(months = 1))
                    .atStartOfDayIn(timeZone)
                    .toEpochMilliseconds()
                start to nextMonth
            }
            ReportPeriod.ALL_TIME -> null
        }
    }

    private fun previousPeriodRange(
        period: ReportPeriod,
        today: LocalDate,
        timeZone: TimeZone
    ): Pair<Long, Long>? {
        return when (period) {
            ReportPeriod.TODAY -> {
                val yest = today.minus(DatePeriod(days = 1))
                yest.atStartOfDayIn(timeZone).toEpochMilliseconds() to
                    today.atStartOfDayIn(timeZone).toEpochMilliseconds()
            }
            ReportPeriod.WEEK -> {
                val end = today.minus(DatePeriod(days = 6)).atStartOfDayIn(timeZone).toEpochMilliseconds()
                val start = today.minus(DatePeriod(days = 13)).atStartOfDayIn(timeZone).toEpochMilliseconds()
                start to end
            }
            ReportPeriod.MONTH -> {
                val thisMonthStart = LocalDate(today.year, today.month, 1)
                val prevMonthStart = thisMonthStart.minus(DatePeriod(months = 1))
                prevMonthStart.atStartOfDayIn(timeZone).toEpochMilliseconds() to
                    thisMonthStart.atStartOfDayIn(timeZone).toEpochMilliseconds()
            }
            ReportPeriod.ALL_TIME -> null
        }
    }

    private fun buildTrendPoints(
        expenses: List<Expense>,
        period: ReportPeriod,
        today: LocalDate,
        timeZone: TimeZone
    ): List<TrendPoint> {
        return when (period) {
            ReportPeriod.TODAY -> {
                // 4 time-of-day blocks: Morning, Midday, Evening, Night
                val blocks = listOf(
                    Triple("00-06", "Late Night (12am-6am)", 0..5),
                    Triple("06-12", "Morning (6am-12pm)", 6..11),
                    Triple("12-18", "Afternoon (12pm-6pm)", 12..17),
                    Triple("18-24", "Evening (6pm-12am)", 18..23),
                )
                blocks.map { (short, full, hours) ->
                    val matching = expenses.filter {
                        FormatUtils.toLocalDateTime(it.createdAtEpochMs, timeZone).hour in hours
                    }
                    TrendPoint(short, full, matching.sumOf { it.amount }, matching.size)
                }
            }
            ReportPeriod.WEEK -> {
                (6 downTo 0).map { offset ->
                    val date = today.minus(DatePeriod(days = offset))
                    val matching = expenses.filter {
                        FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) == date
                    }
                    TrendPoint(
                        label = FormatUtils.dayShortName(date),
                        fullLabel = FormatUtils.formatDayHeader(date, today),
                        total = matching.sumOf { it.amount },
                        count = matching.size
                    )
                }
            }
            ReportPeriod.MONTH -> {
                val weeks = listOf(
                    Triple("W1", "Days 1-7", 1..7),
                    Triple("W2", "Days 8-14", 8..14),
                    Triple("W3", "Days 15-21", 15..21),
                    Triple("W4", "Days 22-31", 22..31)
                )
                weeks.map { (short, full, days) ->
                    val matching = expenses.filter {
                        FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone).dayOfMonth in days
                    }
                    TrendPoint(short, full, matching.sumOf { it.amount }, matching.size)
                }
            }
            ReportPeriod.ALL_TIME -> {
                val grouped = expenses.groupBy {
                    val d = FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone)
                    d.year to d.month
                }.entries.sortedWith(compareBy({ it.key.first }, { it.key.second.ordinal }))
                    .takeLast(6)

                grouped.map { (ym, list) ->
                    val monthStr = FormatUtils.monthShortName(ym.second)
                    TrendPoint(
                        label = monthStr,
                        fullLabel = "$monthStr ${ym.first}",
                        total = list.sumOf { it.amount },
                        count = list.size
                    )
                }
            }
        }
    }
}
