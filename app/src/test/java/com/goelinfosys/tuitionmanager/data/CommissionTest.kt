package com.goelinfosys.tuitionmanager.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.repo.commissionIn
import com.goelinfosys.tuitionmanager.data.repo.tutorialAccounts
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
import java.time.YearMonth
import java.time.ZoneId

/** FR-76, FR-77 through the real database, and the update from schema 5. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestTuitionApp::class)
class CommissionTest {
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

    @Test fun shareIsOwedPaidAndKeptWhenTheStudentIsDeleted() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        assertEquals(t.id, repo.tutorialByNameOrNew(" bright tutorials ").id)
        val e = course("Test Student") { it.copy(tutorialId = t.id, commissionShare = 2000) }
        course("Direct Student") { it }.also { repo.recordPayment(it.studentId, 250000, "cash", today, "") }
        repo.recordPayment(e.studentId, 250000, "cash", LocalDate.parse("2026-11-02"), "")
        val second = repo.recordPayment(e.studentId, 250000, "cash", LocalDate.parse("2026-12-02"), "")
        repo.payCommission(t.id, 30000, "upi", today)

        var snap = repo.snapshotNow()
        assertEquals(70000, snap.tutorialAccounts(today).single().balancePaise)
        assertEquals(50000, snap.commissionIn(YearMonth.of(2026, 12), today))

        repo.deleteStudent(e.studentId)
        snap = repo.snapshotNow()
        assertEquals(70000, snap.tutorialAccounts(today).single().balancePaise)
        assertEquals(50000, snap.commissionIn(YearMonth.of(2026, 12), today))
        assertEquals("2026-27/0003", second)

        repo.removeCommissionPayment(snap.commissionPayments.single { it.kind == "paid" }.id)
        assertEquals(100000, repo.snapshotNow().tutorialAccounts(today).single().balancePaise)
    }

    @Test fun cancelledReceiptTakesItsCommissionBack() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        val e = course("Test Student") { it.copy(tutorialId = t.id, commissionShare = 2000) }
        repo.recordPayment(e.studentId, 250000, "cash", today, "")
        repo.cancelPayment(repo.snapshotNow().payments.single().id, "wrong student")
        assertEquals(0, repo.snapshotNow().tutorialAccounts(today).single().balancePaise)
    }

    @Test fun oneTimeCommissionCountsOnceAfterFeeChangeAndRestart() = runBlocking {
        val t = repo.tutorialByNameOrNew("Bright Tutorials")
        val e = course("Test Student") { it.copy(tutorialId = t.id, commissionOncePaise = 100000, commissionKey = "k") }
        repo.changeFee(e, e.copy(amountPaise = 300000), emptyList(), LocalDate.parse("2026-12-01"))
        repo.recordPayment(e.studentId, 550000, "cash", today, "")
        val running = repo.snapshotNow().enrolments.single { it.status == "active" }
        val stopped = running.copy(status = "left", endOn = "2026-12-20").also { repo.saveEnrolment(it, emptyList()) }
        repo.restartEnrolment(stopped, stopped.copy(status = "active"), emptyList())
        repo.recordPayment(e.studentId, 300000, "cash", today, "")
        assertEquals(100000, repo.snapshotNow().tutorialAccounts(today).single().balancePaise)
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
}
