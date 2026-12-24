package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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

/** The Timetable tab: classes of one date (FR-14, FR-20), or the regular week (FR-78). */
@Composable
fun TimetableTab(vm: AppViewModel, snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    var weekly by rememberSaveable { mutableStateOf(false) }
    // Keeps the picked date and the scroll position while the other view is open.
    val views = rememberSaveableStateHolder()
    val inner = PaddingValues(bottom = padding.calculateBottomPadding())
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
            listOf(false to R.string.timetable_by_date, true to R.string.timetable_every_week).forEachIndexed { i, (value, label) ->
                SegmentedButton(
                    selected = weekly == value, onClick = { weekly = value },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(stringResource(label)) }
            }
        }
        AnimatedContent(
            weekly, Modifier.weight(1f),
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) }, label = "timetableView",
        ) { w ->
            views.SaveableStateProvider(if (w) "week" else "date") {
                if (w) WeekSchedule(snap, inner, openStudent) else TimetableScreen(vm, snap, inner, openStudent)
            }
        }
    }
}

/** FR-78: all seven days with the regular classes of each, whatever happened on one date. */
@Composable
private fun WeekSchedule(snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    val today = Dates.today()
    val week = remember(snap, today) { snap.regularWeek(today) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, padding.calculateBottomPadding() + 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (week.values.all { it.isEmpty() }) {
            item { EmptyState(Icons.Default.CalendarMonth, stringResource(R.string.week_empty_title), stringResource(R.string.week_empty_hint)) }
        } else {
            items(week.entries.toList(), key = { it.key }) { (day, classes) ->
                DayCard(DayOfWeek.of(day), DayOfWeek.of(day) == today.dayOfWeek, classes, snap, openStudent)
            }
        }
    }
}

@Composable
private fun DayCard(day: DayOfWeek, isToday: Boolean, classes: List<WeeklyClass>, snap: Snapshot, openStudent: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        border = if (isToday) BorderStroke(1.5.dp, colors.primary) else null,
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                day.getDisplayName(TextStyle.FULL, Locale.ENGLISH), Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium, color = if (isToday) colors.primary else colors.onSurface,
            )
            if (isToday) Pill(stringResource(R.string.week_today), colors.primary)
            else if (classes.isEmpty()) Text(stringResource(R.string.week_free), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (isToday && classes.isEmpty()) Text(
            stringResource(R.string.week_free), Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
        )
        classes.forEach { c ->
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = colors.outlineVariant)
            WeeklyRow(c, snap, openStudent)
        }
    }
}

@Composable
private fun WeeklyRow(c: WeeklyClass, snap: Snapshot, openStudent: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val student = snap.studentFor(c.enrolmentId)
    val back = c.backOn
    val note = when {
        c.onBreak -> if (back != null) stringResource(R.string.week_on_break_until, Dates.showShort(back)) else stringResource(R.string.week_on_break)
        c.from != null -> stringResource(R.string.week_from, Dates.showShort(c.from))
        c.until != null -> stringResource(R.string.week_until, Dates.showShort(c.until))
        else -> null
    }
    // A class that is not running now is there, but quieter.
    val quiet = c.onBreak || c.from != null
    Row(
        Modifier.fillMaxWidth().clickable(enabled = student != null) { student?.let { openStudent(it.id) } }.padding(14.dp, 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.widthIn(min = 68.dp)) {
            Text(Dates.showTime(c.start), style = MaterialTheme.typography.labelLarge, color = if (quiet) colors.onSurfaceVariant else colors.primary)
            Text(Dates.showTime(c.end), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(
                student?.name.orEmpty(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (quiet) colors.onSurfaceVariant else colors.onSurface,
            )
            Text(
                snap.enrolmentById[c.enrolmentId]?.let { snap.enrolmentLabel(it) }.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
            )
        }
        if (note != null) Pill(note, colors.tertiary)
    }
}
