package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.fee.Ledger
import com.goelinfosys.tuitionmanager.domain.fee.Account
import com.goelinfosys.tuitionmanager.domain.fee.Billing
import com.goelinfosys.tuitionmanager.domain.fee.ClassMark
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.fee.DateChanges
import com.goelinfosys.tuitionmanager.domain.fee.DueShift
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.FeePlan
import com.goelinfosys.tuitionmanager.domain.fee.FeeType
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FeeEngineTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun plan(type: FeeType, amount: Long, billing: Billing = Billing.PREPAID, dueDay: Int? = null, parts: Int = 1, chargeAbsent: Boolean = false) =
        FeePlan("e1", "Python", type, amount, d("2027-01-12"), null, dueDay, parts, chargeAbsent, billing)

    @Test fun `TC-01 monthly prepaid falls due on joining day each month`() {
        val c = FeeEngine.charges(plan(FeeType.MONTHLY, 150000), emptyList(), d("2027-03-20"))
        assertEquals(listOf(d("2027-01-12"), d("2027-02-12"), d("2027-03-12")), c.map { it.dueOn })
    }

    @Test fun `monthly postpaid is due one month after the period starts`() {
        val c = FeeEngine.charges(plan(FeeType.MONTHLY, 150000, Billing.POSTPAID), emptyList(), d("2027-02-20"))
        assertEquals(listOf(d("2027-02-12"), d("2027-03-12")), c.map { it.dueOn })
        val l = FeeEngine.ledger(c, emptyList(), d("2027-02-20"))
        assertEquals(150000, l.duePaise)
    }

    @Test fun `monthly due day 31 uses last day of short months`() {
        val c = FeeEngine.charges(plan(FeeType.MONTHLY, 100000, dueDay = 31), emptyList(), d("2027-03-01"))
        assertEquals(listOf(d("2027-01-31"), d("2027-02-28")), c.map { it.dueOn })
    }

    @Test fun `TC-02 per class charges held only by default`() {
        val classes = (1..12).map { ClassMark("e1", d("2027-01-12").plusDays(it.toLong()), "held") } +
            listOf(ClassMark("e1", d("2027-01-30"), "absent"), ClassMark("e1", d("2027-01-31"), "absent"),
                ClassMark("e1", d("2027-01-29"), "cancelled"))
        val c = FeeEngine.charges(plan(FeeType.PER_CLASS, 30000), classes, d("2027-02-01"))
        assertEquals(360000, c.sumOf { it.amountPaise })
        val withAbsent = FeeEngine.charges(plan(FeeType.PER_CLASS, 30000, chargeAbsent = true), classes, d("2027-02-01"))
        assertEquals(420000, withAbsent.sumOf { it.amountPaise })
    }

    @Test fun `per class postpaid is billed next month`() {
        val classes = listOf(ClassMark("e1", d("2027-01-20"), "held"))
        val c = FeeEngine.charges(plan(FeeType.PER_CLASS, 30000, Billing.POSTPAID, dueDay = 5), classes, d("2027-01-31"))
        assertEquals(d("2027-02-05"), c.single().dueOn)
        assertEquals(0, FeeEngine.ledger(c, emptyList(), d("2027-01-31")).duePaise)
    }

    @Test fun `TC-03 full course in three parts, last part takes rounding`() {
        val c = FeeEngine.charges(plan(FeeType.FULL_COURSE, 1000000, parts = 3), emptyList(), d("2027-01-12"))
        assertEquals(listOf(333333L, 333333L, 333334L), c.map { it.amountPaise })
        assertEquals(listOf(d("2027-01-12"), d("2027-02-12"), d("2027-03-12")), c.map { it.dueOn })
    }

    @Test fun `TC-04 payment clears oldest due first`() {
        val c = FeeEngine.charges(plan(FeeType.MONTHLY, 100000), emptyList(), d("2027-02-20"))
        val l = FeeEngine.ledger(c, listOf(PaymentIn("p1", d("2027-02-20"), 150000)), d("2027-02-20"))
        assertEquals(100000, l.charges[0].paidPaise)
        assertEquals(50000, l.charges[1].paidPaise)
        assertEquals(50000, l.duePaise)
        assertEquals(d("2027-02-12"), l.oldestDueOn)
    }

    @Test fun `advance and top up for per class prepaid`() {
        val p = plan(FeeType.PER_CLASS, 30000)
        val c = FeeEngine.charges(p, listOf(ClassMark("e1", d("2027-01-13"), "held")), d("2027-01-14"))
        val rich = FeeEngine.ledger(c, listOf(PaymentIn("p1", d("2027-01-12"), 300000)), d("2027-01-14"))
        assertEquals(270000, rich.advancePaise)
        assertFalse(FeeEngine.needsTopUp(p, rich))
        val low = FeeEngine.ledger(c, listOf(PaymentIn("p1", d("2027-01-12"), 60000)), d("2027-01-14"))
        assertTrue(FeeEngine.needsTopUp(p, low))
    }

    @Test fun `TC-17 fees counted from skips periods settled before the app`() {
        val p = plan(FeeType.MONTHLY, 500000, Billing.POSTPAID, dueDay = 7).copy(startOn = d("2025-09-01"), feesFrom = d("2026-12-01"))
        val c = FeeEngine.charges(p, emptyList(), d("2026-12-19"))
        assertEquals(listOf(d("2027-01-07")), c.map { it.dueOn })
        assertEquals(0, FeeEngine.ledger(c, emptyList(), d("2026-12-19")).duePaise)
        val noFrom = FeeEngine.charges(p.copy(feesFrom = null), emptyList(), d("2026-12-19"))
        assertEquals(15, FeeEngine.ledger(noFrom, emptyList(), d("2026-12-19")).duePaise / 500000)
    }

    @Test fun `TC-36 restarting a stopped course does not charge the break`() {
        val stopped = d("2027-03-20")
        assertEquals(d("2027-07-01"), FeeEngine.restartOn(stopped, d("2027-01-12"), d("2027-07-01")))
        assertEquals(d("2027-07-10"), FeeEngine.restartOn(stopped, d("2027-07-10"), d("2027-07-01")))
        assertEquals(d("2027-07-01"), FeeEngine.restartOn(null, d("2027-07-10"), d("2027-07-01")))
        // Old course Jan to Mar 20, new one from Jul 1: April, May and June are never charged.
        val old = plan(FeeType.MONTHLY, 150000).copy(endOn = stopped)
        val fresh = plan(FeeType.MONTHLY, 150000).copy(enrolmentId = "e2", startOn = d("2027-07-01"))
        val months = (FeeEngine.charges(old, emptyList(), d("2027-08-15")) + FeeEngine.charges(fresh, emptyList(), d("2027-08-15")))
            .map { it.periodOn.monthValue }
        assertEquals(listOf(1, 2, 3, 7, 8), months)
    }

    @Test fun `TC-40 fee raised from a date keeps earlier months at the old fee`() {
        val old = plan(FeeType.MONTHLY, 100000, dueDay = 12)
        val raised = old.copy(amountPaise = 120000)
        assertTrue(FeeEngine.feeTermsChanged(old, raised))
        assertFalse(FeeEngine.feeTermsChanged(old, old.copy(label = "Renamed")))
        assertFalse(FeeEngine.feeTermsChanged(plan(FeeType.FULL_COURSE, 100000), plan(FeeType.FULL_COURSE, 120000)))
        // Split on 20 April: old course Jan to 19 Apr, new one from 20 Apr with the same due day.
        val before = old.copy(endOn = d("2027-04-19"))
        val after = raised.copy(enrolmentId = "e2", startOn = d("2027-04-20"))
        val all = FeeEngine.charges(before, emptyList(), d("2027-06-01")) + FeeEngine.charges(after, emptyList(), d("2027-06-01"))
        assertEquals(listOf(1 to 100000L, 2 to 100000L, 3 to 100000L, 4 to 100000L, 5 to 120000L),
            all.map { it.periodOn.monthValue to it.amountPaise })
        // Paid January to April in full: nothing due for them after the raise.
        val paid = listOf(PaymentIn("p", d("2027-04-12"), 400000))
        assertEquals(120000, FeeEngine.ledger(all, paid, d("2027-05-12")).duePaise)
    }

    @Test fun `TC-45 monthly fee falls on the start date and trial classes are free`() {
        val c = FeeEngine.charges(plan(FeeType.MONTHLY, 150000), emptyList(), d("2027-03-20"))
        assertEquals(listOf(12, 12, 12), c.map { it.dueOn.dayOfMonth })
        val trial = listOf(ClassMark("e1", d("2027-01-08"), "held"), ClassMark("e1", d("2027-01-12"), "held"))
        assertEquals(listOf(d("2027-01-12")), FeeEngine.charges(plan(FeeType.PER_CLASS, 50000), trial, d("2027-01-31")).map { it.periodOn })
    }

    @Test fun `TC-46 full course stopped early drops the later parts`() {
        val stopped = plan(FeeType.FULL_COURSE, 300000, parts = 3).copy(endOn = d("2027-02-20"))
        assertEquals(listOf(d("2027-01-12"), d("2027-02-12")), FeeEngine.charges(stopped, emptyList(), d("2027-06-01")).map { it.dueOn })
        assertEquals(3, FeeEngine.charges(plan(FeeType.FULL_COURSE, 300000, parts = 3), emptyList(), d("2027-01-12")).size)
    }

    @Test fun `TC-47 a payment marked for a month pays that month, and each fee shows which payment paid it`() {
        // Joined 12 Jan; pays late. Jan was settled outside the app, so the 22 Feb payment is for Feb.
        val c = FeeEngine.charges(plan(FeeType.MONTHLY, 500000), emptyList(), d("2027-03-25"))
        val pays = listOf(
            PaymentIn("p1", d("2027-02-22"), 500000, "e1", d("2027-02-12")),
            PaymentIn("p2", d("2027-03-24"), 500000),
        )
        val l = FeeEngine.ledger(c, pays, d("2027-03-25"))
        val byMonth = l.charges.associate { it.charge.periodOn to it }
        assertEquals(listOf("p1"), byMonth.getValue(d("2027-02-12")).paidBy.map { it.paymentId })
        // The unmarked payment goes to the oldest unpaid month, which is now Jan, not Feb.
        assertEquals(listOf("p2"), byMonth.getValue(d("2027-01-12")).paidBy.map { it.paymentId })
        assertEquals(500000, byMonth.getValue(d("2027-03-12")).outstandingPaise)
        assertEquals(listOf(d("2027-02-12")), l.covers.getValue("p1").map { it.periodOn })
        // Marked for Mar but paying two months: the rest goes to the next month of the same course.
        val ahead = FeeEngine.charges(plan(FeeType.MONTHLY, 500000), emptyList(), d("2027-04-20"))
        val l2 = FeeEngine.ledger(ahead, listOf(PaymentIn("p3", d("2027-03-24"), 1000000, "e1", d("2027-03-12"))), d("2027-03-25"))
        assertEquals(listOf(d("2027-03-12"), d("2027-04-12")), l2.covers.getValue("p3").map { it.periodOn })
        assertEquals(1000000, l2.duePaise)
    }

    // Ankur's student, 27-12-2026: Rs. 2,500 a month from 3 Jul, paid after each month.
    private val lateFees = FeeEngine.charges(plan(FeeType.MONTHLY, 250000, Billing.POSTPAID).copy(startOn = d("2026-07-03")), emptyList(), d("2027-01-27"))
    private fun latePays(vararg marks: String?) = listOf("2026-08-06", "2026-09-06", "2026-10-05", "2026-11-03", "2026-12-07")
        .mapIndexed { i, on -> PaymentIn("p$i", d(on), 250000, marks.getOrNull(i)?.let { "e1" }, marks.getOrNull(i)?.let(::d)) }
    private fun Ledger.paidMonths() = charges.filter { it.paidPaise > 0 }.associate { it.charge.periodOn.toString() to it.paidBy.single().paymentId }

    @Test fun `TC-91 payments marked for later months are put in date order`() {
        val today = d("2026-12-27")
        val a = Account(lateFees, emptyList(), latePays("2026-12-03", "2027-01-03"), emptyList())
        val wrong = FeeEngine.ledger(a, today)
        assertEquals(mapOf("2026-07-03" to "p2", "2026-08-03" to "p3", "2026-09-03" to "p4", "2026-12-03" to "p0", "2027-01-03" to "p1"), wrong.paidMonths())
        assertEquals(500000, wrong.duePaise)
        val right = FeeEngine.inDateOrder(a, today)!!
        assertEquals(mapOf("2026-07-03" to "p0", "2026-08-03" to "p1", "2026-09-03" to "p2", "2026-10-03" to "p3", "2026-11-03" to "p4"), right.paidMonths())
        assertEquals(0, right.duePaise)
        // Nothing to put in order: no marks, or the marked months are the oldest ones, or two courses.
        assertEquals(null, FeeEngine.inDateOrder(a.copy(payments = latePays()), today))
        assertEquals(null, FeeEngine.inDateOrder(a.copy(payments = latePays("2026-07-03", "2026-08-03")), today))
        val other = FeeEngine.charges(plan(FeeType.MONTHLY, 100000).copy(enrolmentId = "e2", label = "Java"), emptyList(), today.plusMonths(1))
        assertEquals(null, FeeEngine.inDateOrder(a.copy(charges = lateFees + other), today))
    }

    @Test fun `TC-92 a second payment marked for a paid month pays the oldest due, not a later month`() {
        val l = FeeEngine.ledger(lateFees, latePays("2026-12-03", "2026-12-03"), d("2026-12-27"))
        assertEquals(mapOf("2026-07-03" to "p1", "2026-08-03" to "p2", "2026-09-03" to "p3", "2026-10-03" to "p4", "2026-12-03" to "p0"), l.paidMonths())
        // Two months paid at once from Aug, and Sep marked for another payment: Sep keeps its own, the rest goes to Oct.
        val two = listOf(PaymentIn("a", d("2026-09-06"), 500000, "e1", d("2026-08-03")), PaymentIn("b", d("2026-10-05"), 250000, "e1", d("2026-09-03")))
        assertEquals(mapOf("2026-08-03" to "a", "2026-09-03" to "b", "2026-10-03" to "a"), FeeEngine.ledger(lateFees, two, d("2026-12-27")).paidMonths())
    }

    // BR-24: started 16-12, the parent pays on the 1st of every month.
    private fun shifted(billing: Billing = Billing.PREPAID, vararg s: DueShift = arrayOf(DueShift(d("2027-01-01")))) =
        plan(FeeType.MONTHLY, 310000, billing).copy(startOn = d("2026-12-16"), shifts = s.toList())
    private fun rows(p: FeePlan, upTo: String) = FeeEngine.charges(p, emptyList(), d(upTo)).map { Triple(it.label, it.dueOn.toString(), it.amountPaise) }

    @Test fun shiftedPostpaidPaysTheDaysFirstThenEachMonthAfterIt() {
        assertEquals(
            listOf(Triple("Python, from 16 Dec 2026 to 31 Dec 2026", "2027-01-01", 160000L), Triple("Python, from 1 Jan 2027 to 31 Jan 2027", "2027-02-01", 310000L), Triple("Python, from 1 Feb 2027 to 28 Feb 2027", "2027-03-01", 310000L)),
            rows(shifted(Billing.POSTPAID), "2027-02-10"),
        )
    }

    @Test fun shiftedPrepaidPaysTheDaysAndTheFirstMonthTogether() {
        assertEquals(
            listOf(Triple("Python, from 16 Dec 2026 to 31 Dec 2026", "2027-01-01", 160000L), Triple("Python, from 1 Jan 2027 to 31 Jan 2027", "2027-01-01", 310000L), Triple("Python, from 1 Feb 2027 to 28 Feb 2027", "2027-02-01", 310000L)),
            rows(shifted(), "2027-02-10"),
        )
        assertEquals(0, FeeEngine.ledger(FeeEngine.charges(shifted(), emptyList(), d("2027-01-20")), emptyList(), d("2026-12-31")).duePaise)
    }

    @Test fun shiftOfARunningCourseKeepsEarlierMonthsAndTheAgreedAmount() {
        val p = shifted(s = arrayOf(DueShift(d("2027-03-10"), 250000)))
        assertEquals(
            listOf("2026-12-16" to 310000L, "2027-01-16" to 310000L, "2027-03-10" to 250000L, "2027-03-10" to 310000L, "2027-04-10" to 310000L),
            FeeEngine.charges(p, emptyList(), d("2027-04-10")).map { it.dueOn.toString() to it.amountPaise },
        )
        assertEquals("16 Feb to 9 Mar 2027", FeeEngine.daysText(FeeEngine.partMonth(p, d("2027-03-10"))!!))
        // On a day a full month ends, nothing is left over; and a second shift counts from the first.
        assertEquals(null, FeeEngine.partMonth(shifted(s = emptyArray()), d("2027-02-16")))
        val twice = shifted(s = arrayOf(DueShift(d("2027-01-01")), DueShift(d("2027-02-15"))))
        assertEquals(listOf("2026-12-16", "2027-01-01", "2027-02-01", "2027-02-15", "2027-03-15"),
            FeeEngine.charges(twice, emptyList(), d("2027-03-20")).map { it.periodOn.toString() })
        assertEquals(155000, FeeEngine.partMonth(twice, d("2027-02-15"))!!.amountPaise)
        // Shift to the 31st: short months use their last day.
        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"),
            FeeEngine.charges(shifted(s = arrayOf(DueShift(d("2027-01-31")))), emptyList(), d("2027-04-01")).map { it.periodOn.toString() }.takeLast(3))
    }

    @Test fun moneyAlreadyPaidCarriesOverAShift() {
        // The full December fee was paid on the 16th, then the parent moved to the 1st: the rest counts for January.
        val c = FeeEngine.charges(shifted(), emptyList(), d("2027-01-05"))
        val l = FeeEngine.ledger(c, listOf(PaymentIn("p", d("2026-12-16"), 310000, "e1", d("2026-12-16"))), d("2027-01-05"))
        assertEquals(160000, l.duePaise)
        // A payment marked for the month from 16-01 stays with January when the shift makes that month start on 01-01.
        val m = FeeEngine.ledger(FeeEngine.charges(shifted(), emptyList(), d("2027-02-05")),
            listOf(PaymentIn("p", d("2027-01-16"), 310000, "e1", d("2027-01-16"))), d("2027-01-20"))
        assertEquals(listOf("Python, from 1 Jan 2027 to 31 Jan 2027"), m.covers.getValue("p").map { it.label })
    }

    @Test fun feeChangeAroundAShiftNeverChargesDaysTwice() {
        val old = shifted()
        fun both(from: String): List<Triple<String, String, Long>> {
            val (stay, go, day) = FeeEngine.splitChanges(old, DateChanges(old.shifts), d(from))
            val a = old.copy(endOn = d(from).minusDays(1), shifts = stay.shifts)
            val b = old.copy(startOn = d(from), dueDay = day, amountPaise = 400000, shifts = go.shifts)
            return rows(a, "2027-02-10") + rows(b, "2027-02-10")
        }
        val part = Triple("Python, from 16 Dec 2026 to 31 Dec 2026", "2027-01-01", 160000L)
        val full = listOf(Triple("Python, from 1 Jan 2027 to 31 Jan 2027", "2027-01-01", 400000L), Triple("Python, from 1 Feb 2027 to 28 Feb 2027", "2027-02-01", 400000L))
        assertEquals(listOf(part) + full, both("2026-12-25"))
        assertEquals(listOf(part) + full, both("2027-01-01"))
        assertEquals(listOf(part, Triple("Python, from 1 Jan 2027 to 31 Jan 2027", "2027-01-01", 310000L), full[1]), both("2027-01-20"))
        // The shift is later than the month the change falls in: it moves to the new fee.
        val late = old.copy(shifts = listOf(DueShift(d("2027-03-01"))))
        val (stay, go, day) = FeeEngine.splitChanges(late, DateChanges(late.shifts), d("2027-01-16"))
        assertEquals(Triple(0, 1, 16), Triple(stay.shifts.size, go.shifts.size, day))
    }

    // BR-25: started 16-12, off for final exams.
    private fun onBreak(vararg b: CourseBreak, shifts: List<DueShift> = emptyList(), billing: Billing = Billing.PREPAID) =
        shifted(billing, *shifts.toTypedArray()).copy(breaks = b.toList())
    private fun dues(p: FeePlan, upTo: String) = FeeEngine.charges(p, emptyList(), d(upTo)).map { it.dueOn.toString() to it.amountPaise }

    @Test fun skippedMonthRestartsOnTheSameDate() {
        val p = onBreak(CourseBreak(d("2027-02-16"), d("2027-03-16")))
        assertEquals(listOf("2026-12-16", "2027-01-16", "2027-03-16", "2027-04-16"), dues(p, "2027-04-20").map { it.first })
        assertEquals(null, FeeEngine.partBeforeBreak(p.copy(breaks = emptyList()), d("2027-02-16")))
    }

    @Test fun breakInsideAMonthChargesItsDaysAndRestartsOnAnotherDate() {
        // 16-01 to 31-01 is 16 of 31 days; classes start again on 10-03, so the fee is on the 10th from then.
        val p = onBreak(CourseBreak(d("2027-02-01"), d("2027-03-10")))
        assertEquals(listOf("2026-12-16" to 310000L, "2027-01-16" to 160000L, "2027-03-10" to 310000L, "2027-04-10" to 310000L), dues(p, "2027-04-12"))
        assertEquals(10, FeeEngine.payDay(p, d("2027-04-01")))
        // Postpaid: the same months, each due one month later.
        assertEquals(listOf("2027-01-16", "2027-02-16", "2027-04-10"),
            dues(onBreak(CourseBreak(d("2027-02-01"), d("2027-03-10")), billing = Billing.POSTPAID), "2027-04-01").map { it.first })
        // An agreed amount for the days, or nothing at all.
        assertEquals(100000, dues(onBreak(CourseBreak(d("2027-02-01"), d("2027-03-10"), 100000)), "2027-02-01").last().second)
        assertEquals(1, dues(onBreak(CourseBreak(d("2027-02-01"), d("2027-03-10"), 0)), "2027-02-01").size)
    }

    @Test fun openBreakChargesNothingUntilTheRestartDateIsSet() {
        assertEquals(listOf("2026-12-16", "2027-01-16"), dues(onBreak(CourseBreak(d("2027-02-16"))), "2028-01-01").map { it.first })
        // Never came back: stopped in June, what was unpaid before the break stays due and nothing is added.
        val left = onBreak(CourseBreak(d("2027-02-16"))).copy(endOn = d("2027-06-05"))
        assertEquals(620000, FeeEngine.ledger(FeeEngine.charges(left, emptyList(), d("2027-12-01")), emptyList(), d("2027-12-01")).duePaise)
    }

    @Test fun breakAndShiftWorkTogether() {
        // Pays on the 1st since January, off for March, back on 10-04 and still wants to pay on the 1st.
        val p = onBreak(CourseBreak(d("2027-03-01"), d("2027-04-10")), shifts = listOf(DueShift(d("2027-01-01")), DueShift(d("2027-05-01"))))
        assertEquals(listOf("2027-01-01" to 160000L, "2027-01-01" to 310000L, "2027-02-01" to 310000L, "2027-05-01" to 217000L, "2027-05-01" to 310000L), dues(p, "2027-05-02"))
        assertEquals(d("2027-05-01"), FeeEngine.nextOnDay(d("2027-04-10"), 1))
        // A shift inside a break does nothing.
        val inside = onBreak(CourseBreak(d("2027-02-16"), d("2027-04-16")), shifts = listOf(DueShift(d("2027-03-01"))))
        assertEquals(listOf("2026-12-16", "2027-01-16", "2027-04-16"), dues(inside, "2027-04-20").map { it.first })
    }

    @Test fun feeChangeAroundABreakNeverChargesTheBreak() {
        val old = onBreak(CourseBreak(d("2027-02-01"), d("2027-03-10")))
        fun both(from: String): List<Pair<String, Long>> {
            val (stay, go, day) = FeeEngine.splitChanges(old, DateChanges(old.shifts, old.breaks), d(from))
            return dues(old.copy(endOn = d(from).minusDays(1), shifts = stay.shifts, breaks = stay.breaks), "2027-04-12") +
                dues(old.copy(startOn = d(from), dueDay = day, amountPaise = 400000, shifts = go.shifts, breaks = go.breaks), "2027-04-12")
        }
        val before = listOf("2026-12-16" to 310000L, "2027-01-16" to 160000L)
        // Before the break in the same month, during it, and on the restart date: always the same fees.
        listOf("2027-01-20", "2027-02-15", "2027-03-10").forEach {
            assertEquals(it, before + listOf("2027-03-10" to 400000L, "2027-04-10" to 400000L), both(it))
        }
        assertEquals(before + listOf("2027-03-10" to 310000L, "2027-04-10" to 400000L), both("2027-03-20"))
    }

    // BR-28: a fee is named by the days it covers.
    private fun details(p: FeePlan, upTo: String) = FeeEngine.charges(p, emptyList(), d(upTo)).map { it.detail }

    @Test fun monthlyFeeShowsItsFirstAndLastDay() {
        val p = plan(FeeType.MONTHLY, 250000).copy(startOn = d("2026-11-15"))
        val c = FeeEngine.charges(p, emptyList(), d("2026-12-20"))
        assertEquals(listOf("Python", "Python"), c.map { it.course })
        assertEquals(listOf("From 15 Nov 2026 to 14 Dec 2026", "From 15 Dec 2026 to 14 Jan 2027"), c.map { it.detail })
        // Started on the 31st: February ends the period early, no day is missed or shown twice.
        assertEquals(listOf("From 31 Jan 2027 to 27 Feb 2027", "From 28 Feb 2027 to 30 Mar 2027", "From 31 Mar 2027 to 29 Apr 2027"),
            details(p.copy(startOn = d("2027-01-31")), "2027-04-01"))
    }

    @Test fun monthCutShortByABreakShowsItsRealLastDay() {
        val p = plan(FeeType.MONTHLY, 250000).copy(startOn = d("2026-11-15"), breaks = listOf(CourseBreak(d("2026-12-25"), d("2027-02-10"))))
        assertEquals(listOf("From 15 Nov 2026 to 14 Dec 2026", "From 15 Dec 2026 to 24 Dec 2026", "From 10 Feb 2027 to 9 Mar 2027"), details(p, "2027-02-15"))
    }

    @Test fun partFeeIsPaidBeforeTheFullFeeDueTheSameDay() {
        val l = FeeEngine.ledger(FeeEngine.charges(shifted(), emptyList(), d("2027-01-05")), emptyList(), d("2027-01-05"))
        assertEquals(listOf("From 16 Dec 2026 to 31 Dec 2026", "From 1 Jan 2027 to 31 Jan 2027"), l.charges.map { it.charge.detail })
    }

    @Test fun `BR-31 without a fixed fee nothing is due and each payment is its own fee`() {
        val open = plan(FeeType.NOT_FIXED, 0)
        assertTrue(FeeEngine.charges(open, listOf(ClassMark("e1", d("2027-01-20"), "held")), d("2027-06-01")).isEmpty())
        // Two on the same day, with different amounts, and one not marked for any course.
        val paid = listOf(PaymentIn("b", d("2027-02-10"), 70000, "e1", d("2027-02-10")), PaymentIn("a", d("2027-02-10"), 200000, "e1", d("2027-02-10")),
            PaymentIn("c", d("2027-03-15"), 150000))
        val l = FeeEngine.ledger(FeeEngine.account(listOf(open), emptyList(), paid), d("2027-06-01"))
        assertEquals(0, l.duePaise)
        assertEquals(0, l.advancePaise)
        assertEquals(420000, l.totalPaidPaise)
        assertEquals(listOf(200000L, 70000L, 150000L), l.charges.map { it.charge.amountPaise })
        assertTrue(l.charges.all { it.outstandingPaise == 0L && it.paidBy.size == 1 })
        assertEquals("Received 15 Mar 2027", l.covers.getValue("c").single().detail)
    }

    @Test fun `BR-31 money for a course without a fixed fee never pays another course`() {
        val fixed = plan(FeeType.MONTHLY, 100000)
        val open = plan(FeeType.NOT_FIXED, 0).copy(enrolmentId = "e2", label = "Java")
        val charges = FeeEngine.charges(fixed, emptyList(), d("2027-01-20"))
        val paid = listOf(PaymentIn("t", d("2027-01-15"), 300000, "e2", d("2027-01-15")), PaymentIn("p", d("2027-01-16"), 40000))
        val l = FeeEngine.ledger(FeeEngine.account(listOf(fixed, open), charges, paid), d("2027-01-20"))
        assertEquals(60000, l.duePaise)
        assertEquals(0, l.advancePaise)
        assertEquals("Java", l.covers.getValue("t").single().course)
        assertEquals("Python", l.covers.getValue("p").single().course)
    }

    @Test fun `BR-31 fee terms change between fixed and not fixed, not within not fixed`() {
        val open = plan(FeeType.NOT_FIXED, 0)
        assertFalse(FeeEngine.feeTermsChanged(open, open.copy(billing = Billing.POSTPAID)))
        assertTrue(FeeEngine.feeTermsChanged(open, plan(FeeType.MONTHLY, 100000)))
        assertTrue(FeeEngine.feeTermsChanged(plan(FeeType.MONTHLY, 100000), open))
    }

    @Test fun `BR-32 only the first month has its own fee`() {
        val p = plan(FeeType.MONTHLY, 250000).copy(firstPaise = 125000)
        assertEquals(listOf(125000L, 250000L, 250000L), FeeEngine.charges(p, emptyList(), d("2027-03-20")).map { it.amountPaise })
        // Nothing for the first month: listed with no amount, so it can be changed again.
        assertEquals(listOf(0L, 250000L), FeeEngine.charges(p.copy(firstPaise = 0), emptyList(), d("2027-02-20")).map { it.amountPaise })
        // Counting fees from the second month: the full fee.
        assertEquals(listOf(250000L), FeeEngine.charges(p.copy(feesFrom = d("2027-02-01")), emptyList(), d("2027-02-20")).map { it.amountPaise })
        assertEquals(125000, FeeEngine.usualFirstMonth(250000))
        assertEquals(75100, FeeEngine.usualFirstMonth(150100))
    }

    @Test fun `BR-32 days before a shifted payment date go by the first month's fee`() {
        val p = plan(FeeType.MONTHLY, 310000).copy(firstPaise = 155000, shifts = listOf(DueShift(d("2027-02-01"))))
        // 12 to 31 Jan is 20 of 31 days.
        assertEquals(listOf(100000L, 310000L), FeeEngine.charges(p, emptyList(), d("2027-02-10")).map { it.amountPaise })
        val agreed = p.copy(shifts = listOf(DueShift(d("2027-02-01"), 90000)))
        assertEquals(90000, FeeEngine.charges(agreed, emptyList(), d("2027-02-10")).first().amountPaise)
    }

    @Test fun `BR-33 one month can have its own amount`() {
        val p = plan(FeeType.MONTHLY, 250000).copy(firstPaise = 125000, monthPaise = mapOf(d("2027-02-12") to 100000L, d("2027-03-12") to 0L))
        assertEquals(listOf(125000L, 100000L, 0L, 250000L), FeeEngine.charges(p, emptyList(), d("2027-04-20")).map { it.amountPaise })
        // The start date is corrected by two days: the amounts stay with their months.
        assertEquals(listOf(125000L, 100000L, 0L), FeeEngine.charges(p.copy(startOn = d("2027-01-10")), emptyList(), d("2027-03-20")).map { it.amountPaise })
        assertTrue(FeeEngine.isFirstMonth(p, d("2027-01-12")))
        assertFalse(FeeEngine.isFirstMonth(p, d("2027-02-12")))
        val l = FeeEngine.ledger(FeeEngine.charges(p, emptyList(), d("2027-03-20")), listOf(PaymentIn("a", d("2027-02-12"), 225000)), d("2027-03-20"))
        assertEquals(0, l.duePaise)
    }

    @Test fun `BR-38 a tutorial that collects keeps the difference on settled months only`() {
        val p = plan(FeeType.MONTHLY, 250000).copy(firstPaise = 125000, monthPaise = mapOf(d("2027-02-12") to 100000L))
        val today = d("2027-03-20")
        fun kept(paid: Long) = FeeEngine.keptByTutorial(p, FeeEngine.ledger(FeeEngine.charges(p, emptyList(), today), listOf(PaymentIn("a", today, paid)), today).charges, today)
        assertEquals(0, kept(100000))
        assertEquals(125000, kept(125000))
        assertEquals(275000, kept(225000))
        assertEquals(275000, kept(475000))
    }
}
