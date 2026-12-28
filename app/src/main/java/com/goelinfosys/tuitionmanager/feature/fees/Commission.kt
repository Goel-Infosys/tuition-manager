package com.goelinfosys.tuitionmanager.feature.fees

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.CommissionEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.TutorialCommission
import com.goelinfosys.tuitionmanager.data.repo.TutorialShare
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.AnimatedMoney
import com.goelinfosys.tuitionmanager.ui.components.DateButton
import com.goelinfosys.tuitionmanager.ui.components.EmptyState
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import java.time.LocalDate

/** FR-84: commission still to pay, by tutorial. Paid ones show on tap. */
@Composable
fun CommissionTab(vm: AppViewModel, snap: Snapshot, bottom: androidx.compose.ui.unit.Dp, openStudent: (String) -> Unit) {
    val students = remember(snap) { snap.tutorialStudents() }
    val unpaid = snap.unpaidCommission()
    val paid = snap.paidCommission()
    var showPaid by rememberSaveable { mutableStateOf(false) }
    LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, bottom), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.padding(bottom = 8.dp)) {
                Text(stringResource(R.string.commission_total), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AnimatedMoney(unpaid.sumOf { it.totalPaise })
            }
        }
        if (unpaid.isEmpty()) item { EmptyState(Icons.Default.CheckCircle, stringResource(R.string.commission_all_paid), stringResource(R.string.commission_none_due)) }
        items(unpaid, key = { "u" + it.tutorialId }) { TutorialCard(vm, snap, it, Modifier.animateItem()) }
        if (paid.isNotEmpty()) item {
            TextButton(onClick = { showPaid = !showPaid }) { Text(stringResource(if (showPaid) R.string.commission_hide_paid else R.string.commission_show_paid)) }
        }
        if (showPaid) items(paid, key = { "p" + it.tutorialId }) { TutorialCard(vm, snap, it, Modifier.animateItem()) }
        // BR-38: what each tutorial student's parent paid, and how it was shared.
        if (students.isNotEmpty()) item { Text(stringResource(R.string.tutorial_students), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium) }
        items(students, key = { "s" + it.id }) { st ->
            Card(onClick = { openStudent(st.id) }, modifier = Modifier.fillMaxWidth().animateItem(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(st.name, style = MaterialTheme.typography.titleSmall)
                    ShareLine(snap.shareOf(st.id, Dates.today()))
                }
            }
        }
    }
}

/** BR-38: parent paid, commission and what the teacher got, side by side. */
@Composable
fun ShareLine(s: TutorialShare, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(R.string.share_parent_paid to s.parentPaidPaise, R.string.commission to s.commissionPaise, R.string.share_i_got to s.gotPaise).forEach { (label, paise) ->
            Column(Modifier.weight(1f)) {
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.rupees(paise), style = MaterialTheme.typography.titleMedium,
                    color = if (label == R.string.share_i_got) StatusColors.held else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun TutorialCard(vm: AppViewModel, snap: Snapshot, t: TutorialCommission, modifier: Modifier) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(t.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(Money.rupees(t.totalPaise), style = MaterialTheme.typography.titleMedium)
            }
            CommissionRows(vm, t.items) { snap.nameOf(it.studentId) }
        }
    }
}

/** One line for each commission, with Mark paid, and a tap to correct it. [title] is the student or the tutorial. */
@Composable
fun CommissionRows(vm: AppViewModel, items: List<CommissionEntity>, title: (CommissionEntity) -> String) {
    var payId by remember { mutableStateOf<String?>(null) }
    var editId by remember { mutableStateOf<String?>(null) }
    Column(Modifier.animateContentSize()) {
        items.forEachIndexed { i, c ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(title(c), style = MaterialTheme.typography.bodyLarge)
                    val paidOn = c.paidOn
                    Text(
                        if (paidOn != null) stringResource(R.string.commission_paid_on, Money.rupees(c.amountPaise), Dates.show(LocalDate.parse(paidOn)))
                        else stringResource(R.string.commission_since, Money.rupees(c.amountPaise), Dates.show(LocalDate.parse(c.owedOn))),
                        style = MaterialTheme.typography.bodySmall, color = if (paidOn != null) StatusColors.held else StatusColors.overdue,
                    )
                }
                TextButton(onClick = { editId = c.id }) { Text(stringResource(R.string.commission_edit)) }
                if (c.paidOn == null) TextButton(onClick = { payId = c.id }) { Text(stringResource(R.string.commission_mark_paid)) }
                else TextButton(onClick = { vm.setCommissionPaid(c.id, null) }) { Text(stringResource(R.string.commission_not_paid)) }
            }
        }
    }
    items.firstOrNull { it.id == payId }?.let { c ->
        MarkPaidDialog(c, title(c), onDismiss = { payId = null }) { vm.setCommissionPaid(c.id, it); payId = null }
    }
    items.firstOrNull { it.id == editId }?.let { c ->
        CommissionDialog(stringResource(R.string.commission_edit_title), c.amountPaise, LocalDate.parse(c.owedOn), onDismiss = { editId = null },
            onDelete = { vm.deleteCommission(c.id); editId = null }) { amount, on -> vm.editCommission(c.id, amount, on); editId = null }
    }
}

@Composable
private fun MarkPaidDialog(c: CommissionEntity, name: String, onDismiss: () -> Unit, onPaid: (LocalDate) -> Unit) {
    var on by remember { mutableStateOf(Dates.today()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.commission_pay_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("$name \u00B7 ${Money.rupees(c.amountPaise)}")
                DateButton(stringResource(R.string.commission_paid_date), on, { on = it }, Modifier.fillMaxWidth(), latest = Dates.today())
            }
        },
        confirmButton = { TextButton(onClick = { onPaid(on) }) { Text(stringResource(R.string.commission_mark_paid)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** Adds or corrects a commission. [onDelete] is null for a new one. */
@Composable
fun CommissionDialog(title: String, amountPaise: Long?, owedOn: LocalDate, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onSave: (Long, LocalDate) -> Unit) {
    var amount by remember { mutableStateOf(amountPaise?.let(Money::plain) ?: "") }
    var on by remember { mutableStateOf(owedOn) }
    val paise = Money.toPaise(amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.commission_amount)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                DateButton(stringResource(R.string.commission_owed_date), on, { on = it }, Modifier.fillMaxWidth())
                if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.commission_delete), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(enabled = paise != null && paise > 0, onClick = { if (paise != null) onSave(paise, on) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
