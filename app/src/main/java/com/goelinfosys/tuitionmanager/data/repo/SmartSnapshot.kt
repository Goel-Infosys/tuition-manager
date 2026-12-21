package com.goelinfosys.tuitionmanager.data.repo

import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import com.goelinfosys.tuitionmanager.domain.smart.Insight
import com.goelinfosys.tuitionmanager.domain.smart.InsightKind
import com.goelinfosys.tuitionmanager.domain.smart.MonthStats
import com.goelinfosys.tuitionmanager.domain.smart.Patterns
import com.goelinfosys.tuitionmanager.domain.smart.SessionIn
import com.goelinfosys.tuitionmanager.domain.smart.Suggest
import com.goelinfosys.tuitionmanager.domain.smart.Summary
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** FR-68: what a new student or course starts with. */
data class StudentDefaults(val school: String, val classYear: String, val board: String)
data class EnrolDefaults(val feeType: String?, val billing: String?, val amountPaise: Long?, val mode: String?, val minutes: Int?)

fun Snapshot.studentDefaults(): StudentDefaults {
    val live = students.filter { it.status == "active" }.ifEmpty { students }
    return StudentDefaults(
        Suggest.mostUsed(live.map { it.schoolCollege }) ?: "",
        Suggest.mostUsed(live.map { it.classYear }) ?: "",
        Suggest.mostUsed(live.map { it.board }) ?: "",
    )
}

fun Snapshot.enrolDefaults(): EnrolDefaults {
    val live = enrolments.filter { it.status == "active" }.ifEmpty { enrolments }
    val type = Suggest.mostUsed(live.map { it.feeType })
    val sameType = live.filter { it.feeType == type }
    val minutes = slots.filter { it.validTo == null }
        .map { Duration.between(LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)).toMinutes().toString() }
    return EnrolDefaults(
        feeType = type,
        billing = Suggest.mostUsed(sameType.map { it.billing }),
        amountPaise = Suggest.mostUsed(sameType.map { it.amountPaise.toString() })?.toLong(),
        mode = Suggest.mostUsed(live.map { it.mode }),
        minutes = Suggest.mostUsed(minutes)?.toInt(),
    )
}

/** FR-68: free start times on a weekday, near the times the teacher usually teaches. */
fun Snapshot.freeStarts(weekday: Int, minutes: Int, exceptEnrolment: String?): List<LocalTime> {
    val others = domainSlots.filter { it.enrolmentId != exceptEnrolment }
    return Suggest.freeStarts(weekday, minutes, others, others.map { it.start })
}

/** FR-69: dues building up (BR-16), late payers (BR-14), often absent (BR-15). Active students only. */
fun Snapshot.insights(today: LocalDate): List<Insight> = students.filter { it.status == "active" }.flatMap { st ->
    val out = mutableListOf<Insight>()
    val ledger = ledgerFor(st.id, today)
    Patterns.duesBuilding(ledger, today)?.let { b ->
        val text = if (b.nextDue == null) "${st.name}: ${b.unpaid} fees unpaid, ${com.goelinfosys.tuitionmanager.core.Money.rupees(ledger.duePaise)} in all"
        else "${st.name}: one fee unpaid and the next is due ${Dates.showShort(b.nextDue)}"
        out += Insight(st.id, InsightKind.DUES_BUILDING, text)
    }
    val avg = Patterns.averageDaysLate(
        chargesFor(st.id, today),
        activePayments.filter { it.studentId == st.id }.map { PaymentIn(it.id, LocalDate.parse(it.paidOn), it.amountPaise, it.enrolmentId, it.forPeriod?.let(LocalDate::parse)) },
        today,
    )
    if (Patterns.isLatePayer(avg)) out += Insight(st.id, InsightKind.LATE_PAYER, "${st.name} usually pays about ${Math.round(avg!!)} days late")
    val ids = enrolments.filter { it.studentId == st.id }.map { it.id }.toSet()
    Patterns.isOftenAbsent(sessions.filter { it.enrolmentId in ids }.map { LocalDate.parse(it.onDate) to it.status }, today)?.let { (a, n) ->
        out += Insight(st.id, InsightKind.OFTEN_ABSENT, "${st.name} missed $a of $n classes in the last 30 days")
    }
    out
}

/** FR-70: figures for one month. */
fun Snapshot.monthStats(month: YearMonth): MonthStats = Summary.of(
    month,
    activePayments.map { LocalDate.parse(it.paidOn) to it.amountPaise },
    sessions.map { SessionIn(LocalDate.parse(it.onDate), it.status, Duration.between(LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)).toMinutes()) },
    students.map { LocalDate.parse(it.joinedOn) },
)

/** Fees due and unpaid at the end of [month] (or today, for the running month). */
fun Snapshot.pendingAt(month: YearMonth, today: LocalDate): Long {
    val at = minOf(month.atEndOfMonth(), today)
    // Students who left still count while they owe money.
    return students.sumOf { ledgerFor(it.id, at).duePaise }
}

/** Collected per student in [month], largest first. */
fun Snapshot.collectedBy(month: YearMonth): List<Pair<String, Long>> =
    activePayments.filter { YearMonth.from(LocalDate.parse(it.paidOn)) == month }
        .groupBy { it.studentId }
        .map { (id, ps) -> nameOf(id) to ps.sumOf { it.amountPaise } }
        .sortedByDescending { it.second }
