package com.goelinfosys.tuitionmanager.feature.fees

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import java.time.Instant
import java.time.ZoneOffset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.ui.AppViewModel

/** FR-31: record a payment in a few taps. Cash is the default. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaymentSheet(vm: AppViewModel, snap: Snapshot, studentId: String, suggestedPaise: Long, onDismiss: () -> Unit) {
    val st = snap.studentById[studentId] ?: return
    var amount by remember { mutableStateOf(if (suggestedPaise > 0) Money.plain(suggestedPaise) else "") }
    var mode by remember { mutableStateOf("cash") }
    var note by remember { mutableStateOf("") }
    var paidOn by remember { mutableStateOf(Dates.today()) }
    var pickDate by remember { mutableStateOf(false) }
    // D2: one tap, one receipt. The button stays off while the payment is being saved.
    var saving by remember { mutableStateOf(false) }
    val failures by vm.failures.collectAsState()
    LaunchedEffect(failures) { saving = false }
    val paise = Money.toPaise(amount)
    // BR-20: which fee this payment is for. Starts on the oldest unpaid fee; the teacher can change it.
    val today = Dates.today()
    val ledger = remember(snap, studentId) { snap.ledgerFor(studentId, today) }
    val open = ledger.charges.filter { it.outstandingPaise > 0 && !it.charge.dueOn.isAfter(today.plusDays(62)) }
    // BR-31: with nothing due, a payment is for the course without a fixed fee, if there is one.
    val notFixed = remember(snap, studentId) { snap.notFixedCourses(studentId) }
    val hasFixedFee = snap.hasFixedFee(studentId)
    var paidFor by remember { mutableStateOf(notFixed.firstOrNull()?.takeIf { ledger.duePaise == 0L }?.let { PaidFor(it.id, today) }) }
    val openCourse = notFixed.firstOrNull { it.id == paidFor?.enrolmentId }
    val canChoose = open.isNotEmpty() || notFixed.size + (if (hasFixedFee) 1 else 0) > 1
    var pickFor by remember { mutableStateOf(false) }
    val covers = if (paise != null && paise > 0)
        snap.previewCovers(studentId, paise, paidOn, paidFor?.enrolmentId, paidFor?.period, today) else emptyList()
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Payment from ${st.name}", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (\u20B9)") },
                singleLine = true, textStyle = MaterialTheme.typography.headlineSmall, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("cash" to "Cash", "upi" to "UPI", "bank" to "Bank").forEach { (k, v) -> FilterChip(mode == k, { mode = k }, label = { Text(v) }) }
            }
            // Older payments: tap to pick the real date (FR-31).
            OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.CalendarMonth, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (paidOn == Dates.today()) "Paid today · tap to change date" else "Paid on ${Dates.show(paidOn)} · change")
            }
            if (amount.isNotEmpty() && paise == null) {
                Text("Enter an amount up to \u20B91,00,00,000", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            // BR-20: show which fee(s) this payment will pay, and let the teacher choose another.
            OutlinedButton(onClick = { pickFor = true }, modifier = Modifier.fillMaxWidth(), enabled = canChoose) {
                Text(
                    when {
                        openCourse != null -> stringResource(if (canChoose) R.string.paid_for_course_change else R.string.paid_for_course, snap.enrolmentLabel(openCourse))
                        open.isEmpty() -> "No fee due yet · kept as advance"
                        covers.isEmpty() -> "Paid for: oldest unpaid fee · change"
                        else -> "Pays ${coversText(covers)}\nTap to change"
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (paise != null && paise > 0 && open.isNotEmpty() && openCourse == null && covers.sumOf { it.second } < paise) {
                Text("${Money.rupees(paise - covers.sumOf { it.second })} more than the fees listed: kept as advance",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = { saving = true; vm.recordPayment(studentId, paise!!, mode, paidOn, note.trim(), paidFor?.enrolmentId, paidFor?.period, onDismiss) },
                enabled = !saving && paise != null && paise > 0,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                contentPadding = PaddingValues(16.dp),
            ) { Text("Save payment") }
        }
        if (pickFor) {
            PaidForDialog("Paid for", open, paidFor, onDismiss = { pickFor = false },
                openCourses = notFixed.map { PaidFor(it.id, today) to snap.enrolmentLabel(it) }, oldestFirst = hasFixedFee) { paidFor = it; pickFor = false }
        }
        // Opened from inside the sheet so the calendar shows on top of it, not behind.
        if (pickDate) {
            // Old payments can be entered with their real date (FR-31). Future dates are not allowed.
            val state = rememberDatePickerState(
                initialSelectedDateMillis = paidOn.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
                selectableDates = object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) =
                        !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isAfter(Dates.today())
                },
            )
            DatePickerDialog(
                onDismissRequest = { pickDate = false },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { paidOn = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        pickDate = false
                    }) { Text("OK") }
                },
            ) { DatePicker(state) }
        }
    }
}
