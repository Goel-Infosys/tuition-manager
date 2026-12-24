package com.goelinfosys.tuitionmanager.feature.students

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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.ui.components.Avatar
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors

@Composable
fun StudentsScreen(snap: Snapshot, padding: PaddingValues, open: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("active") }
    val today = Dates.today()
    val list = snap.studentsNewestFirst
        .filter { filter == "all" || it.status == filter }
        .filter { query.isBlank() || it.name.contains(query, true) || it.mobile.contains(query) || it.schoolCollege.contains(query, true) }

    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search name, mobile or school") },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("active" to "Active", "completed" to "Completed", "left" to "Left", "all" to "All").forEach { (k, v) ->
                FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(v) })
            }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Default.Groups, if (snap.students.isEmpty()) "No students yet" else "No match",
                if (snap.students.isEmpty()) "Tap + to add your first student." else "Try another name or filter.")
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, padding.calculateBottomPadding() + 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(list, key = { it.id }) { st ->
                val ledger = snap.ledgerFor(st.id, today)
                val courses = snap.enrolments.filter { it.studentId == st.id && it.status == "active" }.joinToString { snap.enrolmentLabel(it) }
                Card(
                    onClick = { open(st.id) },
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(st.name, photo = com.goelinfosys.tuitionmanager.core.Photos.file(androidx.compose.ui.platform.LocalContext.current, st.photo))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                courses.ifBlank { listOf(st.classYear, st.schoolCollege).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No course yet" } },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        when {
                            ledger.duePaise > 0 -> Pill(Money.rupees(ledger.duePaise) + " due", StatusColors.overdue)
                            ledger.advancePaise > 0 -> Pill(Money.rupees(ledger.advancePaise) + " advance", StatusColors.held)
                        }
                    }
                }
            }
        }
    }
}
