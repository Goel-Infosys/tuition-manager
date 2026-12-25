package com.goelinfosys.tuitionmanager.domain.schedule

import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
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

/** BR-21: the day and time a moved class had before. */
data class MovedClass(val on: LocalDate, val start: LocalTime)

/** A class on a day: either planned from a slot or already marked (stored session). */
data class DayClass(
    val enrolmentId: String,
    val on: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val sessionId: String?,
    val status: String?, // null = not marked yet (a stored "planned" extra class also shows as null)
    val isExtra: Boolean,
    /** BR-21: where a moved class was before, for its box at the new time. */
    val movedFrom: MovedClass? = null,
)

data class MarkedSession(
    val id: String,
    val enrolmentId: String,
    val on: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val status: String,
    val isExtra: Boolean,
    val note: String = "",
    // Filled in by ScheduleEngine.linkMoves.
    val movedFrom: MovedClass? = null,
    /** BR-21: the class shows at its new time only, so this one has no box of its own. */
    val hidden: Boolean = false,
)

/**
 * A class in the regular week: the same every week, whatever happened on one date.
 * [from] is set when it has not started yet, [until] when its last day is known, [onBreak] during a break (BR-25).
 */
data class WeeklyClass(
    val enrolmentId: String,
    val weekday: Int, // 1 = Monday ... 7 = Sunday
    val start: LocalTime,
    val end: LocalTime,
    val from: LocalDate? = null,
    val until: LocalDate? = null,
    val onBreak: Boolean = false,
    val backOn: LocalDate? = null,
    /** The enrolment whose class days change when this class is changed; null when it is only running out. */
    val editId: String? = null,
)

object ScheduleEngine {
    /** D15/D16: a stored extra or moved class that has not happened yet. */
    const val PLANNED = "planned"

    /** BR-21: a class that was moved away. */
    const val MOVED = "rescheduled"

    private const val MOVED_FROM = "moved:"

    /** The note of the class at the new time: it points back to the class that was moved. */
    fun movedFromNote(id: String) = MOVED_FROM + id

    fun hasMovedFromNote(note: String) = note.startsWith(MOVED_FROM)

    /** The note left on a class that was moved away. */
    fun movedToNote(on: LocalDate, start: LocalTime) = "moved to ${Dates.show(on)} ${Dates.showTime(start)}"

    /** For each class that came from a move, the id of the class it was moved from. */
    private fun movesBack(sessions: List<MarkedSession>): Map<String, String> {
        val moved = sessions.filter { it.status == MOVED }
        if (moved.isEmpty()) return emptyMap()
        val movedIds = moved.map { it.id }.toSet()
        val back = sessions.filter { hasMovedFromNote(it.note) }
            .associate { it.id to it.note.removePrefix(MOVED_FROM) }.filterValues { it in movedIds }.toMutableMap()
        // Up to v0.3.6 a second move wrote over the link to the first one. The date and time in the
        // first class's own note still say which class it became.
        moved.filter { it.isExtra && it.id !in back }.forEach { s ->
            val taken = back.values.toSet()
            moved.firstOrNull {
                it.id != s.id && it.id !in taken && it.enrolmentId == s.enrolmentId && it.note == movedToNote(s.on, s.start)
            }?.let { back[s.id] = it.id }
        }
        return back
    }

    private fun follow(id: String, step: Map<String, String>): List<String> {
        val path = mutableListOf(id)
        while (true) {
            val next = step[path.last()] ?: return path
            if (next in path) return path
            path += next
        }
    }

    /** BR-21: every stop of a class that was moved, from its own time to where it is now. */
    fun moveChain(id: String, sessions: List<MarkedSession>): List<String> {
        val back = movesBack(sessions)
        val forward = back.entries.associate { (to, from) -> from to to }
        return follow(id, back).reversed() + follow(id, forward).drop(1)
    }

    /**
     * BR-21: a moved class has one box, at its new day and time, which says where it was first. Its old
     * day, and any stop in between when it was moved more than once, shows nothing.
     */
    fun linkMoves(sessions: List<MarkedSession>): List<MarkedSession> {
        val back = movesBack(sessions)
        if (back.isEmpty()) return sessions
        val byId = sessions.associateBy { it.id }
        val forward = back.entries.associate { (to, from) -> from to to }
        return sessions.map { s ->
            val now = follow(s.id, forward).last()
            val first = byId.getValue(follow(s.id, back).last())
            when {
                s.id != now -> s.copy(hidden = true)
                s.id != first.id -> s.copy(movedFrom = MovedClass(first.on, first.start))
                else -> s
            }
        }
    }

