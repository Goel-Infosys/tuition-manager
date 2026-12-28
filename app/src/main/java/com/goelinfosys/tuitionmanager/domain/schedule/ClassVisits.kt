package com.goelinfosys.tuitionmanager.domain.schedule

import java.time.LocalDate
import java.time.LocalTime

/** What one check found for a class: its times so far, and whether to mark it held now (BR-10). */
data class VisitUpdate(val dayClass: DayClass, val arrived: LocalTime?, val left: LocalTime?, val mark: Boolean)

/**
 * BR-39: works out when the teacher reached and left a student's place, from checks about a minute apart.
 * It remembers only today's classes, in memory; only the two times of a held class are ever saved.
 */
class ClassVisits {
    private data class Key(val enrolmentId: String, val on: LocalDate, val start: LocalTime)

    private class Visit(val arrived: LocalTime?) {
        var left: LocalTime? = null

        /** The teacher stayed on for the next class at the same place. */
        var stayedOn = false
    }

    private val visits = mutableMapOf<Key, Visit>()

    /** Classes for which the phone was seen elsewhere first, so the moment of reaching the place is known. */
    private val seenAway = mutableSetOf<Key>()

    /** Over, with the leaving time not known: the phone had closed the app when the teacher left. */
    private val missed = mutableSetOf<Key>()

    private val DayClass.key get() = Key(enrolmentId, on, start)

    /** A null [fix] means the location could not be found this time: nothing changes. */
    fun check(now: LocalTime, fix: Fix?, today: List<AutoCandidate>): List<VisitUpdate> {
        val at = now.toSecondOfDay()
        val classes = followed(today)
        return classes.filter { at in opens(it)..closes(it) }.mapNotNull { c ->
            val dc = c.dayClass
            val here = fix?.let { presence(it, c.place!!) }
            val next = classes.firstOrNull { samePlace(it, c) && it.dayClass.start in dc.end..plus(dc.end, STAY_MINUTES) }
            val v = visits[dc.key]
            when {
                v == null && here == true -> arrival(now, c, classes)?.let { visits[dc.key] = it }
                v == null -> if (here == false) { if (now < dc.end) seenAway += dc.key else missed += dc.key }
                here == false && v.left == null -> {
                    val began = dc.status == "held" || at >= dc.start.toSecondOfDay() + AutoAttendance.GRACE_START_MINUTES * 60
                    if (began) v.left = now
                    // Only passing by before the class: the real arrival is still to come.
                    else { visits -= dc.key; seenAway += dc.key }
                }
                // Went out for a while during the class.
                here == true && v.left != null && now < dc.end -> v.left = null
                next != null && v.left == null && now >= next.dayClass.start -> { v.left = dc.end; v.stayedOn = true }
            }
            val visit = visits[dc.key] ?: return@mapNotNull null
            val mark = here == true && AutoAttendance.toMark(now, fix, listOf(c)).isNotEmpty()
            if (dc.status == "held" || mark) VisitUpdate(dc, visit.arrived, visit.left, mark) else null
        }
    }

    private fun arrival(now: LocalTime, c: AutoCandidate, classes: List<AutoCandidate>): Visit? {
        val dc = c.dayClass
        // After the end only a class whose arrival is already saved is picked up again (the phone had closed the app).
        if (now >= dc.end) return if (c.arrived != null && c.left == null) Visit(c.arrived) else null
        if (c.arrived != null) return Visit(c.arrived)
        val before = classes.lastOrNull { samePlace(it, c) && dc.start in it.dayClass.end..plus(it.dayClass.end, STAY_MINUTES) }
            ?.let { visits[it.dayClass.key] }
        // Already there for the class before: this one is taken from its own start.
        if (before != null && (before.left == null || before.stayedOn)) return if (now < dc.start) null else Visit(dc.start)
        // First seen in the middle of the class with no earlier check: when the teacher came is not known.
        return Visit(now.takeIf { dc.key in seenAway || now <= dc.start })
    }

    /** True while some class still needs checks. */
    fun needed(now: LocalTime, today: List<AutoCandidate>): Boolean {
        val at = now.toSecondOfDay()
        return followed(today).any { c ->
            at in opens(c)..closes(c) && (now < c.dayClass.end || visits[c.dayClass.key].let { v ->
                if (v != null) v.left == null else c.arrived != null && c.left == null && c.dayClass.key !in missed
            })
        }
    }

    /** Seconds until the next check: a minute around arrival and leaving, longer in the middle of a class. */
    fun nextCheckSeconds(now: LocalTime, today: List<AutoCandidate>): Long {
        val at = now.toSecondOfDay()
        val open = followed(today).filter { at in opens(it)..closes(it) }
        val settled = open.isNotEmpty() && open.all { c ->
            val v = visits[c.dayClass.key]
            v != null && v.left == null && at in (c.dayClass.start.toSecondOfDay() + 600)..(c.dayClass.end.toSecondOfDay() - 600)
        }
        return if (settled) 180 else 60
    }

    companion object {
        const val BEFORE_MINUTES = 20
        /** How long after the end the app waits for the teacher to leave. */
        const val AFTER_MINUTES = 90
        /** Two classes at one place this close count as one stay. */
        const val STAY_MINUTES = 90

        private fun opens(c: AutoCandidate) = c.dayClass.start.toSecondOfDay() - BEFORE_MINUTES * 60
        private fun closes(c: AutoCandidate) = c.dayClass.end.toSecondOfDay() + AFTER_MINUTES * 60

        /** Never past midnight. */
        private fun plus(t: LocalTime, minutes: Int): LocalTime =
            LocalTime.ofSecondOfDay(minOf(t.toSecondOfDay() + minutes * 60, 24 * 3600 - 1).toLong())

        private fun followed(today: List<AutoCandidate>) =
            today.filter { it.place != null && (it.dayClass.status == null || it.dayClass.status == "held") }.sortedBy { it.dayClass.start }

        private fun samePlace(a: AutoCandidate, b: AutoCandidate) = a !== b &&
            AutoAttendance.distanceMetres(a.place!!.lat, a.place.lng, b.place!!.lat, b.place.lng) <= AutoAttendance.DEFAULT_RADIUS_METRES

        /** True = at the place, false = surely elsewhere, null = the fix is too rough to say. */
        fun presence(fix: Fix, place: Place): Boolean? {
            val d = AutoAttendance.distanceMetres(place.lat, place.lng, fix.lat, fix.lng)
            val r = AutoAttendance.DEFAULT_RADIUS_METRES
            return when {
                d <= r && fix.accuracyMetres <= r -> true
                d - fix.accuracyMetres > r -> false
                else -> null
            }
        }

        /** True when a class with a saved place is on or starts within [BEFORE_MINUTES]. */
        fun anyNear(now: LocalTime, today: List<AutoCandidate>): Boolean = ClassVisits().needed(now, today)
    }
}
