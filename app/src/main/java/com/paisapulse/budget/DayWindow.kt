package com.paisapulse.budget

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** Half-open epoch-millis range [start, end). */
data class TimeRange(val start: Long, val end: Long) {
    operator fun contains(t: Long) = t in start until end
}

/**
 * Maps instants to "budget days" in the device's local timezone.
 * [startHour] lets a day begin after midnight (e.g. 4 AM) for late-night spenders; default is midnight.
 * Transactions are never reset - only the window used to sum them moves.
 */
data class DayWindow(val zone: ZoneId, val startHour: Int = 0) {

    init { require(startHour in 0..23) }

    fun dateOf(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).minusHours(startHour.toLong()).toLocalDate()

    fun startOf(date: LocalDate): Long = date.atTime(startHour, 0).atZone(zone).toInstant().toEpochMilli()

    fun dayRange(date: LocalDate): TimeRange = TimeRange(startOf(date), startOf(date.plusDays(1)))

    fun range(fromInclusive: LocalDate, toInclusive: LocalDate): TimeRange =
        TimeRange(startOf(fromInclusive), startOf(toInclusive.plusDays(1)))

    fun weekRange(date: LocalDate): TimeRange {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return range(monday, monday.plusDays(6))
    }

    fun monthRange(date: LocalDate): TimeRange {
        val first = date.withDayOfMonth(1)
        return range(first, first.plusMonths(1).minusDays(1))
    }
}
