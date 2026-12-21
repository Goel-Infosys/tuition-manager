package com.goelinfosys.tuitionmanager.feature.students

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.feature.fees.PaymentSheet
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.ui.components.AnimatedMoney
import com.goelinfosys.tuitionmanager.ui.components.Avatar
import com.goelinfosys.tuitionmanager.ui.components.Pill
import com.goelinfosys.tuitionmanager.ui.components.SectionTitle
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import com.goelinfosys.tuitionmanager.work.PhoneLocation
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

val feeTypeLabel = mapOf("MONTHLY" to "Monthly", "FULL_COURSE" to "Full course", "PER_CLASS" to "Per class")

fun scheduleText(snap: Snapshot, e: EnrolmentEntity): String {
    val today = Dates.today()
    val slots = snap.slots.filter { it.enrolmentId == e.id && (it.validTo == null || !LocalDate.parse(it.validTo).isBefore(today)) }
    if (slots.isEmpty()) return "No fixed days"
    return slots.groupBy { it.startTime to it.endTime }.entries.joinToString("; ") { (t, list) ->
        val days = list.sortedBy { it.weekday }.joinToString(", ") { DayOfWeek.of(it.weekday).getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }
        "$days ${Dates.showTime(LocalTime.parse(t.first))}-${Dates.showTime(LocalTime.parse(t.second))}"
    }
}

