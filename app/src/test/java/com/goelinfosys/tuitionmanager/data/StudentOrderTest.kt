package com.goelinfosys.tuitionmanager.data

import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import org.junit.Assert.assertEquals
import org.junit.Test

/** FR-73: Students list, newest starting date first. */
class StudentOrderTest {
    private val at = "2026-12-01T00:00:00Z"
    private fun student(name: String, joined: String = "2026-12-20") =
        StudentEntity(id = name, name = name, joinedOn = joined, createdAt = at, updatedAt = at)
    private fun course(student: String, start: String, status: String = "active") = EnrolmentEntity(
        id = "$student-$start", studentId = student, courseId = "c", feeType = "MONTHLY", amountPaise = 300000,
        startOn = start, status = status, createdAt = at, updatedAt = at,
    )
    private fun order(students: List<StudentEntity>, courses: List<EnrolmentEntity>) =
        Snapshot(students = students, enrolments = courses).studentsNewestFirst.map { it.name }

    @Test fun `newest course start comes first, whatever the joining date`() {
        assertEquals(
            listOf("Meera", "Asha", "Zoya"),
            order(
                listOf(student("Asha"), student("Meera", joined = "2026-01-01"), student("Zoya")),
                listOf(course("Asha", "2026-10-05"), course("Meera", "2026-12-15"), course("Zoya", "2025-11-30")),
            ),
        )
    }

    @Test fun `fee change or restart keeps the first starting date`() {
        assertEquals(
            listOf("Meera", "Asha"),
            order(
                listOf(student("Asha"), student("Meera")),
                listOf(course("Asha", "2026-04-01", "changed"), course("Asha", "2026-12-18"), course("Meera", "2026-09-01")),
            ),
        )
    }

    @Test fun `no course uses the joining date and the same date goes by name`() {
        assertEquals(
            listOf("New", "asha", "Bina", "Old"),
            order(
                listOf(student("Bina"), student("Old", "2026-02-01"), student("New", "2026-12-21"), student("asha")),
                listOf(course("Bina", "2026-08-10"), course("asha", "2026-08-10")),
            ),
        )
    }
}
