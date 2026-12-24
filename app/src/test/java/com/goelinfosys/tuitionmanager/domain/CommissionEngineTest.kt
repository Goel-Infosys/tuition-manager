package com.goelinfosys.tuitionmanager.domain

import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.domain.fee.CommissionEngine
import com.goelinfosys.tuitionmanager.domain.fee.CommissionTerms
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** BR-26, BR-27. */
class CommissionEngineTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun fee(e: String, on: String, paise: Long = 250000) = Charge(e, "Maths $on", d(on), paise)
    private fun pay(id: String, on: String, paise: Long) = PaymentIn(id, d(on), paise)
    private fun share(e: String, hundredths: Int) = CommissionTerms(e, "t", d("2026-10-01"), shareHundredths = hundredths)
    private fun lines(terms: List<CommissionTerms>, fees: List<Charge>, paid: List<PaymentIn>) =
        CommissionEngine.lines(terms, FeeEngine.ledger(fees, paid, d("2026-12-22")).charges).map { it.on.toString() to it.amountPaise }

    @Test fun `share is taken from paid fees only`() {
        assertEquals(
            listOf("2026-10-03" to 50000L),
            lines(listOf(share("e", 2000)), listOf(fee("e", "2026-10-01"), fee("e", "2026-11-01")), listOf(pay("p", "2026-10-03", 250000))),
        )
    }

    @Test fun `part payments add up to the share of the whole fee`() {
        // 12.5% of Rs. 1,000 is Rs. 125, whatever the parts: each part alone would round up.
        val got = lines(listOf(share("e", 1250)), listOf(fee("e", "2026-10-01", 100000)),
            listOf(pay("a", "2026-10-01", 33300), pay("b", "2026-10-05", 33300), pay("c", "2026-10-09", 33400)))
        assertEquals(12500L, got.sumOf { it.second })
        assertEquals(3, got.size)
        assert(got.all { it.second % 100 == 0L })
    }

    @Test fun `a direct course of the same student adds nothing`() {
        assertEquals(
            listOf("2026-10-02" to 50000L),
            lines(listOf(share("e", 2000)), listOf(fee("e", "2026-10-01"), fee("direct", "2026-10-02")), listOf(pay("p", "2026-10-02", 500000))),
        )
    }

    @Test fun `one time comes with the first fee paid and only once`() {
        val once = CommissionTerms("e", "t", d("2026-10-01"), oncePaise = 100000)
        val fees = listOf(fee("e", "2026-10-01"), fee("e", "2026-11-01"))
        assertEquals(emptyList<Any>(), lines(listOf(once), fees, emptyList()))
        assertEquals(listOf("2026-10-04" to 100000L), lines(listOf(once), fees, listOf(pay("a", "2026-10-04", 250000), pay("b", "2026-11-04", 250000))))
    }

    @Test fun `one time stays once after a fee change, with the amount set last`() {
        val old = CommissionTerms("old", "t", d("2026-10-01"), oncePaise = 100000, onceKey = "k")
        val new = CommissionTerms("new", "t", d("2026-11-01"), oncePaise = 120000, onceKey = "k")
        assertEquals(
            listOf("2026-10-04" to 120000L),
            lines(listOf(old, new), listOf(fee("old", "2026-10-01"), fee("new", "2026-11-01")), listOf(pay("a", "2026-10-04", 250000), pay("b", "2026-11-04", 250000))),
        )
    }
}
