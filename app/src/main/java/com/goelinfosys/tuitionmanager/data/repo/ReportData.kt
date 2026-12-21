package com.goelinfosys.tuitionmanager.data.repo

import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.domain.report.Cell
import com.goelinfosys.tuitionmanager.domain.report.Report
import com.goelinfosys.tuitionmanager.work.remindersFor
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

private fun t(s: String) = Cell.Text(s)
private fun m(p: Long) = Cell.Money(p)
private fun n(v: Long) = Cell.Number(v)
private val modeName = mapOf("cash" to "Cash", "upi" to "UPI", "bank" to "Bank")
private val statusName = mapOf("active" to "Active", "completed" to "Completed", "left" to "Left")

/** RP-01: payments received from [from] to [to], optionally one mode. Cancelled receipts are left out. */
fun Snapshot.feeCollection(from: LocalDate, to: LocalDate, mode: String?, today: LocalDate): Report {
    val list = activePayments.filter {
        val d = LocalDate.parse(it.paidOn)
        !d.isBefore(from) && !d.isAfter(to) && (mode == null || it.mode == mode)
    }.sortedWith(compareBy({ it.paidOn }, { it.seq }))
    val rows = list.map { p ->
        val forText = if (p.studentId in studentById) ledgerFor(p.studentId, today).covers[p.id]?.joinToString(", ") { it.label } ?: "Advance" else ""
        listOf(t(Dates.show(LocalDate.parse(p.paidOn))), t(p.receiptNo), t(nameOf(p.studentId)), t(modeName[p.mode] ?: p.mode), t(forText), m(p.amountPaise))
    }
    return Report(
        "Fee collection", "${Dates.show(from)} to ${Dates.show(to)}" + (mode?.let { " · ${modeName[it]}" } ?: "") + " · ${rows.size} receipts",
        listOf("Date", "Receipt", "Student", "Mode", "For", "Amount"), listOf(1.1f, 1.3f, 1.6f, 0.7f, 2.2f, 1f),
        rows, listOf(t("Total"), t(""), t(""), t(""), t(""), m(list.sumOf { it.amountPaise })),
    )
}

/** RP-02: who owes money today, oldest first, with at least [minDaysLate] days late. */
fun Snapshot.dues(today: LocalDate, minDaysLate: Long): Report {
    val list = remindersFor(this, today).filter { it.duePaise > 0 && it.daysLate >= minDaysLate }.sortedByDescending { it.daysLate }
    val rows = list.map { r ->
        val courses = enrolments.filter { it.studentId == r.studentId }.map { enrolmentLabel(it) }.distinct().joinToString(", ")
        val st = studentById[r.studentId]
        listOf(t(r.name + if (st != null && st.status != "active") " (${statusName[st.status]?.lowercase()})" else ""),
            t(st?.mobile ?: ""), t(courses), n(r.daysLate), m(r.duePaise))
    }
    return Report(
        "Dues", "As on ${Dates.show(today)}" + (if (minDaysLate > 0) " · $minDaysLate or more days late" else "") + " · ${rows.size} students",
        listOf("Student", "Mobile", "Course", "Days late", "Due"), listOf(1.6f, 1.2f, 2f, 0.8f, 1f),
        rows, listOf(t("Total"), t(""), t(""), t(""), m(list.sumOf { it.duePaise })),
    )
}

/** RP-03: classes per student in [month]: held, absent, no class, moved, attendance and hours taught. */
fun Snapshot.classesTaken(month: YearMonth): Report {
    val inMonth = sessions.filter { YearMonth.from(LocalDate.parse(it.onDate)) == month }
    val byStudent = inMonth.groupBy { studentFor(it.enrolmentId)?.id ?: enrolmentById[it.enrolmentId]?.studentId ?: "" }
    val rows = byStudent.map { (sid, list) ->
        val held = list.count { it.status == "held" }
        val absent = list.count { it.status == "absent" }
        val mins = list.filter { it.status == "held" }.sumOf { Duration.between(LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)).toMinutes() }
        listOf(
            t(nameOf(sid)), n(held.toLong()), n(absent.toLong()), n(list.count { it.status == "cancelled" }.toLong()),
            n(list.count { it.status == "rescheduled" }.toLong()),
            t(if (held + absent > 0) "${held * 100 / (held + absent)}%" else "-"),
            t("%.1f".format(mins / 60.0)),
        )
    }.sortedBy { (it[0] as Cell.Text).value }
    fun sum(i: Int) = rows.sumOf { (it[i] as Cell.Number).value }
    val hours = inMonth.filter { it.status == "held" }.sumOf { Duration.between(LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)).toMinutes() }
    return Report(
        "Classes taken", "${Dates.showMonth(month)} · ${rows.size} students",
        listOf("Student", "Held", "Absent", "No class", "Moved", "Present", "Hours"), listOf(2f, 0.7f, 0.8f, 0.9f, 0.8f, 0.9f, 0.8f),
        rows, listOf(t("Total"), n(sum(1)), n(sum(2)), n(sum(3)), n(sum(4)), t(""), t("%.1f".format(hours / 60.0))),
    )
}

/** RP-04: the student list, optionally one status. */
fun Snapshot.studentList(status: String?): Report {
    val list = students.filter { status == null || it.status == status }.sortedBy { it.name.lowercase() }
    val rows = list.map { st ->
        listOf(
            t(st.name), t(st.mobile), t(st.parentMobile), t(listOf(st.classYear, st.board).filter { it.isNotBlank() }.joinToString(" · ")),
            t(st.schoolCollege), t(enrolments.filter { it.studentId == st.id && it.status == "active" }.map { enrolmentLabel(it) }.distinct().joinToString(", ")),
            t(Dates.show(LocalDate.parse(st.joinedOn))), t(statusName[st.status] ?: st.status),
        )
    }
    return Report(
        "Students", (status?.let { statusName[it] } ?: "All") + " · ${rows.size} students",
        listOf("Name", "Mobile", "Parent", "Class", "School / college", "Courses", "Joined", "Status"),
        listOf(1.5f, 1.1f, 1.1f, 1f, 1.5f, 1.5f, 1f, 0.8f), rows,
    )
}
