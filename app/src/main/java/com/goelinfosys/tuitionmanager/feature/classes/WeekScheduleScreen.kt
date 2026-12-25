package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.domain.schedule.WeeklyClass
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.components.Pill
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** What the dialog is open for: a class to change, or a new one on a day. */
private sealed interface WeekEdit {
    data class Change(val item: WeeklyClass) : WeekEdit
    data class Add(val weekday: Int) : WeekEdit
}

/** FR-78, FR-80: the regular week, one card per day. Tap a class to change it, + on a day to add one. */
@Composable
internal fun WeekSchedule(vm: AppViewModel, snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    val today = Dates.today()
    val week = remember(snap, today) { snap.regularWeek(today) }
    var edit by remember { mutableStateOf<WeekEdit?>(null) }
    if (snap.enrolments.none { it.status == "active" } && week.values.all { it.isEmpty() }) {
        EmptyState(Icons.Default.CalendarMonth, stringResource(R.string.week_empty_title), stringResource(R.string.week_empty_hint))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(stringResource(R.string.week_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(week.entries.toList(), key = { it.key }) { (day, classes) ->
            DayCard(DayOfWeek.of(day), DayOfWeek.of(day) == today.dayOfWeek, classes, snap, onAdd = { edit = WeekEdit.Add(day) }) { edit = WeekEdit.Change(it) }
        }
    }
    when (val e = edit) {
        is WeekEdit.Change -> ChangeWeeklyClassDialog(vm, snap, week, e.item, openStudent) { edit = null }
        is WeekEdit.Add -> AddWeeklyClassDialog(vm, snap, week, e.weekday) { edit = null }
        null -> Unit
    }
}

@Composable
private fun DayCard(
    day: DayOfWeek, isToday: Boolean, classes: List<WeeklyClass>, snap: Snapshot, onAdd: () -> Unit, onClass: (WeeklyClass) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val name = day.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        border = if (isToday) BorderStroke(1.5.dp, colors.primary) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, color = if (isToday) colors.primary else colors.onSurface)
            if (isToday) Pill(stringResource(R.string.week_today), colors.primary)
            Text(
                if (classes.isEmpty()) stringResource(R.string.week_free) else "", Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
            IconButton(onClick = onAdd) { Icon(Icons.Default.Add, stringResource(R.string.week_add_on, name), tint = colors.primary) }
        }
        classes.forEach { c ->
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant)
            WeeklyRow(c, snap) { onClass(c) }
        }
    }
}

@Composable
private fun WeeklyRow(c: WeeklyClass, snap: Snapshot, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val today = Dates.today()
    // FR-81: the class of the next seven days, when only that one is off or moved.
    val next = remember(snap, c, today) { snap.comingDates(c, today, count = 1, weeks = 1).firstOrNull() }
    val changed = when {
        next?.now?.status == "cancelled" -> stringResource(R.string.week_off_on, Dates.showShort(next.on))
        next?.now?.movedFrom != null -> stringResource(R.string.week_moved_on, Dates.showShort(next.on))
        else -> null
    }
    // A class that is not running now is there, but quieter.
    val quiet = c.onBreak || c.from != null
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(14.dp, 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(min = 68.dp)) {
            Text(Dates.showTime(c.start), style = MaterialTheme.typography.labelLarge, color = if (quiet) colors.onSurfaceVariant else colors.primary)
            Text(Dates.showTime(c.end), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(
                snap.studentFor(c.enrolmentId)?.name.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis, color = if (quiet) colors.onSurfaceVariant else colors.onSurface,
            )
            Text(
                snap.enrolmentById[c.enrolmentId]?.let { snap.enrolmentLabel(it) }.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
        }
        val note = weeklyNote(c)
        if (note != null) Pill(note, colors.onSurfaceVariant) else if (changed != null) Pill(changed, colors.error)
    }
}

/** Why a class is not running as usual now, or null. */
@Composable
internal fun weeklyNote(c: WeeklyClass): String? = when {
    c.onBreak -> c.backOn?.let { stringResource(R.string.week_on_break_until, Dates.showShort(it)) } ?: stringResource(R.string.week_on_break)
    c.from != null -> stringResource(R.string.week_from, Dates.showShort(c.from))
    c.until != null -> stringResource(R.string.week_until, Dates.showShort(c.until))
    else -> null
}
