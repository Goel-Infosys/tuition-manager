package com.goelinfosys.tuitionmanager.core

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

object Dates {
    var clock: Clock = Clock.systemDefaultZone()

    fun today(): LocalDate = LocalDate.now(clock)
    fun timeNow(): LocalTime = LocalTime.now(clock)
    fun nowUtc(): String = Instant.now(clock).toString()

    private val display = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)
    private val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayName = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
    private val time12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    private val weekdayShort = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

    /** e.g. "Mon, 14 Dec". */
    fun showWeekdayShort(d: LocalDate): String = d.format(weekdayShort)

    private val weekdayDate = DateTimeFormatter.ofPattern("EEE d", Locale.ENGLISH)

    /** e.g. "Mon 14", where the month is already shown. */
    fun showWeekdayDate(d: LocalDate): String = d.format(weekdayDate)

    fun show(d: LocalDate): String = d.format(display)
    private val monthYear = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH)
    /** e.g. "Sep 2026". */
    fun showMonth(m: java.time.YearMonth): String = m.format(monthYear)
    fun showShort(d: LocalDate): String = d.format(short)
    fun showDay(d: LocalDate): String = d.format(dayName)
    fun showTime(t: LocalTime): String = t.format(time12)

    /** A stored UTC timestamp shown in local time, e.g. "19 Dec, 5:11 PM". */
    fun showStamp(utc: String): String = runCatching {
        Instant.parse(utc).atZone(clock.zone).let { showShort(it.toLocalDate()) + ", " + showTime(it.toLocalTime()) }
    }.getOrDefault("")

    /** The local date of a stored UTC timestamp, or null if it cannot be read. */
    fun localDateOf(utc: String): LocalDate? = runCatching { Instant.parse(utc).atZone(clock.zone).toLocalDate() }.getOrNull()

    /** Financial year label April-March, e.g. 2026-27. */
    fun financialYear(d: LocalDate): String {
        val start = if (d.monthValue >= 4) d.year else d.year - 1
        return "$start-${(start + 1) % 100}".let { if ((start + 1) % 100 < 10) "$start-0${(start + 1) % 100}" else it }
    }
}

object Ids {
    fun new(): String = UUID.randomUUID().toString()
}
