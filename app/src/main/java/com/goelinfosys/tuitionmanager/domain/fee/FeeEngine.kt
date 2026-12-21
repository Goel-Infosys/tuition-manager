package com.goelinfosys.tuitionmanager.domain.fee

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class FeeType { MONTHLY, FULL_COURSE, PER_CLASS }

/** BR-08: prepaid = due at the start of the period; postpaid = due after the period. */
enum class Billing { PREPAID, POSTPAID }

/** What the engine needs to know about one enrolment. Pure data, no Android. */
data class FeePlan(
    val enrolmentId: String,
    val label: String,
    val type: FeeType,
    val amountPaise: Long,
    val startOn: LocalDate,
    val endOn: LocalDate?,
    val dueDay: Int?,
    val instalments: Int,
    val chargeAbsent: Boolean,
    val billing: Billing = Billing.PREPAID,
    /** BR-13: periods before this date were settled before the app was used and are not charged. */
    val feesFrom: LocalDate? = null,
)

/** A class that can be charged under a per class plan. */
data class ClassMark(val enrolmentId: String, val on: LocalDate, val status: String)

data class Charge(
    val enrolmentId: String,
    val label: String,
    val dueOn: LocalDate,
    val amountPaise: Long,
    /** Start of the month, class date or part date the charge is for. */
    val periodOn: LocalDate = dueOn,
)

/**
 * A payment. [forEnrolmentId] and [forPeriod] are set when the teacher said which fee it pays (BR-20);
 * otherwise it goes to the oldest unpaid fee.
 */
data class PaymentIn(
    val id: String,
    val paidOn: LocalDate,
    val amountPaise: Long,
    val forEnrolmentId: String? = null,
    val forPeriod: LocalDate? = null,
)

/** Part of a payment that went to one fee. */
data class PaidPart(val paymentId: String, val paidOn: LocalDate, val amountPaise: Long)

data class ChargeStatus(
    val charge: Charge,
    val paidPaise: Long,
    /** Which payments paid this fee, oldest first. */
    val paidBy: List<PaidPart> = emptyList(),
) {
    val outstandingPaise: Long get() = charge.amountPaise - paidPaise
}

data class Ledger(
    val charges: List<ChargeStatus>,
    val totalChargedPaise: Long,
    val totalPaidPaise: Long,
    /** Due today or earlier and not yet paid. */
    val duePaise: Long,
    /** Money paid beyond everything charged so far. */
    val advancePaise: Long,
    val oldestDueOn: LocalDate?,
    /** For each payment id, the fees it paid (in order). */
    val covers: Map<String, List<Charge>> = emptyMap(),
) {
    fun daysLate(today: LocalDate): Long =
        oldestDueOn?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) } ?: 0
}

object FeeEngine {

    /**
     * Charges for one plan up to and including [upTo].
     * BR-06: monthly fee falls due on the start date each month (or on dueDay, for courses that have one).
     * BR-07: per class fee = rate x classes held (and absent, if chargeAbsent). Cancelled are free.
     * Full course: amount split in equal parts, one per month from the start date; the last part takes the rounding.
     * BR-08: postpaid moves each due date one period later. Per class postpaid is billed on the due day
     * (or the 1st) of the month after the class.
     */
    fun charges(plan: FeePlan, classes: List<ClassMark>, upTo: LocalDate): List<Charge> {
        val end = plan.endOn?.let { minOf(it, upTo) } ?: upTo
        val all = when (plan.type) {
            FeeType.MONTHLY -> monthly(plan, end)
            // BR-19: a full course stopped early does not charge the parts that start after the stop date.
            FeeType.FULL_COURSE -> fullCourse(plan).filter { c -> plan.endOn == null || !c.periodOn.isAfter(plan.endOn) }
            FeeType.PER_CLASS -> classes
                // Classes before the start date (trial classes) are never charged.
                .filter { it.enrolmentId == plan.enrolmentId && !it.on.isAfter(end) && !it.on.isBefore(plan.startOn) }
                .filter { it.status == "held" || (plan.chargeAbsent && it.status == "absent") }
                .sortedBy { it.on }
                .map {
                    val due = if (plan.billing == Billing.POSTPAID) {
                        val next = it.on.withDayOfMonth(1).plusMonths(1)
                        next.withDayOfMonth(minOf(plan.dueDay ?: 1, next.lengthOfMonth()))
                    } else it.on
                    Charge(plan.enrolmentId, "${plan.label} class ${it.on}", due, plan.amountPaise, it.on)
                }
        }
        return plan.feesFrom?.let { from -> all.filter { !it.periodOn.isBefore(from) } } ?: all
    }

