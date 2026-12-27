package com.goelinfosys.tuitionmanager.data.repo

import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import java.time.LocalDate

/** FR-83: order of the Students list. */
enum class StudentSort(val label: String) {
    NEWEST("Newest first"), OLDEST("Oldest first"), NAME("Name A to Z"), DUE("Most fee due");

    companion object {
        fun of(name: String): StudentSort = entries.firstOrNull { it.name == name } ?: NEWEST
    }
}

/** FR-82: narrows the Students list by what is owed today. */
enum class FeeFilter(val label: String) { ANY("Any"), DUE("Fee due"), ADVANCE("Paid in advance"), CLEAR("Nothing due") }

/** FR-82: [status] is active, completed, left or all; [courseId] null means every course. */
data class StudentFilter(val status: String = "active", val fee: FeeFilter = FeeFilter.ANY, val courseId: String? = null)

/** FR-82: students in each status, whatever is searched or filtered. "all" is everyone. */
fun Snapshot.studentCounts(): Map<String, Int> =
    students.groupingBy { it.status }.eachCount() + ("all" to students.size)

/** The courses a student is known by: the running ones, or every past one when none is running. */
private fun Snapshot.coursesByStudent(): Map<String, Set<String>> = enrolments.groupBy { it.studentId }.mapValues { (_, list) ->
    list.filter { it.status == "active" }.ifEmpty { list }.map { it.courseId }.toSet()
}

/** FR-82: courses to choose from, by name: those of the students in [status]. */
fun Snapshot.coursesToFilter(status: String): List<Pair<String, String>> {
    val byStudent = coursesByStudent()
    return students.filter { status == "all" || it.status == status }
        .flatMap { byStudent[it.id].orEmpty() }.distinct()
        .mapNotNull { id -> courseById[id]?.let { id to it.name } }
        .sortedBy { it.second.lowercase() }
}

/** FR-73, FR-82, FR-83: the Students list as shown. */
fun Snapshot.studentList(query: String, filter: StudentFilter, sort: StudentSort, today: LocalDate): List<StudentEntity> {
    val q = query.trim()
    val byStudent = if (filter.courseId == null) emptyMap() else coursesByStudent()
    val list = studentsNewestFirst.filter { s ->
        (filter.status == "all" || s.status == filter.status) &&
            (q.isEmpty() || s.name.contains(q, true) || s.mobile.contains(q) || s.schoolCollege.contains(q, true)) &&
            (filter.courseId == null || filter.courseId in byStudent[s.id].orEmpty()) &&
            when (filter.fee) {
                FeeFilter.ANY -> true
                FeeFilter.DUE -> ledgerFor(s.id, today).duePaise > 0
                FeeFilter.ADVANCE -> ledgerFor(s.id, today).let { it.duePaise <= 0 && it.advancePaise > 0 }
                FeeFilter.CLEAR -> ledgerFor(s.id, today).duePaise <= 0
            }
    }
    // Sorting keeps the order of equal ones, so the same amount due stays newest first.
    return when (sort) {
        StudentSort.NEWEST -> list
        StudentSort.OLDEST -> list.sortedWith(compareBy<StudentEntity> { startedOn.getValue(it.id) }.thenBy { it.name.lowercase() })
        StudentSort.NAME -> list.sortedBy { it.name.lowercase() }
        StudentSort.DUE -> list.sortedByDescending { ledgerFor(it.id, today).duePaise }
    }
}
