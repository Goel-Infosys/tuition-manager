package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import com.goelinfosys.tuitionmanager.domain.schedule.Slot
import com.goelinfosys.tuitionmanager.domain.smart.Patterns
import com.goelinfosys.tuitionmanager.domain.smart.SessionIn
import com.goelinfosys.tuitionmanager.domain.smart.Suggest
import com.goelinfosys.tuitionmanager.domain.smart.Summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class SmartTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalTime.parse(s)
    private fun fee(due: String) = Charge("e1", "Fee", d(due), 300000)

    @Test fun mostUsedIgnoresBlanksAndPrefersRecentOnTie() {
        assertEquals("CBSE", Suggest.mostUsed(listOf("ICSE", "CBSE", "", "CBSE", "ICSE ", " CBSE")))
        assertEquals("B", Suggest.mostUsed(listOf("A", "B")))
        assertNull(Suggest.mostUsed(listOf("", " ")))
    }

    @Test fun freeStartsSkipBusyTimesAndStayNearUsualHours() {
        val busy = listOf(Slot("s1", "e1", 1, t("17:00"), t("18:00"), d("2026-01-01"), null))
        val free = Suggest.freeStarts(1, 60, busy, listOf(t("17:00")))
        assertEquals(listOf(t("15:30"), t("16:00"), t("18:00"), t("18:30")), free)
        // Another weekday is not blocked.
        assertTrue(t("17:00") in Suggest.freeStarts(2, 60, busy, listOf(t("17:00"))))
    }

    @Test fun latePayerFromHistory() { // TC-24
        val charges = listOf(fee("2026-09-07"), fee("2026-10-07"), fee("2026-11-07"))
        val pays = listOf(PaymentIn("p1", d("2026-09-20"), 300000), PaymentIn("p2", d("2026-10-25"), 300000), PaymentIn("p3", d("2026-11-17"), 300000))
        val avg = Patterns.averageDaysLate(charges, pays, d("2026-12-01"))
        assertEquals((13 + 18 + 10) / 3.0, avg!!, 0.01)
        assertTrue(Patterns.isLatePayer(avg))
        val onTime = listOf(PaymentIn("p1", d("2026-09-07"), 900000))
        assertFalse(Patterns.isLatePayer(Patterns.averageDaysLate(charges, onTime, d("2026-12-01"))))
    }

    @Test fun oftenAbsent() { // TC-25
        val today = d("2026-12-20")
        val marks = listOf("held", "absent", "held", "absent", "held", "absent").mapIndexed { i, s -> today.minusDays(i * 3L) to s }
        assertNotNull(Patterns.isOftenAbsent(marks, today))
        val fine = listOf("held", "held", "held", "absent", "held").mapIndexed { i, s -> today.minusDays(i * 3L) to s }
        assertNull(Patterns.isOftenAbsent(fine, today))
        // Old absences do not count.
        assertNull(Patterns.isOftenAbsent(List(5) { today.minusDays(40L + it) to "absent" }, today))
    }

    @Test fun duesBuildingUp() { // TC-26
        val charges = listOf(fee("2026-11-07"), fee("2026-12-07"), fee("2027-01-07"))
        val two = FeeEngine.ledger(charges, emptyList(), d("2026-12-20"))
        assertEquals(2, Patterns.duesBuilding(two, d("2026-12-20"))!!.unpaid)
        val one = FeeEngine.ledger(charges, listOf(PaymentIn("p", d("2026-11-07"), 300000)), d("2027-01-05"))
        assertEquals(d("2027-01-07"), Patterns.duesBuilding(one, d("2027-01-05"))!!.nextDue)
        assertNull(Patterns.duesBuilding(one, d("2026-12-20")))
    }

    @Test fun monthSummaryAndChange() { // TC-27
        val dec = YearMonth.of(2026, 12)
        val s = Summary.of(
            dec,
            listOf(d("2026-12-02") to 300000L, d("2026-11-30") to 100000L),
            listOf(SessionIn(d("2026-12-03"), "held", 60), SessionIn(d("2026-12-04"), "held", 90), SessionIn(d("2026-12-05"), "absent", 60),
                SessionIn(d("2026-12-06"), "cancelled", 60)),
            listOf(d("2026-12-10"), d("2026-10-01")),
        )
        assertEquals(300000L, s.collectedPaise)
        assertEquals(2, s.held); assertEquals(1, s.absent); assertEquals(1, s.cancelled)
        assertEquals(150L, s.minutesTaught); assertEquals(1, s.newStudents)
        assertEquals(50, Summary.change(150, 100))
        assertNull(Summary.change(5, 0))
    }
}