@Composable
fun StudentProfileScreen(
    vm: AppViewModel, snap: Snapshot, studentId: String, padding: PaddingValues,
    edit: () -> Unit, enrol: (String?) -> Unit,
) {
    val st = snap.studentById[studentId] ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = Dates.today()
    val ledger = snap.ledgerFor(studentId, today)
    val enrolments = snap.enrolments.filter { it.studentId == studentId }
    val payments = snap.payments.filter { it.studentId == studentId }
    var showPay by remember { mutableStateOf(false) }
    var placeFor by remember { mutableStateOf<String?>(null) }
    var cancelId by remember { mutableStateOf<String?>(null) }

    var locating by remember { mutableStateOf<String?>(null) }
    fun findAndSave(id: String) {
        if (!PhoneLocation.isOn(ctx)) { vm.toast("Location is off. Turn it on from the quick settings and tap again."); return }
        locating = id
        scope.launch {
            val loc = PhoneLocation.current(ctx)
            locating = null
            when {
                loc == null -> vm.toast("Could not find your location. Step near a window or outside and try again.")
                loc.hasAccuracy() && loc.accuracy > 150f ->
                    vm.toast("Location is rough (about ${loc.accuracy.toInt()} m), so it was not saved. Step near a window and try again.")
                else -> vm.setPlace(id, loc.latitude, loc.longitude)
            }
        }
    }
    val locationPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val id = placeFor
        when {
            id == null -> {}
            PhoneLocation.hasPrecise(ctx) -> findAndSave(id)
            // R3: "Approximate" only gives fixes of a few km, so a place cannot be saved with it.
            PhoneLocation.hasForeground(ctx) -> {
                vm.toast("Precise location is needed to save a place. In Permissions > Location, turn on \"Use precise location\".")
                PhoneLocation.openAppSettings(ctx)
            }
            else -> vm.toast("Location permission is needed to save the place")
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 8.dp, 16.dp, padding.calculateBottomPadding() + 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(st.name, Modifier.size(56.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(st.name, style = MaterialTheme.typography.headlineSmall)
                    Text(listOf(st.classYear, st.board, st.schoolCollege).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Joined ${Dates.show(LocalDate.parse(st.joinedOn))}" },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = edit) { Icon(Icons.Default.Edit, null); Spacer(Modifier.width(4.dp)); Text("Edit") }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Student" to st.mobile, "Parent" to st.parentMobile).filter { it.second.isNotBlank() }.forEach { (who, num) ->
                    AssistChip(onClick = { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$num"))) },
                        label = { Text("Call $who") }, leadingIcon = { Icon(Icons.Default.Call, null, Modifier.size(18.dp)) })
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (ledger.advancePaise > 0) "Advance" else "Due now", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        AnimatedMoney(if (ledger.advancePaise > 0) ledger.advancePaise else ledger.duePaise,
                            color = if (ledger.duePaise > 0) StatusColors.overdue else MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Paid so far ${Money.rupees(ledger.totalPaidPaise)}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Button(onClick = { showPay = true }) { Icon(Icons.Default.Payments, null); Spacer(Modifier.width(6.dp)); Text("Record payment") }
                }
            }
        }
        item { SectionTitle("Courses") { TextButton(onClick = { enrol(null) }) { Icon(Icons.Default.Add, null); Text("Add course") } } }
        // BR-18: earlier fees of a course whose fee changed, shown as one line each.
        val oldFees = enrolments.filter { it.status == "changed" }
        if (oldFees.isNotEmpty()) item {
            Column(Modifier.padding(horizontal = 4.dp)) {
                oldFees.sortedBy { it.startOn }.forEach { o ->
                    Text(
                        "${snap.enrolmentLabel(o)}: earlier fee ${Money.rupees(o.amountPaise)}" +
                            (if (o.feeType == "PER_CLASS") " per class" else " a month") +
                            " until ${o.endOn?.let { Dates.show(LocalDate.parse(it)) } ?: ""}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(enrolments.filter { it.status != "changed" }, key = { it.id }) { e ->
            val held = snap.sessions.count { it.enrolmentId == e.id && it.status == "held" }
            Card(onClick = { enrol(e.id) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(snap.enrolmentLabel(e), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill(feeTypeLabel[e.feeType] + " · " + (if (e.billing == "PREPAID") "Prepaid" else "Postpaid"), MaterialTheme.colorScheme.primary)
                    }
                    Text("${Money.rupees(e.amountPaise)}${if (e.feeType == "PER_CLASS") " per class" else if (e.feeType == "MONTHLY") " a month" else ""} · $held classes held",
                        style = MaterialTheme.typography.bodyMedium)
                    Text(scheduleText(snap, e), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (e.mode == "home" && e.status == "active") {
                        val savePlace: () -> Unit = {
                            placeFor = e.id
                            if (PhoneLocation.hasPrecise(ctx)) findAndSave(e.id)
                            else locationPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                        AnimatedVisibility(locating == e.id) {
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Finding your location...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (locating != e.id) AnimatedContent(targetState = Pair(e.placeLat != null, e.placeSavedAt), label = "place") { (saved, at) ->
                            if (!saved) {
                                OutlinedButton(onClick = savePlace, modifier = Modifier.padding(top = 8.dp)) {
                                    Icon(Icons.Default.MyLocation, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                                    Text("I'm here: save this place")
                                }
                            } else {
                                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        Modifier.background(StatusColors.held.copy(alpha = 0.14f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Default.CheckCircle, null, tint = StatusColors.held, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Place saved" + (at?.let { " · " + Dates.showStamp(it) } ?: ""),
                                            color = StatusColors.held, style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    TextButton(onClick = savePlace) { Text("Update") }
                                }
                            }
                        }
                        if (e.placeLat != null && !e.autoAttendance) {
                            Text("Automatic attendance is off for this course", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item { SectionTitle("Fee details") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    val rows = ledger.charges.filter { !it.charge.dueOn.isAfter(today.plusDays(31)) }.reversed().take(24)
                    if (rows.isEmpty()) Text("Nothing charged yet", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    rows.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.charge.label, style = MaterialTheme.typography.bodyMedium)
                                Text("Due ${Dates.show(c.charge.dueOn)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(Money.rupees(c.charge.amountPaise), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(8.dp))
                            when {
                                c.outstandingPaise == 0L -> Pill("Paid", StatusColors.held)
                                c.charge.dueOn.isAfter(today) -> Pill("Upcoming", MaterialTheme.colorScheme.primary)
                                else -> Pill("Due", StatusColors.overdue)
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Payments") }
        items(payments, key = { it.id }) { p ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${Money.rupees(p.amountPaise)} · ${p.mode.uppercase()}", style = MaterialTheme.typography.titleSmall)
                        Text("Receipt ${p.receiptNo} · ${Dates.show(LocalDate.parse(p.paidOn))}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p.cancelledOn != null) Text("Cancelled: ${p.cancelReason}", style = MaterialTheme.typography.bodySmall, color = StatusColors.overdue)
                    }
                    if (p.cancelledOn == null) TextButton(onClick = { cancelId = p.id }) { Text("Cancel") }
                }
            }
        }
    }

    if (showPay) PaymentSheet(vm, snap, st.id, ledger.duePaise, onDismiss = { showPay = false })
    cancelId?.let { id -> CancelReceiptDialog(onDismiss = { cancelId = null }, onConfirm = { vm.cancelPayment(id, it); cancelId = null }) }
}

@Composable
fun CancelReceiptDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var reason by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cancel this receipt?") },
        text = {
            Column {
                Text("The receipt stays in the list as cancelled and its number is not used again.")
                androidx.compose.material3.OutlinedTextField(reason, { reason = it }, label = { Text("Reason *") }, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(reason.trim()) }, enabled = reason.isNotBlank()) { Text("Cancel receipt") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
    )
}