    private fun monthly(plan: FeePlan, end: LocalDate): List<Charge> {
        val day = (plan.dueDay ?: plan.startOn.dayOfMonth).coerceIn(1, 31)
        val out = mutableListOf<Charge>()
        var month = plan.startOn.withDayOfMonth(1)
        // First due is in the start month if the due day has not passed, else the next month.
        var due = month.withDayOfMonth(minOf(day, month.lengthOfMonth()))
        if (due.isBefore(plan.startOn)) {
            month = month.plusMonths(1)
            due = month.withDayOfMonth(minOf(day, month.lengthOfMonth()))
        }
        while (!due.isAfter(end)) {
            val name = due.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)
            val payOn = if (plan.billing == Billing.POSTPAID) due.plusMonths(1) else due
            out += Charge(plan.enrolmentId, "${plan.label} $name ${due.year}", payOn, plan.amountPaise, due)
            month = month.plusMonths(1)
            due = month.withDayOfMonth(minOf(day, month.lengthOfMonth()))
        }
        return out
    }

    private fun fullCourse(plan: FeePlan): List<Charge> {
        val parts = plan.instalments.coerceAtLeast(1)
        val each = plan.amountPaise / parts
        return (0 until parts).map { i ->
            val amount = if (i == parts - 1) plan.amountPaise - each * (parts - 1) else each
            val label = if (parts == 1) "${plan.label} course fee" else "${plan.label} part ${i + 1} of $parts"
            val offset = if (plan.billing == Billing.POSTPAID) i + 1L else i.toLong()
            Charge(plan.enrolmentId, label, plan.startOn.plusMonths(offset), amount, plan.startOn.plusMonths(i.toLong()))
        }
    }

    /**
     * BR-03: payments are applied to the oldest unpaid fee first, across all of a student's enrolments.
     * BR-20: a payment the teacher marked for a fee goes to that fee first, then to the next fees of the
     * same course; anything left over joins the oldest-first pool. Marked payments are placed before the
     * rest, so an unmarked payment never takes a fee that a marked one was meant for.
     * Charges dated after [today] are listed but never counted as due.
     */
    fun ledger(charges: List<Charge>, payments: List<PaymentIn>, today: LocalDate): Ledger {
        val sorted = charges.sortedWith(compareBy({ it.dueOn }, { it.label }))
        val left = LongArray(sorted.size) { sorted[it].amountPaise }
        val parts = Array(sorted.size) { mutableListOf<PaidPart>() }
        val byDate = payments.sortedWith(compareBy({ it.paidOn }, { it.id }))
        val leftover = mutableListOf<Pair<PaymentIn, Long>>()
        fun put(i: Int, p: PaymentIn, amount: Long): Long {
            val take = minOf(amount, left[i])
            if (take > 0) { left[i] -= take; parts[i] += PaidPart(p.id, p.paidOn, take) }
            return amount - take
        }
        for (p in byDate) {
            var rest = p.amountPaise
            if (p.forEnrolmentId != null && p.forPeriod != null) {
                for (i in sorted.indices) {
                    val c = sorted[i]
                    if (rest == 0L) break
                    if (c.enrolmentId == p.forEnrolmentId && !c.periodOn.isBefore(p.forPeriod)) rest = put(i, p, rest)
                }
            }
            if (rest > 0) leftover += p to rest
        }
        for ((p, amount) in leftover) {
            var rest = amount
            for (i in sorted.indices) { if (rest == 0L) break; rest = put(i, p, rest) }
        }
        val statuses = sorted.mapIndexed { i, c -> ChargeStatus(c, c.amountPaise - left[i], parts[i].sortedBy { it.paidOn }) }
        val covers = mutableMapOf<String, MutableList<Charge>>()
        statuses.forEach { st -> st.paidBy.forEach { covers.getOrPut(it.paymentId) { mutableListOf() } += st.charge } }
        val dueNow = statuses.filter { !it.charge.dueOn.isAfter(today) && it.outstandingPaise > 0 }
        return Ledger(
            charges = statuses,
            totalChargedPaise = sorted.sumOf { it.amountPaise },
            totalPaidPaise = payments.sumOf { it.amountPaise },
            duePaise = dueNow.sumOf { it.outstandingPaise },
            // D6: advance = paid beyond everything due up to today (later fees listed ahead don't hide it).
            advancePaise = (payments.sumOf { it.amountPaise } - sorted.filter { !it.dueOn.isAfter(today) }.sumOf { it.amountPaise })
                .coerceAtLeast(0),
            oldestDueOn = dueNow.minOfOrNull { it.charge.dueOn },
            covers = covers,
        )
    }

    /**
     * BR-17: a stopped course that is started again becomes a new enrolment, so the break is never charged.
     * It starts on the date the teacher picked if that is after the stop date, otherwise today.
     */
    fun restartOn(stoppedOn: LocalDate?, picked: LocalDate, today: LocalDate): LocalDate =
        if (stoppedOn != null && picked.isAfter(stoppedOn)) picked else today

    /**
     * BR-18: a change to how a monthly or per class course is charged (fee, type, prepaid/postpaid, due day,
     * charge for absence) applies from a date forward. Full course changes apply to the whole course.
     */
    fun feeTermsChanged(old: FeePlan, new: FeePlan): Boolean =
        old.type != FeeType.FULL_COURSE && (
            old.amountPaise != new.amountPaise || old.type != new.type || old.billing != new.billing ||
                old.dueDay != new.dueDay || old.chargeAbsent != new.chargeAbsent
            )

    /** BR-09: per class prepaid needs a top-up when the advance covers fewer than [classes] classes. */
    fun needsTopUp(plan: FeePlan, ledger: Ledger, classes: Int = 2): Boolean =
        plan.type == FeeType.PER_CLASS && plan.billing == Billing.PREPAID &&
            ledger.duePaise == 0L && ledger.advancePaise < plan.amountPaise * classes
}
