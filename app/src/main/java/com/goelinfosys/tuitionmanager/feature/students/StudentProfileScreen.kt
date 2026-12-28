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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.core.Money
import com.goelinfosys.tuitionmanager.data.db.EnrolmentEntity
import com.goelinfosys.tuitionmanager.data.repo.Snapshot
import com.goelinfosys.tuitionmanager.data.repo.classHistory
import com.goelinfosys.tuitionmanager.data.repo.feeHistory
import com.goelinfosys.tuitionmanager.feature.fees.PaymentSheet
import com.goelinfosys.tuitionmanager.feature.fees.PaidFor
import com.goelinfosys.tuitionmanager.feature.fees.CommissionDialog
import com.goelinfosys.tuitionmanager.feature.fees.CommissionRows
import com.goelinfosys.tuitionmanager.feature.fees.PaidForDialog
import com.goelinfosys.tuitionmanager.feature.fees.ShareLine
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

val feeTypeLabel = mapOf("MONTHLY" to "Monthly", "FULL_COURSE" to "Full course", "PER_CLASS" to "Per class", "NOT_FIXED" to "No fixed fee")

fun scheduleText(snap: Snapshot, e: EnrolmentEntity): String {
    val today = Dates.today()
    val current = snap.slots.filter { it.enrolmentId == e.id && (it.validTo == null || !LocalDate.parse(it.validTo).isBefore(today)) }
    // Days that end today because they were changed give way to the new ones.
    val slots = current.filter { it.validTo == null }.ifEmpty { current }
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
    // BR-36: set when a payment sits on a later month while an older one is due.
    val ordered = remember(snap, studentId, today) { snap.inDateOrder(studentId, today) }
    var askOrder by remember { mutableStateOf(false) }
    val classes = remember(snap, studentId) { snap.classHistory(studentId) }
    var showPay by remember { mutableStateOf(false) }
    var placeFor by remember { mutableStateOf<String?>(null) }
    var cancelId by remember { mutableStateOf<String?>(null) }
    var addCommission by remember { mutableStateOf(false) }
    val viaTutorial = enrolments.filter { it.tutorialId != null && it.status != "changed" }
        .sortedWith(compareBy<EnrolmentEntity> { it.status != "active" }.thenByDescending { it.startOn }).firstOrNull()
    var feeOf by remember { mutableStateOf<com.goelinfosys.tuitionmanager.domain.fee.Charge?>(null) }
    var moveId by remember { mutableStateOf<String?>(null) }
    var endId by remember { mutableStateOf<String?>(null) }
    var editId by remember { mutableStateOf<String?>(null) }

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
                        // BR-31: nothing is ever due when no course has a fixed fee, so show what came in.
                        val onlyReceived = enrolments.isNotEmpty() && !snap.hasFixedFee(studentId)
                        Text(if (onlyReceived) stringResource(R.string.received_so_far) else if (ledger.advancePaise > 0) "Advance" else "Due now", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        AnimatedMoney(if (onlyReceived) ledger.totalPaidPaise else if (ledger.advancePaise > 0) ledger.advancePaise else ledger.duePaise,
                            color = if (ledger.duePaise > 0) StatusColors.overdue else MaterialTheme.colorScheme.onPrimaryContainer)
                        if (!onlyReceived) Text("Paid so far ${Money.rupees(ledger.totalPaidPaise)}", style = MaterialTheme.typography.bodySmall,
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
                        "${snap.enrolmentLabel(o)}: " +
                            (if (o.feeType == "NOT_FIXED") "no fixed fee" else "earlier fee ${Money.rupees(o.amountPaise)}" +
                                (if (o.feeType == "PER_CLASS") " per class" else " a month")) +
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
                        Pill(feeTypeLabel[e.feeType] + (if (e.feeType == "NOT_FIXED") "" else if (e.billing == "PREPAID") " · Prepaid" else " · Postpaid"), MaterialTheme.colorScheme.primary)
                    }
                    val feeText = when (e.feeType) {
                        "NOT_FIXED" -> ""
                        "PER_CLASS" -> "${Money.rupees(e.amountPaise)} per class · "
                        "MONTHLY" -> "${Money.rupees(e.amountPaise)} a month · " + (e.firstMonthPaise?.let { "first month ${Money.rupees(it)} · " } ?: "")
                        else -> "${Money.rupees(e.amountPaise)} · "
                    }
                    Text("$feeText$held classes held",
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
                    snap.tutorialName(e)?.let { Text("Through $it", style = MaterialTheme.typography.bodyMedium) }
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
        // FR-22: every class held, month by month, with attendance.
        if (classes.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.class_history)) }
            item { ClassHistory(classes) }
        }
        item { SectionTitle(stringResource(R.string.fees_and_payments)) }
        if (ordered != null) item { OutOfOrderNote(onFix = { askOrder = true }) }
        item {
            // BR-29: each fee with the payments that paid it, in one list.
            val history = remember(ledger, payments, today) { feeHistory(ledger, payments, today) }
            FeesAndPayments(history, today, PaymentActions(changeFee = { moveId = it }, correct = { editId = it }, cancel = { cancelId = it }),
                // BR-33: a tutorial can pay less for any month.
                canChangeFee = { c -> snap.enrolmentById[c.enrolmentId]?.let { it.feeType == "MONTHLY" && snap.collectorOf(it) == "tutorial" } == true },
                onChangeFee = { feeOf = it })
        }
        // FR-84: what the teacher owes the tutorial for this student.
        val commissions = snap.commissions.filter { it.studentId == studentId }
        if (viaTutorial != null || commissions.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle(stringResource(R.string.commission)) {
                    if (viaTutorial != null) TextButton(onClick = { addCommission = true }) { Icon(Icons.Default.Add, null); Text(stringResource(R.string.commission_add)) }
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    ShareLine(snap.shareOf(studentId, today), Modifier.padding(16.dp))
                    if (commissions.isEmpty()) Text(stringResource(R.string.commission_none_owed), Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else CommissionRows(vm, commissions.sortedWith(compareBy({ it.paidOn != null }, { it.owedOn }))) { c ->
                        snap.tutorials.firstOrNull { it.id == c.tutorialId }?.name ?: ""
                    }
                }
            }
        }
    }

    if (askOrder && ordered != null) DateOrderDialog(ledger.duePaise, ordered.duePaise, onDismiss = { askOrder = false }) {
        askOrder = false; vm.payOldestFirst(st.id)
    }
    if (addCommission && viaTutorial != null) {
        CommissionDialog(stringResource(R.string.commission_add_title), null, today, onDismiss = { addCommission = false }) { amount, on ->
            vm.addCommission(viaTutorial.id, amount, on); addCommission = false
        }
    }
    if (showPay) PaymentSheet(vm, snap, st.id, ledger.duePaise, onDismiss = { showPay = false })
    feeOf?.let { c ->
        MonthFeeDialog(c, snap.enrolmentById[c.enrolmentId]?.amountPaise ?: 0, onDismiss = { feeOf = null }) {
            vm.setMonthFee(c.enrolmentId, c.periodOn, it); feeOf = null
        }
    }
    moveId?.let { id ->
        val p = payments.firstOrNull { it.id == id }
        val current = p?.forPeriod?.let { per -> p.enrolmentId?.let { PaidFor(it, LocalDate.parse(per)) } }
        val notFixed = snap.notFixedCourses(st.id)
        val options = ledger.charges.filter { snap.enrolmentById[it.charge.enrolmentId]?.feeType != "NOT_FIXED" && it.charge.amountPaise > 0 && !it.charge.dueOn.isAfter(today.plusDays(62)) }
        PaidForDialog(p?.let { "${Money.rupees(it.amountPaise)} paid ${Dates.show(LocalDate.parse(it.paidOn))} is for" } ?: "Payment is for", options, current, onDismiss = { moveId = null },
            openCourses = notFixed.map { PaidFor(it.id, p?.paidOn?.let(LocalDate::parse) ?: today) to snap.enrolmentLabel(it) },
            oldestFirst = snap.hasFixedFee(st.id)) {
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
            com.goelinfosys.tuitionmanager.feature.fees.EditPaymentDialog(p, onDismiss = { editId = null }) { amt, mode, on ->
                vm.editPayment(id, amt, mode, on); editId = null
            }
        }
    }
    cancelId?.let { id -> CancelReceiptDialog(onDismiss = { cancelId = null }, onConfirm = { vm.cancelPayment(id); cancelId = null }) }
}

@Composable
fun CancelReceiptDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cancel this receipt?") },
        text = { Text("The receipt stays in the list as cancelled.") },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Cancel receipt") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
    )
}

private enum class PlaceFix { LOCATION_SETTINGS, APP_SETTINGS, SAVE_ANYWAY, RETRY }

/** What happened on the last "save this place" tap, shown on the course card until the next tap. */
private data class PlaceNote(val enrolmentId: String, val text: String, val fix: PlaceFix, val lat: Double? = null, val lng: Double? = null)
