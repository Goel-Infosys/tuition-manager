package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.fee.Billing
import com.goelinfosys.tuitionmanager.domain.fee.ClassMark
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
}
