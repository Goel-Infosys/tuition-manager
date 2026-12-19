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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.domain.schedule.DayClass
import com.goelinfosys.tuitionmanager.ui.components.Avatar
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors

private val modeLabel = mapOf("home" to "Home visit", "teacher_place" to "At my place", "online" to "Online")

@Composable
fun ClassRow(
    dc: DayClass,
    snap: Snapshot,
    onMark: (String) -> Unit,
    onUndo: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val e = snap.enrolmentById[dc.enrolmentId]
    val st = snap.studentFor(dc.enrolmentId)
    val session = snap.sessionById(dc.sessionId)
    val auto = session?.markedBy == "auto"
    val accent = when (dc.status) {
        "held" -> StatusColors.held
        "absent" -> StatusColors.absent
        "cancelled" -> StatusColors.cancelled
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
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(62.dp)) {
                Text(Dates.showTime(dc.start), style = MaterialTheme.typography.labelLarge, color = accent)
                Text(Dates.showTime(dc.end), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Avatar(st?.name ?: "?")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(st?.name ?: "Student", style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(e?.let { snap.enrolmentLabel(it) }, e?.mode?.let { modeLabel[it] }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (dc.isExtra) Pill("Extra", MaterialTheme.colorScheme.tertiary)
                    if (auto) Pill("Auto", MaterialTheme.colorScheme.secondary)
                    if (e?.placeLat != null && dc.status == null) {
                        Icon(Icons.Default.LocationOn, "Place saved", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp).width(14.dp))
                    }
                }
            }
            AnimatedContent(
                targetState = dc.status,
                transitionSpec = { (scaleIn() + fadeIn()) togetherWith fadeOut() },
                label = "mark",
            ) { status ->
                if (status == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilledTonalIconButton(
                            onClick = { onMark("held") },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StatusColors.held.copy(alpha = 0.15f)),
                        ) { Icon(Icons.Default.Check, "Held", tint = StatusColors.held) }
                        FilledTonalIconButton(
                            onClick = { onMark("absent") },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = StatusColors.absent.copy(alpha = 0.12f)),
                        ) { Icon(Icons.Default.Close, "Absent", tint = StatusColors.absent) }
                        IconButton(onClick = { onMark("cancelled") }) {
                            Icon(Icons.Default.EventBusy, "Cancelled", tint = StatusColors.cancelled)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill(status.replaceFirstChar { it.uppercase() }, accent)
                        IconButton(onClick = onUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Undo") }
                    }
                }
            }
        }
    }
}
