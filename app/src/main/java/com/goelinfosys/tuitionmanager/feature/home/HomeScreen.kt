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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.WbSunny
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
import com.goelinfosys.tuitionmanager.ui.components.AnimatedCount
import com.goelinfosys.tuitionmanager.ui.components.AnimatedMoney
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.components.SectionTitle
import com.goelinfosys.tuitionmanager.ui.components.StatCard
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import com.goelinfosys.tuitionmanager.work.remindersFor
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun HomeScreen(
    vm: AppViewModel,
    snap: Snapshot,
    settings: Settings,
    padding: PaddingValues,
    openStudent: (String) -> Unit,
    openFees: () -> Unit,
) {
    val today = Dates.today()
    val classes = snap.classesOn(today)
    val monthStart = today.withDayOfMonth(1)
    val collected = snap.activePayments.filter { !LocalDate.parse(it.paidOn).isBefore(monthStart) }.sumOf { it.amountPaise }
    val reminders = remindersFor(snap, today)
    val totalDue = reminders.sumOf { it.duePaise }
    val hour = LocalTime.now().hour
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
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Collected this month", Icons.Default.Savings, StatusColors.held, Modifier.weight(1f)) {
                    AnimatedMoney(collected)
                }
                StatCard("Due now", Icons.Default.AccountBalanceWallet, if (totalDue > 0) StatusColors.overdue else MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    AnimatedMoney(totalDue, color = if (totalDue > 0) StatusColors.overdue else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Classes today", Icons.Default.EventAvailable, MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    AnimatedCount(classes.size)
                }
                StatCard("Marked", Icons.Default.WbSunny, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f)) {
                    AnimatedCount(classes.count { it.status != null })
                }
            }
        }
        item { SectionTitle("Today's classes") }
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
            )
        }
        if (reminders.isNotEmpty()) {
            item { SectionTitle("Fee reminders") { TextButton(onClick = openFees) { Text("See all") } } }
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth().animateContentSize(),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        reminders.take(5).forEach {
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                androidx.compose.material3.Icon(
                                    Icons.Default.NotificationsActive, null,
                                    tint = if (it.daysLate > 0) StatusColors.overdue else MaterialTheme.colorScheme.primary,
                                )
                                Spacer(Modifier.height(0.dp).padding(start = 10.dp))
                                Text(it.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 10.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
