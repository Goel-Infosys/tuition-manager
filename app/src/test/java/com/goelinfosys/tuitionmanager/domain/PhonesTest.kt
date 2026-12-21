package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.core.Phones
import org.junit.Assert.assertEquals
import org.junit.Test

class PhonesTest {
    @Test fun `TC-49 pasted mobile numbers become 10 digits`() {
        assertEquals("9876543210", Phones.clean("+91 98765 43210"))
        assertEquals("9876543210", Phones.clean("098765-43210"))
        assertEquals("9876543210", Phones.clean("9876543210"))
    }
}