    fun slotActiveOn(slot: Slot, day: LocalDate): Boolean =
        slot.weekday == day.dayOfWeek.value &&
            !day.isBefore(slot.validFrom) &&
            (slot.validTo == null || !day.isAfter(slot.validTo))

    /** BR-25: the parts of a slot outside the breaks, so no class is planned during one. */
    fun outsideBreaks(slot: Slot, breaks: List<CourseBreak>): List<Slot> {
        val out = mutableListOf<Slot>()
        var from: LocalDate? = slot.validFrom
        for (b in breaks.sortedBy { it.from }) {
            val at = from ?: break
            if (b.backOn != null && !b.backOn.isAfter(at)) continue
            if (at.isBefore(b.from)) out += slot.copy(validFrom = at, validTo = listOfNotNull(slot.validTo, b.from.minusDays(1)).min())
            from = b.backOn
        }
        from?.let { out += slot.copy(validFrom = it) }
        return out.filter { it.validTo == null || !it.validTo.isBefore(it.validFrom) }
    }

    /**
     * Classes for [day] in time order. A marked session replaces the planned class of the same
     * enrolment at the same start time. Extra classes are added as they are. [sessions] come from
     * [linkMoves], so a moved class shows once (BR-21).
     */
    fun classesOn(day: LocalDate, slots: List<Slot>, sessions: List<MarkedSession>): List<DayClass> {
        val marked = sessions.filter { it.on == day }
        // One planned class per enrolment and start time, even if two slots overlap by mistake.
        val planned = slots.filter { slotActiveOn(it, day) }.distinctBy { it.enrolmentId to it.start }.mapNotNull { s ->
            val m = marked.firstOrNull { it.enrolmentId == s.enrolmentId && it.start == s.start && !it.isExtra }
            if (m?.hidden == true) null
            else DayClass(s.enrolmentId, day, s.start, s.end, m?.id, m?.status, false, m?.movedFrom)
        }
        val usedIds = planned.mapNotNull { it.sessionId }.toSet()
        val others = marked.filter { it.id !in usedIds && !it.hidden }.map {
            DayClass(it.enrolmentId, day, it.start, it.end, it.id, it.status.takeIf { s -> s != PLANNED }, it.isExtra, it.movedFrom)
        }
        return (planned + others).sortedBy { it.start }
    }

    /**
     * FR-78: the regular week as it stands on [today], by weekday (1 to 7, always all seven) in time order.
     * Extra, moved and marked classes are of one date only, so they play no part. Class days already
     * replaced are left out. [slots] are the class days before breaks are taken out: a course on a break
     * keeps its place and is flagged. [courseKey] is the same for two enrolments of one student's course,
     * so a fee change from a later date (BR-18) does not list the class twice.
     */
    fun regularWeek(
        today: LocalDate, slots: List<Slot>, breaks: Map<String, List<CourseBreak>>, courseKey: (String) -> String,
    ): Map<Int, List<WeeklyClass>> {
        val current = slots.filter { it.validTo == null || (!it.validTo.isBefore(today) && !it.validTo.isBefore(it.validFrom)) }
        // BR-34: days changed after today's class was marked start tomorrow. The new days are the regular ones already.
        val tomorrow = today.plusDays(1)
        val changedToday = current.groupBy { courseKey(it.enrolmentId) }
            .filterValues { list -> list.any { it.validTo == today } && list.any { it.validTo == null && it.validFrom == tomorrow } }.keys
        val rows = current.filter { it.validTo != today || courseKey(it.enrolmentId) !in changedToday }
            .groupBy { listOf(courseKey(it.enrolmentId), it.weekday, it.start, it.end) }.values
            .map { same ->
                val s = same.minBy { it.validFrom }
                val pause = breaks[s.enrolmentId].orEmpty().firstOrNull { it.covers(today) }
                WeeklyClass(
                    s.enrolmentId, s.weekday, s.start, s.end,
                    from = s.validFrom.takeIf { it.isAfter(if (courseKey(s.enrolmentId) in changedToday) tomorrow else today) },
                    until = if (same.any { it.validTo == null }) null else same.maxOf { it.validTo!! },
                    onBreak = pause != null, backOn = pause?.backOn,
                    editId = same.firstOrNull { it.validTo == null }?.enrolmentId,
                )
            }
        return (1..7).associateWith { d -> rows.filter { it.weekday == d }.sortedWith(compareBy({ it.start }, { it.end })) }
    }

    /** One coming date of a regular class: [now] is the class as it stands, at its own time, marked, or where it was moved to. */
    data class ComingDate(val on: LocalDate, val now: DayClass)

