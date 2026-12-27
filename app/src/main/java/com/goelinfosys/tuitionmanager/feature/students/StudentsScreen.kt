package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.repo.FeeFilter
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.StudentFilter
import com.goelinfosys.tuitionmanager.data.repo.StudentSort
import com.goelinfosys.tuitionmanager.data.repo.coursesToFilter
import com.goelinfosys.tuitionmanager.data.repo.studentCounts
import com.goelinfosys.tuitionmanager.data.repo.studentList
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.AnimatedCount
import com.goelinfosys.tuitionmanager.ui.components.Avatar
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.components.SectionTitle
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentsScreen(vm: AppViewModel, snap: Snapshot, settings: Settings, padding: PaddingValues, open: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("active") }
    var fee by rememberSaveable { mutableStateOf(FeeFilter.ANY) }
    var courseId by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(StudentSort.of(settings.studentSort)) }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val today = Dates.today()
    // A course can be removed while it is the chosen filter; it then no longer counts.
    val course = courseId?.takeIf { it in snap.courseById }
    val counts = remember(snap) { snap.studentCounts() }
    val list = remember(snap, query, status, fee, course, sort, today) {
        snap.studentList(query, StudentFilter(status, fee, course), sort, today)
    }
    val filters = listOfNotNull(fee.takeIf { it != FeeFilter.ANY }?.label, course?.let { snap.courseById[it]?.name })
    fun clear() { fee = FeeFilter.ANY; courseId = null; listState.requestScrollToItem(0) }

    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val active = counts["active"] ?: 0
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                AnimatedCount(active)
                Text(
                    if (active == 1) "active student" else "active students", Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SortButton(sort) {
                sort = it
                listState.requestScrollToItem(0)
                vm.updateSettings { s -> s.copy(studentSort = it.name) }
            }
            IconButton(onClick = { filtering = true }) {
                BadgedBox(badge = { if (filters.isNotEmpty()) Badge { Text("${filters.size}") } }) {
                    Icon(Icons.Default.FilterList, "Filter")
                }
            }
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            placeholder = { Text("Search name, mobile or school") },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("active" to "Active", "completed" to "Completed", "left" to "Left", "all" to "All").forEach { (k, v) ->
                FilterChip(
                    selected = status == k, onClick = { status = k; listState.requestScrollToItem(0) },
                    label = { Text("$v ${counts[k] ?: 0}") },
                )
            }
        }
        AnimatedVisibility(filters.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${list.size} of ${counts[status] ?: 0} · " + filters.joinToString(" · "), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = ::clear) { Text("Clear") }
            }
        }
        if (list.isEmpty()) {
            EmptyState(Icons.Default.Groups, if (snap.students.isEmpty()) "No students yet" else "No match",
                if (snap.students.isEmpty()) "Tap + to add your first student." else "Try another name or filter.")
        }
        LazyColumn(
            state = listState,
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
    if (filtering) ModalBottomSheet(
        onDismissRequest = { filtering = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        FilterChoices(
            fee, course, remember(snap, status) { snap.coursesToFilter(status) }, course?.let { snap.courseById[it]?.name },
            onFee = { fee = it; listState.requestScrollToItem(0) }, onCourse = { courseId = it; listState.requestScrollToItem(0) },
        )
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            TextButton(onClick = ::clear, enabled = filters.isNotEmpty()) { Text("Clear") }
            Button(onClick = { filtering = false }) { Text(if (list.size == 1) "Show 1 student" else "Show ${list.size} students") }
        }
    }
}

@Composable
private fun SortButton(sort: StudentSort, onPick: (StudentSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Icon(Icons.AutoMirrored.Filled.Sort, "Sort", Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(sort.label)
        }
        DropdownMenu(open, { open = false }) {
            StudentSort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.label) }, onClick = { onPick(s); open = false },
                    trailingIcon = { if (s == sort) Icon(Icons.Default.Check, "Selected") },
                )
            }
        }
    }
}

/** FR-82: what the filter button opens. Each tap applies at once. [chosenName] keeps a chosen course in view when no student here has it. */
@Composable
private fun FilterChoices(
    fee: FeeFilter, courseId: String?, courses: List<Pair<String, String>>, chosenName: String?,
    onFee: (FeeFilter) -> Unit, onCourse: (String?) -> Unit,
) {
    val shown = if (courseId == null || courses.any { it.first == courseId }) courses else courses + (courseId to chosenName.orEmpty())
    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        SectionTitle("Fees")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FeeFilter.entries.forEach { f -> FilterChip(selected = fee == f, onClick = { onFee(f) }, label = { Text(f.label) }) }
        }
        if (shown.isNotEmpty()) {
            SectionTitle("Course")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = courseId == null, onClick = { onCourse(null) }, label = { Text("All courses") })
                shown.forEach { (id, name) -> FilterChip(selected = courseId == id, onClick = { onCourse(id) }, label = { Text(name) }) }
            }
        }
    }
}
