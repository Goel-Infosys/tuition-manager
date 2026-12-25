package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository.SlotInput
import com.goelinfosys.tuitionmanager.data.repo.freeStarts
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.domain.schedule.WeekGrid
import com.goelinfosys.tuitionmanager.domain.schedule.WeeklyClass
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private fun dayName(d: Int, style: TextStyle = TextStyle.SHORT) = DayOfWeek.of(d).getDisplayName(style, Locale.ENGLISH)

/** Regular class days of a course, as saved now. */
private fun Snapshot.weeklySlots(enrolmentId: String): List<SlotInput> = slots.filter { it.enrolmentId == enrolmentId && it.validTo == null }
    .map { SlotInput(it.weekday, LocalTime.parse(it.startTime), LocalTime.parse(it.endTime)) }

private fun minutesOf(s: SlotInput): Int =
    ((s.end.toSecondOfDay() - s.start.toSecondOfDay()) / 60).let { if (it <= 0) it + WeekGrid.MINUTES_IN_DAY else it }

/** FR-80: change the day, time or length of one regular class, or remove it. */
@Composable
internal fun ChangeWeeklyClassDialog(
    vm: AppViewModel, snap: Snapshot, week: Map<Int, List<WeeklyClass>>, c: WeeklyClass, openStudent: (String) -> Unit, onDismiss: () -> Unit,
) {
    val student = snap.studentFor(c.enrolmentId)
    val editId = c.editId
    val old = SlotInput(c.weekday, c.start, c.end)
    var day by remember { mutableStateOf(c.weekday) }
    var start by remember { mutableStateOf(c.start) }
    var minutes by remember { mutableStateOf(minutesOf(old)) }
    var removing by remember { mutableStateOf(false) }
    var oneDate by remember { mutableStateOf(editId == null) }
    if (removing && editId != null) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.week_remove_title)) },
            text = { Text(stringResource(R.string.week_remove_text, student?.name.orEmpty(), dayName(c.weekday, TextStyle.FULL))) },
            confirmButton = {
                TextButton(onClick = { vm.changeWeek(editId, old, emptyList()); onDismiss() }) {
                    Text(stringResource(R.string.week_remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { removing = false }) { Text(stringResource(R.string.week_cancel)) } },
        )
        return
    }
    val taken = if (editId == null) emptySet() else snap.weeklySlots(editId).map { it.weekday }.toSet() - c.weekday
    val new = SlotInput(day, start, start.plusMinutes(minutes.toLong()))
    val fits = endsByMidnight(start, minutes)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(student?.name ?: stringResource(R.string.week_change_title), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    listOfNotNull(snap.enrolmentById[c.enrolmentId]?.let { snap.enrolmentLabel(it) }, weeklyNote(c)).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (editId != null) ScopeSwitch(oneDate) { oneDate = it } else Text(stringResource(R.string.week_ending_note))
                if (oneDate) ComingDates(vm, snap, c)
                else if (editId != null) {
                    DayChips(setOf(day), taken) { day = it }
                    TimeAndLength(start, minutes, { start = it }, { minutes = it })
                    Warnings(snap, week, setOf(day), start, minutes, fits) { it.editId == editId }
                    Text(stringResource(R.string.week_every_week_note), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    if (student != null) TextButton(onClick = { onDismiss(); openStudent(student.id) }) { Text(stringResource(R.string.week_open_student)) }
                    if (editId != null && !oneDate) TextButton(onClick = { removing = true }) {
                        Text(stringResource(R.string.week_remove), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            if (oneDate) TextButton(onClick = onDismiss) { Text(stringResource(R.string.week_date_done)) }
            else if (editId != null) TextButton(onClick = { vm.changeWeek(editId, old, listOf(new)); onDismiss() }, enabled = fits && new != old) {
                Text(stringResource(R.string.week_save))
            }
        },
        dismissButton = { if (!oneDate) TextButton(onClick = onDismiss) { Text(stringResource(R.string.week_cancel)) } },
    )
}

@Composable
private fun ScopeSwitch(oneDate: Boolean, onChange: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to R.string.week_scope_every, true to R.string.week_scope_date).forEachIndexed { i, (value, label) ->
            SegmentedButton(oneDate == value, { onChange(value) }, SegmentedButtonDefaults.itemShape(i, 2)) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

/** FR-81: the next dates of this class. Move or call off one of them; the other weeks stay as they are. */
@Composable
private fun ComingDates(vm: AppViewModel, snap: Snapshot, c: WeeklyClass) {
    val today = Dates.today()
    val dates = remember(snap, c, today) { snap.comingDates(c, today) }
    var moving by remember { mutableStateOf<DayClass?>(null) }
    if (dates.isEmpty()) Text(stringResource(R.string.week_date_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
    dates.forEach { (on, now) ->
        val state = when {
            now.status == "held" -> stringResource(R.string.week_date_held)
            now.status == "absent" -> stringResource(R.string.week_date_absent)
            now.status == "cancelled" -> stringResource(R.string.week_date_off)
            now.movedFrom != null -> stringResource(R.string.week_date_moved, Dates.showWeekdayShort(now.on), Dates.showTime(now.start))
            else -> null
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Dates.showWeekdayShort(on), style = MaterialTheme.typography.titleSmall)
                if (state != null) Text(state, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state == null) {
                TextButton(onClick = { moving = now }) { Text(stringResource(R.string.week_date_move)) }
                TextButton(onClick = { vm.mark(now, "cancelled") }) { Text(stringResource(R.string.week_date_off)) }
            } else if (now.status == "cancelled") {
                TextButton(onClick = { vm.unmark(now) }) { Text(stringResource(R.string.week_date_undo)) }
            } else if (now.status == null) {
                TextButton(onClick = { vm.undoMove(now) }) { Text(stringResource(R.string.week_date_undo)) }
            }
        }
    }
    moving?.let { dc ->
        MoveClassDialog(dc.on, dc.start, onDismiss = { moving = null }) { on, at -> moving = null; vm.reschedule(dc, on, at) }
    }
}

/** FR-80: add a regular class to a running course, on one or more days at the same time. */
@Composable
internal fun AddWeeklyClassDialog(
    vm: AppViewModel, snap: Snapshot, week: Map<Int, List<WeeklyClass>>, weekday: Int, at: LocalTime?, onDismiss: () -> Unit,
) {
    val courses = remember(snap) { snap.enrolments.filter { it.status == "active" }.sortedBy { snap.studentFor(it.id)?.name.orEmpty().lowercase() } }
    var picked by remember { mutableStateOf<EnrolmentEntity?>(null) }
    var days by remember { mutableStateOf(setOf(weekday)) }
    var minutes by remember { mutableStateOf(60) }
    var start by remember {
        // Without a tapped time: the free time nearest to 5 PM.
        mutableStateOf(at ?: snap.freeStarts(weekday, 60, null).minByOrNull { abs(it.toSecondOfDay() - 17 * 3600) } ?: LocalTime.of(17, 0))
    }
    val taken = picked?.let { e -> snap.weeklySlots(e.id).map { it.weekday }.toSet() }.orEmpty()
    val chosen = days - taken
    val fits = endsByMidnight(start, minutes)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.week_add_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CoursePicker(snap, courses, picked) { e ->
                    picked = e
                    // Start from the length of this course's usual class.
                    snap.weeklySlots(e.id).firstOrNull()?.let { minutes = minutesOf(it) }
                }
                DayChips(chosen, taken) { d -> days = if (d in days) days - d else days + d }
                TimeAndLength(start, minutes, { start = it }, { minutes = it })
                Warnings(snap, week, chosen, start, minutes, fits) { false }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    picked?.let { e -> vm.changeWeek(e.id, null, chosen.sorted().map { SlotInput(it, start, start.plusMinutes(minutes.toLong())) }) }
                    onDismiss()
                },
                enabled = picked != null && chosen.isNotEmpty() && fits,
            ) { Text(stringResource(R.string.week_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.week_cancel)) } },
    )
}

