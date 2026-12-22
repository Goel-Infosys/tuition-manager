package com.goelinfosys.tuitionmanager.data.repo

import com.goelinfosys.tuitionmanager.data.db.CommissionPaymentEntity
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.db.TutorialEntity
import com.goelinfosys.tuitionmanager.domain.fee.CommissionEngine
import com.goelinfosys.tuitionmanager.domain.fee.CommissionLine
import com.goelinfosys.tuitionmanager.domain.fee.CommissionTerms
import java.time.LocalDate
import java.time.YearMonth

/** FR-77: where the teacher stands with one tutorial. */
data class TutorialAccount(
    val tutorial: TutorialEntity,
    /** Commission per student name, with "kept" amounts of deleted students, largest first. */
    val byStudent: List<Pair<String, Long>>,
    val payments: List<CommissionPaymentEntity>,
) {
    val earnedPaise: Long get() = byStudent.sumOf { it.second }
    val paidPaise: Long get() = payments.sumOf { it.amountPaise }
    /** Still to pay; below zero when more was paid than has come up so far. */
    val balancePaise: Long get() = earnedPaise - paidPaise
}

fun EnrolmentEntity.commissionTerms(): CommissionTerms? {
    val tutorial = tutorialId ?: return null
    if (commissionShare == null && commissionOncePaise == null) return null
    return CommissionTerms(id, tutorial, LocalDate.parse(startOn), commissionShare, commissionOncePaise, commissionKey ?: id)
}

/** BR-26, BR-27: every commission that has come up for a student up to [today]. */
fun Snapshot.commissionFor(studentId: String, today: LocalDate): List<CommissionLine> {
    val terms = enrolments.filter { it.studentId == studentId }.mapNotNull { it.commissionTerms() }
    return if (terms.isEmpty()) emptyList() else CommissionEngine.lines(terms, ledgerFor(studentId, today).charges)
}

/** Tutorials in use, the ones with most to pay first. */
fun Snapshot.tutorialAccounts(today: LocalDate): List<TutorialAccount> {
    if (tutorials.isEmpty()) return emptyList()
    val lines = students.flatMap { st -> commissionFor(st.id, today).map { st.name to it } }
    val linked = enrolments.mapNotNull { it.tutorialId }.toSet()
    return tutorials.map { t ->
        val own = commissionPayments.filter { it.tutorialId == t.id }
        val earned = lines.filter { it.second.tutorialId == t.id }.map { it.first to it.second.amountPaise } +
            own.filter { it.kind == "kept" }.map { it.note to it.amountPaise }
        TutorialAccount(
            t, earned.groupBy({ it.first }, { it.second }).map { it.key to it.value.sum() }.sortedByDescending { it.second },
            own.filter { it.kind == "paid" }.sortedByDescending { it.onDate },
        )
    }.filter { it.tutorial.id in linked || it.byStudent.isNotEmpty() || it.payments.isNotEmpty() }
        .sortedByDescending { it.balancePaise }
}

/** Commission on the fees collected in [month] (FR-70). */
fun Snapshot.commissionIn(month: YearMonth, today: LocalDate): Long =
    students.flatMap { commissionFor(it.id, today) }.filter { YearMonth.from(it.on) == month }.sumOf { it.amountPaise } +
        commissionPayments.filter { it.kind == "kept" && YearMonth.from(LocalDate.parse(it.onDate)) == month }.sumOf { it.amountPaise }

/** The commission of a course in words, e.g. "Bright Tutorials · 20% of each fee"; null for a direct student. */
fun Snapshot.commissionText(e: EnrolmentEntity): String? {
    val name = tutorials.firstOrNull { it.id == e.tutorialId }?.name ?: return null
    return when {
        e.commissionOncePaise != null -> "$name \u00B7 ${com.goelinfosys.tuitionmanager.core.Money.rupees(e.commissionOncePaise)} one time"
        e.commissionShare != null -> "$name \u00B7 ${percentText(e.commissionShare)}% of each fee"
        else -> name
    }
}

/** 2000 -> "20", 1250 -> "12.5". */
fun percentText(hundredths: Int): String = java.math.BigDecimal(hundredths).movePointLeft(2).stripTrailingZeros().toPlainString()
