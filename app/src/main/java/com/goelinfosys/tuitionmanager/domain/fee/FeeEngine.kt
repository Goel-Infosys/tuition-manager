package com.goelinfosys.tuitionmanager.domain.fee

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** NOT_FIXED (BR-31): no fee is asked for; whatever is received is the fee. For courses that came through a tutorial. */
enum class FeeType { MONTHLY, FULL_COURSE, PER_CLASS, NOT_FIXED }

/** BR-08: prepaid = due at the start of the period; postpaid = due after the period. */
enum class Billing { PREPAID, POSTPAID }

/**
 * BR-24: from [on], a monthly fee is paid on that day of the month. The days between the last full month and
 * [on] become one part-month fee, due on [on]: [partPaise], or worked out by days when null.
 */
data class DueShift(val on: LocalDate, val partPaise: Long? = null)

/**
 * BR-25: no classes and no monthly fee from [from] until the day before [backOn] (null = restart date not
 * known yet). A month already running at [from] is charged for its days before the break: [partPaise], or
 * worked out by days when null. The full fee starts again on [backOn].
 */
data class CourseBreak(val from: LocalDate, val backOn: LocalDate? = null, val partPaise: Long? = null) {
    fun covers(day: LocalDate): Boolean = !day.isBefore(from) && (backOn == null || day.isBefore(backOn))
}

/** Everything that moves the payment dates of one course. */
data class DateChanges(val shifts: List<DueShift> = emptyList(), val breaks: List<CourseBreak> = emptyList())

/** BR-24, BR-25: the days left over before a shift or a break, first and last day included. */
data class PartMonth(val from: LocalDate, val to: LocalDate, val amountPaise: Long) {
    val days: Long get() = ChronoUnit.DAYS.between(from, to) + 1
}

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
    /** BR-24: payment date shifts of a monthly fee. */
    val shifts: List<DueShift> = emptyList(),
    /** BR-25: breaks, e.g. for final exams. */
    val breaks: List<CourseBreak> = emptyList(),
    /** BR-32: the fee for the first month when a tutorial keeps part of it; null = the same as every month. */
    val firstPaise: Long? = null,
    /** BR-33: months with their own amount, by a day in the month they are for. */
    val monthPaise: Map<LocalDate, Long> = emptyMap(),
)

