package com.goelinfosys.tuitionmanager.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.repo.classHistory
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.domain.schedule.MovedClass
import com.goelinfosys.tuitionmanager.screens.TestTuitionApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

/** BR-21 through the real database: one box for a moved class, and undoing the move. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestTuitionApp::class)
class MoveClassTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TuitionRepository
    private val mon = LocalDate.parse("2026-12-21")
    private val tue = mon.plusDays(1)
    private val eight = LocalTime.of(20, 0)
    private fun t(s: String) = LocalTime.parse(s)

    @Before fun open() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TuitionRepository(db)
        val s = repo.newStudent("Test Student").also { repo.saveStudent(it) }
        val course = repo.courseByNameOrNew("Maths", "MONTHLY", 310000)
        val now = Dates.nowUtc()
        repo.saveEnrolment(
            EnrolmentEntity("e1", s.id, course.id, "MONTHLY", amountPaise = 310000, startOn = "2026-12-01", createdAt = now, updatedAt = now),
            listOf(TuitionRepository.SlotInput(1, eight, LocalTime.of(21, 0))),
        )
    }

    @After fun close() = db.close()

    private suspend fun on(day: LocalDate): List<DayClass> = repo.snapshotNow().classesOn(day)

    /** The class is back at its own time as if it was never moved. */
    private suspend fun assertPutBack() {
        val c = on(mon).single()
        assertEquals(listOf(eight, null, null, null), listOf(c.start, c.status, c.sessionId, c.movedFrom))
        assertEquals(0, on(tue).size)
    }

    @Test fun movedTwiceMarkedAndPutBack() = runBlocking {
        repo.reschedule(on(mon).single(), mon, t("17:00"))
        repo.reschedule(on(mon).single(), mon, t("18:05"))
        var c = on(mon).single()
        assertEquals(t("18:05"), c.start)
        assertEquals(MovedClass(mon, eight), c.movedFrom)

        repo.mark(c, "held")
        c = on(mon).single()
        assertEquals("held", c.status)
        // Marked: the move cannot be undone until the mark is.
        repo.undoMove(c.sessionId!!)
        assertEquals("held", on(mon).single().status)

        repo.unmark(c.sessionId)
        repo.undoMove(on(mon).single().sessionId!!)
        assertPutBack()
    }

    @Test fun movedToAnotherDayTwiceAndPutBack() = runBlocking {
        repo.reschedule(on(mon).single(), tue, t("18:00"))
        repo.reschedule(on(tue).single(), tue, t("19:00"))
        assertEquals(0, on(mon).size)
        assertEquals(MovedClass(mon, eight), on(tue).single().movedFrom)
        repo.undoMove(on(tue).single().sessionId!!)
        assertPutBack()
    }

    // FR-22: every class held is listed, a moved one once, on its new day.
    @Test fun historyListsEveryHeldClass() = runBlocking {
        val mondays = generateSequence(LocalDate.parse("2026-12-07")) { it.plusWeeks(1) }.take(5).toList()
        mondays.dropLast(1).forEachIndexed { i, d -> repo.mark(on(d).single(), if (i == 1) "absent" else "held") }
        repo.reschedule(on(mondays.last()).single(), mondays.last().plusDays(1), t("18:00"))
        repo.mark(on(mondays.last().plusDays(1)).single(), "held")
        val snap = repo.snapshotNow()
        val history = snap.classHistory(snap.students.single().id)
        assertEquals(listOf("2027-01", "2026-12"), history.map { it.month.toString() })
        assertEquals(listOf("2027-01-05"), history[0].held.map { it.on.toString() })
        assertEquals(listOf("2026-12-07", "2026-12-21", "2026-12-28"), history[1].held.map { it.on.toString() })
        assertEquals(75, history[1].presentPercent)
    }

    @Test fun movingBackToTheFirstTimeUndoesTheMove() = runBlocking {
        repo.reschedule(on(mon).single(), mon, t("18:05"))
        repo.reschedule(on(mon).single(), mon, eight)
        assertPutBack()
    }

    @Test fun undoingTheMoveOfAnExtraClassKeepsTheExtraClass() = runBlocking {
        repo.addExtraClass("e1", tue, t("10:00"), t("11:00"))
        repo.reschedule(on(tue).single(), tue, t("12:00"))
        repo.undoMove(on(tue).single().sessionId!!)
        val c = on(tue).single()
        assertEquals(listOf(t("10:00"), null, true, null), listOf(c.start, c.status, c.isExtra, c.movedFrom))
    }
}
