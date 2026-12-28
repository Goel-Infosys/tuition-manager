package com.goelinfosys.tuitionmanager.feature.classes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.domain.schedule.MovedClass
import com.goelinfosys.tuitionmanager.ui.components.Avatar
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors

private val statusLabel = mapOf("held" to "Held", "absent" to "Absent", "cancelled" to "No class", "rescheduled" to "Moved")

private val modeLabel = mapOf("home" to "Home visit", "teacher_place" to "At my place", "online" to "Online")

@Composable
fun ClassRow(
    dc: DayClass,
    snap: Snapshot,
    onMark: (String) -> Unit,
    onUndo: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    /** Show the day as well as the time, for classes from other days. */
    showDate: Boolean = false,
    /** D16: move this class to another day or time. Null hides the button. */
    onMove: ((java.time.LocalDate, java.time.LocalTime) -> Unit)? = null,
    /** BR-21: put a moved class back at its old time, offered until it is marked. Null hides the button. */
    onUndoMove: (() -> Unit)? = null,
) {
    var moving by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val e = snap.enrolmentById[dc.enrolmentId]
    val st = snap.studentFor(dc.enrolmentId)
    val session = snap.sessionById(dc.sessionId)
    val auto = dc.status != null && session?.markedBy == "auto"
    val accent = when (dc.status) {
        "held" -> StatusColors.held
        "absent" -> StatusColors.absent
        "cancelled", "rescheduled" -> StatusColors.cancelled
        else -> MaterialTheme.colorScheme.primary
    }
    val bg by animateColorAsState(
        if (dc.status == null) MaterialTheme.colorScheme.surfaceContainer else accent.copy(alpha = 0.08f), label = "rowbg",
    )
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = bg),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(st?.name ?: "?")
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(st?.name ?: "Student", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        listOfNotNull(e?.let { snap.enrolmentLabel(it) }, e?.mode?.let { modeLabel[it] }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (showDate) Text(Dates.showWeekdayShort(dc.on), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(Dates.showTime(dc.start), style = MaterialTheme.typography.labelLarge, color = accent)
                    Text(Dates.showTime(dc.end), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            dc.movedFrom?.let { from ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.EditCalendar, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(movedText(dc, from), Modifier.weight(1f).padding(start = 6.dp), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (dc.status == null && onUndoMove != null) {
                        TextButton(onClick = onUndoMove) { Text(stringResource(R.string.undo_move)) }
                    }
                }
            }
            classTimesText(session?.arrivedAt?.let(java.time.LocalTime::parse), session?.leftAt?.let(java.time.LocalTime::parse))?.let {
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, null, Modifier.size(16.dp), tint = StatusColors.held)
                    Text(it, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium, color = StatusColors.held)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (dc.isExtra && dc.movedFrom == null) Pill("Extra", MaterialTheme.colorScheme.tertiary)
                    if (dc.status == null && onMove != null) {
                        IconButton(onClick = { moving = true }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.EditCalendar, "Move to another day or time", Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (auto) Pill("Auto", MaterialTheme.colorScheme.secondary)
                    if (e?.placeLat != null && e.autoAttendance && dc.status == null) {
                        Icon(Icons.Default.LocationOn, "Place saved", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
                AnimatedContent(
                    targetState = dc.status,
                    transitionSpec = { (scaleIn() + fadeIn()) togetherWith fadeOut() },
                    label = "mark",
                ) { status ->
                    if (status == null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            // F5: a class that hasn't happened yet can only be called off, not marked held or absent.
                            if (!dc.on.isAfter(Dates.today())) {
                                MarkChip("Held", Icons.Default.Check, StatusColors.held) { onMark("held") }
                                MarkChip("Absent", Icons.Default.Close, StatusColors.absent) { onMark("absent") }
                            }
                            MarkChip("No class", Icons.Default.EventBusy, StatusColors.cancelled) { onMark("cancelled") }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill(statusLabel[status] ?: status.replaceFirstChar { it.uppercase() }, accent)
                            IconButton(onClick = onUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                        }
                    }
                }
            }
        }
    }
    if (moving && onMove != null) {
        MoveClassDialog(dc.on, dc.start, onDismiss = { moving = false }) { d, t -> moving = false; onMove(d, t) }
    }
}

/** BR-39: "From 4:02 PM to 5:06 PM". While the class is running only the first part; null when nothing was recorded. */
@Composable
fun classTimesText(arrived: java.time.LocalTime?, left: java.time.LocalTime?): String? = when {
    arrived != null && left != null -> stringResource(R.string.class_from_to, Dates.showTime(arrived), Dates.showTime(left))
    arrived != null -> stringResource(R.string.class_from, Dates.showTime(arrived))
    left != null -> stringResource(R.string.class_until, Dates.showTime(left))
    else -> null
}

/** BR-21: "Moved from 8:00 PM", with the day only when it is another one. */
@Composable
private fun movedText(dc: DayClass, from: MovedClass): String {
    val day = if (from.on == dc.on) "" else Dates.showWeekdayShort(from.on) + ", "
    return stringResource(R.string.moved_from, day + Dates.showTime(from.start))
}

@Composable
private fun MarkChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = color.copy(alpha = 0.14f), contentColor = color),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = Modifier.height(34.dp),
    ) {
        Icon(icon, null, Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
