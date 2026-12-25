package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.domain.schedule.WeekGrid
import com.goelinfosys.tuitionmanager.domain.schedule.WeeklyClass
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val axisWidth = 38.dp

/** Below this an hour cannot hold a name, so a very long day scrolls instead of shrinking further. */
private val minHour = 34.dp
private val shortTime = DateTimeFormatter.ofPattern("h:mm", Locale.ENGLISH)
private val hourLabel = DateTimeFormatter.ofPattern("h a", Locale.ENGLISH)

/** What the dialog is open for: a class to change, or a new one on a day at a time. */
private sealed interface WeekEdit {
    data class Change(val item: WeeklyClass) : WeekEdit
    data class Add(val weekday: Int, val start: LocalTime?) : WeekEdit
}

/** FR-78, FR-80: the regular week on one page. Tap a class to change it, a free time to add one. */
@Composable
internal fun WeekSchedule(vm: AppViewModel, snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    val today = Dates.today()
    val week = remember(snap, today) { snap.regularWeek(today) }
    var edit by remember { mutableStateOf<WeekEdit?>(null) }
    if (snap.enrolments.none { it.status == "active" } && week.values.all { it.isEmpty() }) {
        EmptyState(Icons.Default.CalendarMonth, stringResource(R.string.week_empty_title), stringResource(R.string.week_empty_hint))
        return
    }
    Column(Modifier.fillMaxSize().padding(start = 4.dp, end = 8.dp, bottom = padding.calculateBottomPadding() + 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.week_hint), Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { edit = WeekEdit.Add(today.dayOfWeek.value, null) }) {
                Icon(Icons.Default.Add, null)
                Text(stringResource(R.string.week_add))
            }
        }
        DayNames(today.dayOfWeek)
        WeekPage(week, today.dayOfWeek, snap, Modifier.weight(1f), onClass = { edit = WeekEdit.Change(it) }) { day, at -> edit = WeekEdit.Add(day, at) }
    }
    when (val e = edit) {
        is WeekEdit.Change -> ChangeWeeklyClassDialog(vm, snap, week, e.item, openStudent) { edit = null }
        is WeekEdit.Add -> AddWeeklyClassDialog(vm, snap, week, e.weekday, e.start) { edit = null }
        null -> Unit
    }
}

@Composable
private fun DayNames(today: DayOfWeek) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = axisWidth, bottom = 4.dp)) {
        DayOfWeek.entries.forEach { d ->
            Text(
                d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                Modifier.weight(1f).padding(horizontal = 1.dp)
                    .background(if (d == today) colors.primary else Color.Transparent, RoundedCornerShape(8.dp)).padding(vertical = 4.dp),
                color = if (d == today) colors.onPrimary else colors.onSurface,
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1,
            )
        }
    }
}

