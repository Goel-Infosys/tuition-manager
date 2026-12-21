package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Ids
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.enrolDefaults
import com.goelinfosys.tuitionmanager.data.repo.freeStarts
import com.goelinfosys.tuitionmanager.data.repo.TuitionRepository
import com.goelinfosys.tuitionmanager.domain.schedule.ScheduleEngine
import com.goelinfosys.tuitionmanager.domain.schedule.Slot
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EnrolScreen(vm: AppViewModel, snap: Snapshot, studentId: String, enrolmentId: String?, padding: PaddingValues, done: () -> Unit) {
    val existing = enrolmentId?.let { snap.enrolmentById[it] }
    val today = Dates.today()
    val now = Dates.nowUtc()
    val current = existing?.let { e -> snap.slots.filter { it.enrolmentId == e.id && it.validTo == null } } ?: emptyList()

    // FR-68: a new course starts with the fee type, billing, fee, place and class length used most.
    val usual = remember { if (existing == null) snap.enrolDefaults() else null }
    var course by remember { mutableStateOf(existing?.let { snap.enrolmentLabel(it) } ?: "") }
    var feeType by remember { mutableStateOf(existing?.feeType ?: usual?.feeType ?: "MONTHLY") }
    var billing by remember { mutableStateOf(existing?.billing ?: usual?.billing ?: "PREPAID") }
    var amount by remember { mutableStateOf(existing?.let { Money.plain(it.amountPaise) } ?: usual?.amountPaise?.let { Money.plain(it) } ?: "") }
    var parts by remember { mutableIntStateOf(existing?.instalments ?: 1) }
    var dueDay by remember { mutableStateOf(existing?.dueDay?.toString() ?: "") }
    var chargeAbsent by remember { mutableStateOf(existing?.chargeAbsent ?: false) }
    var mode by remember { mutableStateOf(existing?.mode ?: usual?.mode ?: "home") }
    var startOn by remember { mutableStateOf(existing?.startOn?.let(LocalDate::parse) ?: today) }
    // FR-11: each class day has its own start time and length.
    var times by remember {
        mutableStateOf(
            current.associate { sl ->
                val st = LocalTime.parse(sl.startTime)
                sl.weekday to DayTime(st, java.time.Duration.between(st, LocalTime.parse(sl.endTime)).toMinutes().toInt())
            },
        )
    }
    var lastUsed by remember { mutableStateOf(times.values.lastOrNull() ?: DayTime(LocalTime.of(17, 0), usual?.minutes ?: 60)) }
    fun setDay(d: Int, t: DayTime) { times = times + (d to t); lastUsed = t }
    var auto by remember { mutableStateOf(existing?.autoAttendance ?: true) }
    var status by remember { mutableStateOf(existing?.status ?: "active") }
    var feesFrom by remember { mutableStateOf(existing?.feesFrom?.let(LocalDate::parse)) }
    var feeFrom by remember { mutableStateOf<LocalDate?>(null) }
    var saving by remember { mutableStateOf(false) }
    val failures by vm.failures.collectAsState()
    LaunchedEffect(failures) { saving = false }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf<String?>(null) } // "start", "fees" or "feeFrom"
    var pickDue by remember { mutableStateOf(false) }
    var pickTimeFor by remember { mutableStateOf<Int?>(null) }

    val others = snap.domainSlots.filter { it.enrolmentId != existing?.id }
    val clashes = times.flatMap { (d, t) -> ScheduleEngine.clashes(Slot("new", "new", d, t.start, t.end, today, null), others) }
    val amountPaise = Money.toPaise(amount)
    val amountLabel = when (feeType) { "MONTHLY" -> "Fee per month (\u20B9)"; "PER_CLASS" -> "Fee per class (\u20B9)"; else -> "Total course fee (\u20B9)" }

    Column(
        Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(course, { course = it }, label = { Text("Course or subject *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        // E7: only courses some student is (or was) enrolled in; ones left over from deleted courses are not offered.
        val inUse = snap.enrolments.map { it.courseId }.toSet()
        val suggestions = snap.courses.filter { it.id in inUse }.map { it.name }.distinct().filter { it != course && (course.isBlank() || it.contains(course, true)) }.take(6)
        if (suggestions.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            suggestions.forEach { name -> FilterChip(false, { course = name }, label = { Text(name) }) }
        }

        Text("Fee type", style = MaterialTheme.typography.labelLarge)
        Segmented(listOf("MONTHLY" to "Monthly", "FULL_COURSE" to "Full course", "PER_CLASS" to "Per class"), feeType) { feeType = it }
        Text("When is it paid?", style = MaterialTheme.typography.labelLarge)
        Segmented(listOf("PREPAID" to "Prepaid (in advance)", "POSTPAID" to "Postpaid (after)"), billing) { billing = it }

        OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("$amountLabel *") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        AnimatedVisibility(feeType == "FULL_COURSE") {
            Column {
                Text("Paid in", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 4, 6).forEach { n -> FilterChip(parts == n, { parts = n }, label = { Text(if (n == 1) "One go" else "$n parts") }) }
                }
            }
        }
        // BR-06: a monthly fee falls on the course's start date each month; there is no fixed fee day.
        // A course that already has a picked day keeps the picker so it can be cleared.
        val showDuePicker = (feeType == "MONTHLY" && existing?.dueDay != null && existing.feeType == "MONTHLY") ||
            (feeType == "PER_CLASS" && billing == "POSTPAID")
        AnimatedVisibility(feeType == "MONTHLY" && !showDuePicker) {
            Text(
                "Fee due on the start date each month (the ${ordinal(startOn.dayOfMonth)}). Classes before the start date, such as trial classes, are not charged.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(showDuePicker) {
            // Tap to pick a day from a grid; no typing needed.
            val dayNum = dueDay.toIntOrNull()
            val defaultText = if (feeType == "MONTHLY") "start date (${ordinal(startOn.dayOfMonth)})" else "1st"
            OutlinedButton(onClick = { pickDue = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Event, null)
                Text(
                    (if (feeType == "MONTHLY") "  Fee due on: " else "  Bill on: ") +
                        (dayNum?.let { ordinal(it) + if (feeType == "MONTHLY") " of each month" else " of next month" } ?: defaultText),
                )
            }
        }
        AnimatedVisibility(feeType == "PER_CLASS") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Charge when the student is absent", Modifier.weight(1f))
                Switch(chargeAbsent, { chargeAbsent = it })
            }
        }

        Text("Where", style = MaterialTheme.typography.labelLarge)
        Segmented(listOf("home" to "Student's home", "teacher_place" to "My place", "online" to "Online"), mode) { mode = it }
        AnimatedVisibility(mode == "home") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Automatic attendance")
                    Text("Marks the class when you are at the saved place during class time", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(auto, { auto = it })
            }
        }

        OutlinedButton(onClick = { pickDate = "start" }, modifier = Modifier.fillMaxWidth()) { Text("Started on ${Dates.show(startOn)}") }
        AnimatedVisibility(startOn.isBefore(today)) {
            Column {
                OutlinedButton(onClick = { pickDate = "fees" }, modifier = Modifier.fillMaxWidth()) {
                    Text("Count fees from ${Dates.show(feesFrom ?: startOn)}")
                }
                Text(
                    "Already studying with you? Pick the first month not yet paid. Fees before that date are treated as settled.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Text("Class days", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { d ->
                FilterChip(d in times, { if (d in times) times = times - d else setDay(d, lastUsed) },
                    label = { Text(dayName(d)) })
            }
        }
        if (times.isNotEmpty()) Text(
            "Set the time and length for each day. A new day copies the last one you set.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        times.toSortedMap().forEach { (d, t) ->
            // U6: wraps onto a second line on narrow phones or large text instead of squeezing.
            FlowRow(Modifier.fillMaxWidth().animateContentSize(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(dayName(d), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(44.dp))
                OutlinedButton(onClick = { pickTimeFor = d }) { Icon(Icons.Default.Schedule, null); Text(" ${Dates.showTime(t.start)}") }
                DurationPicker(t.minutes) { setDay(d, t.copy(minutes = it)) }
                Text("to ${Dates.showTime(t.end)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // FR-68: free times on this day, near the hours you usually teach.
            val free = remember(d, t.minutes, snap.slots) { snap.freeStarts(d, t.minutes, existing?.id) }
            if (free.isNotEmpty() && t.start !in free && (existing == null || clashes.any { it.weekday == d })) {
                FlowRow(Modifier.padding(start = 52.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text("Free:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically))
                    free.forEach { f ->
                        SuggestionChip(onClick = { setDay(d, t.copy(start = f)) }, label = { Text(Dates.showTime(f)) })
                    }
                }
            }
        }
        // D11: a class must end the same day; one running past midnight would break the timetable.
        val pastMidnight = times.values.any { it.start.toSecondOfDay() + it.minutes * 60 > 24 * 3600 }
        if (pastMidnight) {
            Text("A class must end by midnight. Choose an earlier start or a shorter class.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        AnimatedVisibility(clashes.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = StatusColors.overdue.copy(alpha = 0.1f))) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = StatusColors.overdue)
                    Text(" Clashes with " + clashes.mapNotNull { snap.studentFor(it.enrolmentId)?.name }.distinct().joinToString(),
                        color = StatusColors.overdue)
                }
            }
        }
        // BR-18: a new fee (or how it is charged) applies from a date; earlier months keep the old one.
        val feeChanged = existing != null && existing.status == "active" && status == "active" && existing.feeType != "FULL_COURSE" && (
            existing.amountPaise != amountPaise || existing.feeType != feeType || existing.billing != billing ||
                existing.dueDay != dueDay.toIntOrNull()?.coerceIn(1, 31) || existing.chargeAbsent != chargeAbsent
            )
        AnimatedVisibility(feeChanged) {
            Column {
                OutlinedButton(onClick = { pickDate = "feeFrom" }, modifier = Modifier.fillMaxWidth()) {
                    Text("New fee applies from ${Dates.show(feeFrom ?: today)}")
                }
                Text(
                    "Months before this date keep the old fee. Pick the first month the new fee is for.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (existing != null) {
            Text("Status", style = MaterialTheme.typography.labelLarge)
            Segmented(listOf("active" to "Active", "completed" to "Completed", "left" to "Stopped"), status) { status = it }
            // BR-17: starting a stopped course again does not charge the break.
            AnimatedVisibility(existing.status != "active" && status == "active") {
                Text(
                    "This course starts again from today (or the start date above, if later). The months it was stopped are not charged.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Button(
            enabled = !saving && !pastMidnight && course.isNotBlank() && amountPaise != null && amountPaise > 0,
            onClick = {
                saving = true
                val e = (existing ?: EnrolmentEntity(id = Ids.new(), studentId = studentId, courseId = "", feeType = feeType,
                    amountPaise = 0, startOn = startOn.toString(), createdAt = now, updatedAt = now)).copy(
                    feeType = feeType, billing = billing, amountPaise = amountPaise ?: 0, instalments = if (feeType == "FULL_COURSE") parts else 1,
                    dueDay = dueDay.toIntOrNull()?.coerceIn(1, 31)?.takeIf { feeType != "MONTHLY" || showDuePicker }, chargeAbsent = chargeAbsent, mode = mode,
                    startOn = startOn.toString(), status = status, autoAttendance = auto,
                    feesFrom = feesFrom?.takeIf { it.isAfter(startOn) }?.toString(),
                    endOn = if (status != "active") (existing?.endOn ?: today.toString()) else null,
                )
                vm.saveEnrolment(e, course.trim(), times.toSortedMap().map { (d, t) -> TuitionRepository.SlotInput(d, t.start, t.end) },
                    feeFrom.takeIf { feeChanged }, done)
            },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
        ) { Text("Save") }
        // D3: a course added by mistake can be removed with its classes and charges. Payments stay.
        if (existing != null) {
            TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete this course", color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this course?") },
            text = {
                Text("Its class days, marked classes and fees are removed. Payments stay with the student. " +
                    "Use this only for a course added by mistake; to end a real course, set its status to Completed or Stopped.")
            },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; saving = true; vm.deleteEnrolment(existing.id, done) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }

    pickDate?.let { which ->
        val initial = when (which) { "start" -> startOn; "feeFrom" -> feeFrom ?: today; else -> feesFrom ?: startOn }
        val state = rememberDatePickerState(initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        when (which) { "start" -> startOn = d; "feeFrom" -> feeFrom = d; else -> feesFrom = d }
                    }
                    pickDate = null
                }) { Text("OK") }
            },
        ) { DatePicker(state) }
    }
    if (pickDue) {
        AlertDialog(
            onDismissRequest = { pickDue = false },
            title = { Text(if (feeType == "MONTHLY") "Fee due on" else "Bill on (next month)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(dueDay.isEmpty(), { dueDay = ""; pickDue = false },
                        label = { Text(if (feeType == "MONTHLY") "Start date (${ordinal(startOn.dayOfMonth)})" else "1st (default)") })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (1..31).forEach { n ->
                            FilterChip(dueDay == n.toString(), { dueDay = n.toString(); pickDue = false },
                                label = { Text("$n", modifier = Modifier.width(22.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) })
                        }
                    }
                    Text("In shorter months, 29 to 31 fall on the last day.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { pickDue = false }) { Text("Close") } },
        )
    }
    pickTimeFor?.let { d ->
        val t = times[d] ?: lastUsed
        val state = rememberTimePickerState(t.start.hour, t.start.minute, false)
        AlertDialog(
            onDismissRequest = { pickTimeFor = null },
            confirmButton = { TextButton(onClick = { setDay(d, t.copy(start = LocalTime.of(state.hour, state.minute))); pickTimeFor = null }) { Text("OK") } },
            text = { TimePicker(state) },
        )
    }
}

data class DayTime(val start: LocalTime, val minutes: Int) {
    val end: LocalTime get() = start.plusMinutes(minutes.toLong())
}

private fun ordinal(n: Int) = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

private fun dayName(d: Int) = DayOfWeek.of(d).getDisplayName(TextStyle.SHORT, Locale.ENGLISH)

private fun durationLabel(m: Int) = when {
    m < 60 -> "${m}m"
    m % 60 == 0 -> "${m / 60}h"
    else -> "${m / 60}h ${m % 60}m"
}

@Composable
private fun DurationPicker(minutes: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text(durationLabel(minutes)) }
        DropdownMenu(open, { open = false }) {
            listOf(30, 45, 60, 75, 90, 120, 150, 180).forEach { m ->
                DropdownMenuItem(text = { Text(durationLabel(m)) }, onClick = { onPick(m); open = false })
            }
        }
    }
}

@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, (k, v) ->
            SegmentedButton(
                selected = selected == k, onClick = { onSelect(k) },
                shape = SegmentedButtonDefaults.itemShape(i, options.size),
                // No tick icon: the fill already shows the choice, and long labels like "Student's home" fit.
                icon = {},
            ) { Text(v, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
        }
    }
}
