package com.goelinfosys.tuitionmanager.feature.summary

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.collectedBy
import com.goelinfosys.tuitionmanager.data.repo.commissionIn
import com.goelinfosys.tuitionmanager.data.repo.monthStats
import com.goelinfosys.tuitionmanager.data.repo.pendingAt
import com.goelinfosys.tuitionmanager.domain.smart.Summary
import com.goelinfosys.tuitionmanager.ui.components.AnimatedCount
import com.goelinfosys.tuitionmanager.ui.components.AnimatedMoney
import com.goelinfosys.tuitionmanager.ui.components.SectionTitle
import com.goelinfosys.tuitionmanager.ui.components.StatCard
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthName = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)

/** FR-70: one month's earnings, pending fees and classes, compared with the month before. */
@Composable
fun SummaryScreen(snap: Snapshot, padding: PaddingValues, openReports: () -> Unit = {}) {
    val today = Dates.today()
    val thisMonth = YearMonth.from(today)
    var monthText by rememberSaveable { mutableStateOf(thisMonth.toString()) }
    val month = YearMonth.parse(monthText)

    Column(Modifier.padding(top = padding.calculateTopPadding())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monthText = month.minusMonths(1).toString() }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month")
            }
            Text(month.format(monthName), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconButton(onClick = { monthText = month.plusMonths(1).toString() }, enabled = month < thisMonth) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month")
            }
        }
        AnimatedContent(
            month,
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (slideInHorizontally { it * dir / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it * dir / 3 } + fadeOut())
            },
            label = "month",
        ) { m -> MonthBody(snap, m, today, padding, openReports) }
    }
}

@Composable
private fun MonthBody(snap: Snapshot, m: YearMonth, today: java.time.LocalDate, padding: PaddingValues, openReports: () -> Unit) {
    val now = snap.monthStats(m)
    val before = snap.monthStats(m.minusMonths(1))
    val pending = snap.pendingAt(m, today)
    val pendingBefore = snap.pendingAt(m.minusMonths(1), today)
    val prev = m.minusMonths(1).format(DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH))
    val byStudent = snap.collectedBy(m)
    val commission = snap.commissionIn(m, today)

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // RP-01 to RP-04: full lists as PDF or Excel.
        item {
            androidx.compose.material3.OutlinedButton(onClick = openReports, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.Icon(Icons.Default.Assessment, null); Text("  Reports (PDF, Excel)")
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Collected", Icons.Default.Savings, StatusColors.held, Modifier.weight(1f)) {
                    AnimatedMoney(now.collectedPaise); Change(Summary.change(now.collectedPaise, before.collectedPaise), prev, upIsGood = true)
                }
                StatCard(if (m == YearMonth.from(today)) "Pending now" else "Pending at month end", Icons.Default.AccountBalanceWallet,
                    if (pending > 0) StatusColors.overdue else MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    AnimatedMoney(pending); Change(Summary.change(pending, pendingBefore), prev, upIsGood = false)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Classes taken", Icons.Default.EventAvailable, MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    AnimatedCount(now.held); Change(Summary.change(now.held.toLong(), before.held.toLong()), prev, upIsGood = true)
                }
                StatCard("Hours taught", Icons.Default.Schedule, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f)) {
                    Text(hours(now.minutesTaught), style = MaterialTheme.typography.headlineSmall)
                    Change(Summary.change(now.minutesTaught, before.minutesTaught), prev, upIsGood = true)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Absent / no class", Icons.Default.EventBusy, StatusColors.absent, Modifier.weight(1f)) {
                    Text("${now.absent} / ${now.cancelled}", style = MaterialTheme.typography.headlineSmall)
                }
                StatCard("New students", Icons.Default.PersonAdd, MaterialTheme.colorScheme.secondary, Modifier.weight(1f)) {
                    AnimatedCount(now.newStudents)
                }
            }
        }
        // FR-77: only for a teacher who has students through a tutorial.
        if (commission > 0) item {
            Text("Commission on these fees ${Money.rupees(commission)}. You keep ${Money.rupees(now.collectedPaise - commission)}.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (byStudent.isNotEmpty()) {
            item { SectionTitle("Collected by student") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        byStudent.forEach { (name, paise) ->
                            Row(Modifier.fillMaxWidth()) {
                                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text(Money.rupees(paise), style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Change(pct: Int?, prev: String, upIsGood: Boolean) {
    val text = when {
        pct == null -> "No figures for $prev"
        pct == 0 -> "Same as $prev"
        pct >= 200 -> "About ${(pct + 100 + 50) / 100} times $prev"
        pct > 0 -> "Up $pct% from $prev"
        else -> "Down ${-pct}% from $prev"
    }
    val good = pct != null && pct != 0 && ((pct > 0) == upIsGood)
    val bad = pct != null && pct != 0 && !good
    Text(
        text, style = MaterialTheme.typography.labelSmall,
        color = when { good -> StatusColors.held; bad -> StatusColors.overdue; else -> MaterialTheme.colorScheme.onSurfaceVariant },
    )
}

private fun hours(min: Long) = if (min % 60 == 0L) "${min / 60}h" else "${min / 60}h ${min % 60}m"