/** Seven day columns over the hours that have classes, stretched to fill the page. */
@Composable
private fun WeekPage(
    week: Map<Int, List<WeeklyClass>>, today: DayOfWeek, snap: Snapshot, modifier: Modifier,
    onClass: (WeeklyClass) -> Unit, onFree: (Int, LocalTime) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val all = remember(week) { week.values.flatten() }
    val names = remember(week, snap) { shortNames(all.mapNotNull { snap.studentFor(it.enrolmentId) }.associate { it.id to it.name }) }
    val (first, last) = remember(all) { WeekGrid.hours(all) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val hour = maxOf(minHour, maxHeight / (last - first))
        Row(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).height(hour * (last - first))) {
            Box(Modifier.width(axisWidth).fillMaxHeight()) {
                (first until last).forEach { h ->
                    Text(
                        LocalTime.of(h, 0).format(hourLabel), Modifier.offset(y = hour * (h - first)).fillMaxWidth().padding(end = 4.dp),
                        fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.End, maxLines = 1, color = colors.onSurfaceVariant,
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                (first until last).forEach { h -> HorizontalDivider(Modifier.offset(y = hour * (h - first)), color = colors.outlineVariant.copy(alpha = 0.6f)) }
                Row(Modifier.fillMaxSize()) {
                    week.forEach { (day, classes) ->
                        DayColumn(day, day == today.value, classes, snap, names, first, hour, onClass, onFree, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayColumn(
    day: Int, isToday: Boolean, classes: List<WeeklyClass>, snap: Snapshot, names: Map<String, String>, first: Int, hour: Dp,
    onClass: (WeeklyClass) -> Unit, onFree: (Int, LocalTime) -> Unit, modifier: Modifier,
) {
    val tint = if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.07f) else Color.Transparent
    val free by rememberUpdatedState(onFree)
    BoxWithConstraints(
        modifier.fillMaxHeight().padding(horizontal = 1.dp).background(tint, RoundedCornerShape(6.dp))
            .pointerInput(day, first, hour) {
                detectTapGestures { at -> free(day, WeekGrid.halfHourAt(first * 60 + (at.y / hour.toPx() * 60).toInt())) }
            },
    ) {
        val width = maxWidth
        WeekGrid.place(classes).forEach { p ->
            val from = WeekGrid.startMinute(p.item)
            val lane = width / p.lanes
            ClassBlock(
                p.item, p.lanes > 1, snap, names, hour * ((WeekGrid.endMinute(p.item) - from) / 60f),
                Modifier.offset(lane * p.lane, hour * ((from - first * 60) / 60f)).width(lane),
            ) { onClass(p.item) }
        }
    }
}

@Composable
private fun ClassBlock(
    c: WeeklyClass, narrow: Boolean, snap: Snapshot, names: Map<String, String>, height: Dp, modifier: Modifier, onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val student = snap.studentFor(c.enrolmentId)
    val course = snap.enrolmentById[c.enrolmentId]?.let { snap.enrolmentLabel(it) }.orEmpty()
    val note = weeklyNote(c)
    // FR-81: the class of the next seven days, when only that one is off or moved.
    val today = Dates.today()
    val next = remember(snap, c, today) { snap.comingDates(c, today, count = 1, weeks = 1).firstOrNull()?.now }
    val changed = when {
        next?.status == "cancelled" -> stringResource(R.string.week_off_short)
        next?.movedFrom != null -> stringResource(R.string.week_moved_short)
        else -> null
    }
    val described = stringResource(
        R.string.week_class_described, DayOfWeek.of(c.weekday).getDisplayName(TextStyle.FULL, Locale.ENGLISH),
        student?.name.orEmpty(), course, Dates.showTime(c.start), Dates.showTime(c.end),
    ) + listOfNotNull(note, changed).joinToString("") { ", $it" }
    // The same colour for a student on every day, as on their picture (Avatar).
    val hue = ((student?.name.orEmpty().hashCode() and 0xFFFFFF) % 360).toFloat()
    val accent = Color.hsl(hue, 0.55f, 0.55f)
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier.height(height).padding(0.5.dp).alpha(if (c.onBreak || c.from != null) 0.5f else 1f).clip(shape)
            .background(accent.copy(alpha = 0.24f).compositeOver(colors.surface)).clickable(onClick = onOpen)
            .clearAndSetSemantics { contentDescription = described; onClick { onOpen(); true } },
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
        Column(Modifier.padding(start = 2.dp, top = 2.dp)) {
            Text(
                names[student?.id].orEmpty(), fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface,
                // Side by side there is room for a few letters only; the place on the page tells the time.
                maxLines = if (!narrow && height > (if (changed == null) 40.dp else 54.dp)) 2 else 1, softWrap = !narrow,
                overflow = if (narrow) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
            if (!narrow && height > 28.dp && (changed == null || height > 42.dp)) Text(
                if (c.onBreak) stringResource(R.string.week_break_short) else c.start.format(shortTime),
                fontSize = 10.sp, lineHeight = 12.sp, color = colors.onSurfaceVariant, maxLines = 1,
            )
            if (changed != null && height > 28.dp) Text(
                changed, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.error, maxLines = 1, softWrap = false,
            )
        }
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

/** First names by student id; two students with the same first name get the initial of their last name too. */
internal fun shortNames(names: Map<String, String>): Map<String, String> {
    fun words(n: String) = n.trim().split(Regex("\\s+"))
    val shared = names.values.groupingBy { words(it).first().lowercase() }.eachCount()
    return names.mapValues { (_, n) ->
        val w = words(n)
        if (w.size > 1 && shared.getValue(w.first().lowercase()) > 1) "${w.first()} ${w.last().first().uppercase()}" else w.first()
    }
}
