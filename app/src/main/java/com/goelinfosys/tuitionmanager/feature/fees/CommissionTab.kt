package com.goelinfosys.tuitionmanager.feature.fees

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.CommissionPaymentEntity
import com.goelinfosys.tuitionmanager.data.repo.TutorialAccount
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.AnimatedMoney
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import java.time.LocalDate

/** FR-77: what the teacher owes each tutorial. Tap a tutorial to see the students and payments behind it. */
@Composable
internal fun CommissionTab(vm: AppViewModel, accounts: List<TutorialAccount>, bottom: Dp) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var pay by remember { mutableStateOf<TutorialAccount?>(null) }
    var remove by remember { mutableStateOf<CommissionPaymentEntity?>(null) }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant

    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.padding(bottom = 8.dp)) {
                Text("Commission to pay", style = MaterialTheme.typography.labelLarge, color = soft)
                AnimatedMoney(accounts.sumOf { it.balancePaise.coerceAtLeast(0) })
            }
        }
        items(accounts, key = { it.tutorial.id }) { a ->
            Card(onClick = { open = if (open == a.tutorial.id) null else a.tutorial.id }, modifier = Modifier.fillMaxWidth().animateItem(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(a.tutorial.name, style = MaterialTheme.typography.titleMedium)
                            Text("Total ${Money.rupees(a.earnedPaise)} \u00B7 paid ${Money.rupees(a.paidPaise)}", style = MaterialTheme.typography.bodySmall, color = soft)
                            if (a.balancePaise < 0) Text("${Money.rupees(-a.balancePaise)} paid in advance", style = MaterialTheme.typography.bodySmall, color = soft)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (a.balancePaise > 0) Text(Money.rupees(a.balancePaise), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { pay = a }) { Text("Pay") }
                        }
                    }
                    AnimatedVisibility(open == a.tutorial.id) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            HorizontalDivider()
                            if (a.byStudent.isEmpty()) Text("Nothing yet. Commission is added when a student pays.", style = MaterialTheme.typography.bodySmall, color = soft)
                            a.byStudent.forEach { (name, paise) ->
                                Row { Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text(Money.rupees(paise), style = MaterialTheme.typography.bodyMedium) }
                            }
                            if (a.payments.isNotEmpty()) HorizontalDivider()
                            a.payments.forEach { p ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Paid ${Money.rupees(p.amountPaise)} \u00B7 ${Dates.show(LocalDate.parse(p.onDate))} \u00B7 ${p.mode.uppercase()}",
                                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = soft)
                                    TextButton(onClick = { remove = p }) { Text("Remove") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    pay?.let { a ->
        PayCommissionDialog(a, onDismiss = { pay = null }) { amount, mode, on -> vm.payCommission(a.tutorial.id, amount, mode, on); pay = null }
    }
    remove?.let { p ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("Remove this payment?") },
            text = { Text("${Money.rupees(p.amountPaise)} paid on ${Dates.show(LocalDate.parse(p.onDate))} will count as not paid.") },
            confirmButton = { TextButton(onClick = { vm.removeCommissionPayment(p.id); remove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Keep") } },
        )
    }
}

@Composable
private fun PayCommissionDialog(a: TutorialAccount, onDismiss: () -> Unit, onSave: (Long, String, LocalDate) -> Unit) {
    var amount by remember { mutableStateOf(if (a.balancePaise > 0) Money.plain(a.balancePaise) else "") }
    var mode by remember { mutableStateOf("cash") }
    var on by remember { mutableStateOf(Dates.today()) }
    val paise = Money.toPaise(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay ${a.tutorial.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (\u20B9)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amount.isNotEmpty() && paise == null)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("cash" to "Cash", "upi" to "UPI", "bank" to "Bank").forEach { (k, v) -> FilterChip(mode == k, { mode = k }, label = { Text(v) }) }
                }
                DateButton("Paid on", on, { on = it }, Modifier.fillMaxWidth(), latest = Dates.today())
            }
        },
        confirmButton = { TextButton(onClick = { onSave(paise!!, mode, on) }, enabled = paise != null && paise > 0) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
