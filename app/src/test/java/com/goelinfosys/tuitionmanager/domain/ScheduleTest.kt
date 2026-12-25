package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.schedule.AutoAttendance
import com.goelinfosys.tuitionmanager.domain.schedule.AutoCandidate
import com.goelinfosys.tuitionmanager.domain.schedule.Fix
import com.goelinfosys.tuitionmanager.domain.schedule.MarkedSession
import com.goelinfosys.tuitionmanager.domain.schedule.MovedClass
import com.goelinfosys.tuitionmanager.domain.schedule.Place
import com.goelinfosys.tuitionmanager.domain.schedule.ScheduleEngine
import com.goelinfosys.tuitionmanager.domain.schedule.Slot
import com.goelinfosys.tuitionmanager.domain.schedule.WeekGrid
import com.goelinfosys.tuitionmanager.domain.schedule.WeeklyClass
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

    private fun moved(id: String, day: LocalDate, start: String, status: String, extra: Boolean, note: String) =
        MarkedSession(id, "riya", day, t(start), t(start).plusHours(1), status, extra, note)

    @Test fun `TC-74 a class moved within the day shows once, at the new time`() {
        val slots = listOf(slot("s1", "riya", 1, "20:00", "21:00"), slot("s2", "aman", 1, "19:00", "20:00"))
        listOf(ScheduleEngine.PLANNED to null, "held" to "held").forEach { (stored, shown) ->
            val marks = ScheduleEngine.linkMoves(listOf(
                moved("m1", mon, "20:00", "rescheduled", false, ScheduleEngine.movedToNote(mon, t("18:05"))),
                moved("m2", mon, "18:05", stored, true, "moved:m1"),
            ))
            val day = ScheduleEngine.classesOn(mon, slots, marks)
            assertEquals(listOf("riya" to t("18:05"), "aman" to t("19:00")), day.map { it.enrolmentId to it.start })
            assertEquals(shown, day.first().status)
            assertEquals(MovedClass(mon, t("20:00")), day.first().movedFrom)
        }
    }

    @Test fun `TC-52 a class moved to another day shows only on the new day`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"))
        val tue = mon.plusDays(1)
        val marks = ScheduleEngine.linkMoves(listOf(
            moved("m1", mon, "17:00", "rescheduled", false, ScheduleEngine.movedToNote(tue, t("18:00"))),
            moved("m2", tue, "18:00", ScheduleEngine.PLANNED, true, "moved:m1"),
        ))
        assertEquals(0, ScheduleEngine.classesOn(mon, slots, marks).size)
        val now = ScheduleEngine.classesOn(tue, slots, marks).single()
        assertEquals(null, now.status)
        assertEquals(MovedClass(mon, t("17:00")), now.movedFrom)
        // Not marked by the next day: it is listed once under "Not marked yet".
        assertEquals(listOf(tue), ScheduleEngine.unmarked(mon, tue, slots, marks, emptyMap()).map { it.on })
    }

    @Test fun `TC-75 a class moved twice shows once and names its first time`() {
        val slots = listOf(slot("s1", "riya", 1, "20:00", "21:00"))
        // The middle class: as kept now, and as v0.3.6 and older left it, with the link written over.
        listOf("moved:m1", ScheduleEngine.movedToNote(mon, t("18:05"))).forEach { middle ->
            val all = listOf(
                moved("m1", mon, "20:00", "rescheduled", false, ScheduleEngine.movedToNote(mon, t("17:00"))),
                moved("m2", mon, "17:00", "rescheduled", true, middle),
                moved("m3", mon, "18:05", ScheduleEngine.PLANNED, true, "moved:m2"),
            )
            val only = ScheduleEngine.classesOn(mon, slots, ScheduleEngine.linkMoves(all)).single()
            assertEquals(t("18:05"), only.start)
            assertEquals(MovedClass(mon, t("20:00")), only.movedFrom)
            all.forEach { assertEquals(listOf("m1", "m2", "m3"), ScheduleEngine.moveChain(it.id, all)) }
        }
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

    private fun week(slots: List<Slot>, breaks: Map<String, List<CourseBreak>> = emptyMap(), key: (String) -> String = { it }) =
        ScheduleEngine.regularWeek(mon, slots, breaks, key)

    @Test fun `regular week lists all seven days in time order`() {
        val w = week(listOf(slot("s1", "riya", 1, "17:00", "18:00"), slot("s2", "aman", 1, "09:00", "10:00"), slot("s3", "riya", 7, "11:00", "12:00")))
        assertEquals((1..7).toList(), w.keys.toList())
        assertEquals(listOf("aman", "riya"), w.getValue(1).map { it.enrolmentId })
        assertEquals(listOf("riya"), w.getValue(7).map { it.enrolmentId })
        assertTrue((2..6).all { w.getValue(it).isEmpty() })
        assertTrue(w.getValue(1).all { it.from == null && it.until == null && !it.onBreak })
    }

    @Test fun `regular week leaves out replaced days and dates the coming and ending ones`() {
        val w = week(listOf(
            slot("old", "riya", 1, "16:00", "17:00").copy(validTo = mon.minusDays(1)),
            slot("now", "riya", 1, "17:00", "18:00"),
            slot("new", "aman", 2, "16:00", "17:00").copy(validFrom = mon.plusDays(8)),
            slot("end", "kabir", 3, "16:00", "17:00").copy(validTo = mon.plusDays(9)),
        ))
        assertEquals(listOf(t("17:00")), w.getValue(1).map { it.start })
        assertEquals(mon.plusDays(8), w.getValue(2).single().from)
        assertEquals(mon.plusDays(9), w.getValue(3).single().until)
    }

    @Test fun `regular week keeps a course on a break and says when it is back`() {
        val slots = listOf(slot("s1", "riya", 1, "17:00", "18:00"), slot("s2", "aman", 2, "17:00", "18:00"), slot("s3", "kabir", 3, "17:00", "18:00"))
        val w = week(slots, mapOf(
            "riya" to listOf(CourseBreak(mon.minusDays(7), mon.plusDays(7))),
            "aman" to listOf(CourseBreak(mon)),
            "kabir" to listOf(CourseBreak(mon.minusDays(14), mon), CourseBreak(mon.plusDays(1))), // back today, next one not begun
        ))
        assertTrue(w.getValue(1).single().onBreak)
        assertEquals(mon.plusDays(7), w.getValue(1).single().backOn)
        assertTrue(w.getValue(2).single().onBreak)
        assertEquals(null, w.getValue(2).single().backOn)
        assertTrue(!w.getValue(3).single().onBreak)
    }

    @Test fun `regular week shows a class once when only its fee changes later`() {
        val slots = listOf(
            slot("s1", "old", 1, "17:00", "18:00").copy(validTo = mon.plusDays(20)),
            slot("s2", "new", 1, "17:00", "18:00").copy(validFrom = mon.plusDays(21)),
        )
        val c = week(slots, key = { "riya/python" }).getValue(1).single()
        assertEquals("old", c.enrolmentId)
        assertEquals(null, c.from)
        assertEquals(null, c.until)
    }

    @Test fun `regular week shows days changed after today's class was marked, once and as running`() {
        val c = week(listOf(
            slot("old", "riya", 1, "17:00", "18:00").copy(validTo = mon),
            slot("kept", "riya", 3, "17:00", "18:00").copy(validTo = mon),
            slot("new", "riya", 1, "18:00", "19:00").copy(validFrom = mon.plusDays(1)),
            slot("kept2", "riya", 3, "17:00", "18:00").copy(validFrom = mon.plusDays(1)),
        )).values.flatten()
        assertEquals(listOf(1 to t("18:00"), 3 to t("17:00")), c.map { it.weekday to it.start })
        assertTrue(c.all { it.from == null && it.until == null && it.editId == "riya" })
    }

    @Test fun `a class that is running out cannot be changed, one with a later fee changes under the new one`() {
        val ending = week(listOf(slot("s", "kabir", 3, "16:00", "17:00").copy(validTo = mon.plusDays(9)))).getValue(3).single()
        assertEquals(null, ending.editId)
        val fee = week(listOf(
            slot("s1", "old", 1, "17:00", "18:00").copy(validTo = mon.plusDays(20)),
            slot("s2", "new", 1, "17:00", "18:00").copy(validFrom = mon.plusDays(21)),
        ), key = { "riya/python" }).getValue(1).single()
        assertEquals("new", fee.editId)
    }

    private fun weekly(e: String, a: String, b: String) = WeeklyClass(e, 1, t(a), t(b))

    @Test fun `week page covers all classes, six hours at least, midnight as the end of the day`() {
        assertEquals(15 to 21, WeekGrid.hours(emptyList()))
        assertEquals(16 to 22, WeekGrid.hours(listOf(weekly("a", "16:30", "17:30"))))
        assertEquals(7 to 21, WeekGrid.hours(listOf(weekly("a", "07:15", "08:15"), weekly("b", "19:30", "20:30"))))
        assertEquals(18 to 24, WeekGrid.hours(listOf(weekly("a", "23:00", "00:00"))))
    }

    @Test fun `overlapping classes share the width, the others keep it`() {
        val p = WeekGrid.place(listOf(weekly("d", "20:00", "21:00"), weekly("b", "17:30", "18:30"), weekly("a", "17:00", "18:00"), weekly("c", "18:00", "19:00")))
        assertEquals(listOf("a", "b", "c", "d"), p.map { it.item.enrolmentId })
        assertEquals(listOf(0 to 2, 1 to 2, 0 to 2, 0 to 1), p.map { it.lane to it.lanes })
        assertTrue(!WeekGrid.overlaps(weekly("a", "17:00", "18:00"), 18 * 60, 19 * 60))
        assertTrue(WeekGrid.overlaps(weekly("a", "23:00", "00:00"), 23 * 60 + 30, 24 * 60))
    }

    @Test fun `a tap picks the half hour it falls in`() {
        assertEquals(t("17:00"), WeekGrid.halfHourAt(17 * 60 + 29))
        assertEquals(t("17:30"), WeekGrid.halfHourAt(17 * 60 + 30))
        assertEquals(t("23:30"), WeekGrid.halfHourAt(24 * 60 + 5))
    }
}
