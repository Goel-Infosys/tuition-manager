package com.goelinfosys.tuitionmanager.data.repo

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** One marked class of a student. [arrived] and [left] are the real times (BR-39), when they were recorded. */
data class PastClass(
    val id: String, val course: String, val on: LocalDate, val start: LocalTime, val end: LocalTime, val status: String,
    val arrived: LocalTime? = null, val left: LocalTime? = null,
)

/** FR-22: the marked classes of one month, in date order. */
data class ClassMonth(val month: YearMonth, val classes: List<PastClass>) {
    val held = classes.filter { it.status == "held" }
    val absent = classes.count { it.status == "absent" }
    val off = classes.count { it.status == "cancelled" }

    /** Null when no class was held or missed. */
    val presentPercent: Int? = (held.size + absent).takeIf { it > 0 }?.let { held.size * 100 / it }
}

/** FR-22: every marked class of a student in all courses, also ended ones, newest month first. */
fun Snapshot.classHistory(studentId: String): List<ClassMonth> {
    val labels = enrolments.filter { it.studentId == studentId }.associate { it.id to enrolmentLabel(it) }
    return sessions.filter { it.enrolmentId in labels && it.status in setOf("held", "absent", "cancelled") }
        .map {
            PastClass(it.id, labels.getValue(it.enrolmentId), LocalDate.parse(it.onDate), LocalTime.parse(it.startTime), LocalTime.parse(it.endTime), it.status,
                it.arrivedAt?.let(LocalTime::parse), it.leftAt?.let(LocalTime::parse))
        }
        .sortedWith(compareBy({ it.on }, { it.start }))
        .groupBy { YearMonth.from(it.on) }.map { (m, list) -> ClassMonth(m, list) }.sortedByDescending { it.month }
}
