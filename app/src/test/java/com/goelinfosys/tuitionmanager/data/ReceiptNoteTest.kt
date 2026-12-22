package com.goelinfosys.tuitionmanager.data

import com.goelinfosys.tuitionmanager.data.repo.withoutEditLog
import org.junit.Assert.assertEquals
import org.junit.Test

/** BR-22: edit lines written by versions 0.2.9 to 0.3.4 are dropped, the teacher's own note stays. */
class ReceiptNoteTest {
    @Test fun `old edit lines are dropped, with or without a reason`() {
        assertEquals("", withoutEditLog("Edited 21-12-2026: typing mistake (was amount \u20B95,000)"))
        assertEquals("", withoutEditLog("Edited 21-12-2026: wrong note"))
        assertEquals("December fee", withoutEditLog("December fee\nEdited 22-12-2026 (was amount \u20B95,000, mode CASH)"))
    }

    @Test fun `teacher's own note stays even when it starts with Edited`() {
        assertEquals("Edited video project fee", withoutEditLog("Edited video project fee"))
        assertEquals("Paid by uncle\nBalance next week", withoutEditLog("Paid by uncle\nBalance next week"))
    }
}
