package com.goelinfosys.tuitionmanager.domain.schedule

/** Times of a regular class in minutes of its day, for the clash warning (FR-12, FR-80). */
object WeekClock {
    const val MINUTES_IN_DAY = 24 * 60

    private fun startMinute(c: WeeklyClass): Int = c.start.toSecondOfDay() / 60

    /** A class that ends at midnight ends at the end of its day, not at its start. */
    private fun endMinute(c: WeeklyClass): Int = (c.end.toSecondOfDay() / 60).let { if (it == 0) MINUTES_IN_DAY else it }

    fun overlaps(c: WeeklyClass, startMinute: Int, endMinute: Int): Boolean = startMinute(c) < endMinute && startMinute < endMinute(c)
}
