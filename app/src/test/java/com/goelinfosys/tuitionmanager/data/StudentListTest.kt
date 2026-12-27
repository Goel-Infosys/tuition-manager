package com.goelinfosys.tuitionmanager.data

import com.goelinfosys.tuitionmanager.data.db.CourseEntity
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.repo.FeeFilter
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.StudentFilter
import com.goelinfosys.tuitionmanager.data.repo.StudentSort
import com.goelinfosys.tuitionmanager.data.repo.coursesToFilter
import com.goelinfosys.tuitionmanager.data.repo.studentCounts
import com.goelinfosys.tuitionmanager.data.repo.studentList
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** FR-82, FR-83: counts, filters and order of the Students list. */
class StudentListTest {
    private val at = "2026-12-01T00:00:00Z"
    private val today = LocalDate.parse("2026-12-20")
    private fun student(name: String, status: String = "active") =
        StudentEntity(id = name, name = name, joinedOn = "2026-12-20", status = status, createdAt = at, updatedAt = at)
    private fun course(student: String, course: String, start: String, rupees: Long, status: String = "active", end: String? = null) = EnrolmentEntity(
        id = "$student-$course", studentId = student, courseId = course, feeType = "MONTHLY", amountPaise = rupees * 100,
        startOn = start, endOn = end, status = status, createdAt = at, updatedAt = at,
    )
    private fun paid(student: String, rupees: Long) =
        PaymentEntity(
            id = "p-$student", receiptNo = "", fy = "2026-27", seq = 1, studentId = student, amountPaise = rupees * 100,
            paidOn = "2026-12-15", createdAt = at, updatedAt = at,
        )

    // Asha owes 1000, Meera 3000, Zoya has paid 500 more than due, Bina has just paid. Dev has left.
    private val snap = Snapshot(
        students = listOf(student("Zoya"), student("Asha"), student("Meera"), student("Bina"), student("Dev", "left")),
        courses = listOf("Python", "Java", "Art").map { CourseEntity(it, it, createdAt = at, updatedAt = at) },
        enrolments = listOf(
            course("Asha", "Python", "2026-12-01", 1000), course("Meera", "Java", "2026-12-10", 3000),
            course("Zoya", "Python", "2026-12-05", 1000), course("Bina", "Java", "2026-12-08", 2000),
            course("Bina", "Python", "2026-12-08", 0, "left", "2026-12-09"),
            course("Dev", "Art", "2026-12-02", 0, "left", "2026-12-09"),
        ),
        payments = listOf(paid("Zoya", 1500), paid("Bina", 2000)),
    )
    private fun names(filter: StudentFilter = StudentFilter(), sort: StudentSort = StudentSort.NEWEST, query: String = "") =
        snap.studentList(query, filter, sort, today).map { it.name }

    @Test fun `counts each status and everyone`() {
        val c = snap.studentCounts()
        assertEquals(listOf(4, null, 1, 5), listOf(c["active"], c["completed"], c["left"], c["all"]))
    }

    @Test fun `orders`() {
        assertEquals(listOf("Meera", "Bina", "Zoya", "Asha"), names())
        assertEquals(listOf("Asha", "Zoya", "Bina", "Meera"), names(sort = StudentSort.OLDEST))
        assertEquals(listOf("Asha", "Bina", "Meera", "Zoya"), names(sort = StudentSort.NAME))
        assertEquals(listOf("Meera", "Asha", "Bina", "Zoya"), names(sort = StudentSort.DUE))
    }

    @Test fun `fee filters`() {
        assertEquals(listOf("Meera", "Asha"), names(StudentFilter(fee = FeeFilter.DUE)))
        assertEquals(listOf("Zoya"), names(StudentFilter(fee = FeeFilter.ADVANCE)))
        assertEquals(listOf("Bina", "Zoya"), names(StudentFilter(fee = FeeFilter.CLEAR)))
    }

    @Test fun `course filter goes by the running course, or the past ones when none is running`() {
        assertEquals(listOf("Zoya", "Asha"), names(StudentFilter(courseId = "Python")))
        assertEquals(listOf("Dev"), names(StudentFilter(status = "all", courseId = "Art")))
        assertEquals(listOf("Java", "Python"), snap.coursesToFilter("active").map { it.second })
        assertEquals(listOf("Art"), snap.coursesToFilter("left").map { it.second })
    }

    @Test fun `filters and search work together`() {
        assertEquals(listOf("Asha"), names(StudentFilter(fee = FeeFilter.DUE, courseId = "Python")))
        assertEquals(emptyList<String>(), names(StudentFilter(fee = FeeFilter.DUE), query = "zoya"))
        assertEquals(listOf("Zoya"), names(query = " zoya "))
    }

    @Test fun `an unknown saved order falls back to newest first`() {
        assertEquals(StudentSort.NEWEST, StudentSort.of(""))
        assertEquals(StudentSort.DUE, StudentSort.of("DUE"))
    }
}
