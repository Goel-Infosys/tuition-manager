package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.schedule.AutoCandidate
import com.goelinfosys.tuitionmanager.domain.schedule.ClassVisits
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.domain.schedule.Fix
import com.goelinfosys.tuitionmanager.domain.schedule.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** BR-39: the time the teacher reached the student's place and the time of leaving. */
class ClassVisitsTest {
    private val mon = LocalDate.parse("2026-12-28")
    private val home = Place(26.8467, 80.9462)
    private val there = Fix(26.8468, 80.9463, 20f)
    private val away = Fix(26.86, 80.96, 20f)
    private val rough = Fix(26.8468, 80.9463, 900f)
    private fun t(s: String) = LocalTime.parse(s)

    /** Plays a day minute list through [ClassVisits] and keeps the classes as the database would. */
    private inner class Day(vararg classes: AutoCandidate) {
        var today = classes.toList()
        var visits = ClassVisits()
        val markedAt = mutableMapOf<LocalTime, LocalTime>()

        fun at(time: String, fix: Fix?) = apply {
            visits.check(t(time), fix, today).forEach { u ->
                if (u.mark) markedAt[u.dayClass.start] = t(time)
                today = today.map {
                    if (it.dayClass.start == u.dayClass.start) it.copy(dayClass = it.dayClass.copy(status = "held"), arrived = u.arrived, left = u.left) else it
                }
            }
        }

        fun restart() = apply { visits = ClassVisits() }
        fun times(i: Int = 0) = today[i].arrived to today[i].left
        fun needed(time: String) = visits.needed(t(time), today)
    }

    private fun cls(start: String, end: String, status: String? = null, id: String = "e$start", place: Place = home) =
        AutoCandidate(DayClass(id, mon, t(start), t(end), null, status, false), place)

    @Test fun reachedAndLeft() {
        val d = Day(cls("16:00", "17:00")).at("15:40", away).at("16:03", there).at("16:05", there)
        assertEquals(t("16:05"), d.markedAt[t("16:00")])
        assertEquals(t("16:03") to null, d.times())
        d.at("17:00", there)
        assertTrue(d.needed("17:05"))
        d.at("17:12", away)
        assertEquals(t("16:03") to t("17:12"), d.times())
        assertFalse(d.needed("17:13"))
    }

    @Test fun earlyAndLateArrival() {
        assertEquals(t("15:52") to null, Day(cls("16:00", "17:00")).at("15:45", away).at("15:52", there).at("16:06", there).times())
        assertEquals(t("16:25") to null, Day(cls("16:00", "17:00")).at("15:45", away).at("16:25", there).times())
    }

    @Test fun passingByBeforeTheClassIsNotTheArrival() {
        val d = Day(cls("16:00", "17:00")).at("15:45", there).at("15:48", away).at("16:01", there).at("16:06", there)
        assertEquals(t("16:01") to null, d.times())
    }

    @Test fun shortTripDuringTheClass() {
        val d = Day(cls("16:00", "17:00")).at("15:58", there).at("16:06", there).at("16:30", away)
        assertEquals(t("15:58") to t("16:30"), d.times())
        d.at("16:40", there)
        assertEquals(t("15:58") to null, d.times())
        d.at("16:50", away)
        assertEquals(t("15:58") to t("16:50"), d.times())
        assertTrue(d.needed("16:55"))
        assertFalse(d.needed("17:00"))
    }

    @Test fun noLocationChangesNothing() {
        val d = Day(cls("16:00", "17:00")).at("15:58", there).at("16:06", there).at("16:20", null).at("16:30", rough)
        assertEquals(t("15:58") to null, d.times())
    }

    /** First seen in the middle of the class, for example the app was opened then: no guess at the arrival. */
    @Test fun arrivalNotKnown() {
        val d = Day(cls("16:00", "17:00")).at("16:30", there)
        assertEquals(t("16:30"), d.markedAt[t("16:00")])
        assertEquals(null to null, d.times())
        assertEquals(null to t("17:03"), d.at("17:03", away).times())
    }

    @Test fun twoClassesAtOnePlace() {
        val d = Day(cls("16:00", "17:00"), cls("17:00", "18:00")).at("15:50", away).at("15:59", there).at("16:06", there).at("16:55", there)
        assertEquals(null, d.today[1].dayClass.status)
        d.at("17:00", there).at("17:06", there).at("18:04", away)
        assertEquals(t("15:59") to t("17:00"), d.times(0))
        assertEquals(t("17:00") to t("18:04"), d.times(1))
    }

    @Test fun leftBetweenTwoClassesAtOnePlace() {
        val d = Day(cls("16:00", "17:00"), cls("17:30", "18:30")).at("15:59", there).at("16:06", there)
            .at("17:02", away).at("17:28", there).at("17:36", there).at("18:31", away)
        assertEquals(t("15:59") to t("17:02"), d.times(0))
        assertEquals(t("17:28") to t("18:31"), d.times(1))
    }

    @Test fun absentClassHasNoTimesAndTeacherMarkGetsThem() {
        val absent = Day(cls("16:00", "17:00", status = "absent"))
        assertFalse(absent.needed("16:10"))
        assertEquals(null to null, absent.at("16:10", there).times())
        val d = Day(cls("16:00", "17:00")).at("15:59", there)
        d.today = d.today.map { it.copy(dayClass = it.dayClass.copy(status = "held")) }
        d.at("16:02", there).at("17:01", away)
        assertTrue(d.markedAt.isEmpty())
        assertEquals(t("15:59") to t("17:01"), d.times())
    }

    @Test fun appClosedByThePhone() {
        val d = Day(cls("16:00", "17:00")).at("15:59", there).at("16:06", there).restart().at("16:40", there).at("17:04", away)
        assertEquals(t("15:59") to t("17:04"), d.times())
        // Left while the app was closed: the leaving time stays empty, and checks stop.
        val lost = Day(cls("16:00", "17:00")).at("15:59", there).at("16:06", there).restart().at("17:40", away)
        assertEquals(t("15:59") to null, lost.times())
        assertFalse(lost.needed("17:41"))
    }

    @Test fun visitOutsideClassTimeRecordsNothing() {
        val d = Day(cls("16:00", "17:00"))
        assertFalse(ClassVisits.anyNear(t("15:39"), d.today))
        assertTrue(ClassVisits.anyNear(t("15:40"), d.today))
        assertFalse(ClassVisits.anyNear(t("20:00"), d.today))
        assertEquals(null, d.at("17:20", there).today[0].dayClass.status)
    }

    @Test fun lateEveningClassStopsAtMidnight() {
        val d = Day(cls("22:30", "23:30")).at("22:29", there).at("22:36", there).at("23:59", there)
        assertEquals(t("22:29") to null, d.times())
    }
}
