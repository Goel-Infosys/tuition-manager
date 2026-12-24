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

    @Test fun `overlapping slots of one course give one class, not two`() {
        val a = slot("old", "riya", 1, "17:00", "18:00")
        val b = slot("new", "riya", 1, "17:00", "18:00")
        assertEquals(1, ScheduleEngine.classesOn(mon, listOf(a, b), emptyList()).size)
    }

    @Test fun `edited course keeps past days, new course starts on its start date`() {
        val start = mon.minusDays(40)
        assertEquals(start, ScheduleEngine.newSlotsFrom(true, start, mon))
        assertEquals(mon, ScheduleEngine.newSlotsFrom(false, start, mon))
        assertEquals(mon.plusDays(5), ScheduleEngine.newSlotsFrom(false, mon.plusDays(5), mon))
    }

    @Test fun `repair moves new slots after the old ones closed`() {
        val start = LocalDate.parse("2026-11-01")
        val old = ScheduleEngine.SlotDates("a", "riya", start, LocalDate.parse("2026-12-09"), "2026-11-01T10:00:00Z")
        val mid = ScheduleEngine.SlotDates("b", "riya", start, LocalDate.parse("2026-12-19"), "2026-12-10T10:00:00Z")
        val now = ScheduleEngine.SlotDates("c", "riya", start, null, "2026-12-20T10:00:00Z")
        val other = ScheduleEngine.SlotDates("d", "aman", start, null, "2026-12-20T10:00:00Z")
        val fix = ScheduleEngine.repairSlotDates(listOf(old, mid, now, other))
        assertEquals(LocalDate.parse("2026-12-10"), fix["b"])
        assertEquals(LocalDate.parse("2026-12-20"), fix["c"])
        assertEquals(setOf("b", "c"), fix.keys)
        // Running it again on repaired data changes nothing.
        val again = listOf(old, mid.copy(validFrom = fix.getValue("b")), now.copy(validFrom = fix.getValue("c")), other)
        assertTrue(ScheduleEngine.repairSlotDates(again).isEmpty())
    }

    @Test fun `unmarked lists past classes nobody marked, from the day the course was added`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"), slot("s2", "aman", 1, "16:00", "17:00"))
        val lastMon = mon.minusWeeks(1)
        val marks = listOf(MarkedSession("m1", "riya", mon, t("17:00"), t("18:00"), "held", false))
        val list = ScheduleEngine.unmarked(lastMon, mon, slots, marks, mapOf("riya" to lastMon, "aman" to mon))
        // riya: last Monday unmarked, this Monday marked. aman: added this Monday, so only this Monday.
        assertEquals(listOf("riya" to lastMon, "aman" to mon), list.map { it.enrolmentId to it.on })
    }

    @Test fun `TC-52 a moved class shows as moved and the new one waits to be marked`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"))
        val tue = mon.plusDays(1)
        val marks = listOf(
            MarkedSession("m1", "riya", mon, t("17:00"), t("18:00"), "rescheduled", false),
            MarkedSession("m2", "riya", tue, t("18:00"), t("19:00"), ScheduleEngine.PLANNED, true),
        )
        assertEquals("rescheduled", ScheduleEngine.classesOn(mon, slots, marks).single().status)
        val moved = ScheduleEngine.classesOn(tue, slots, marks).single()
        assertEquals(null, moved.status)
        // Not marked by the next day: it is listed under "Not marked yet".
        val open = ScheduleEngine.unmarked(mon, tue, slots, marks, emptyMap())
        assertEquals(listOf(tue), open.map { it.on })
    }

    @Test fun `TC-57 fee reminder shows from class start until 30 minutes after it ends`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"), slot("s2", "aman", 1, "18:00", "19:00"), slot("s3", "late", 1, "23:00", "23:59"))
        val classes = ScheduleEngine.classesOn(mon, slots, emptyList())
        fun at(time: String) = ScheduleEngine.feeReminderClasses(t(time), classes).map { it.enrolmentId }
        assertEquals(emptyList<String>(), at("16:59"))
        assertEquals(listOf("riya"), at("17:00"))
        assertEquals(listOf("riya", "aman"), at("18:29"))
        assertEquals(listOf("aman"), at("18:30"))
        assertEquals(listOf("late"), at("23:59"))
    }

    @Test fun `TC-58 fee reminder stays for a held class, not for absent, called off or moved`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"))
        fun shown(status: String) = ScheduleEngine.feeReminderClasses(
            t("17:30"), ScheduleEngine.classesOn(mon, slots, listOf(MarkedSession("m1", "riya", mon, t("17:00"), t("18:00"), status, false))),
        ).size
        assertEquals(1, shown("held"))
        listOf("absent", "cancelled", "rescheduled").forEach { assertEquals(it, 0, shown(it)) }
        val extra = listOf(MarkedSession("m2", "riya", mon, t("17:00"), t("18:00"), ScheduleEngine.PLANNED, true))
        assertEquals(1, ScheduleEngine.feeReminderClasses(t("17:30"), ScheduleEngine.classesOn(mon, emptyList(), extra)).size)
    }

    // BR-25: no classes are planned during a break; they come back on the restart date.
    @Test fun noClassesDuringABreak() {
        val monday = Slot("b", "e", 1, LocalTime.of(17, 0), LocalTime.of(18, 0), LocalDate.parse("2027-01-04"), null)
        fun days(vararg b: com.goelinfosys.tuitionmanager.domain.fee.CourseBreak): List<Int> {
            val slots = ScheduleEngine.outsideBreaks(monday, b.toList())
            return listOf("2027-02-01", "2027-02-08", "2027-03-01", "2027-03-08").map { ScheduleEngine.classesOn(LocalDate.parse(it), slots, emptyList()).size }
        }
        val from = LocalDate.parse("2027-02-08")
        assertEquals(listOf(1, 1, 1, 1), days())
        assertEquals(listOf(1, 0, 0, 1), days(com.goelinfosys.tuitionmanager.domain.fee.CourseBreak(from, LocalDate.parse("2027-03-08"))))
        assertEquals(listOf(1, 0, 0, 0), days(com.goelinfosys.tuitionmanager.domain.fee.CourseBreak(from)))
    }
}
