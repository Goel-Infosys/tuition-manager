package com.goelinfosys.tuitionmanager.domain.schedule

import java.time.LocalDate
import java.time.LocalTime

data class Slot(
    val id: String,
    val enrolmentId: String,
    val weekday: Int, // 1 = Monday ... 7 = Sunday
    val start: LocalTime,
    val end: LocalTime,
    val validFrom: LocalDate,
    val validTo: LocalDate?,
)

/** A class on a day: either planned from a slot or already marked (stored session). */
data class DayClass(
    val enrolmentId: String,
    val on: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val sessionId: String?,
    val status: String?, // null = not marked yet
    val isExtra: Boolean,
)

data class MarkedSession(
    val id: String,
    val enrolmentId: String,
    val on: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val status: String,
    val isExtra: Boolean,
)

object ScheduleEngine {

    fun slotActiveOn(slot: Slot, day: LocalDate): Boolean =
        slot.weekday == day.dayOfWeek.value &&
            !day.isBefore(slot.validFrom) &&
            (slot.validTo == null || !day.isAfter(slot.validTo))

    /**
     * Classes for [day] in time order. A marked session replaces the planned class of the same
     * enrolment at the same start time. Extra classes are added as they are.
     */
    fun classesOn(day: LocalDate, slots: List<Slot>, sessions: List<MarkedSession>): List<DayClass> {
        val marked = sessions.filter { it.on == day }
        val planned = slots.filter { slotActiveOn(it, day) }.map { s ->
            val m = marked.firstOrNull { it.enrolmentId == s.enrolmentId && it.start == s.start && !it.isExtra }
            DayClass(s.enrolmentId, day, s.start, s.end, m?.id, m?.status, false)
        }
        val usedIds = planned.mapNotNull { it.sessionId }.toSet()
        val others = marked.filter { it.id !in usedIds }.map {
            DayClass(it.enrolmentId, day, it.start, it.end, it.id, it.status, it.isExtra)
        }
        return (planned + others).sortedBy { it.start }
    }

    /** FR-12: slots of other enrolments on the same weekday whose times overlap. */
    fun clashes(candidate: Slot, existing: List<Slot>): List<Slot> =
        existing.filter {
            it.id != candidate.id &&
                it.weekday == candidate.weekday &&
                it.start < candidate.end && candidate.start < it.end &&
                (it.validTo == null || !it.validTo.isBefore(candidate.validFrom))
        }
}