private fun endsByMidnight(start: LocalTime, minutes: Int) = start.toSecondOfDay() / 60 + minutes <= WeekGrid.MINUTES_IN_DAY

@Composable
private fun CoursePicker(snap: Snapshot, courses: List<EnrolmentEntity>, picked: EnrolmentEntity?, onPick: (EnrolmentEntity) -> Unit) {
    var open by remember { mutableStateOf(false) }
    fun label(e: EnrolmentEntity) = "${snap.studentFor(e.id)?.name.orEmpty()} · ${snap.enrolmentLabel(e)}"
    Box {
        OutlinedButton(onClick = { open = true }, Modifier.fillMaxWidth()) {
            Text(picked?.let { label(it) } ?: stringResource(R.string.week_pick_course), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown, null)
        }
        DropdownMenu(open, { open = false }) {
            courses.forEach { e -> DropdownMenuItem(text = { Text(label(e)) }, onClick = { onPick(e); open = false }) }
        }
    }
}

/** Days the course already has are switched off: a course has one class a day (FR-11). */
@Composable
private fun DayChips(selected: Set<Int>, taken: Set<Int>, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..7).forEach { d -> FilterChip(d in selected, { onPick(d) }, label = { Text(dayName(d)) }, enabled = d !in taken) }
    }
}

@Composable
private fun TimeAndLength(start: LocalTime, minutes: Int, onStart: (LocalTime) -> Unit, onMinutes: (Int) -> Unit) {
    TimeButton(stringResource(R.string.week_starts), start, onStart, Modifier.fillMaxWidth())
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (lengths + minutes).distinct().sorted().forEach { m -> FilterChip(minutes == m, { onMinutes(m) }, label = { Text(lengthLabel(m)) }) }
    }
}

/** FR-12: a clash is a warning, not a block. Running past midnight is not allowed. */
@Composable
private fun Warnings(
    snap: Snapshot, week: Map<Int, List<WeeklyClass>>, days: Set<Int>, start: LocalTime, minutes: Int, fits: Boolean, own: (WeeklyClass) -> Boolean,
) {
    if (!fits) {
        Text(stringResource(R.string.week_midnight), color = MaterialTheme.colorScheme.error)
        return
    }
    val from = start.toSecondOfDay() / 60
    val clashes = days.sorted().flatMap { d -> week.getValue(d).filter { !own(it) && WeekGrid.overlaps(it, from, from + minutes) } }
    if (clashes.isNotEmpty()) Text(
        stringResource(R.string.week_clash, clashes.map { "${snap.studentFor(it.enrolmentId)?.name.orEmpty()} (${dayName(it.weekday)})" }.distinct().joinToString()),
        color = MaterialTheme.colorScheme.error,
    )
}
