package com.goelinfosys.tuitionmanager.data.repo

import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.domain.fee.ChargeStatus
import com.goelinfosys.tuitionmanager.domain.fee.Ledger
import java.time.LocalDate

/** [paise] of a payment that went to one fee, or that no fee has used yet. */
data class PaymentPart(val payment: PaymentEntity, val paise: Long)

data class FeeWithPayments(val fee: ChargeStatus, val paidBy: List<PaymentPart>)

/** BR-29: a student's fees and payments as one list. Every payment is in it at least once. */
data class FeeHistory(
    /** Money no fee has used yet, newest payment first. */
    val advance: List<PaymentPart>,
    /** Fees up to a month ahead, and later ones already paid for, newest first. */
    val fees: List<FeeWithPayments>,
    val cancelled: List<PaymentEntity>,
)

/** BR-29. [payments] are one student's payments, cancelled ones too. */
fun feeHistory(ledger: Ledger, payments: List<PaymentEntity>, today: LocalDate): FeeHistory {
    val byId = payments.associateBy { it.id }
    val used = mutableMapOf<String, Long>()
    val fees = ledger.charges.map { c ->
        val parts = c.paidBy.groupBy { it.paymentId }.mapNotNull { (id, list) ->
            val paise = list.sumOf { it.amountPaise }
            used[id] = (used[id] ?: 0) + paise
            byId[id]?.let { PaymentPart(it, paise) }
        }
        FeeWithPayments(c, parts)
    }
    val (cancelled, active) = payments.partition { it.cancelledOn != null }
    return FeeHistory(
        advance = active.map { PaymentPart(it, it.amountPaise - (used[it.id] ?: 0)) }.filter { it.paise > 0 }.sortedByDescending { it.payment.paidOn },
        fees = fees.filter { !it.fee.charge.dueOn.isAfter(today.plusDays(31)) || it.paidBy.isNotEmpty() }.reversed(),
        cancelled = cancelled.sortedByDescending { it.paidOn },
    )
}
