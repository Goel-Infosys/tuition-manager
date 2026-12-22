package com.goelinfosys.tuitionmanager.feature.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.feature.classes.ClassRow
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.components.SectionTitle
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import com.goelinfosys.tuitionmanager.work.remindersFor
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.goelinfosys.tuitionmanager.data.repo.insights
import com.goelinfosys.tuitionmanager.data.repo.monthStats
import com.goelinfosys.tuitionmanager.domain.schedule.ScheduleEngine
import com.goelinfosys.tuitionmanager.domain.smart.InsightKind
import com.goelinfosys.tuitionmanager.feature.fees.PaymentSheet
import com.goelinfosys.tuitionmanager.work.Reminder
import java.time.YearMonth
import java.time.LocalDate

@Composable
fun HomeScreen(
    vm: AppViewModel,
    snap: Snapshot,
    settings: Settings,
    padding: PaddingValues,
    openStudent: (String) -> Unit,
    openFees: () -> Unit,
    openSummary: () -> Unit,
) {
    var collectFor by remember { mutableStateOf<Reminder?>(null) }
    val now by rememberNow()
    val today = now.toLocalDate()
    val insights = snap.insights(today)
    val classes = snap.classesOn(today)
    val unmarked = snap.unmarkedBefore(today)
    var showAllUnmarked by remember { mutableStateOf(false) }
    val reminders = remindersFor(snap, today)
    val totalDue = reminders.sumOf { it.duePaise }
    // FR-72 / BR-23: fee reminders of the students whose class is on now, one card per student.
    val atClass = ScheduleEngine.feeReminderClasses(now.toLocalTime(), classes).mapNotNull { dc ->
        val id = snap.studentFor(dc.enrolmentId)?.id
        reminders.firstOrNull { it.studentId == id }?.let { dc to it }
    }.distinctBy { it.second.studentId }
    val otherReminders = reminders.filter { r -> atClass.none { it.second.studentId == r.studentId } }
    val hour = now.hour
    val greet = when { hour < 12 -> "Good morning"; hour < 17 -> "Good afternoon"; else -> "Good evening" }

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 88.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(vertical = 8.dp)) {
                Text(Dates.showDay(today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (settings.teacherName.isBlank()) greet else "$greet, ${settings.teacherName.split(" ").first()}",
                    style = MaterialTheme.typography.headlineMedium,
                )
            }
        }
        items(atClass, key = { "f" + it.second.studentId }) { (dc, r) ->
            ClassTimeFeeCard(dc, r, onCollect = { collectFor = r }, onOpen = { openStudent(r.studentId) }, modifier = Modifier.animateItem())
        }
        item { DueNowCard(totalDue, reminders.count { it.duePaise > 0 }, openFees) }
        // FR-60: birthdays today, among students still studying.
        val birthdays = snap.students.filter { st ->
            st.status == "active" && st.birthday?.let { LocalDate.parse(it) }?.let { it.month == today.month && it.dayOfMonth == today.dayOfMonth } == true
        }
        if (birthdays.isNotEmpty()) item {
            androidx.compose.material3.Card(
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Icons.Default.Cake, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                    Text(
                        "  Birthday today: " + birthdays.joinToString(", ") { st ->
                            val age = st.birthday?.let { java.time.Period.between(LocalDate.parse(it), today).years }
                            st.name + (age?.takeIf { it in 3..80 }?.let { " ($it)" } ?: "")
                        },
                        color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        // Today's classes come right after the amount due, so they are on screen without scrolling.
        item {
            val marked = classes.count { it.status != null }
            SectionTitle(
                if (classes.isEmpty()) "Today's classes"
                else "Today's classes · $marked of ${classes.size} marked",
            )
        }
        if (classes.isEmpty()) {
            item { EmptyState(Icons.Default.EventAvailable, "No classes today", "Classes appear here from each student's schedule.") }
        }
        items(classes, key = { it.enrolmentId + it.start + (it.sessionId ?: "") }) { dc ->
            ClassRow(
                dc, snap,
                onMark = { vm.mark(dc, it) },
                onUndo = { vm.unmark(dc) },
                onOpen = { snap.studentFor(dc.enrolmentId)?.let { openStudent(it.id) } },
                modifier = Modifier.animateItem(),
                onMove = { on, t -> vm.reschedule(dc, on, t) },
                onUndoMove = { vm.undoMove(dc) },
            )
        }
        if (unmarked.isNotEmpty()) {
            // FR-71: earlier classes nobody marked, so none is missed (or left uncharged).
            item {
                SectionTitle("Not marked yet · ${unmarked.size}") {
                    if (unmarked.size > 3) TextButton(onClick = { showAllUnmarked = !showAllUnmarked }) {
                        Text(if (showAllUnmarked) "Show less" else "Show all")
                    }
                }
            }
            items(if (showAllUnmarked) unmarked else unmarked.take(3), key = { "u" + it.enrolmentId + it.on + it.start }) { dc ->
                ClassRow(
                    dc, snap,
                    onMark = { vm.mark(dc, it) },
                    onUndo = {},
                    onOpen = { snap.studentFor(dc.enrolmentId)?.let { openStudent(it.id) } },
                    showDate = true,
                    modifier = Modifier.animateItem(),
                )
            }
        }
        item {
            // FR-70: the month so far, with a way into the full summary.
            Card(
                onClick = openSummary,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Insights, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Monthly summary", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        val held = snap.monthStats(YearMonth.from(today)).held
                        Text("$held classes taken this month. Compare with last month.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
        }
        if (insights.isNotEmpty()) {
            // FR-69: patterns worth a look. Teacher only.
            item { SectionTitle("Needs attention") }
            items(insights, key = { "i" + it.studentId + it.kind }) { ins ->
                Card(
                    onClick = { openStudent(ins.studentId) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth().animateItem(),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (icon, tint) = when (ins.kind) {
                            InsightKind.DUES_BUILDING -> Icons.Default.AccountBalanceWallet to StatusColors.overdue
                            InsightKind.LATE_PAYER -> Icons.Default.HourglassBottom to StatusColors.absent
                            InsightKind.OFTEN_ABSENT -> Icons.Default.EventBusy to StatusColors.cancelled
                        }
                        Icon(icon, null, tint = tint)
                        Text(ins.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        if (otherReminders.isNotEmpty()) {
            item { SectionTitle("Fee reminders") { TextButton(onClick = openFees) { Text("See all") } } }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        otherReminders.take(5).forEach {
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                androidx.compose.material3.Icon(
                                    Icons.Default.NotificationsActive, null,
                                    tint = if (it.daysLate > 0) StatusColors.overdue else MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.height(0.dp).padding(start = 10.dp))
                                Text(it.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp).weight(1f))
                                if (it.duePaise > 0) {
                                    val r = it
                                    FilledTonalButton(onClick = { collectFor = r }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Collect") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    collectFor?.let { r -> PaymentSheet(vm, snap, r.studentId, r.duePaise) { collectFor = null } }
}
