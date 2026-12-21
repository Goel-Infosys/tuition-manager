package com.goelinfosys.tuitionmanager.feature.fees

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.PaymentEntity
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import java.time.LocalDate

/** FR-35: correct a receipt with a reason. The number stays, so the date stays in the same financial year. */
@Composable
fun EditPaymentDialog(p: PaymentEntity, onDismiss: () -> Unit, onSave: (Long, String, LocalDate, String, String) -> Unit) {
    var amount by remember { mutableStateOf(Money.plain(p.amountPaise)) }
    var mode by remember { mutableStateOf(p.mode) }
    var on by remember { mutableStateOf(LocalDate.parse(p.paidOn)) }
    var reason by remember { mutableStateOf("") }
    val paise = Money.toPaise(amount)
    val sameYear = Dates.financialYear(on) == p.fy
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Correct receipt ${p.receiptNo}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (\u20B9)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amount.isNotEmpty() && paise == null)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("cash" to "Cash", "upi" to "UPI", "bank" to "Bank").forEach { (k, v) -> FilterChip(mode == k, { mode = k }, label = { Text(v) }) }
                }
                DateButton("Paid on", on, { on = it }, Modifier.fillMaxWidth(), latest = Dates.today())
                if (!sameYear) Text("The date must stay in financial year ${p.fy}. For another year, cancel this receipt and record the payment again.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                OutlinedTextField(reason, { reason = it }, label = { Text("Reason *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("The reason and the old values are kept on the receipt.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(paise!!, mode, on, p.note.lines().filterNot { it.startsWith("Edited ") }.joinToString("\n"), reason.trim()) },
                enabled = paise != null && paise > 0 && sameYear && reason.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
