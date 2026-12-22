package com.goelinfosys.tuitionmanager.domain.fee

import java.time.LocalDate

/**
 * What a tutorial takes for one course: a share of each fee (BR-26) or one amount once (BR-27).
 * [shareHundredths] is in hundredths of a percent, so 2000 is 20%.
 */
data class CommissionTerms(
    val enrolmentId: String,
    val tutorialId: String,
    val startOn: LocalDate,
    val shareHundredths: Int? = null,
    val oncePaise: Long? = null,
    /** The same for a course and the ones a fee change or restart made from it. */
    val onceKey: String = enrolmentId,
)

/** Commission that came up on [on], when the student paid. */
data class CommissionLine(
    val tutorialId: String,
    val enrolmentId: String,
    val label: String,
    val on: LocalDate,
    val amountPaise: Long,
)

object CommissionEngine {

    /**
     * Commission for one student's courses, worked out from the fees they have paid. An unpaid fee adds nothing.
     * BR-26: share of the fee paid, rounded to a whole rupee over the fee, so part payments add up exactly.
     * BR-27: a one-time commission comes up with the first fee paid, once, whatever happens to the course later.
     */
    fun lines(terms: List<CommissionTerms>, charges: List<ChargeStatus>): List<CommissionLine> {
        val paid = charges.filter { it.paidBy.isNotEmpty() }.groupBy { it.charge.enrolmentId }
        val shares = terms.filter { it.oncePaise == null && it.shareHundredths != null }.flatMap { t ->
            paid[t.enrolmentId].orEmpty().flatMap { c ->
                var soFar = 0L
                c.paidBy.map { part ->
                    val before = share(soFar, t.shareHundredths ?: 0)
                    soFar += part.amountPaise
                    CommissionLine(t.tutorialId, t.enrolmentId, c.charge.label, part.paidOn, share(soFar, t.shareHundredths ?: 0) - before)
                }
            }
        }
        val once = terms.filter { it.oncePaise != null }.groupBy { it.onceKey }.values.mapNotNull { same ->
            val first = same.flatMap { paid[it.enrolmentId].orEmpty() }.flatMap { it.paidBy }.minOfOrNull { it.paidOn } ?: return@mapNotNull null
            // The course as it is now decides the tutorial and the amount.
            val now = same.maxBy { it.startOn }
            CommissionLine(now.tutorialId, now.enrolmentId, "One time", first, now.oncePaise ?: 0)
        }
        return (shares + once).filter { it.amountPaise > 0 }.sortedBy { it.on }
    }

    private fun share(paise: Long, hundredths: Int): Long = Math.round(paise * hundredths / 1_000_000.0) * 100
}
