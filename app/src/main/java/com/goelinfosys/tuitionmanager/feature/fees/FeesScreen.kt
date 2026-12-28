package com.goelinfosys.tuitionmanager.feature.fees

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.feature.students.CancelReceiptDialog
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.AnimatedMoney
import com.goelinfosys.tuitionmanager.ui.components.Avatar
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import com.goelinfosys.tuitionmanager.work.remindersFor
import java.time.LocalDate

/** FR-33 dues list and the payments register. */
@Composable
fun FeesScreen(vm: AppViewModel, snap: Snapshot, padding: PaddingValues, openStudent: (String) -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var payFor by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var cancelId by remember { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf("") }
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    val today = Dates.today()
    // FR-84: the tab is there only for teachers with students from a tutorial.
    val hasCommission = snap.commissions.isNotEmpty() || snap.enrolments.any { it.tutorialId != null }
    if (tab == 2 && !hasCommission) tab = 0

    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text("Dues") })
            Tab(tab == 1, { tab = 1 }, text = { Text("Payments") })
            if (hasCommission) Tab(tab == 2, { tab = 2 }, text = { Text(stringResource(R.string.commission)) })
        }
        val bottom = padding.calculateBottomPadding() + 88.dp
        if (tab == 2) CommissionTab(vm, snap, bottom, openStudent)
        else if (tab == 0) {
            val list = remindersFor(snap, today)
            LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Text("Total to collect", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AnimatedMoney(list.sumOf { it.duePaise })
                    }
                }
                if (list.isEmpty()) item { EmptyState(Icons.Default.CheckCircle, "All clear", "No fee is due right now.") }
                items(list, key = { it.studentId }) { r ->
                    Card(onClick = { openStudent(r.studentId) }, modifier = Modifier.fillMaxWidth().animateItem(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(r.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.name, style = MaterialTheme.typography.titleMedium)
                                if (r.duePaise > 0) Pill(if (r.daysLate == 0L) "Due today" else "${r.daysLate} days late",
                                    if (r.daysLate > 0) StatusColors.overdue else MaterialTheme.colorScheme.primary)
                                else Text("Advance running low", style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (r.duePaise > 0) Text(Money.rupees(r.duePaise), style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { payFor = r.studentId to r.duePaise }) { Text("Collect") }
                            }
                        }
                    }
                }
            }
        } else {
            // U8: find a payment by name or receipt number, and by month.
            val months = snap.payments.map { java.time.YearMonth.from(LocalDate.parse(it.paidOn)) }.distinct().sortedDescending()
            val shown = snap.payments.filter { p ->
                (month == null || java.time.YearMonth.from(LocalDate.parse(p.paidOn)).toString() == month) &&
                    (search.isBlank() || snap.nameOf(p.studentId).contains(search.trim(), true))
            }
            LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (snap.payments.isEmpty()) item { EmptyState(Icons.AutoMirrored.Filled.ReceiptLong, "No payments yet", "Payments you record show here.") }
                else item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.OutlinedTextField(search, { search = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Search name") },
                            leadingIcon = { androidx.compose.material3.Icon(Icons.Default.Search, null) })
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { androidx.compose.material3.FilterChip(month == null, { month = null }, label = { Text("All") }) }
                            items(months) { m ->
                                androidx.compose.material3.FilterChip(month == m.toString(), { month = m.toString() },
                                    label = { Text(Dates.showMonth(m)) })
                            }
                        }
                        if (month != null || search.isNotBlank()) {
                            Text("${shown.count { it.cancelledOn == null }} payments · ${Money.rupees(shown.filter { it.cancelledOn == null }.sumOf { it.amountPaise })}",
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(shown, key = { it.id }) { p ->
                    // A deleted student's receipts stay, under their name (BR-02); there is no page to open.
                    val name = snap.nameOf(p.studentId)
                    val cancelled = p.cancelledOn != null
                    Card(modifier = Modifier.fillMaxWidth().animateItem(), onClick = { if (p.studentId in snap.studentById) openStudent(p.studentId) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleSmall)
                                Text("${Dates.show(LocalDate.parse(p.paidOn))} · ${p.mode.uppercase()}",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                // BR-20: the fees this payment paid.
                                if (!cancelled && p.studentId in snap.studentById) {
                                    snap.ledgerFor(p.studentId, today).covers[p.id]?.let { list ->
                                        Text("For " + coversText(list.map { it to it.amountPaise }), style = MaterialTheme.typography.bodySmall,
                                            color = StatusColors.held)
                                    }
                                }
                            }
                            Text(Money.rupees(p.amountPaise), style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (cancelled) TextDecoration.LineThrough else null)
                            if (!cancelled) TextButton(onClick = { cancelId = p.id }) { Text("Cancel") }
                        }
                    }
                }
            }
        }
    }
    payFor?.let { (id, due) -> PaymentSheet(vm, snap, id, due) { payFor = null } }
    cancelId?.let { id -> CancelReceiptDialog(onDismiss = { cancelId = null }, onConfirm = { vm.cancelPayment(id); cancelId = null }) }
}