    /**
     * FR-81: the next [count] dates of a regular class from [from], at most [weeks] weeks ahead. Dates inside a
     * break or before the course starts are not listed. [enrolmentIds] are all the enrolments of the course, as
     * a fee change makes a new one (BR-18). [slots] have the breaks taken out; [sessions] come from [linkMoves].
     */
    fun comingDates(
        weekday: Int, start: LocalTime, enrolmentIds: Set<String>, from: LocalDate, slots: List<Slot>, sessions: List<MarkedSession>,
        count: Int = 4, weeks: Int = 10,
    ): List<ComingDate> {
        val first = from.plusDays(((weekday - from.dayOfWeek.value + 7) % 7).toLong())
        return (0 until weeks).asSequence().map { first.plusWeeks(it.toLong()) }.mapNotNull { d ->
            val own = classesOn(d, slots, sessions).firstOrNull { it.enrolmentId in enrolmentIds && !it.isExtra && it.start == start }
                ?: sessions.firstOrNull { !it.hidden && it.enrolmentId in enrolmentIds && it.movedFrom == MovedClass(d, start) }
                    ?.let { DayClass(it.enrolmentId, it.on, it.start, it.end, it.id, it.status.takeIf { s -> s != PLANNED }, it.isExtra, it.movedFrom) }
            own?.let { ComingDate(d, it) }
        }.take(count).toList()
    }

    /** BR-23: how long after a class ends its fee reminder stays, so the fee can be taken on the way out. */
    const val FEE_REMINDER_AFTER_MINUTES = 30

    /**
     * BR-23: classes whose fee reminder shows at [now], from the start of the class until
     * [afterMinutes] after its end. A class marked absent, called off or moved shows nothing.
     */
    fun feeReminderClasses(now: LocalTime, today: List<DayClass>, afterMinutes: Int = FEE_REMINDER_AFTER_MINUTES): List<DayClass> {
        // Counted in seconds of the day, so a class ending near midnight does not wrap round.
        val at = now.toSecondOfDay()
        return today.filter {
            (it.status == null || it.status == "held") &&
                at >= it.start.toSecondOfDay() && at < it.end.toSecondOfDay() + afterMinutes * 60
        }
    }

    /** FR-12: slots of other enrolments on the same weekday whose times overlap. */
    fun clashes(candidate: Slot, existing: List<Slot>): List<Slot> =
        existing.filter {
            it.id != candidate.id &&
                it.weekday == candidate.weekday &&
                it.start < candidate.end && candidate.start < it.end &&
                (it.validTo == null || !it.validTo.isBefore(candidate.validFrom))
        }

    /**
     * First day of a new set of class days. A new course uses its start date, so past classes of a
     * student already studying can be marked. An edited course uses today (or the start date, if later),
     * so classes already past keep the old days and times.
     */
    fun newSlotsFrom(isNewCourse: Boolean, startOn: LocalDate, today: LocalDate): LocalDate =
        if (isNewCourse) startOn else maxOf(today, startOn)

    /** A stored slot with what is needed to repair its dates. createdAt is UTC ISO 8601. */
    data class SlotDates(val id: String, val enrolmentId: String, val validFrom: LocalDate, val validTo: LocalDate?, val createdAt: String)

    /**
     * Repair for slots saved before v0.2.2: an edit closed the old slots at yesterday but started the new
     * ones at the course start, so both ran on past days. A slot made after an older slot of the same
     * course was closed starts the day after that close. Returns slot id to corrected valid-from date.
     */
    fun repairSlotDates(slots: List<SlotDates>): Map<String, LocalDate> {
        val out = mutableMapOf<String, LocalDate>()
        slots.groupBy { it.enrolmentId }.values.forEach { list ->
            list.forEach { s ->
                val from = list.filter { o -> o.id != s.id && o.validTo != null && o.createdAt < s.createdAt && !o.validTo.isBefore(s.validFrom) }
                    .maxOfOrNull { it.validTo!!.plusDays(1) }
                if (from != null && from.isAfter(s.validFrom)) out[s.id] = from
            }
        }
        return out
    }

    /**
     * Planned classes from [from] to [to] that nobody marked, oldest first. A class before the day the
     * course was added to the app ([addedOn]) is not asked for: it was settled before the app was used.
     */
    fun unmarked(
        from: LocalDate, to: LocalDate, slots: List<Slot>, sessions: List<MarkedSession>, addedOn: Map<String, LocalDate>,
    ): List<DayClass> {
        val out = mutableListOf<DayClass>()
        var d = from
        while (!d.isAfter(to)) {
            out += classesOn(d, slots, sessions).filter { c ->
                c.status == null && (c.isExtra || addedOn[c.enrolmentId]?.let { !d.isBefore(it) } ?: true)
            }
            d = d.plusDays(1)
        }
        return out
    }
}
