package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.schedule.AutoAttendance
import com.goelinfosys.tuitionmanager.domain.schedule.AutoCandidate
import com.goelinfosys.tuitionmanager.domain.schedule.Fix
import com.goelinfosys.tuitionmanager.domain.schedule.MarkedSession
import com.goelinfosys.tuitionmanager.domain.schedule.Place
import com.goelinfosys.tuitionmanager.domain.schedule.ScheduleEngine
import com.goelinfosys.tuitionmanager.domain.schedule.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ScheduleTest {
    private val mon = LocalDate.parse("2027-01-11") // Monday
    private fun t(s: String) = LocalTime.parse(s)
    private fun slot(id: String, e: String, wd: Int, a: String, b: String) = Slot(id, e, wd, t(a), t(b), mon.minusDays(30), null)

    @Test fun `classes come from slots and marks replace planned ones`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"), slot("s2", "aman", 1, "16:00", "17:00"), slot("s3", "x", 2, "16:00", "17:00"))
        val marks = listOf(MarkedSession("m1", "riya", mon, t("17:00"), t("18:00"), "held", false),
            MarkedSession("m2", "aman", mon, t("19:00"), t("20:00"), "held", true))
        val day = ScheduleEngine.classesOn(mon, slots, marks)
        assertEquals(listOf("aman", "riya", "aman"), day.map { it.enrolmentId })
        assertEquals("held", day[1].status)
        assertTrue(day[2].isExtra)
    }

    @Test fun `TC-07 clash found for overlapping times on same day`() {
        val existing = listOf(slot("s1", "riya", 1, "17:00", "18:00"))
        assertEquals(1, ScheduleEngine.clashes(slot("n", "aman", 1, "17:30", "18:30"), existing).size)
        assertEquals(0, ScheduleEngine.clashes(slot("n", "aman", 1, "18:00", "19:00"), existing).size)
    }

    private val home = Place(26.8467, 80.9462)
    private val atHome = Fix(26.8468, 80.9463, 20f)

    @Test fun `auto marks only the class running now at that place`() {
        // Two siblings at the same home, back to back.
        val slots = listOf(slot("s1", "riya", 1, "16:00", "17:00"), slot("s2", "aman", 1, "17:00", "18:00"))
        val day = ScheduleEngine.classesOn(mon, slots, emptyList()).map { AutoCandidate(it, home) }
        val at1630 = AutoAttendance.toMark(t("16:30"), atHome, day)
        assertEquals(listOf("riya"), at1630.map { it.enrolmentId })
        val at1710 = AutoAttendance.toMark(t("17:10"), atHome, day)
        assertEquals(listOf("aman"), at1710.map { it.enrolmentId })
    }

    @Test fun `visit outside class time marks nothing`() {
        val slots = listOf(slot("s1", "riya", 1, "16:00", "17:00"))
        val day = ScheduleEngine.classesOn(mon, slots, emptyList()).map { AutoCandidate(it, home) }
        assertTrue(AutoAttendance.toMark(t("20:00"), atHome, day).isEmpty())
        assertTrue(AutoAttendance.toMark(t("16:02"), atHome, day).isEmpty())
    }

    @Test fun `far away, poor fix or already marked marks nothing`() {
        val slots = listOf(slot("s1", "riya", 1, "16:00", "17:00"))
        val day = ScheduleEngine.classesOn(mon, slots, emptyList()).map { AutoCandidate(it, home) }
        assertTrue(AutoAttendance.toMark(t("16:30"), Fix(26.86, 80.96, 20f), day).isEmpty())
        assertTrue(AutoAttendance.toMark(t("16:30"), Fix(26.8468, 80.9463, 500f), day).isEmpty())
        val marked = ScheduleEngine.classesOn(mon, slots, listOf(MarkedSession("m", "riya", mon, t("16:00"), t("17:00"), "absent", false)))
            .map { AutoCandidate(it, home) }
        assertTrue(AutoAttendance.toMark(t("16:30"), atHome, marked).isEmpty())
    }
}
