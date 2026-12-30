package com.spendsnap.app.domain.analytics

import kotlinx.datetime.Clock
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToLong

object FormatUtils {

    fun formatAmount(amount: Double): String {
        val sign = if (amount < 0) "-" else ""
        return "$sign${formatNumber(abs(amount))}"
    }

    fun formatCompactAmount(amount: Double): String {
        val absVal = abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            absVal >= 1_000_000 -> "$sign${formatOneDecimal(absVal / 1_000_000.0)}M"
            absVal >= 10_000 -> "$sign${formatOneDecimal(absVal / 1_000.0)}k"
            else -> formatAmount(amount)
        }
    }

    fun formatNumber(value: Double): String {
        val roundedCents = (value * 100.0).roundToLong()
        val whole = roundedCents / 100
        val cents = abs(roundedCents % 100)
        val wholeStr = whole.toString().reversed().chunked(3).joinToString(",").reversed()
        return if (cents == 0L) {
            wholeStr
        } else {
            "$wholeStr.${cents.toString().padStart(2, '0')}"
        }
    }

    private fun formatOneDecimal(value: Double): String {
        val rounded = (value * 10.0).roundToLong()
        val whole = rounded / 10
        val dec = abs(rounded % 10)
        return if (dec == 0L) "$whole" else "$whole.$dec"
    }

    fun formatTime(epochMs: Long, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)
        val hour12 = when {
            dt.hour == 0 -> 12
            dt.hour > 12 -> dt.hour - 12
            else -> dt.hour
        }
        val amPm = if (dt.hour < 12) "AM" else "PM"
        val minuteStr = dt.minute.toString().padStart(2, '0')
        return "$hour12:$minuteStr $amPm"
    }

    fun formatDayHeader(
        date: LocalDate,
        today: LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
    ): String {
        return when (date) {
            today -> "Today"
            today.minus(DatePeriod(days = 1)) -> "Yesterday"
            else -> formatDateShort(date)
        }
    }

    fun formatDateShort(date: LocalDate): String =
        "${monthShortName(date.month)} ${date.dayOfMonth}, ${date.year}"

    fun formatDateRange(start: LocalDate, end: LocalDate): String {
        return if (start == end) {
            formatDateShort(start)
        } else if (start.year == end.year) {
            "${monthShortName(start.month)} ${start.dayOfMonth} – ${monthShortName(end.month)} ${end.dayOfMonth}, ${end.year}"
        } else {
            "${formatDateShort(start)} – ${formatDateShort(end)}"
        }
    }

    fun formatDateTimeFull(epochMs: Long, timeZone: TimeZone = TimeZone.currentSystemDefault()): String {
        val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)
        return "${monthShortName(dt.month)} ${dt.dayOfMonth}, ${dt.year} • ${formatTime(epochMs, timeZone)}"
    }

    fun toLocalDate(epochMs: Long, timeZone: TimeZone = TimeZone.currentSystemDefault()): LocalDate =
        Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone).date

    fun toLocalDateTime(epochMs: Long, timeZone: TimeZone = TimeZone.currentSystemDefault()): LocalDateTime =
        Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(timeZone)

    fun dayShortName(date: LocalDate): String =
        date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercaseChar() }

    fun monthShortName(month: Month): String = when (month) {
        Month.JANUARY -> "Jan"
        Month.FEBRUARY -> "Feb"
        Month.MARCH -> "Mar"
        Month.APRIL -> "Apr"
        Month.MAY -> "May"
        Month.JUNE -> "Jun"
        Month.JULY -> "Jul"
        Month.AUGUST -> "Aug"
        Month.SEPTEMBER -> "Sep"
        Month.OCTOBER -> "Oct"
        Month.NOVEMBER -> "Nov"
        Month.DECEMBER -> "Dec"
    }
}
