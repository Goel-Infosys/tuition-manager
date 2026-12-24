package com.goelinfosys.tuitionmanager.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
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
}
