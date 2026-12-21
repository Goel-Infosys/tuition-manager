package com.goelinfosys.tuitionmanager.feature.students

import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.ui.AppViewModel

@Composable
fun StudentEditScreen(
    vm: AppViewModel, snap: Snapshot, studentId: String?, padding: PaddingValues,
    deleted: () -> Unit = {}, done: (String) -> Unit,
) {
    var saving by remember { mutableStateOf(false) }
    val failures by vm.failures.collectAsState()
    LaunchedEffect(failures) { saving = false }
    var confirmDelete by remember { mutableStateOf(false) }
    var base by remember { mutableStateOf<StudentEntity?>(null) }
    LaunchedEffect(studentId) {
        base = studentId?.let { snap.studentById[it] } ?: vm.newStudent("")
    }
    val s = base ?: return
    var name by remember(s.id) { mutableStateOf(s.name) }
    var mobile by remember(s.id) { mutableStateOf(s.mobile) }
    var parent by remember(s.id) { mutableStateOf(s.parentMobile) }
    var school by remember(s.id) { mutableStateOf(s.schoolCollege) }
    var cls by remember(s.id) { mutableStateOf(s.classYear) }
    var board by remember(s.id) { mutableStateOf(s.board) }
    var address by remember(s.id) { mutableStateOf(s.address) }
    var notes by remember(s.id) { mutableStateOf(s.notes) }
    var status by remember(s.id) { mutableStateOf(s.status) }
    var joined by remember(s.id) { mutableStateOf(java.time.LocalDate.parse(s.joinedOn)) }
    var birthday by remember(s.id) { mutableStateOf(s.birthday?.let(java.time.LocalDate::parse)) }
    var photo by remember(s.id) { mutableStateOf(s.photo) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // FR-01: a photo from the phone's gallery (no permission needed with the system photo picker).
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) com.goelinfosys.tuitionmanager.core.Photos.save(ctx, uri, "${s.id}-${System.currentTimeMillis()}.jpg")?.let { photo = it } }

    Column(
        Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            com.goelinfosys.tuitionmanager.ui.components.Avatar(name.ifBlank { "?" }, Modifier.size(64.dp),
                com.goelinfosys.tuitionmanager.core.Photos.file(ctx, photo))
            androidx.compose.material3.TextButton(onClick = {
                pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text(if (photo == null) "Add photo" else "Change photo") }
            if (photo != null) androidx.compose.material3.TextButton(onClick = { photo = null }) { Text("Remove") }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        OutlinedTextField(mobile, { mobile = com.goelinfosys.tuitionmanager.core.Phones.clean(it) }, label = { Text("Mobile") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(parent, { parent = com.goelinfosys.tuitionmanager.core.Phones.clean(it) }, label = { Text("Parent's mobile") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        // FR-68: type, or pick from values used before (most used first).
        SuggestField(school, { school = it }, "School or college", usedBefore(snap.students.map { it.schoolCollege }), Modifier.fillMaxWidth(),
            KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SuggestField(cls, { cls = it }, "Class / year", usedBefore(snap.students.map { it.classYear }), Modifier.weight(1f))
            SuggestField(board, { board = it }, "Board / university", usedBefore(snap.students.map { it.board }), Modifier.weight(1f),
                KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
        }
        // D10: the real joining date, for old students entered later.
        com.goelinfosys.tuitionmanager.ui.components.DateButton("Joined on", joined, { joined = it }, Modifier.fillMaxWidth(),
            latest = com.goelinfosys.tuitionmanager.core.Dates.today())
        // FR-60: birthdays show on Home on the day.
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            val b = birthday
            if (b == null) {
                androidx.compose.material3.OutlinedButton(onClick = { birthday = com.goelinfosys.tuitionmanager.core.Dates.today().minusYears(15) },
                    modifier = Modifier.weight(1f)) { Text("Add birthday") }
            } else {
                com.goelinfosys.tuitionmanager.ui.components.DateButton("Birthday", b, { birthday = it }, Modifier.weight(1f),
                    latest = com.goelinfosys.tuitionmanager.core.Dates.today())
                androidx.compose.material3.TextButton(onClick = { birthday = null }) { Text("Clear") }
            }
        }
        OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
        if (studentId != null) {
            Text("Status", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("active" to "Active", "completed" to "Completed", "left" to "Left").forEach { (k, v) ->
                    FilterChip(status == k, { status = k }, label = { Text(v) })
                }
            }
        }
        Button(
            onClick = {
                val out = s.copy(name = name.trim(), mobile = mobile, parentMobile = parent, schoolCollege = school.trim(),
                    classYear = cls.trim(), board = board.trim(), address = address.trim(), notes = notes.trim(), status = status, joinedOn = joined.toString(),
                    birthday = birthday?.toString(), photo = photo)
                saving = true
                vm.saveStudent(out) { done(out.id) }
            },
            enabled = !saving && name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            contentPadding = PaddingValues(16.dp),
        ) { Text("Save") }
        // D3: remove a student added by mistake, or on their request.
        if (studentId != null) {
            androidx.compose.material3.TextButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Delete this student", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete && studentId != null) {
        val receipts = snap.payments.count { it.studentId == studentId && it.cancelledOn == null }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${s.name}?") },
            text = {
                Text(
                    "Their courses, classes, fees and contact details are removed. " + if (receipts > 0)
                        "Their $receipts receipt(s) stay in the Payments list under their name, because receipts are never deleted. " +
                            "Cancel a receipt first if it was entered by mistake."
                    else "This cannot be undone.",
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirmDelete = false; saving = true; vm.deleteStudent(studentId, deleted) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}

/** Distinct values used before, most used first (ties: most recent first). Blanks left out. */
private fun usedBefore(values: List<String>): List<String> {
    val clean = values.map { it.trim() }.filter { it.isNotEmpty() }
    val counts = clean.groupingBy { it.lowercase() }.eachCount()
    return clean.asReversed().distinctBy { it.lowercase() }.sortedByDescending { counts[it.lowercase()] }
}

/** A text box with a drop-down of earlier values that narrows as you type. The keyboard stays up. */
@Composable
private fun SuggestField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    options: List<String>,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
) {
    var open by remember { mutableStateOf(false) }
    val shown = options.filter { it.contains(value.trim(), ignoreCase = true) && !it.equals(value.trim(), ignoreCase = true) }.take(8)
    Box(modifier) {
        OutlinedTextField(
            value, { onChange(it); open = true }, label = { Text(label) }, singleLine = true, keyboardOptions = keyboard,
            trailingIcon = {
                if (options.isNotEmpty()) IconButton(onClick = { open = !open }) {
                    Icon(if (open && shown.isNotEmpty()) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown, "Show earlier entries")
                }
            },
            modifier = Modifier.fillMaxWidth().onFocusChanged { open = it.isFocused },
        )
        DropdownMenu(
            expanded = open && shown.isNotEmpty(),
            onDismissRequest = { open = false },
            properties = PopupProperties(focusable = false),
        ) {
            shown.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { onChange(o); open = false }) }
        }
    }
}
