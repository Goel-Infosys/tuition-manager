package com.goelinfosys.tuitionmanager.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.fee.DateChanges
import com.goelinfosys.tuitionmanager.domain.fee.DueShift
import com.goelinfosys.tuitionmanager.screens.TestTuitionApp
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** BR-24, BR-25 through the real database: saving, a break, not coming back, and starting again. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestTuitionApp::class)
class BreakAndShiftTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: TuitionRepository
    private val monday = listOf(TuitionRepository.SlotInput(1, LocalTime.of(17, 0), LocalTime.of(18, 0)))
    private fun d(s: String) = LocalDate.parse(s)
    private fun on(day: String) {
        val zone = ZoneId.systemDefault()
        Dates.clock = Clock.fixed(d(day).atTime(12, 0).atZone(zone).toInstant(), zone)
    }

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TuitionRepository(db)
    }

    @After fun close() { db.close(); Dates.clock = Clock.systemDefaultZone() }

    @Test fun shiftThenBreakThenNotComingBackThenStartedAgain() = runBlocking {
        on("2026-12-16")
        val s = repo.newStudent("Test Student").also { repo.saveStudent(it) }
        val course = repo.courseByNameOrNew("Maths", "MONTHLY", 310000)
        val now = Dates.nowUtc()
        val e = EnrolmentEntity("e1", s.id, course.id, "MONTHLY", amountPaise = 310000, startOn = "2026-12-16", createdAt = now, updatedAt = now)
        val shift = DueShift(d("2027-01-01"))
        repo.saveEnrolment(e, monday, DateChanges(listOf(shift)))
        assertEquals(listOf(160000L, 310000L), repo.snapshotNow().ledgerFor(s.id, d("2027-01-01")).charges.filter { it.charge.dueOn == d("2027-01-01") }.map { it.charge.amountPaise })

        on("2027-01-25")
        repo.saveEnrolment(e, monday, DateChanges(listOf(shift), listOf(CourseBreak(d("2027-02-01")))))
        var snap = repo.snapshotNow()
        assertEquals(1, snap.classesOn(d("2027-01-25")).size)
        assertEquals(0, snap.classesOn(d("2027-02-01")).size)
        assertEquals(470000, snap.ledgerFor(s.id, d("2027-06-01")).duePaise)

        on("2027-06-05")
        repo.endAfterBreak("e1")
        snap = repo.snapshotNow()
        assertEquals("left", snap.studentById.getValue(s.id).status)
        assertEquals(470000, snap.ledgerFor(s.id, d("2027-12-01")).duePaise)

        on("2027-07-10")
        repo.restartEnrolment(snap.enrolmentById.getValue("e1"), snap.enrolmentById.getValue("e1").copy(status = "active"), monday,
            DateChanges(snap.shiftsOf("e1"), snap.breaksOf("e1")))
        snap = repo.snapshotNow()
        assertEquals("active", snap.studentById.getValue(s.id).status)
        assertEquals(470000 + 310000, snap.ledgerFor(s.id, d("2027-07-10")).duePaise)
        assertEquals(1, snap.classesOn(d("2027-07-12")).size)
    }

    @Test fun feeChangeKeepsTheShiftedDay() = runBlocking {
        on("2026-12-16")
        val s = repo.newStudent("Test Student").also { repo.saveStudent(it) }
        val course = repo.courseByNameOrNew("Maths", "MONTHLY", 310000)
        val now = Dates.nowUtc()
        val e = EnrolmentEntity("e1", s.id, course.id, "MONTHLY", amountPaise = 310000, startOn = "2026-12-16", createdAt = now, updatedAt = now)
        val changes = DateChanges(listOf(DueShift(d("2027-01-01"))))
        repo.saveEnrolment(e, monday, changes)
        repo.changeFee(e, e.copy(amountPaise = 400000), monday, d("2027-02-01"), changes)
        assertEquals(
            listOf("2027-01-01" to 160000L, "2027-01-01" to 310000L, "2027-02-01" to 400000L, "2027-03-01" to 400000L),
            repo.snapshotNow().ledgerFor(s.id, d("2027-02-10")).charges.map { it.charge.dueOn.toString() to it.charge.amountPaise },
        )
    }
}
