package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.remember
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** FR-14 weekly timetable and FR-20 marking for any day. */
@Composable
fun TimetableScreen(vm: AppViewModel, snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    val today = Dates.today()
    var dayText by rememberSaveable { mutableStateOf(today.toString()) }
    val day = LocalDate.parse(dayText)
    val weekStart = day.with(DayOfWeek.MONDAY)
    var addExtra by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { dayText = day.minusWeeks(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous week") }
            Text(
                "${Dates.showShort(weekStart)} - ${Dates.showShort(weekStart.plusDays(6))}",
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            if (day != today) Text("Today", color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { dayText = today.toString() }.padding(8.dp))
            IconButton(onClick = { dayText = day.plusWeeks(1).toString() }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next week") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            (0..6).forEach { i ->
                val d = weekStart.plusDays(i.toLong())
                val dayClasses = snap.classesOn(d)
                val count = dayClasses.size
                // U10: a past day with a class nobody marked gets a red dot.
                val needsMarking = d.isBefore(today) && dayClasses.any { it.status == null }
                val selected = d == day
                Column(
                    Modifier.weight(1f).padding(2.dp)
                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { dayText = d.toString() }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), style = MaterialTheme.typography.labelSmall, color = fg)
                    Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = fg)
                    Box(
                        Modifier.padding(top = 3.dp).size(6.dp).background(
                            if (count == 0) Color.Transparent else if (selected) fg
                            else if (needsMarking) com.goelinfosys.tuitionmanager.ui.theme.StatusColors.overdue else MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(3.dp),
                        ),
                    )
                }
            }
        }
        AnimatedContent(
            targetState = day,
            transitionSpec = {
                val dir = if (targetState.isAfter(initialState)) 1 else -1
                slideInHorizontally { it * dir / 3 } togetherWith slideOutHorizontally { -it * dir / 3 }
            },
            label = "day",
        ) { d ->
            val classes = snap.classesOn(d)
            LazyColumn(
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, padding.calculateBottomPadding() + 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // D15: an extra class on this day (or any other).
                item {
                    androidx.compose.material3.OutlinedButton(onClick = { addExtra = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, null); Text(" Add extra class")
                    }
                }
                if (classes.isEmpty()) item { EmptyState(Icons.Default.EventAvailable, "No classes", Dates.showDay(d)) }
                items(classes, key = { it.enrolmentId + it.start + (it.sessionId ?: "") }) { dc ->
                    ClassRow(dc, snap, onMark = { vm.mark(dc, it) }, onUndo = { vm.unmark(dc) },
                        onOpen = { snap.studentFor(dc.enrolmentId)?.let { openStudent(it.id) } }, modifier = Modifier.animateItem(),
                        onMove = { on, t -> vm.reschedule(dc, on, t) }, onUndoMove = { vm.undoMove(dc) })
                }
            }
        }
    }
    if (addExtra) {
        ExtraClassDialog(snap, day, onDismiss = { addExtra = false }) { id, on, start, end ->
            addExtra = false; vm.addExtra(id, on, start, end); dayText = on.toString()
        }
    }
}
