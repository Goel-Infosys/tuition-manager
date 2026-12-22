package com.goelinfosys.tuitionmanager.demo

import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository.SlotInput
import java.time.LocalTime

/** Made-up students for screenshots and "try with sample data" (FR-66). Never real people. */
object DemoData {
    private data class Kid(
        val name: String, val cls: String, val school: String, val course: String, val feeType: String,
        val billing: String, val rupees: Long, val days: List<Int>, val start: String, val minutes: Long, val mode: String,
    )

    private val kids = listOf(
        Kid("Aarav Mehta", "Class 11", "City Montessori School", "Python - Class 11", "MONTHLY", "PREPAID", 2500, listOf(1, 3, 5), "16:00", 60, "home"),
        Kid("Diya Srivastava", "Class 12", "La Martiniere Girls", "Computer Science - Class 12", "MONTHLY", "POSTPAID", 3000, listOf(2, 4, 6), "17:00", 90, "home"),
        Kid("Kabir Khan", "B.Tech 1st year", "AKTU", "C Programming", "PER_CLASS", "PREPAID", 400, listOf(1, 2, 3, 4, 5), "19:00", 60, "online"),
        Kid("Ishita Verma", "Class 9", "St. Francis College", "Scratch and Python basics", "FULL_COURSE", "PREPAID", 9000, listOf(6, 7), "11:00", 60, "teacher_place"),
        Kid("Rohan Gupta", "BCA 2nd year", "Lucknow University", "Java", "PER_CLASS", "POSTPAID", 500, listOf(2, 5), "18:30", 90, "home"),
    )

    suspend fun load(repo: TuitionRepository) {
        val today = Dates.today()
        kids.forEachIndexed { i, k ->
            val s = repo.newStudent(k.name).copy(
                classYear = k.cls, schoolCollege = k.school, mobile = "98390${10000 + i * 1111}",
                joinedOn = today.minusMonths(2).toString(),
            )
            repo.saveStudent(s)
            val course = repo.courseByNameOrNew(k.course, k.feeType, k.rupees * 100)
            val now = Dates.nowUtc()
            val e = EnrolmentEntity(
                id = s.id + "-e", studentId = s.id, courseId = course.id, feeType = k.feeType, billing = k.billing,
                amountPaise = k.rupees * 100, instalments = if (k.feeType == "FULL_COURSE") 3 else 1,
                dueDay = if (k.feeType == "MONTHLY") 5 else null, mode = k.mode,
                startOn = today.minusMonths(2).withDayOfMonth(1).toString(),
                placeLat = if (k.mode == "home") 26.85 + i * 0.01 else null, placeLng = if (k.mode == "home") 80.95 else null,
                createdAt = now, updatedAt = now,
                // FR-76: one student came through a tutorial that takes a share of each fee.
                tutorialId = if (i == kids.lastIndex) repo.tutorialByNameOrNew("Bright Tutorials").id else null,
                commissionShare = if (i == kids.lastIndex) 2000 else null,
            )
            val start = LocalTime.parse(k.start)
            repo.saveEnrolment(e, k.days.map { SlotInput(it, start, start.plusMinutes(k.minutes)) })
        }
        // Some history: classes held over the last three weeks and a few payments.
        val snap = repo.snapshotNow()
        for (back in 21 downTo 1) {
            val d = today.minusDays(back.toLong())
            snap.classesOn(d).forEachIndexed { j, dc -> repo.mark(dc, if ((back + j) % 9 == 0) "absent" else "held") }
        }
        snap.students.forEachIndexed { i, st ->
            if (i % 2 == 0) repo.recordPayment(st.id, (2500 + i * 500) * 100L, if (i == 2) "upi" else "cash", today.minusDays(10L + i), "")
        }
    }
}
