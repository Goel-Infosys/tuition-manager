package com.goelinfosys.tuitionmanager.feature.students

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.MoreVert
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
import com.goelinfosys.tuitionmanager.data.repo.commissionText
import com.goelinfosys.tuitionmanager.feature.fees.PaymentSheet
import com.goelinfosys.tuitionmanager.feature.fees.PaidFor
import com.goelinfosys.tuitionmanager.feature.fees.PaidForDialog
import com.goelinfosys.tuitionmanager.feature.fees.coversText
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
    var moveId by remember { mutableStateOf<String?>(null) }
    var endId by remember { mutableStateOf<String?>(null) }
    var editId by remember { mutableStateOf<String?>(null) }
    var allFees by remember { mutableStateOf(false) }
    var allClasses by remember { mutableStateOf(false) }
    val receiptOf = payments.associate { it.id to it.receiptNo.substringAfterLast('/') }

    // Save place: every tap ends in something the teacher can see on the card itself (spinner, message
    // with a button, or the saved tick), not only a short message at the bottom of the screen.
    var locating by remember { mutableStateOf<String?>(null) }
    var placeNote by remember { mutableStateOf<PlaceNote?>(null) }
    fun findAndSave(id: String) {
        placeNote = null
        if (!PhoneLocation.isOn(ctx)) {
            placeNote = PlaceNote(id, "Location is off on this phone. Turn it on, then tap again.", PlaceFix.LOCATION_SETTINGS)
            return
        }
        locating = id
        scope.launch {
            val loc = try { PhoneLocation.current(ctx) } catch (e: Exception) { null }
            locating = null
            placeNote = when {
                loc == null -> PlaceNote(id, "Could not find your location. Step near a window or outside and tap again.", PlaceFix.RETRY)
                loc.hasAccuracy() && loc.accuracy > 150f ->
                    PlaceNote(id, "Location is rough (about ${loc.accuracy.toInt()} m). Try again near a window, or save it as it is.",
                        PlaceFix.SAVE_ANYWAY, loc.latitude, loc.longitude)
                else -> { vm.setPlace(id, loc.latitude, loc.longitude); null }
            }
        }
    }
    val locationPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        val id = placeFor ?: return@rememberLauncherForActivityResult
        placeNote = when {
            PhoneLocation.hasPrecise(ctx) -> { findAndSave(id); null }
            // R3: "Approximate" only gives fixes of a few km, so a place cannot be saved with it.
            PhoneLocation.hasForeground(ctx) -> PlaceNote(id,
                "The app has only approximate location. Open settings, tap Permissions > Location and turn on \"Use precise location\".",
                PlaceFix.APP_SETTINGS)
            // Android stops showing the permission box after two refusals; then only settings can allow it.
            else -> PlaceNote(id,
                "Location permission is off for this app. Open settings, tap Permissions > Location and choose \"Allow only while using the app\".",
                PlaceFix.APP_SETTINGS)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp, padding.calculateTopPadding() + 8.dp, 16.dp, padding.calculateBottomPadding() + 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(st.name, Modifier.size(56.dp), com.goelinfosys.tuitionmanager.core.Photos.file(ctx, st.photo))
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
                    Button(onClick = { showPay = true }) { Icon(Icons.Default.Payments, null); Spacer(Modifier.width(6.dp)); Text("Collect") }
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
                    // BR-24, BR-25: the payment day once it was changed, and a break that is on or coming.
                    val br = snap.breaksOf(e.id).lastOrNull { it.backOn == null || it.backOn.isAfter(today) }?.takeIf { e.status == "active" }
                    if (br != null) Text(
                        (if (br.covers(today)) "On a break since " else "Break from ") + Dates.show(br.from) +
                            (br.backOn?.let { ", starts again ${Dates.show(it)}" } ?: ", restart date not set"),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                    )
                    if (br != null && br.covers(today)) Row {
                        TextButton(onClick = { enrol(e.id) }) { Text(if (br.backOn == null) "Set restart date" else "Change restart date") }
                        TextButton(onClick = { endId = e.id }) { Text("Not coming back") }
                    }
                    val moved = (snap.shiftsOf(e.id).map { it.on } + snap.breaksOf(e.id).mapNotNull { it.backOn }).maxOrNull()
                    if (e.feeType == "MONTHLY" && br == null && moved != null) {
                        Text("Pays on the ${ordinal(moved.dayOfMonth)} of each month" + (if (moved.isAfter(today)) " from ${Dates.show(moved)}" else ""),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    snap.commissionText(e)?.let { Text("Through $it", style = MaterialTheme.typography.bodyMedium) }
                    Text(scheduleText(snap, e), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (e.mode == "home" && e.status == "active") {
                        val savePlace: () -> Unit = {
                            placeFor = e.id
                            placeNote = null
                            if (PhoneLocation.hasPrecise(ctx)) findAndSave(e.id)
                            else locationPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                        AnimatedVisibility(locating == e.id) {
                            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Finding your location (up to 25 seconds)...", style = MaterialTheme.typography.bodyMedium)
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
                        placeNote?.takeIf { it.enrolmentId == e.id && locating != e.id }?.let { n ->
                            Column(
                                Modifier.padding(top = 8.dp).fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(12.dp)).padding(12.dp),
                            ) {
                                Text(n.text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                                Row {
                                    when (n.fix) {
                                        PlaceFix.LOCATION_SETTINGS -> TextButton(onClick = {
                                            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                                        }) { Text("Turn on location") }
                                        PlaceFix.APP_SETTINGS -> TextButton(onClick = { PhoneLocation.openAppSettings(ctx) }) { Text("Open settings") }
                                        PlaceFix.SAVE_ANYWAY -> TextButton(onClick = { vm.setPlace(e.id, n.lat!!, n.lng!!); placeNote = null }) { Text("Save as it is") }
                                        PlaceFix.RETRY -> {}
                                    }
                                    TextButton(onClick = savePlace) { Text("Try again") }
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
        // D18: class history, month by month, with attendance.
        val ids = enrolments.map { it.id }.toSet()
        val past = snap.sessions.filter { it.enrolmentId in ids && it.status in setOf("held", "absent", "cancelled") }
        if (past.isNotEmpty()) {
            item { SectionTitle("Class history") }
            item {
                val byMonth = past.groupBy { java.time.YearMonth.from(LocalDate.parse(it.onDate)) }.toSortedMap(reverseOrder())
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        val months = if (allClasses) byMonth.entries.toList() else byMonth.entries.take(6)
                        months.forEachIndexed { i, (m, list) ->
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                            val held = list.count { it.status == "held" }
                            val absent = list.count { it.status == "absent" }
                            val off = list.count { it.status == "cancelled" }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(Dates.showMonth(m), style = MaterialTheme.typography.bodyMedium)
                                    Text(listOfNotNull("$held held", absent.takeIf { it > 0 }?.let { "$it absent" }, off.takeIf { it > 0 }?.let { "$it no class" })
                                        .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (held + absent > 0) {
                                    val pct = held * 100 / (held + absent)
                                    Pill("$pct% present", if (pct >= 80) StatusColors.held else StatusColors.overdue)
                                }
                            }
                        }
                        if (byMonth.size > 6) {
                            TextButton(onClick = { allClasses = !allClasses }, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(if (allClasses) "Show fewer" else "Show all ${byMonth.size} months")
                            }
                        }
                    }
                }
            }
        }
        item { SectionTitle("Fee details") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    val shown = ledger.charges.filter { !it.charge.dueOn.isAfter(today.plusDays(31)) }.reversed()
                    val rows = if (allFees) shown else shown.take(12)
                    if (rows.isEmpty()) Text("Nothing charged yet", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    rows.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.charge.label, style = MaterialTheme.typography.bodyMedium)
                                Text("Due ${Dates.show(c.charge.dueOn)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                // BR-20: which payment(s) paid this fee, so it is clear when each month was paid.
                                if (c.paidBy.isNotEmpty()) {
                                    Text(
                                        c.paidBy.joinToString(", ") { "Paid ${Dates.show(it.paidOn)} (receipt ${receiptOf[it.paymentId] ?: "-"})" } +
                                            if (c.outstandingPaise > 0) " · ${Money.rupees(c.outstandingPaise)} left" else "",
                                        style = MaterialTheme.typography.bodySmall, color = StatusColors.held,
                                    )
                                }
                            }
                            Text(Money.rupees(c.charge.amountPaise), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(8.dp))
                            when {
                                c.outstandingPaise == 0L -> Pill("Paid", StatusColors.held)
                                c.paidPaise > 0 && c.charge.dueOn.isAfter(today) -> Pill("Part paid", MaterialTheme.colorScheme.primary)
                                c.charge.dueOn.isAfter(today) -> Pill("Upcoming", MaterialTheme.colorScheme.primary)
                                c.paidPaise > 0 -> Pill("Part paid", StatusColors.overdue)
                                else -> Pill("Due", StatusColors.overdue)
                            }
                        }
                    }
                    if (shown.size > 12) {
                        TextButton(onClick = { allFees = !allFees }, modifier = Modifier.padding(horizontal = 8.dp)) {
                            Text(if (allFees) "Show fewer" else "Show all ${shown.size}")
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
                        ledger.covers[p.id]?.takeIf { p.cancelledOn == null }?.let { list ->
                            val parts = list.map { c -> c to (ledger.charges.first { it.charge == c }.paidBy.filter { it.paymentId == p.id }.sumOf { it.amountPaise }) }
                            Text("For ${coversText(parts)}", style = MaterialTheme.typography.bodySmall, color = StatusColors.held)
                        }
                        if (p.cancelledOn == null && ledger.covers[p.id] == null) {
                            Text("Kept as advance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (p.cancelledOn != null) Text("Cancelled: ${p.cancelReason}", style = MaterialTheme.typography.bodySmall, color = StatusColors.overdue)
                    }
                    if (p.cancelledOn == null) {
                        // FR-35, BR-20: what can be done with a receipt, in one menu.
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Receipt options") }
                            androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Change month it paid") }, onClick = { menu = false; moveId = p.id })
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Correct amount or date") }, onClick = { menu = false; editId = p.id })
                                androidx.compose.material3.DropdownMenuItem(text = { Text("Cancel receipt") }, onClick = { menu = false; cancelId = p.id })
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPay) PaymentSheet(vm, snap, st.id, ledger.duePaise, onDismiss = { showPay = false })
    moveId?.let { id ->
        val p = payments.firstOrNull { it.id == id }
        val current = p?.forPeriod?.let { per -> p.enrolmentId?.let { PaidFor(it, LocalDate.parse(per)) } }
        val options = ledger.charges.filter { !it.charge.dueOn.isAfter(today.plusDays(62)) }
        PaidForDialog("Receipt ${p?.receiptNo ?: ""} is for", options, current, onDismiss = { moveId = null }) {
            vm.setPaymentFor(id, it?.enrolmentId, it?.period); moveId = null
        }
    }
    endId?.let { id ->
        val only = enrolments.none { it.id != id && it.status == "active" }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { endId = null },
            title = { Text("Stop this course?") },
            text = {
                Text((if (only) "${st.name} moves to Left. " else "") + "No more classes or fees are added. " +
                    (if (ledger.duePaise > 0) "The ${Money.rupees(ledger.duePaise)} due now stays on the Dues list. " else "") +
                    "You can start the course again later.")
            },
            confirmButton = { TextButton(onClick = { endId = null; vm.endAfterBreak(id) }) { Text("Stop course") } },
            dismissButton = { TextButton(onClick = { endId = null }) { Text("Keep on break") } },
        )
    }
    editId?.let { id ->
        payments.firstOrNull { it.id == id }?.let { p ->
            com.goelinfosys.tuitionmanager.feature.fees.EditPaymentDialog(p, onDismiss = { editId = null }) { amt, mode, on, note ->
                vm.editPayment(id, amt, mode, on, note); editId = null
            }
        }
    }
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

private enum class PlaceFix { LOCATION_SETTINGS, APP_SETTINGS, SAVE_ANYWAY, RETRY }

/** What happened on the last "save this place" tap, shown on the course card until the next tap. */
private data class PlaceNote(val enrolmentId: String, val text: String, val fix: PlaceFix, val lat: Double? = null, val lng: Double? = null)
