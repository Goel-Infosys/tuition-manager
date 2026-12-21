package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import java.time.LocalDate
import java.time.LocalTime

/** A button that shows a time and opens a clock to change it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeButton(label: String, value: LocalTime, onChange: (LocalTime) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Icon(Icons.Default.Schedule, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("$label: ${Dates.showTime(value)}")
    }
    if (open) {
        val state = rememberTimePickerState(value.hour, value.minute, false)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { onChange(LocalTime.of(state.hour, state.minute)); open = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
}

private val lengths = listOf(30, 45, 60, 75, 90, 120, 150, 180)

private fun lengthLabel(m: Int) = if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} h" else "${m / 60} h ${m % 60} min"

/** D16: move one class to another day or time. */
@Composable
fun MoveClassDialog(from: LocalDate, start: LocalTime, onDismiss: () -> Unit, onMove: (LocalDate, LocalTime) -> Unit) {
    var day by remember { mutableStateOf(from) }
    var time by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move this class") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("It shows as moved on ${Dates.show(from)}, and as a class on the new day. Moved classes are not charged twice.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DateButton("Day", day, { day = it }, Modifier.fillMaxWidth())
                TimeButton("Time", time, { time = it }, Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onMove(day, time) }, enabled = day != from || time != start) { Text("Move") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** D15: add an extra class for one of the running courses. */
@Composable
fun ExtraClassDialog(snap: Snapshot, day: LocalDate, onDismiss: () -> Unit, onAdd: (String, LocalDate, LocalTime, LocalTime) -> Unit) {
    val courses = snap.enrolments.filter { it.status == "active" }
        .sortedBy { snap.studentFor(it.id)?.name ?: "" }
    var picked by remember { mutableStateOf(courses.firstOrNull()?.id) }
    var on by remember { mutableStateOf(day) }
    var start by remember { mutableStateOf(LocalTime.of(17, 0)) }
    var minutes by remember { mutableStateOf(60) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add extra class") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (courses.isEmpty()) Text("Add a course to a student first.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    courses.forEach { e ->
                        FilterChip(picked == e.id, {
                            picked = e.id
                            // Start from the length of this course's usual class.
                            snap.slots.firstOrNull { it.enrolmentId == e.id && it.validTo == null }?.let {
                                minutes = java.time.Duration.between(LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)).toMinutes().toInt()
                                start = LocalTime.parse(it.startTime)
                            }
                        }, label = { Text("${snap.studentFor(e.id)?.name ?: "?"} · ${snap.enrolmentLabel(e)}", maxLines = 1) })
                    }
                }
                DateButton("Day", on, { on = it }, Modifier.fillMaxWidth())
                TimeButton("Starts", start, { start = it }, Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lengths.forEach { m -> FilterChip(minutes == m, { minutes = m }, label = { Text(lengthLabel(m)) }) }
                }
                val late = start.toSecondOfDay() + minutes * 60 > 24 * 3600
                if (late) Text("A class must end by midnight.", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            val ok = picked != null && start.toSecondOfDay() + minutes * 60 <= 24 * 3600
            TextButton(onClick = { onAdd(picked!!, on, start, start.plusMinutes(minutes.toLong())) }, enabled = ok) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