/** BR-31: a student's fees and payments once the money for courses without a fixed fee is set apart. */
data class Account(
    /** Fees of courses with a fixed fee. */
    val charges: List<Charge>,
    /** One paid fee for each payment received for a course without a fixed fee. */
    val received: List<Charge>,
    /** Payments for [charges] and advance. */
    val payments: List<PaymentIn>,
    /** Payments that make up [received]. */
    val receivedPayments: List<PaymentIn>,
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
    /** BR-28: the two lines a fee is shown in: the course, then what the fee is for. */
    val course: String = label,
    val detail: String = "",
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
     * BR-24: a shifted payment date gives one part-month fee, then the full fee on the new day each month.
     * BR-25: a break charges nothing until the course starts again.
     * BR-07: per class fee = rate x classes held (and absent, if chargeAbsent). Cancelled are free.
     * Full course: amount split in equal parts, one per month from the start date; the last part takes the rounding.
     * BR-08: postpaid moves each due date one period later. Per class postpaid is billed on the due day
     * (or the 1st) of the month after the class.
     */
    fun charges(plan: FeePlan, classes: List<ClassMark>, upTo: LocalDate): List<Charge> {
        val end = plan.endOn?.let { minOf(it, upTo) } ?: upTo
        val all = when (plan.type) {
            FeeType.NOT_FIXED -> emptyList()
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
                    fee(plan, "Class on ${dateText(it.on)}", due, plan.amountPaise, it.on)
                }
        }
        return plan.feesFrom?.let { from -> all.filter { !it.periodOn.isBefore(from) } } ?: all
    }

    /**
     * BR-31: a course without a fixed fee never has anything due. Each payment for it becomes a fee of the same
     * amount, received that day. A payment belongs to such a course when it is marked for it, or when it is not
     * marked and the student has no course with a fixed fee.
     */
    fun account(plans: List<FeePlan>, charges: List<Charge>, payments: List<PaymentIn>): Account {
        val open = plans.filter { it.type == FeeType.NOT_FIXED }.sortedBy { it.startOn }
        if (open.isEmpty()) return Account(charges, emptyList(), payments, emptyList())
        val known = plans.map { it.enrolmentId }.toSet()
        val onlyOpen = open.size == plans.size
        val received = mutableListOf<Charge>()
        val mine = mutableListOf<PaymentIn>()
        val rest = mutableListOf<PaymentIn>()
        // Same order as the ledger, so two payments on one day each meet their own fee.
        for (p in payments.sortedWith(compareBy({ it.paidOn }, { it.id }))) {
            val plan = open.firstOrNull { it.enrolmentId == p.forEnrolmentId }
                ?: if (onlyOpen && p.forEnrolmentId !in known) open.lastOrNull { !it.startOn.isAfter(p.paidOn) } ?: open.first() else null
            if (plan == null) { rest += p; continue }
            received += fee(plan, "Received ${dateText(p.paidOn)}", p.paidOn, p.amountPaise, p.paidOn)
            mine += p.copy(forEnrolmentId = plan.enrolmentId, forPeriod = p.paidOn)
        }
        return Account(charges, received, rest, mine)
    }

    /** The ledger of a whole account: nothing received for a course without a fixed fee is due or advance. */
    fun ledger(a: Account, today: LocalDate): Ledger = ledger(a.charges + a.received, a.payments + a.receivedPayments, today)

    /** BR-28: a fee is named by its course and what it is for, never by a month name. */
    private fun fee(plan: FeePlan, detail: String, dueOn: LocalDate, amountPaise: Long, periodOn: LocalDate) = Charge(
        plan.enrolmentId, "${plan.label}, ${detail.replaceFirstChar { it.lowercase() }}", dueOn, amountPaise, periodOn, plan.label, detail)

    /** One fee period of a monthly plan, [from] to [to] (both included), paid on [payOn]. [part] is set for left-over days (BR-24, BR-25). */
    private data class Period(val from: LocalDate, val to: LocalDate, val payOn: LocalDate, val part: PartMonth? = null)

    private fun onDay(month: LocalDate, day: Int): LocalDate = month.withDayOfMonth(minOf(day, month.lengthOfMonth()))

    private fun nextDue(due: LocalDate, day: Int): LocalDate = onDay(due.withDayOfMonth(1).plusMonths(1), day)

    /** Fee periods that start on or before [end], and the day of the month in force after the last change. */
    private fun periods(plan: FeePlan, end: LocalDate): Pair<List<Period>, Int> {
        var day = (plan.dueDay ?: plan.startOn.dayOfMonth).coerceIn(1, 31)
        val out = mutableListOf<Period>()
        fun payOn(from: LocalDate) = if (plan.billing == Billing.POSTPAID) from.plusMonths(1) else from
        // First due is in the start month if the due day has not passed, else the next month.
        var due = onDay(plan.startOn.withDayOfMonth(1), day)
        if (due.isBefore(plan.startOn)) due = nextDue(due, day)
        fun full(from: LocalDate) = Period(from, nextDue(from, day).minusDays(1), payOn(from))
        // Full months that fit before a date stay as they are.
        fun fullMonthsBefore(date: LocalDate) {
            while (!nextDue(due, day).isAfter(date)) { out += full(due); due = nextDue(due, day) }
        }
        fun part(from: LocalDate, until: LocalDate, agreed: Long?): PartMonth {
            val whole = ChronoUnit.DAYS.between(from, if (from == due) nextDue(due, day) else from.plusMonths(1))
            val days = minOf(ChronoUnit.DAYS.between(from, until), whole)
            // BR-32: left-over days that are the first fee go by the first month's amount.
            val month = plan.firstPaise?.takeIf { out.isEmpty() } ?: plan.amountPaise
            return PartMonth(from, until.minusDays(1), agreed ?: (Math.round(month * days / (whole * 100.0)) * 100))
        }
        val breaks = plan.breaks.filter { it.backOn == null || it.backOn.isAfter(plan.startOn) }.sortedBy { it.from }
        val shifts = usedShifts(plan.shifts, breaks).filter { it.on.isAfter(plan.startOn) }.sortedBy { it.on }.toMutableList()

        fun shift(s: DueShift) {
            fullMonthsBefore(s.on)
            // With an old picked due day the first fee can be later than the shift: count from the start date.
            if (due != s.on) {
                val from = if (due.isBefore(s.on)) due else plan.startOn
                out += Period(from, s.on.minusDays(1), s.on, part(from, s.on, s.partPaise))
            }
            due = s.on
            day = s.on.dayOfMonth
        }
        for (b in breaks) {
            while (shifts.isNotEmpty() && !shifts.first().on.isAfter(b.from)) shift(shifts.removeAt(0))
            fullMonthsBefore(b.from)
            if (due.isBefore(b.from)) out += Period(due, b.from.minusDays(1), payOn(due), part(due, b.from, b.partPaise))
            // Restart date not known yet: nothing more is charged until it is set.
            if (b.backOn == null) return out.filter { !it.from.isAfter(end) } to day
            due = b.backOn
            day = b.backOn.dayOfMonth
        }
        shifts.forEach(::shift)
        while (!due.isAfter(end)) { out += full(due); due = nextDue(due, day) }
        return out.filter { !it.from.isAfter(end) } to day
    }

    /** BR-25: a shift that falls inside a break has no effect; the restart date sets the day. */
    fun usedShifts(shifts: List<DueShift>, breaks: List<CourseBreak>): List<DueShift> =
        shifts.filter { s -> breaks.none { it.from.isBefore(s.on) && (it.covers(s.on) || it.backOn == s.on) } }

    private fun monthly(plan: FeePlan, end: LocalDate): List<Charge> = periods(plan, end).first
        // BR-33: an amount set for one month comes first, also when a corrected date moved the months a little.
        // BR-32: then the first month's own amount.
        .mapIndexed { i, p ->
            val own = plan.monthPaise.filterKeys { !it.isBefore(p.from) && !it.isAfter(p.to) }.maxByOrNull { it.key }?.value
            // Left-over days the teacher set to nothing are not a fee.
            val amount = own ?: p.part?.amountPaise?.takeIf { it > 0 } ?: if (p.part != null) null else plan.firstPaise?.takeIf { i == 0 } ?: plan.amountPaise
            p to amount
        }
        .mapNotNull { (p, amount) -> amount?.let { p to it } }
        .map { (p, amount) ->
            val days = if (p.from == p.to) "For ${dateText(p.from)}" else "From ${dateText(p.from)} to ${dateText(p.to)}"
            fee(plan, days, p.payOn, amount, p.from)
        }

    private fun monthName(d: LocalDate) = d.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)

    /** e.g. "15 Nov 2026". */
    private fun dateText(d: LocalDate) = "${d.dayOfMonth} ${monthName(d)} ${d.year}"

    /** e.g. "16 to 31 Dec 2026" or "20 Dec to 4 Jan 2027". */
    fun daysText(p: PartMonth): String = when {
        p.from == p.to -> "${p.to.dayOfMonth} ${monthName(p.to)} ${p.to.year}"
        p.from.month == p.to.month -> "${p.from.dayOfMonth} to ${p.to.dayOfMonth} ${monthName(p.to)} ${p.to.year}"
        else -> "${p.from.dayOfMonth} ${monthName(p.from)} to ${p.to.dayOfMonth} ${monthName(p.to)} ${p.to.year}"
    }

    /** BR-24: the days a shift to [on] leaves over, with their fee; null when a full month ends just before it. */
    fun partMonth(plan: FeePlan, on: LocalDate): PartMonth? = leftOver(
        plan.copy(shifts = plan.shifts.filter { it.on.isBefore(on) } + DueShift(on), breaks = plan.breaks.filter { it.from.isBefore(on) }), on,
    )

    /** BR-25: the days of the running month before a break from [from], with their fee; null when there are none. */
    fun partBeforeBreak(plan: FeePlan, from: LocalDate): PartMonth? = leftOver(
        plan.copy(shifts = plan.shifts.filter { !it.on.isAfter(from) }, breaks = plan.breaks.filter { it.from.isBefore(from) } + CourseBreak(from)), from,
    )?.takeIf { plan.shifts.none { it.on == from } } // a shift on that very day already closed the month

    private fun leftOver(plan: FeePlan, before: LocalDate): PartMonth? =
        periods(plan, before).first.lastOrNull { it.part?.to == before.minusDays(1) }?.part

    /** The day of the month the fee is paid on after every change up to [on] (BR-06, BR-24, BR-25). */
    fun payDay(plan: FeePlan, on: LocalDate): Int = periods(
        plan.copy(shifts = plan.shifts.filter { !it.on.isAfter(on) }, breaks = plan.breaks.filter { it.backOn != null && !it.backOn.isAfter(on) }),
        plan.startOn,
    ).second

    /** The first payment date after [date] on day [day] of the month. */
    fun nextOnDay(date: LocalDate, day: Int): LocalDate =
        onDay(date.withDayOfMonth(1), day).let { if (it.isAfter(date)) it else nextDue(it, day) }

    /**
     * BR-18 with BR-24 and BR-25: a fee change from [from] splits the course in two. The first set of changes
     * stays with the old fee, the second goes to the new one, and the number is the day the new one is paid on.
     * Left-over days that began before [from] stay with the old fee, so they keep the amount agreed. A break
     * running on [from] is in both, so neither charges it.
     */
    fun splitChanges(old: FeePlan, all: DateChanges, from: LocalDate): Triple<DateChanges, DateChanges, Int> {
        val plan = old.copy(shifts = all.shifts.sortedBy { it.on }, breaks = all.breaks.sortedBy { it.from })
        val (stay, go) = plan.shifts.partition { s ->
            !s.on.isAfter(from) || partMonth(plan, s.on)?.from?.isBefore(from) == true
        }
        val stayBreaks = plan.breaks.filter { it.from.isBefore(from) || partBeforeBreak(plan, it.from)?.from?.isBefore(from) == true }
        val goBreaks = plan.breaks.filter { it.backOn == null || it.backOn.isAfter(from) }
        val day = payDay(plan.copy(shifts = stay, breaks = plan.breaks.filter { !it.from.isAfter(from) }), maxOf(from, stay.lastOrNull()?.on ?: from))
        return Triple(DateChanges(stay, stayBreaks), DateChanges(go, goBreaks), day)
    }

    /** BR-32: is the fee for [periodOn] the first whole month of the course? */
    fun isFirstMonth(plan: FeePlan, periodOn: LocalDate): Boolean =
        plan.type == FeeType.MONTHLY && periods(plan, periodOn).first.firstOrNull()?.let { it.from == periodOn && it.part == null } == true

    /**
     * BR-38: what a tutorial that collects the fee kept for itself: for each settled month, the usual fee less
     * what the teacher got (BR-32, BR-33). [fees] are the student's fees from the ledger.
     */
    fun keptByTutorial(plan: FeePlan, fees: List<ChargeStatus>, today: LocalDate): Long {
        val settled = fees.filter { it.charge.enrolmentId == plan.enrolmentId && it.outstandingPaise == 0L && (it.paidPaise > 0 || !it.charge.dueOn.isAfter(today)) }
        if (plan.type != FeeType.MONTHLY || settled.isEmpty()) return 0
        val usual = charges(plan.copy(firstPaise = null, monthPaise = emptyMap()), emptyList(), settled.maxOf { it.charge.periodOn })
            .associate { it.periodOn to it.amountPaise }
        return settled.sumOf { ((usual[it.charge.periodOn] ?: 0L) - it.charge.amountPaise).coerceAtLeast(0) }
    }

    /** BR-32: the usual deal: the tutorial keeps half of the first month. Whole rupees. */
    fun usualFirstMonth(amountPaise: Long): Long = Math.round(amountPaise / 200.0) * 100

    private fun fullCourse(plan: FeePlan): List<Charge> {
        val parts = plan.instalments.coerceAtLeast(1)
        val each = plan.amountPaise / parts
        return (0 until parts).map { i ->
            val amount = if (i == parts - 1) plan.amountPaise - each * (parts - 1) else each
            val detail = if (parts == 1) "Course fee" else "Part ${i + 1} of $parts"
            val offset = if (plan.billing == Billing.POSTPAID) i + 1L else i.toLong()
            fee(plan, detail, plan.startOn.plusMonths(offset), amount, plan.startOn.plusMonths(i.toLong()))
        }
    }

    /**
     * BR-03: payments are applied to the oldest unpaid fee first, across all of a student's enrolments.
     * BR-20: a payment the teacher marked for a fee goes to that fee first, then to the next fees of the
     * same course; anything left over joins the oldest-first pool. Marked payments are placed before the
     * rest, so an unmarked payment never takes a fee that a marked one was meant for.
     * When other payments already paid the marked fee in full, the payment is placed like an unmarked one:
     * it never moves on to a later month by itself while an older one is due.
     * Charges dated after [today] are listed but never counted as due.
     */
    fun ledger(charges: List<Charge>, payments: List<PaymentIn>, today: LocalDate): Ledger {
        val sorted = charges.sortedWith(compareBy({ it.dueOn }, { it.course }, { it.periodOn }))
        val left = LongArray(sorted.size) { sorted[it].amountPaise }
        val parts = Array(sorted.size) { mutableListOf<PaidPart>() }
        val byDate = payments.sortedWith(compareBy({ it.paidOn }, { it.id }))
        val leftover = mutableListOf<Pair<PaymentIn, Long>>()
        fun put(i: Int, p: PaymentIn, amount: Long): Long {
            val take = minOf(amount, left[i])
            if (take > 0) { left[i] -= take; parts[i] += PaidPart(p.id, p.paidOn, take) }
            return amount - take
        }
        // The fees each marked payment may pay: the marked one first, then the later ones of that course.
        val own = byDate.associate { p -> p.id to marked(p, sorted) }
        val rest = byDate.associate { it.id to it.amountPaise }.toMutableMap()
        // Every marked fee is paid first, so money left over from one payment never takes the fee marked for another.
        for (p in byDate) own.getValue(p.id).firstOrNull()?.let { rest[p.id] = put(it, p, p.amountPaise) }
        for (p in byDate) {
            val fees = own.getValue(p.id)
            // A marked fee set to nothing (BR-33) passes the money on to the next fees.
            if (fees.isNotEmpty() && (rest.getValue(p.id) < p.amountPaise || sorted[fees.first()].amountPaise == 0L)) {
                for (i in fees.drop(1)) rest[p.id] = put(i, p, rest.getValue(p.id))
            }
            if (rest.getValue(p.id) > 0) leftover += p to rest.getValue(p.id)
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

    /** BR-20: where in [sorted] the fee [p] is marked for is, followed by the later fees of the same course. */
    private fun marked(p: PaymentIn, sorted: List<Charge>): List<Int> {
        if (p.forEnrolmentId == null || p.forPeriod == null) return emptyList()
        val own = sorted.filter { it.enrolmentId == p.forEnrolmentId }.map { it.periodOn }
        // BR-24: when a shift moved the periods, the payment stays with the one its date now falls in.
        val start = if (p.forPeriod in own || own.none { it.isAfter(p.forPeriod) }) p.forPeriod
        else own.filter { it.isBefore(p.forPeriod) }.maxOrNull() ?: p.forPeriod
        return sorted.indices.filter { sorted[it].enrolmentId == p.forEnrolmentId && !sorted[it].periodOn.isBefore(start) }
    }

    /**
     * BR-36: the ledger as it would be with every payment on the oldest fee first, when a marked payment sits on
     * a later fee while an older one is due. Null when there is nothing to put in order, and for a student with
     * more than one course, where the money of one course could end up on the other.
     */
    fun inDateOrder(a: Account, today: LocalDate): Ledger? {
        if (a.receivedPayments.isNotEmpty() || a.charges.distinctBy { it.course }.size != 1) return null
        val marked = a.payments.filter { it.forPeriod != null }.map { it.id }.toSet()
        val now = ledger(a, today)
        val oldest = now.oldestDueOn ?: return null
        if (now.charges.none { st -> st.charge.dueOn.isAfter(oldest) && st.paidBy.any { it.paymentId in marked } }) return null
        return ledger(a.charges, a.payments.map { it.copy(forEnrolmentId = null, forPeriod = null) }, today)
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
        old.type != FeeType.FULL_COURSE && !(old.type == FeeType.NOT_FIXED && new.type == FeeType.NOT_FIXED) && (
            old.amountPaise != new.amountPaise || old.type != new.type || old.billing != new.billing ||
                old.dueDay != new.dueDay || old.chargeAbsent != new.chargeAbsent
            )

    /** BR-09: per class prepaid needs a top-up when the advance covers fewer than [classes] classes. */
    fun needsTopUp(plan: FeePlan, ledger: Ledger, classes: Int = 2): Boolean =
        plan.type == FeeType.PER_CLASS && plan.billing == Billing.PREPAID &&
            ledger.duePaise == 0L && ledger.advancePaise < plan.amountPaise * classes
}
