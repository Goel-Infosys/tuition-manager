package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import com.goelinfosys.tuitionmanager.domain.fee.DueShift
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.PartMonth
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import java.time.LocalDate

/**
 * BR-24: the parent wants to pay on another date. The teacher picks the new date; the days left over before it
 * are shown with their fee, which can be changed. [after] is the start date or the last shift: the new date
 * must be later. [partOf] works out the left-over days for a date.
 */
@Composable
fun ShiftPaymentDialog(
    after: LocalDate, start: LocalDate, monthlyPaise: Long, postpaid: Boolean,
    partOf: (LocalDate) -> PartMonth?, onDismiss: () -> Unit, onSave: (DueShift) -> Unit,
) {
    var on by remember { mutableStateOf(start) }
    var typed by remember { mutableStateOf<String?>(null) } // null = the amount worked out by days
    val valid = on.isAfter(after)
    val part = if (valid) partOf(on) else null
    val paise = typed?.let(Money::toPaise)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Shift payment date") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateButton("Pays from", on, { on = it; typed = null }, Modifier.fillMaxWidth())
                if (!valid) {
                    Text("Pick a date after ${Dates.show(after)}.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                } else {
                    if (part != null) {
                        OutlinedTextField(
                            typed ?: Money.plain(part.amountPaise), { typed = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Fee for ${FeeEngine.daysText(part)} (\u20B9)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            supportingText = { Text("${part.days} ${if (part.days == 1L) "day" else "days"}, to be paid on ${Dates.show(on)}. Change the amount if you agreed on another.") },
                            isError = typed != null && paise == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        )
                    } else {
                        Text("A full month ends just before this date, so there are no extra days to charge.", style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        "Full fee of ${Money.rupees(monthlyPaise)}: first on ${Dates.show(if (postpaid) on.plusMonths(1) else on)}, " +
                            "then on the ${ordinal(on.dayOfMonth)} of every month.",
                        style = MaterialTheme.typography.bodyMedium, color = quiet,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid && (typed == null || paise != null), onClick = { onSave(DueShift(on, if (part == null) null else paise)) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
