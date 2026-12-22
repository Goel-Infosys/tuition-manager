package com.goelinfosys.tuitionmanager.data

import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.data.repo.correctionNote
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** BR-22: a corrected receipt keeps the old values in its note, without asking for a reason. */
class CorrectionNoteTest {
    private val at = "2026-12-01T00:00:00Z"
    private val today = LocalDate.of(2026, 12, 21)
    private val paidOn = LocalDate.of(2026, 12, 5)
    private val old = PaymentEntity(id = "p", receiptNo = "2026-27/0004", fy = "2026-27", seq = 4, studentId = "s",
        paidOn = paidOn.toString(), amountPaise = 500000, mode = "cash", createdAt = at, updatedAt = at)

    @Test fun `old amount is kept with the date of the correction`() {
        assertEquals("Edited 21-12-2026 (was amount \u20B95,000)", correctionNote(old, 450000, "cash", paidOn, "", today))
    }

    @Test fun `teacher's own note stays above, every changed value is listed`() {
        assertEquals(
            "December fee\nEdited 21-12-2026 (was amount \u20B95,000, date 05-12-2026, mode CASH)",
            correctionNote(old, 450000, "upi", paidOn.plusDays(1), "December fee", today),
        )
    }

    @Test fun `nothing changed adds nothing`() {
        assertEquals("December fee", correctionNote(old, 500000, "cash", paidOn, "December fee", today))
    }
}
