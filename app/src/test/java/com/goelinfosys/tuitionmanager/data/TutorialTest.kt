package com.goelinfosys.tuitionmanager.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.repo.TutorialShare
import com.goelinfosys.tuitionmanager.screens.TestTuitionApp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** FR-76 through the real database, and the update from schema 5. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestTuitionApp::class)
class TutorialTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase
    private lateinit var repo: TuitionRepository
    private val today = LocalDate.parse("2026-12-22")

    @Before fun open() {
        val zone = ZoneId.systemDefault()
        Dates.clock = Clock.fixed(today.atTime(12, 0).atZone(zone).toInstant(), zone)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = TuitionRepository(db)
    }

    @After fun close() { db.close(); Dates.clock = Clock.systemDefaultZone() }

    private suspend fun course(name: String, change: (EnrolmentEntity) -> EnrolmentEntity): EnrolmentEntity {
        val s = repo.newStudent(name).also { repo.saveStudent(it) }
        val c = repo.courseByNameOrNew("Maths", "MONTHLY", 250000)
        val now = Dates.nowUtc()
        val e = change(EnrolmentEntity("e-$name", s.id, c.id, "MONTHLY", amountPaise = 250000, startOn = "2026-11-01", createdAt = now, updatedAt = now))
        repo.saveEnrolment(e, emptyList())
        return e
    }

    @Test fun nameStaysAfterFeeChangeAndRestart() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        assertEquals(t.id, repo.tutorialByNameOrNew(" bright tutorials ").id)
        val e = course("Test Student") { it.copy(tutorialId = t.id) }
        val direct = course("Direct Student") { it }
        repo.changeFee(e, e.copy(amountPaise = 300000), emptyList(), LocalDate.parse("2026-12-01"))
        val running = repo.snapshotNow().enrolments.single { it.studentId == e.studentId && it.status == "active" }
        val stopped = running.copy(status = "left", endOn = "2026-12-20").also { repo.saveEnrolment(it, emptyList()) }
        repo.restartEnrolment(stopped, stopped.copy(status = "active"), emptyList())
        val snap = repo.snapshotNow()
        assertEquals("Bright Tutorials", snap.tutorialName(snap.enrolments.single { it.studentId == e.studentId && it.status == "active" }))
        assertEquals(null, snap.tutorialName(snap.enrolments.single { it.studentId == direct.studentId }))
    }

    /** Commission details saved by 0.3.4 to 0.3.8 change nothing about the fees. */
    @Test fun oldCommissionDetailsDoNotChangeFees() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        val e = course("Test Student") { it.copy(tutorialId = t.id, commissionShare = 2000) }
        repo.recordPayment(e.studentId, 250000, "cash", today, "")
        val snap = repo.snapshotNow()
        assertEquals(250000, snap.ledgerFor(e.studentId, today).duePaise)
        assertEquals("Bright Tutorials", snap.tutorialName(snap.enrolments.single()))
        repo.deleteStudent(e.studentId)
        assertEquals(1, repo.snapshotNow().payments.size)
    }

    /** DB-01: a phone on version 0.3.3 (schema 5) opens with its data after the update. */
    @Test fun updateFromSchema5KeepsData() = runBlocking {
        val file = context.getDatabasePath("old.db").apply { parentFile?.mkdirs() }
        val schema = JSONObject(File("schemas/com.goelinfosys.tuitionmanager.data.db.AppDatabase/5.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val tables = schema.getJSONArray("entities")
            for (i in 0 until tables.length()) {
                val table = tables.getJSONObject(i)
                fun sql(o: JSONObject) = o.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName"))
                old.execSQL(sql(table))
                val indices = table.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) old.execSQL(sql(indices.getJSONObject(j)))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
            old.execSQL("INSERT INTO student (id, name, mobile, parentMobile, schoolCollege, classYear, board, address, notes, joinedOn, status, createdAt, updatedAt, isDeleted) " +
                "VALUES ('s', 'Test Student', '', '', '', '', '', '', '', '2026-11-01', 'active', '2026-11-01T00:00:00Z', '2026-11-01T00:00:00Z', 0)")
            old.execSQL("INSERT INTO course (id, name, level, defaultFeeType, defaultAmountPaise, isActive, createdAt, updatedAt, isDeleted) " +
                "VALUES ('c', 'Maths', '', 'MONTHLY', 250000, 1, '2026-11-01T00:00:00Z', '2026-11-01T00:00:00Z', 0)")
            old.execSQL("INSERT INTO enrolment (id, studentId, courseId, feeType, billing, amountPaise, instalments, chargeAbsent, mode, startOn, status, autoAttendance, createdAt, updatedAt, isDeleted) " +
                "VALUES ('e', 's', 'c', 'MONTHLY', 'PREPAID', 250000, 1, 0, 'home', '2026-11-01', 'active', 1, '2026-11-01T00:00:00Z', '2026-11-01T00:00:00Z', 0)")
            old.version = 5
        }
        val updated = Room.databaseBuilder(context, AppDatabase::class.java, "old.db").allowMainThreadQueries().build()
        try {
            val snap = TuitionRepository(updated).snapshotNow()
            assertEquals("Test Student", snap.students.single().name)
            assertEquals(null, snap.enrolments.single().tutorialId)
            assertEquals(500000, snap.ledgerFor("s", today).duePaise)
        } finally { updated.close() }
    }

    /** BR-31: from a fixed fee to none and back; earlier fees and payments stay as they were. */
    @Test fun noFixedFeeAsksForNothing() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        val e = course("Test Student") { it.copy(tutorialId = t.id) }
        repo.recordPayment(e.studentId, 250000, "cash", LocalDate.parse("2026-11-01"), "")
        repo.changeFee(e, e.copy(feeType = "NOT_FIXED", amountPaise = 0), emptyList(), LocalDate.parse("2026-12-01"))
        val open = repo.snapshotNow().notFixedCourses(e.studentId).single()
        assertEquals("NOT_FIXED", open.feeType)
        assertEquals(0, repo.snapshotNow().ledgerFor(e.studentId, today).duePaise)
        repo.recordPayment(e.studentId, 180000, "upi", today, "", open.id, today)
        var ledger = repo.snapshotNow().ledgerFor(e.studentId, today)
        assertEquals(0, ledger.duePaise)
        assertEquals(0, ledger.advancePaise)
        assertEquals(430000, ledger.totalPaidPaise)
        // A fixed fee from the new year: money received before does not pay it.
        val fixed = open.copy(feeType = "MONTHLY", amountPaise = 200000)
        repo.changeFee(open, fixed, emptyList(), LocalDate.parse("2027-01-01"))
        ledger = repo.snapshotNow().ledgerFor(e.studentId, LocalDate.parse("2027-01-02"))
        assertEquals(200000, ledger.duePaise)
    }

    /** BR-31: a student with only such a course needs no choice; the payment sheet shows the course. */
    @Test fun unmarkedPaymentGoesToTheOnlyCourse() = runBlocking {
        val e = course("Test Student") { it.copy(feeType = "NOT_FIXED", amountPaise = 0) }
        val snap = repo.snapshotNow()
        val preview = snap.previewCovers(e.studentId, 90000, today, null, null, today).single()
        assertEquals(90000, preview.second)
        assertEquals("Received 22 Dec 2026", preview.first.detail)
        assertEquals(false, snap.hasFixedFee(e.studentId))
    }

    /** BR-32: half for the first month, the full fee after it, also once the fee changes. */
    @Test fun firstMonthKeepsItsOwnFee() = runBlocking {
        val e = course("Test Student") { it.copy(firstMonthPaise = 125000) }
        fun fees(on: LocalDate) = runBlocking { repo.snapshotNow().ledgerFor(e.studentId, on).charges.filter { !it.charge.dueOn.isAfter(on) }.map { it.charge.amountPaise } }
        assertEquals(listOf(125000L, 250000L), fees(today))
        repo.changeFee(e, e.copy(amountPaise = 300000), emptyList(), LocalDate.parse("2027-01-01"))
        assertEquals(listOf(125000L, 250000L, 300000L), fees(LocalDate.parse("2027-01-05")))
    }

    /** BR-33: one month's fee changes, the others do not; it stays through a later fee change. */
    @Test fun oneMonthCanBeLess() = runBlocking {
        val e = course("Test Student") { it.copy(firstMonthPaise = 125000) }
        fun fees(on: LocalDate) = runBlocking { repo.snapshotNow().ledgerFor(e.studentId, on).charges.filter { !it.charge.dueOn.isAfter(on) }.map { it.charge.amountPaise } }
        repo.setMonthFee(e.id, LocalDate.parse("2026-12-01"), 100000)
        repo.setMonthFee(e.id, LocalDate.parse("2027-02-01"), 150000)
        repo.setMonthFee(e.id, LocalDate.parse("2026-11-01"), 90000)
        assertEquals(90000L, repo.snapshotNow().enrolments.single().firstMonthPaise)
        assertEquals(listOf(90000L, 100000L), fees(today))
        repo.setMonthFee(e.id, LocalDate.parse("2026-12-01"), 110000)
        val now = repo.snapshotNow().enrolments.single()
        repo.changeFee(now, now.copy(amountPaise = 300000), emptyList(), LocalDate.parse("2027-01-01"))
        assertEquals(listOf(90000L, 110000L, 300000L, 150000L), fees(LocalDate.parse("2027-02-05")))
    }

    /** BR-20, BR-36: marks follow a fee change, go when a course gets a fixed fee, and can be cleared. */
    @Test fun marksOnPaymentsStayRight() = runBlocking {
        val e = course("Test Student") { it }
        val jan = LocalDate.parse("2027-01-01")
        repo.recordPayment(e.studentId, 250000, "upi", today, "", e.id, jan)
        repo.changeFee(e, e.copy(amountPaise = 300000), emptyList(), LocalDate.parse("2026-12-01"))
        var snap = repo.snapshotNow()
        val running = snap.enrolments.single { it.studentId == e.studentId && it.status == "active" }
        assertEquals(running.id to "2027-01-01", snap.payments.single().let { it.enrolmentId to it.forPeriod })
        assertEquals(550000, snap.ledgerFor(e.studentId, today).duePaise)
        assertEquals(300000L, snap.inDateOrder(e.studentId, today)?.duePaise)
        repo.payOldestFirst(e.studentId)
        snap = repo.snapshotNow()
        assertEquals(300000, snap.ledgerFor(e.studentId, today).duePaise)
        assertEquals(null, snap.inDateOrder(e.studentId, today))

        val open = course("Second Student") { it.copy(feeType = "NOT_FIXED", amountPaise = 0) }
        repo.recordPayment(open.studentId, 250000, "upi", LocalDate.parse("2026-11-05"), "", open.id, today)
        repo.saveEnrolment(open.copy(feeType = "MONTHLY", amountPaise = 250000), emptyList())
        val paid = repo.snapshotNow().ledgerFor(open.studentId, today).charges.single { it.paidPaise > 0 }
        assertEquals("2026-11-01", paid.charge.periodOn.toString())
    }

    /** FR-84, BR-37: unpaid commission is listed by tutorial until it is marked paid; fees do not change. */
    @Test fun unpaidCommissionByTutorial() = runBlocking {
        val a = repo.tutorialByNameOrNew("Bright Tutorials")
        val b = repo.tutorialByNameOrNew("City Classes")
        val one = course("Student One") { it.copy(tutorialId = a.id) }
        val two = course("Student Two") { it.copy(tutorialId = a.id) }
        val three = course("Student Three") { it.copy(tutorialId = b.id) }
        val direct = course("Direct Student") { it }
        repo.addCommission(one.id, 125000, LocalDate.parse("2026-11-01"))
        repo.addCommission(two.id, 100000, LocalDate.parse("2026-12-01"))
        repo.addCommission(three.id, 50000, LocalDate.parse("2026-10-01"))
        repo.addCommission(direct.id, 50000, today)
        var snap = repo.snapshotNow()
        assertEquals(listOf("City Classes" to 50000L, "Bright Tutorials" to 225000L), snap.unpaidCommission().map { it.name to it.totalPaise })
        assertEquals(500000, snap.ledgerFor(one.studentId, today).duePaise)

        val first = snap.commissions.single { it.enrolmentId == one.id }
        repo.setCommissionPaid(first.id, today)
        snap = repo.snapshotNow()
        assertEquals(100000L, snap.unpaidCommission().single { it.tutorialId == a.id }.totalPaise)
        assertEquals("2026-12-22", snap.paidCommission().single().items.single().paidOn)
        repo.setCommissionPaid(first.id, null)
        assertEquals(225000L, repo.snapshotNow().unpaidCommission().single { it.tutorialId == a.id }.totalPaise)

        // The tutorial was typed wrong: the unpaid part follows. A paid one stays when the student is deleted.
        repo.saveEnrolment(two.copy(tutorialId = b.id), emptyList())
        assertEquals(150000L, repo.snapshotNow().unpaidCommission().single { it.tutorialId == b.id }.totalPaise)
        repo.setCommissionPaid(first.id, today)
        repo.deleteStudent(one.studentId)
        repo.deleteStudent(two.studentId)
        snap = repo.snapshotNow()
        assertEquals(1, snap.paidCommission().size)
        assertEquals(50000L, snap.unpaidCommission().single().totalPaise)
    }

    /** BR-38: parent paid, commission, and what the teacher got, whoever collects the fee. */
    @Test fun shareWhoeverCollects() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        // The teacher collects 2,500 twice and owes 1,250.
        val mine = course("Student One") { it.copy(tutorialId = t.id, collectedBy = "me") }
        repo.addCommission(mine.id, 125000, LocalDate.parse("2026-11-01"))
        repo.recordPayment(mine.studentId, 500000, "cash", today, "")
        // The tutorial collects, keeps half of November, and has not paid for December.
        val theirs = course("Student Two") { it.copy(tutorialId = t.id, collectedBy = "tutorial", firstMonthPaise = 125000) }
        repo.recordPayment(theirs.studentId, 125000, "upi", today, "")
        val snap = repo.snapshotNow()
        assertEquals(TutorialShare(500000, 125000, 375000), snap.shareOf(mine.studentId, today))
        assertEquals(TutorialShare(250000, 125000, 125000), snap.shareOf(theirs.studentId, today))
        assertEquals(listOf("Student One", "Student Two"), snap.tutorialStudents().map { it.name })
    }
}
