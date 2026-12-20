package com.goelinfosys.tuitionmanager.feature.students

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.data.db.StudentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.studentDefaults
import com.goelinfosys.tuitionmanager.ui.AppViewModel

@Composable
fun StudentEditScreen(vm: AppViewModel, snap: Snapshot, studentId: String?, padding: PaddingValues, done: (String) -> Unit) {
    var base by remember { mutableStateOf<StudentEntity?>(null) }
    LaunchedEffect(studentId) {
        base = studentId?.let { snap.studentById[it] } ?: vm.newStudent("").let { n ->
            // FR-68: a new student starts with the school, class and board used most.
            val d = snap.studentDefaults()
            n.copy(schoolCollege = d.school, classYear = d.classYear, board = d.board)
        }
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

    Column(
        Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(name, { name = it }, label = { Text("Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        OutlinedTextField(mobile, { mobile = it.filter(Char::isDigit).take(10) }, label = { Text("Mobile") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(parent, { parent = it.filter(Char::isDigit).take(10) }, label = { Text("Parent's mobile") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(school, { school = it }, label = { Text("School or college") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(cls, { cls = it }, label = { Text("Class / year") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(board, { board = it }, label = { Text("Board / university") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        if (studentId == null && (s.schoolCollege.isNotEmpty() || s.classYear.isNotEmpty() || s.board.isNotEmpty())) {
            Text("School, class and board are filled from your usual entries. Change them if needed.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    classYear = cls.trim(), board = board.trim(), address = address.trim(), notes = notes.trim(), status = status)
                vm.saveStudent(out) { done(out.id) }
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            contentPadding = PaddingValues(16.dp),
        ) { Text("Save") }
    }
}
