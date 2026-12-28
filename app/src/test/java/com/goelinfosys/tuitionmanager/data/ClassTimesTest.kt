package com.goelinfosys.tuitionmanager.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.repo.classHistory
import com.goelinfosys.tuitionmanager.screens.TestTuitionApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

/** BR-39 and BR-12 through the real database: from and to times, and an automatic mark that was undone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestTuitionApp::class)
class ClassTimesTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TuitionRepository
    private val mon = LocalDate.parse("2026-12-21")
    private fun t(s: String) = LocalTime.parse(s)

    @Before fun open() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TuitionRepository(db)
        val s = repo.newStudent("Test Student").also { repo.saveStudent(it) }
        val course = repo.courseByNameOrNew("Maths", "MONTHLY", 310000)
        val now = Dates.nowUtc()
        repo.saveEnrolment(
            EnrolmentEntity("e1", s.id, course.id, "MONTHLY", amountPaise = 310000, startOn = "2026-12-01", createdAt = now, updatedAt = now),
            listOf(TuitionRepository.SlotInput(1, t("16:00"), t("17:00"))),
        )
    }

    @After fun close() = db.close()

    private suspend fun cls(i: Int = 0) = repo.snapshotNow().classesOn(mon)[i]
    private suspend fun history() = repo.snapshotNow().let { it.classHistory(it.students.single().id).single().classes.single() }

    @Test fun timesAreKeptOnAHeldClassOnly() = runBlocking {
        repo.setClassTimes(cls(), t("16:02"), null)
        assertEquals(null, cls().sessionId)
        assertTrue(repo.mark(cls(), "held", by = "auto"))
        repo.setClassTimes(cls(), t("16:02"), t("17:06"))
        assertEquals(t("16:02") to t("17:06"), history().let { it.arrived to it.left })
        // The teacher's mark replaces the automatic one; the times stay.
        repo.mark(cls(), "held")
        assertEquals(t("16:02"), history().arrived)
        repo.mark(cls(), "absent")
        assertEquals(null to null, history().let { it.arrived to it.left })
    }

    @Test fun undoneAutomaticMarkIsNotMadeAgain() = runBlocking {
        assertTrue(repo.mark(cls(), "held", by = "auto"))
        assertFalse(repo.mark(cls(), "held", by = "auto"))
        repo.unmark(cls().sessionId!!)
        assertFalse(repo.mark(cls(), "held", by = "auto"))
        assertEquals(null, cls().status)
        assertTrue(repo.mark(cls(), "held"))
        // The same for an extra class, which goes back to planned.
        repo.addExtraClass("e1", mon, t("18:00"), t("19:00"))
        assertTrue(repo.mark(cls(1), "held", by = "auto"))
        repo.unmark(cls(1).sessionId!!)
        assertFalse(repo.mark(cls(1), "held", by = "auto"))
        assertTrue(repo.mark(cls(1), "held"))
    }

    /** The teacher undid their own tap by mistake: automatic attendance may still mark the class. */
    @Test fun undoneTeacherMarkCanStillBeAutomatic() = runBlocking {
        repo.mark(cls(), "held")
        repo.unmark(cls().sessionId!!)
        assertTrue(repo.mark(cls(), "held", by = "auto"))
    }
}
