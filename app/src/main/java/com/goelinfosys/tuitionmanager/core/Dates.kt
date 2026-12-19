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
    fun nowUtc(): String = Instant.now(clock).toString()

    private val display = DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH)
    private val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
    private val dayName = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
    private val time12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    fun show(d: LocalDate): String = d.format(display)
    fun showShort(d: LocalDate): String = d.format(short)
    fun showDay(d: LocalDate): String = d.format(dayName)
    fun showTime(t: LocalTime): String = t.format(time12)

    /** Financial year label April-March, e.g. 2026-27. */
    fun financialYear(d: LocalDate): String {
        val start = if (d.monthValue >= 4) d.year else d.year - 1
        return "$start-${(start + 1) % 100}".let { if ((start + 1) % 100 < 10) "$start-0${(start + 1) % 100}" else it }
    }
}

object Ids {
    fun new(): String = UUID.randomUUID().toString()
}
