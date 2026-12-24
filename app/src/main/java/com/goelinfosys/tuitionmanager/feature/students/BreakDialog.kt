package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.domain.fee.CourseBreak
import com.goelinfosys.tuitionmanager.domain.fee.DueShift
import com.goelinfosys.tuitionmanager.domain.fee.FeeEngine
import com.goelinfosys.tuitionmanager.domain.fee.PartMonth
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import java.time.LocalDate

/**
 * BR-25: a break, e.g. for final exams. [initial] is the break to change; its restart date may not be set yet.
 * [monthly] shows the fee part; [payDay] is the day of the month paid on before the break. When the course
 * starts again on another day, the teacher chooses whether the fee moves to it or stays on the old day, which
 * is saved as a payment date shift (BR-24).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BreakDialog(
    initial: CourseBreak, after: LocalDate, monthly: Boolean, payDay: (LocalDate) -> Int,
    partOf: (LocalDate) -> PartMonth?, onDismiss: () -> Unit, onSave: (CourseBreak, DueShift?) -> Unit,
) {
    var from by remember { mutableStateOf(initial.from) }
    var back by remember { mutableStateOf(initial.backOn ?: initial.from.plusMonths(1)) }
    var known by remember { mutableStateOf(initial.backOn != null) }
    var typed by remember { mutableStateOf(initial.partPaise?.let(Money::plain)) } // null = the amount worked out by days
    var keepDay by remember { mutableStateOf(false) }
    val fromOk = from.isAfter(after)
    val backOk = !known || back.isAfter(from)
    val part = if (monthly && fromOk) partOf(from) else null
    val paise = typed?.let(Money::toPaise)
    val oldDay = payDay(from)
    val newDay = known && monthly && back.dayOfMonth != oldDay
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Break in classes") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateButton("Break from", from, {
                    from = it; typed = null
                    if (!back.isAfter(it)) back = it.plusMonths(1)
                }, Modifier.fillMaxWidth())
                if (!fromOk) Text("Pick a date after ${Dates.show(after)}.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Restart date is known", Modifier.weight(1f))
                    Switch(known, { known = it })
                }
                if (known) {
                    DateButton("Starts again on", back, { back = it }, Modifier.fillMaxWidth())
                    if (!backOk) Text("Pick a date after the break starts.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (part != null) OutlinedTextField(
                    typed ?: Money.plain(part.amountPaise), { typed = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Fee for ${FeeEngine.daysText(part)} (\u20B9)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = { Text("${part.days} ${if (part.days == 1L) "day" else "days"} before the break. Change the amount if you agreed on another.") },
                    isError = typed != null && paise == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (newDay && backOk) {
                    Text("Monthly fee after the break", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(!keepDay, { keepDay = false }, label = { Text("From the ${ordinal(back.dayOfMonth)}") })
                        FilterChip(keepDay, { keepDay = true }, label = { Text("Stay on the ${ordinal(oldDay)}") })
                    }
                }
                Text(
                    when {
                        !monthly -> "No classes are planned during the break."
                        !known -> "No classes and no monthly fee until you set the restart date here."
                        newDay && keepDay -> "No classes and no monthly fee during the break. The days from ${Dates.show(back)} are paid on ${Dates.show(FeeEngine.nextOnDay(back, oldDay))}, then the full fee on the ${ordinal(oldDay)}."
                        else -> "No classes and no monthly fee during the break. The full fee starts again from ${Dates.show(back)}."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = fromOk && backOk && (part == null || typed == null || paise != null), onClick = {
                onSave(
                    CourseBreak(from, back.takeIf { known }, if (part == null) null else paise),
                    if (newDay && keepDay) DueShift(FeeEngine.nextOnDay(back, oldDay)) else null,
                )
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
