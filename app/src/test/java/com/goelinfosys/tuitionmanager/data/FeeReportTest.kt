package com.goelinfosys.tuitionmanager.data

import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.feeCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.LocalDate

/** RP-01, FR-32: the fees report has no receipt number, and every row lines up with the headings. */
class FeeReportTest {
    private val at = "2026-12-01T00:00:00Z"
    private val today = LocalDate.of(2026, 12, 22)

    @Test fun `no receipt number in the fees report`() {
        val snap = Snapshot(
            students = listOf(StudentEntity(id = "s", name = "Asha", joinedOn = "2026-12-01", createdAt = at, updatedAt = at)),
            payments = listOf(PaymentEntity(id = "p", receiptNo = "2026-27/0004", fy = "2026-27", seq = 4, studentId = "s",
                paidOn = "2026-12-05", amountPaise = 500000, createdAt = at, updatedAt = at)),
        )
        val r = snap.feeCollection(LocalDate.of(2026, 12, 1), today, null, today)
        assertEquals(1, r.rows.size)
        assertFalse(r.toString().contains("2026-27/0004"))
        assertEquals(r.columns.size, r.rows[0].size)
        assertEquals(r.columns.size, r.weights.size)
        assertEquals(r.columns.size, r.totals!!.size)
    }
}
