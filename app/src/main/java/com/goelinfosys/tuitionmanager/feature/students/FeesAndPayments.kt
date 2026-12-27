package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.data.repo.FeeHistory
import com.goelinfosys.tuitionmanager.data.repo.FeeWithPayments
import com.goelinfosys.tuitionmanager.data.repo.PaymentPart
import com.goelinfosys.tuitionmanager.data.repo.withoutEditLog
import com.goelinfosys.tuitionmanager.domain.fee.Charge
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import java.time.LocalDate

private const val FIRST_ROWS = 12

/** What the menu on a payment does. Each gets the payment id. */
class PaymentActions(val changeFee: (String) -> Unit, val correct: (String) -> Unit, val cancel: (String) -> Unit)

/** BR-29: every fee with the payments that paid it, in one card. [onChangeFee] changes one month's fee (BR-33). */
@Composable
fun FeesAndPayments(h: FeeHistory, today: LocalDate, actions: PaymentActions, canChangeFee: (Charge) -> Boolean = { false }, onChangeFee: (Charge) -> Unit = {}) {
    var all by remember { mutableStateOf(false) }
    var showCancelled by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(vertical = 8.dp).animateContentSize()) {
            val fees = if (all) h.fees else h.fees.take(FIRST_ROWS)
            if (h.advance.isEmpty() && h.fees.isEmpty()) {
                Text(stringResource(R.string.fees_none), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (h.advance.isNotEmpty()) {
                Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
                    Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.fees_advance), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(Money.rupees(h.advance.sumOf { it.paise }), style = MaterialTheme.typography.bodyMedium)
                    }
                    h.advance.forEach { PaymentLine(it, actions) }
                }
            }
            fees.forEachIndexed { i, f ->
                if (i > 0 || h.advance.isNotEmpty()) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                FeeRow(f, today, actions, if (canChangeFee(f.fee.charge)) ({ onChangeFee(f.fee.charge) }) else null)
            }
            if (h.fees.size > FIRST_ROWS) {
                TextButton(onClick = { all = !all }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (all) stringResource(R.string.fees_show_fewer) else stringResource(R.string.fees_show_all, h.fees.size))
                }
            }
            if (h.cancelled.isNotEmpty()) {
                TextButton(onClick = { showCancelled = !showCancelled }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(stringResource(if (showCancelled) R.string.fees_hide_cancelled else R.string.fees_show_cancelled, h.cancelled.size))
                }
                if (showCancelled) h.cancelled.forEach { CancelledLine(it) }
            }
        }
    }
}

@Composable
private fun FeeRow(f: FeeWithPayments, today: LocalDate, actions: PaymentActions, change: (() -> Unit)?) {
    val c = f.fee
    val later = c.charge.dueOn.isAfter(today)
    Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.charge.course, style = MaterialTheme.typography.bodyMedium)
                Text(c.charge.detail, style = MaterialTheme.typography.bodySmall)
                if (c.outstandingPaise > 0) {
                    val due = Dates.show(c.charge.dueOn)
                    Text(
                        if (c.paidPaise > 0) stringResource(R.string.fees_left_due, Money.rupees(c.outstandingPaise), due) else stringResource(R.string.fees_due, due),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (change != null) IconButton(onClick = change) {
                Icon(Icons.Default.Edit, stringResource(R.string.month_fee_change), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Text(Money.rupees(c.charge.amountPaise), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(8.dp))
            val waiting = if (later) MaterialTheme.colorScheme.primary else StatusColors.overdue
            when {
                c.charge.amountPaise == 0L -> Pill(stringResource(R.string.fees_no_fee), MaterialTheme.colorScheme.primary)
                c.outstandingPaise == 0L -> Pill(stringResource(R.string.fees_paid), StatusColors.held)
                c.paidPaise > 0 -> Pill(stringResource(R.string.fees_part_paid), waiting)
                else -> Pill(stringResource(if (later) R.string.fees_upcoming else R.string.fees_due_pill), waiting)
            }
        }
        f.paidBy.forEach { PaymentLine(it, actions) }
    }
}

private fun modeName(mode: String) = if (mode == "upi") "UPI" else mode.replaceFirstChar { it.uppercase() }

/** One payment, or the part of it that went here, with its menu (FR-35, BR-20). */
@Composable
private fun PaymentLine(part: PaymentPart, actions: PaymentActions) {
    val p = part.payment
    val amount = if (part.paise < p.amountPaise)
        stringResource(R.string.fees_part_of, Money.rupees(part.paise), Money.rupees(p.amountPaise)) else Money.rupees(p.amountPaise)
    val note = withoutEditLog(p.note)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.fees_paid_line, amount, Dates.show(LocalDate.parse(p.paidOn)), modeName(p.mode)),
                style = MaterialTheme.typography.bodySmall, color = StatusColors.held)
            if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        var menu by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.payment_options)) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.payment_change_fee)) }, onClick = { menu = false; actions.changeFee(p.id) })
                DropdownMenuItem(text = { Text(stringResource(R.string.payment_correct)) }, onClick = { menu = false; actions.correct(p.id) })
                DropdownMenuItem(text = { Text(stringResource(R.string.payment_cancel)) }, onClick = { menu = false; actions.cancel(p.id) })
            }
        }
    }
}

/** BR-36: shown above the list when a payment sits on a later month while an older one is due. */
@Composable
fun OutOfOrderNote(onFix: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(stringResource(R.string.order_note), Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onFix, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.order_fix)) }
        }
    }
}

/** BR-36: says what changes before anything does. */
@Composable
fun DateOrderDialog(dueNow: Long, dueAfter: Long, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.order_title)) },
    text = {
        Text(stringResource(R.string.order_text) + "\n\n" +
            if (dueNow == dueAfter) stringResource(R.string.order_due_same, Money.rupees(dueNow))
            else stringResource(R.string.order_due, Money.rupees(dueNow), Money.rupees(dueAfter)))
    },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.order_fix)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.order_keep)) } },
)

@Composable
private fun CancelledLine(p: PaymentEntity) {
    val note = withoutEditLog(p.note)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Text(stringResource(R.string.fees_paid_line, Money.rupees(p.amountPaise), Dates.show(LocalDate.parse(p.paidOn)), modeName(p.mode)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
        if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
