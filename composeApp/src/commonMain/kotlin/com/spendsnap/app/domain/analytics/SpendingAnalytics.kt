package com.spendsnap.app.domain.analytics

import com.spendsnap.app.domain.model.DateRangeFilter
import com.spendsnap.app.domain.model.DefaultCategories
import com.spendsnap.app.domain.model.Expense
import com.spendsnap.app.domain.model.ExpenseCategory
import com.spendsnap.app.domain.model.ExpenseGroupOption
import com.spendsnap.app.domain.model.ExpenseSortOption
import com.spendsnap.app.domain.model.InputSource
import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.max

enum class ReportPeriod(val label: String) {
    TODAY("Today"),
    WEEK("7 Days"),
    MONTH("Month"),
    ALL_TIME("All"),
    CUSTOM("Range")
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

data class ExpenseGroup(
    val key: String,
    val title: String,
    val subtitle: String? = null,
    val accentColorHex: Long? = null,
    val totalAmount: Double,
    val expenses: List<Expense>
)

data class SpendingReport(
    val period: ReportPeriod,
    val customDateRange: DateRangeFilter? = null,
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
        customDateRange: DateRangeFilter? = null,
        nowEpochMs: Long = Clock.System.now().toEpochMilliseconds(),
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): SpendingReport {
        val nowDate = Instant.fromEpochMilliseconds(nowEpochMs).toLocalDateTime(timeZone).date
        val normalizedRange = customDateRange?.let { range ->
            if (range.startDate <= range.endDate) range else DateRangeFilter(range.endDate, range.startDate)
        }

        val currentRange = periodRange(period, nowDate, normalizedRange, timeZone)
        val previousRange = previousPeriodRange(period, nowDate, normalizedRange, timeZone)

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
            ReportPeriod.CUSTOM -> {
                if (normalizedRange != null) {
                    max(1, normalizedRange.startDate.daysUntil(normalizedRange.endDate) + 1)
                } else {
                    1
                }
            }
            ReportPeriod.ALL_TIME -> {
                val uniqueDays = currentExpenses.map { FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) }.distinct().size
                max(1, uniqueDays)
            }
        }
        val dailyAverage = totalSpent / daysSpan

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
            .groupBy { it.category.id }
            .map { (_, list) ->
                val category = list.first().category
                val catTotal = list.sumOf { it.amount }
                CategoryBreakdown(
                    category = category,
                    total = catTotal,
                    percentage = if (totalSpent > 0.0) (catTotal / totalSpent).toFloat() else 0f,
                    count = list.size
                )
            }
            .sortedByDescending { it.total }

        val trendPoints = buildTrendPoints(currentExpenses, period, nowDate, normalizedRange, timeZone)

        val byDay = currentExpenses.groupBy { FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) }
        val highestDayEntry = byDay.maxByOrNull { (_, list) -> list.sumOf { it.amount } }
        val highestDayLabel = highestDayEntry?.key?.let { FormatUtils.formatDayHeader(it, nowDate) }
        val highestDayTotal = highestDayEntry?.value?.sumOf { it.amount } ?: 0.0

        return SpendingReport(
            period = period,
            customDateRange = if (period == ReportPeriod.CUSTOM) normalizedRange else null,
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

    fun sortExpenses(
        expenses: List<Expense>,
        sortOption: ExpenseSortOption
    ): List<Expense> = when (sortOption) {
        ExpenseSortOption.NEWEST -> expenses.sortedWith(
            compareByDescending<Expense> { it.createdAtEpochMs }.thenByDescending { it.id }
        )
        ExpenseSortOption.OLDEST -> expenses.sortedWith(
            compareBy<Expense> { it.createdAtEpochMs }.thenBy { it.id }
        )
        ExpenseSortOption.HIGHEST_AMOUNT -> expenses.sortedWith(
            compareByDescending<Expense> { it.amount }.thenByDescending { it.createdAtEpochMs }
        )
        ExpenseSortOption.LOWEST_AMOUNT -> expenses.sortedWith(
            compareBy<Expense> { it.amount }.thenByDescending { it.createdAtEpochMs }
        )
        ExpenseSortOption.NAME_AZ -> expenses.sortedWith(
            compareBy<Expense> { it.title.lowercase() }.thenByDescending { it.createdAtEpochMs }
        )
    }

    fun groupExpenses(
        expenses: List<Expense>,
        groupOption: ExpenseGroupOption,
        sortOption: ExpenseSortOption,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
        timeZone: TimeZone = TimeZone.currentSystemDefault()
    ): List<ExpenseGroup> {
        if (expenses.isEmpty()) return emptyList()

        return when (groupOption) {
            ExpenseGroupOption.NONE -> {
                val sorted = sortExpenses(expenses, sortOption)
                listOf(
                    ExpenseGroup(
                        key = "all",
                        title = "All Entries",
                        subtitle = "${sorted.size} ${if (sorted.size == 1) "item" else "items"}",
                        totalAmount = sorted.sumOf { it.amount },
                        expenses = sorted
                    )
                )
            }
            ExpenseGroupOption.DATE -> {
                val grouped = expenses.groupBy { FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) }
                val orderedDates = if (sortOption == ExpenseSortOption.OLDEST) {
                    grouped.keys.sorted()
                } else {
                    grouped.keys.sortedDescending()
                }
                orderedDates.map { date ->
                    val items = sortExpenses(grouped[date].orEmpty(), sortOption)
                    ExpenseGroup(
                        key = "date_$date",
                        title = FormatUtils.formatDayHeader(date, today),
                        subtitle = "${items.size} ${if (items.size == 1) "entry" else "entries"}",
                        totalAmount = items.sumOf { it.amount },
                        expenses = items
                    )
                }
            }
            ExpenseGroupOption.CATEGORY -> {
                val grouped = expenses.groupBy { it.category.id }
                val groups = grouped.map { (catId, list) ->
                    val cat = list.first().category
                    val sorted = sortExpenses(list, sortOption)
                    ExpenseGroup(
                        key = "cat_$catId",
                        title = cat.displayName,
                        subtitle = "${sorted.size} ${if (sorted.size == 1) "entry" else "entries"}",
                        accentColorHex = cat.colorHex,
                        totalAmount = sorted.sumOf { it.amount },
                        expenses = sorted
                    )
                }
                when (sortOption) {
                    ExpenseSortOption.LOWEST_AMOUNT -> groups.sortedBy { it.totalAmount }
                    ExpenseSortOption.NAME_AZ -> groups.sortedBy { it.title.lowercase() }
                    else -> groups.sortedByDescending { it.totalAmount }
                }
            }
            ExpenseGroupOption.ITEM -> {
                val grouped = expenses.groupBy { DefaultCategories.normalizeKey(it.title) }
                val groups = grouped.map { (normTitle, list) ->
                    val sorted = sortExpenses(list, sortOption)
                    val displayTitle = DefaultCategories.formatDisplayName(list.first().title)
                    ExpenseGroup(
                        key = "item_$normTitle",
                        title = displayTitle,
                        subtitle = "${sorted.size}× • avg ${FormatUtils.formatAmount(sorted.sumOf { it.amount } / sorted.size)}",
                        accentColorHex = list.first().category.colorHex,
                        totalAmount = sorted.sumOf { it.amount },
                        expenses = sorted
                    )
                }
                when (sortOption) {
                    ExpenseSortOption.LOWEST_AMOUNT -> groups.sortedBy { it.totalAmount }
                    ExpenseSortOption.NAME_AZ -> groups.sortedBy { it.title.lowercase() }
                    else -> groups.sortedByDescending { it.totalAmount }
                }
            }
        }
    }

    fun exportCsv(expenses: List<Expense>, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val sb = StringBuilder()
        sb.appendLine("id,date_time,title,amount,category,source,raw_input")
        for (e in expenses) {
            val dt = FormatUtils.toLocalDateTime(e.createdAtEpochMs, timeZone).toString()
            val safeTitle = escapeCsv(e.title)
            val safeCategory = escapeCsv(e.category.displayName)
            val safeRaw = escapeCsv(e.rawInput)
            sb.appendLine("${e.id},$dt,$safeTitle,${e.amount},$safeCategory,${e.inputSource.id},$safeRaw")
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
        customDateRange: DateRangeFilter?,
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
            ReportPeriod.CUSTOM -> {
                val range = customDateRange ?: DateRangeFilter(today.minus(DatePeriod(days = 6)), today)
                val start = range.startDate.atStartOfDayIn(timeZone).toEpochMilliseconds()
                val endExclusive = range.endDate.plus(DatePeriod(days = 1)).atStartOfDayIn(timeZone).toEpochMilliseconds()
                start to endExclusive
            }
            ReportPeriod.ALL_TIME -> null
        }
    }

    private fun previousPeriodRange(
        period: ReportPeriod,
        today: LocalDate,
        customDateRange: DateRangeFilter?,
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
            ReportPeriod.CUSTOM -> {
                val range = customDateRange ?: return null
                val spanDays = max(1, range.startDate.daysUntil(range.endDate) + 1)
                val prevStart = range.startDate.minus(DatePeriod(days = spanDays))
                prevStart.atStartOfDayIn(timeZone).toEpochMilliseconds() to
                    range.startDate.atStartOfDayIn(timeZone).toEpochMilliseconds()
            }
            ReportPeriod.ALL_TIME -> null
        }
    }

    private fun buildTrendPoints(
        expenses: List<Expense>,
        period: ReportPeriod,
        today: LocalDate,
        customDateRange: DateRangeFilter?,
        timeZone: TimeZone
    ): List<TrendPoint> {
        return when (period) {
            ReportPeriod.TODAY -> {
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
            ReportPeriod.CUSTOM -> {
                val range = customDateRange ?: DateRangeFilter(today.minus(DatePeriod(days = 6)), today)
                val totalDays = max(1, range.startDate.daysUntil(range.endDate) + 1)
                when {
                    totalDays <= 10 -> {
                        (0 until totalDays).map { offset ->
                            val date = range.startDate.plus(DatePeriod(days = offset))
                            val matching = expenses.filter {
                                FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone) == date
                            }
                            TrendPoint(
                                label = "${date.dayOfMonth}",
                                fullLabel = FormatUtils.formatDateShort(date),
                                total = matching.sumOf { it.amount },
                                count = matching.size
                            )
                        }
                    }
                    totalDays <= 62 -> {
                        val bucketCount = minOf(6, max(2, (totalDays + 6) / 7))
                        val bucketSize = (totalDays + bucketCount - 1) / bucketCount
                        (0 until bucketCount).mapNotNull { i ->
                            val startOffset = i * bucketSize
                            if (startOffset >= totalDays) return@mapNotNull null
                            val endOffset = minOf(totalDays - 1, startOffset + bucketSize - 1)
                            val bStart = range.startDate.plus(DatePeriod(days = startOffset))
                            val bEnd = range.startDate.plus(DatePeriod(days = endOffset))
                            val matching = expenses.filter {
                                val d = FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone)
                                d in bStart..bEnd
                            }
                            TrendPoint(
                                label = "${bStart.dayOfMonth}/${bStart.monthNumber}",
                                fullLabel = FormatUtils.formatDateRange(bStart, bEnd),
                                total = matching.sumOf { it.amount },
                                count = matching.size
                            )
                        }
                    }
                    else -> buildMonthlyBuckets(expenses, timeZone)
                }
            }
            ReportPeriod.ALL_TIME -> buildMonthlyBuckets(expenses, timeZone)
        }
    }

    private fun buildMonthlyBuckets(
        expenses: List<Expense>,
        timeZone: TimeZone
    ): List<TrendPoint> {
        val grouped = expenses.groupBy {
            val d = FormatUtils.toLocalDate(it.createdAtEpochMs, timeZone)
            d.year to d.month
        }.entries.sortedWith(compareBy({ it.key.first }, { it.key.second.ordinal }))
            .takeLast(6)

        return grouped.map { (ym, list) ->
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
