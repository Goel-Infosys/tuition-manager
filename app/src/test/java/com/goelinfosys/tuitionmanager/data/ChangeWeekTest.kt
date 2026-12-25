package com.goelinfosys.tuitionmanager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository.SlotInput
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.fee.DateChanges
import com.goelinfosys.tuitionmanager.domain.fee.DueShift
import com.goelinfosys.tuitionmanager.screens.TestTuitionApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** FR-80, BR-34: the regular week changed from the Timetable, through the real database. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestTuitionApp::class)
class ChangeWeekTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TuitionRepository
    private val monday = LocalDate.parse("2026-12-21")
    private val mon5 = slot(1, "17:00")
    private val wed5 = slot(3, "17:00")

    private fun slot(day: Int, at: String) = LocalTime.parse(at).let { SlotInput(day, it, it.plusHours(1)) }
    private fun setToday(d: LocalDate) {
        val zone = ZoneId.systemDefault()
        Dates.clock = Clock.fixed(d.atTime(12, 0).atZone(zone).toInstant(), zone)
    }

    // A course on Monday and Wednesday at 5 PM, added a month ago, with a payment date shift and a coming break.
    @Before fun open() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = TuitionRepository(db)
        setToday(monday.minusDays(35))
        val s = repo.newStudent("Test Student").also { repo.saveStudent(it) }
        val c = repo.courseByNameOrNew("Maths", "MONTHLY", 250000)
        val now = Dates.nowUtc()
        repo.saveEnrolment(
            EnrolmentEntity("e", s.id, c.id, "MONTHLY", amountPaise = 250000, startOn = "2026-11-01", createdAt = now, updatedAt = now),
            listOf(mon5, wed5),
            DateChanges(listOf(DueShift(LocalDate.parse("2026-12-10"))), listOf(CourseBreak(LocalDate.parse("2027-02-01")))),
        )
        setToday(monday)
    }

    @After fun close() { db.close(); Dates.clock = Clock.systemDefaultZone() }

    private suspend fun week() = repo.snapshotNow().regularWeek(Dates.today()).values.flatten().map { it.weekday to it.start.toString() }
    private suspend fun startsOn(d: LocalDate) = repo.snapshotNow().classesOn(d).map { it.start.toString() }

    @Test fun changeAppliesFromTodayAndLeavesThePastAndTheFees() = runBlocking {
        val before = repo.snapshotNow()
        assertEquals(monday, repo.changeWeek("e", mon5, listOf(slot(1, "18:00"))))
        assertEquals(listOf(1 to "18:00", 3 to "17:00"), week())
        assertEquals(listOf("17:00"), startsOn(monday.minusDays(7)))
        assertEquals(listOf("18:00"), startsOn(monday))
        val after = repo.snapshotNow()
        assertEquals(before.shiftsOf("e"), after.shiftsOf("e"))
        assertEquals(before.breaksOf("e"), after.breaksOf("e"))
        assertEquals(before.enrolmentById["e"], after.enrolmentById["e"])
    }

    @Test fun addOnTwoDaysMoveAndRemove() = runBlocking {
        repo.changeWeek("e", null, listOf(slot(5, "16:00"), slot(6, "16:00")))
        assertEquals(listOf(1 to "17:00", 3 to "17:00", 5 to "16:00", 6 to "16:00"), week())
        repo.changeWeek("e", wed5, listOf(slot(4, "17:00")))
        repo.changeWeek("e", slot(6, "16:00"), emptyList())
        assertEquals(listOf(1 to "17:00", 4 to "17:00", 5 to "16:00"), week())
        assertEquals(null, repo.changeWeek("e", mon5, listOf(mon5)))
    }

    @Test fun afterTodaysClassIsMarkedTheChangeStartsTomorrow() = runBlocking {
        repo.mark(repo.snapshotNow().classesOn(monday).single(), "held")
        assertEquals(monday.plusDays(1), repo.changeWeek("e", mon5, listOf(slot(1, "18:00"))))
        assertEquals(listOf("17:00"), startsOn(monday))
        assertEquals(listOf("18:00"), startsOn(monday.plusDays(7)))
        assertEquals(listOf(1 to "18:00", 3 to "17:00"), week())
        // A second change on the same day replaces the first.
        assertEquals(monday.plusDays(1), repo.changeWeek("e", slot(1, "18:00"), listOf(slot(1, "19:00"))))
        assertEquals(listOf("17:00"), startsOn(monday))
        assertEquals(listOf(1 to "19:00", 3 to "17:00"), week())
    }

    @Test fun secondClassOnADayAndAStoppedCourseAreRefused() = runBlocking {
        assertTrue(runCatching { repo.changeWeek("e", null, listOf(slot(1, "09:00"))) }.isFailure)
        assertEquals(listOf(1 to "17:00", 3 to "17:00"), week())
        repo.endAfterBreak("e")
        assertTrue(runCatching { repo.changeWeek("e", null, listOf(slot(2, "09:00"))) }.isFailure)
    }

    @Test fun lastClassRemovedThenAddedAgain() = runBlocking {
        repo.changeWeek("e", mon5, emptyList())
        repo.changeWeek("e", wed5, emptyList())
        assertEquals(emptyList<Pair<Int, String>>(), week())
        repo.changeWeek("e", null, listOf(slot(2, "10:00")))
        assertEquals(listOf(2 to "10:00"), week())
        assertEquals(listOf("17:00"), startsOn(monday.minusDays(7)))
    }

    private suspend fun coming() = repo.snapshotNow().let { snap ->
        val c = snap.regularWeek(monday).getValue(1).single()
        snap.comingDates(c, monday, count = 3).map { "${it.on.dayOfMonth}: ${it.now.status ?: if (it.now.movedFrom != null) "moved ${it.now.on.dayOfMonth} ${it.now.start}" else "planned"}" }
    }

    @Test fun oneDateOffOrMovedAndUndone() = runBlocking {
        assertEquals(listOf("21: planned", "28: planned", "4: planned"), coming())
        repo.mark(repo.snapshotNow().classesOn(monday.plusDays(7)).single(), "cancelled")
        repo.reschedule(repo.snapshotNow().classesOn(monday).single(), monday.plusDays(1), LocalTime.of(18, 0))
        assertEquals(listOf("21: moved 22 18:00", "28: cancelled", "4: planned"), coming())
        assertEquals(listOf(1 to "17:00", 3 to "17:00"), week())
        val snap = repo.snapshotNow()
        snap.comingDates(snap.regularWeek(monday).getValue(1).single(), monday, count = 2).forEach { repo.unmark(it.now.sessionId!!) }
        // Undo of a move that waits to be marked goes through undoMove, as the page does.
        repo.snapshotNow().classesOn(monday.plusDays(1)).firstOrNull()?.let { repo.undoMove(it.sessionId!!) }
        assertEquals(listOf("21: planned", "28: planned", "4: planned"), coming())
    }

    @Test fun oneDateChangesGoWithTheClassWhenTheWeekChanges() = runBlocking {
        repo.mark(repo.snapshotNow().classesOn(monday.plusDays(7)).single(), "cancelled")
        repo.reschedule(repo.snapshotNow().classesOn(monday.plusDays(14)).single(), monday.plusDays(16), LocalTime.of(9, 0))
        repo.changeWeek("e", mon5, listOf(slot(2, "18:00"))) // Monday 5 PM becomes Tuesday 6 PM
        val snap = repo.snapshotNow()
        assertEquals(listOf("cancelled"), snap.classesOn(monday.plusDays(8)).map { it.status })
        assertEquals(emptyList<String>(), startsOn(monday.plusDays(7)))
        assertEquals(emptyList<String>(), startsOn(monday.plusDays(15)))
        assertEquals(listOf("09:00", "17:00"), startsOn(monday.plusDays(16)))
        assertEquals(listOf("18:00"), startsOn(monday.plusDays(22)))
    }

    @Test fun aMoveToTheNewRegularTimeIsNoLongerAMove() = runBlocking {
        repo.reschedule(repo.snapshotNow().classesOn(monday.plusDays(7)).single(), monday.plusDays(7), LocalTime.of(18, 0))
        repo.changeWeek("e", mon5, listOf(slot(1, "18:00")))
        val c = repo.snapshotNow().classesOn(monday.plusDays(7)).single()
        assertEquals("18:00", c.start.toString())
        assertEquals(null, c.movedFrom)
    }

    @Test fun removedClassLeavesNoOffDatesButKeepsAMovedOne() = runBlocking {
        repo.mark(repo.snapshotNow().classesOn(monday.plusDays(7)).single(), "cancelled")
        repo.reschedule(repo.snapshotNow().classesOn(monday.plusDays(14)).single(), monday.plusDays(15), LocalTime.of(9, 0))
        repo.changeWeek("e", mon5, emptyList())
        assertEquals(emptyList<String>(), startsOn(monday.plusDays(7)))
        assertEquals(listOf("09:00"), startsOn(monday.plusDays(15)))
    }
}
