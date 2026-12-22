package com.goelinfosys.tuitionmanager.data

import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.data.repo.FeeHistory
import com.goelinfosys.tuitionmanager.data.repo.feeHistory
import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.PaymentIn
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** BR-29: fees and payments in one list, and no payment goes missing from it. */
class FeeHistoryTest {
    private val at = "2026-12-01T00:00:00Z"
    private val today = LocalDate.of(2026, 12, 22)
    private fun d(s: String) = LocalDate.parse(s)
    private fun fee(on: String) = Charge("e", "Python $on", d(on), 250000)
    private fun pay(id: String, on: String, paise: Long, cancelled: Boolean = false) = PaymentEntity(
        id = id, receiptNo = id, fy = "2026-27", seq = 1, studentId = "s", paidOn = on, amountPaise = paise,
        cancelledOn = if (cancelled) on else null, createdAt = at, updatedAt = at)

    private fun history(fees: List<Charge>, payments: List<PaymentEntity>): FeeHistory {
        val active = payments.filter { it.cancelledOn == null }.map { PaymentIn(it.id, d(it.paidOn), it.amountPaise) }
        return feeHistory(FeeEngine.ledger(fees, active, today), payments, today)
    }
    private fun FeeHistory.parts() = fees.map { f -> f.paidBy.map { it.payment.id to it.paise } }

    @Test fun `one payment over two fees shows under both, the rest is advance`() {
        val h = history(listOf(fee("2026-11-15"), fee("2026-12-15")), listOf(pay("p", "2026-12-16", 600000)))
        assertEquals(listOf(listOf("p" to 250000L), listOf("p" to 250000L)), h.parts())
        assertEquals(listOf(100000L), h.advance.map { it.paise })
    }

    @Test fun `two part payments show under one fee`() {
        val h = history(listOf(fee("2026-12-15")), listOf(pay("a", "2026-12-15", 100000), pay("b", "2026-12-20", 50000)))
        assertEquals(listOf(listOf("a" to 100000L, "b" to 50000L)), h.parts())
        assertEquals(100000L, h.fees.single().fee.outstandingPaise)
    }

    @Test fun `payment before any fee is advance, a cancelled one is kept apart`() {
        val h = history(emptyList(), listOf(pay("a", "2026-12-15", 100000), pay("x", "2026-12-10", 70000, cancelled = true)))
        assertEquals(listOf("a"), h.advance.map { it.payment.id })
        assertEquals(listOf("x"), h.cancelled.map { it.id })
    }

    @Test fun `a fee far ahead shows only once it is paid`() {
        val far = listOf(fee("2026-12-15"), fee("2027-03-15"))
        assertEquals(1, history(far, emptyList()).fees.size)
        val h = history(far, listOf(pay("p", "2026-12-16", 500000)))
        assertEquals(listOf(d("2027-03-15"), d("2026-12-15")), h.fees.map { it.fee.charge.dueOn })
    }
}
