package com.goelinfosys.tuitionmanager.domain.schedule

import java.time.LocalTime

/** FR-78: how the regular week is laid out on one page: the hours shown, and classes side by side when they overlap. */
object WeekGrid {
    /** A class with its place among the ones it overlaps: [lane] of [lanes], from the left. */
    data class Placed(val item: WeeklyClass, val lane: Int, val lanes: Int)

    const val MINUTES_IN_DAY = 24 * 60

    fun startMinute(c: WeeklyClass): Int = c.start.toSecondOfDay() / 60

    /** A class that ends at midnight ends at the end of its day, not at its start. */
    fun endMinute(c: WeeklyClass): Int = (c.end.toSecondOfDay() / 60).let { if (it == 0) MINUTES_IN_DAY else it }

    /** First hour and the hour after the last one, wide enough for every class and at least [atLeast] hours. */
    fun hours(classes: List<WeeklyClass>, atLeast: Int = 6): Pair<Int, Int> {
        val from = classes.minOfOrNull { startMinute(it) / 60 } ?: 15
        val to = classes.maxOfOrNull { (endMinute(it) + 59) / 60 } ?: from
        val end = maxOf(to, minOf(24, from + atLeast))
        return minOf(from, end - atLeast) to end
    }

    fun overlaps(c: WeeklyClass, startMinute: Int, endMinute: Int): Boolean = startMinute(c) < endMinute && startMinute < endMinute(c)

    /** Classes of one day in time order. Those that overlap share the width; the others keep all of it. */
    fun place(day: List<WeeklyClass>): List<Placed> {
        val out = mutableListOf<Placed>()
        var group = mutableListOf<Pair<WeeklyClass, Int>>()
        val laneEnds = mutableListOf<Int>()
        fun close() {
            out += group.map { (c, lane) -> Placed(c, lane, laneEnds.size) }
            group = mutableListOf()
            laneEnds.clear()
        }
        for (c in day.sortedWith(compareBy({ startMinute(it) }, { endMinute(it) }))) {
            if (laneEnds.isNotEmpty() && laneEnds.all { it <= startMinute(c) }) close()
            val free = laneEnds.indexOfFirst { it <= startMinute(c) }
            val lane = if (free >= 0) free else laneEnds.size
            if (free >= 0) laneEnds[free] = endMinute(c) else laneEnds += endMinute(c)
            group += c to lane
        }
        close()
        return out
    }

    /** The half hour a tap at [minute] of the day falls in, as a start time. */
    fun halfHourAt(minute: Int): LocalTime = LocalTime.ofSecondOfDay(minute.coerceIn(0, MINUTES_IN_DAY - 30) / 30 * 30 * 60L)
}
