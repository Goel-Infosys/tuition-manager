package com.goelinfosys.tuitionmanager.feature.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.goelinfosys.tuitionmanager.R
import com.goelinfosys.tuitionmanager.BuildConfig
import com.goelinfosys.tuitionmanager.MainActivity
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.backup.BackupManager
import com.goelinfosys.tuitionmanager.backup.DriveBackup
import com.goelinfosys.tuitionmanager.backup.DriveConsentNeeded
import com.goelinfosys.tuitionmanager.backup.DriveFile
import com.goelinfosys.tuitionmanager.ui.theme.StatusColors
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material3.CircularProgressIndicator
import com.goelinfosys.tuitionmanager.core.Dates
import com.goelinfosys.tuitionmanager.data.settings.DarkMode
import com.goelinfosys.tuitionmanager.data.settings.Palette
import com.goelinfosys.tuitionmanager.data.settings.Settings
import com.goelinfosys.tuitionmanager.feature.students.Segmented
import com.goelinfosys.tuitionmanager.ui.AppViewModel
import com.goelinfosys.tuitionmanager.work.PhoneLocation
import kotlinx.coroutines.launch

val paletteColors = mapOf(
    Palette.INDIGO to Color(0xFF4F46E5), Palette.TEAL to Color(0xFF0F766E),
    Palette.SAFFRON to Color(0xFFC2410C), Palette.ROSE to Color(0xFFBE185D),
)

@Composable
fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
fun ThemePicker(settings: Settings, vm: AppViewModel) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        paletteColors.forEach { (p, c) ->
            Box(
                Modifier.size(44.dp).background(c, CircleShape)
                    .border(3.dp, if (settings.palette == p) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { vm.updateSettings { it.copy(palette = p) } },
                contentAlignment = Alignment.Center,
            ) { if (settings.palette == p) Icon(Icons.Default.Check, null, tint = Color.White) }
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        FilterChip(settings.palette == Palette.DEVICE, { vm.updateSettings { it.copy(palette = Palette.DEVICE) } },
            label = { Text("Match my wallpaper") })
    }
    Segmented(listOf("SYSTEM" to "Auto", "LIGHT" to "Light", "DARK" to "Dark"), settings.darkMode.name) { m ->
        vm.updateSettings { it.copy(darkMode = DarkMode.valueOf(m)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: AppViewModel, settings: Settings, padding: PaddingValues, openReports: () -> Unit = {}) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as TuitionApp
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(settings.teacherName) }
    var institute by remember { mutableStateOf(settings.instituteName) }
    var phone by remember { mutableStateOf(settings.phone) }
    var address by remember { mutableStateOf(settings.address) }
    // Permission warnings are read again each time the teacher comes back from Android settings.
    var resumed by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }
    var confirmUndo by remember { mutableStateOf(false) }
    var driveBusy by remember { mutableStateOf(false) }
    var driveFiles by remember { mutableStateOf<List<DriveFile>?>(null) }
    var confirmDrive by remember { mutableStateOf<DriveFile?>(null) }

    fun driveBackupNow() = scope.launch {
        driveBusy = true
        runCatching { DriveBackup.backupNow(app) }
            .onSuccess { vm.toast("Backed up to Google Drive") }
            .onFailure { vm.toast(if (it is DriveConsentNeeded) "Sign in to Google Drive first" else "Drive backup failed. Check internet and try again.") }
        driveBusy = false
    }
    val driveConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val ok = r.resultCode == android.app.Activity.RESULT_OK &&
            runCatching { DriveBackup.resultFromIntent(ctx, r.data).accessToken != null }.getOrDefault(false)
        if (ok) { vm.updateSettings { it.copy(driveBackupOn = true) }; driveBackupNow() }
        else vm.toast("Google Drive was not connected")
    }
    fun connectDrive(then: () -> Unit) = scope.launch {
        runCatching { DriveBackup.authorize(ctx) }
            .onSuccess { r ->
                if (r.hasResolution()) driveConsent.launch(IntentSenderRequest.Builder(r.pendingIntent!!.intentSender).build())
                else then()
            }
            .onFailure { vm.toast("Could not reach Google: ${it.message}") }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching { BackupManager.export(app, uri) }
                .onSuccess { vm.toast("Backup saved") }.onFailure { vm.toast("Backup failed: ${it.message}") }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmRestore = uri }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val bgPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        vm.updateSettings { it.copy(autoAttendanceOn = ok) }
        if (!ok) vm.toast("Choose \"Allow all the time\" for location so classes can be marked when the app is closed")
    }
    val fgPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) bgPerm.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        else vm.toast("Location permission is needed for automatic attendance")
    }

    Column(
        Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard("Your details") {
            // F13: saved as you type; nothing is lost by going back.
            OutlinedTextField(name, { name = it; vm.updateSettings { s -> s.copy(teacherName = it.trim()) } },
                label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(institute, { institute = it; vm.updateSettings { s -> s.copy(instituteName = it.trim()) } },
                label = { Text("Institute name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { v -> phone = v.filter { it.isDigit() || it == '+' || it == ' ' }; vm.updateSettings { s -> s.copy(phone = phone.trim()) } },
                label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
            OutlinedTextField(address, { address = it; vm.updateSettings { s -> s.copy(address = it.trim()) } },
                label = { Text("Address (optional)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
            // FR-61: logo for reports (optional).
            var logoStamp by remember { mutableStateOf(0) }
            val logo = remember(logoStamp) { com.goelinfosys.tuitionmanager.core.Photos.file(ctx, com.goelinfosys.tuitionmanager.core.Photos.LOGO) }
            val pickLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                if (uri != null && com.goelinfosys.tuitionmanager.core.Photos.save(ctx, uri, com.goelinfosys.tuitionmanager.core.Photos.LOGO) != null) logoStamp++
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val bmp = remember(logoStamp) { logo?.let { android.graphics.BitmapFactory.decodeFile(it.path)?.asImageBitmap() } }
                if (bmp != null) androidx.compose.foundation.Image(bmp, "Logo", Modifier.size(48.dp))
                TextButton(onClick = {
                    pickLogo.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(if (bmp == null) "Add logo (for reports)" else "Change logo") }
                if (bmp != null) TextButton(onClick = {
                    com.goelinfosys.tuitionmanager.core.Photos.delete(ctx, com.goelinfosys.tuitionmanager.core.Photos.LOGO); logoStamp++
                }) { Text("Remove") }
            }
            Text("Saved as you type.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsCard("Reports") {
            Text("Fees collected, dues, classes and students, as PDF or Excel.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = openReports) { Text("Open reports") }
        }
        SettingsCard("Theme") { ThemePicker(settings, vm) }
        SettingsCard("Fee reminders") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Daily reminder on this phone", Modifier.weight(1f))
                Switch(settings.remindersOn, { on ->
                    vm.updateSettings { it.copy(remindersOn = on) }
                    if (on && Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(8, 9, 12, 18, 20).forEach { h ->
                    FilterChip(settings.reminderHour == h, { vm.updateSettings { it.copy(reminderHour = h) } },
                        label = { Text(if (h < 12) "$h am" else if (h == 12) "12 pm" else "${h - 12} pm") })
                }
            }
            if (resumed >= 0 && settings.remindersOn && !com.goelinfosys.tuitionmanager.work.Notifier.canPost(ctx)) {
                Text("Notifications are blocked for this app, so reminders cannot show.", style = MaterialTheme.typography.bodySmall,
                    color = StatusColors.overdue)
                TextButton(onClick = {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }) { Text("Allow notifications") }
            }
            Text("Reminders come only to you. Nothing is sent to students or parents.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsCard("Automatic attendance") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Mark classes by location")
                    Text("Only during a scheduled class, only at that student's saved place. You can undo any automatic mark.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(settings.autoAttendanceOn && PhoneLocation.hasBackground(ctx), { on ->
                    if (!on) vm.updateSettings { it.copy(autoAttendanceOn = false) }
                    else if (PhoneLocation.hasBackground(ctx)) vm.updateSettings { it.copy(autoAttendanceOn = true) }
                    else if (PhoneLocation.hasPrecise(ctx)) bgPerm.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else fgPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                })
            }
            // R4: with "Approximate" location only, fixes are a few km off and no class can ever be marked.
            if (resumed >= 0 && settings.autoAttendanceOn && PhoneLocation.hasBackground(ctx) && !PhoneLocation.hasPrecise(ctx)) {
                Text("Location is set to approximate, so no class can be marked. Turn on \"Use precise location\" for this app.",
                    style = MaterialTheme.typography.bodySmall, color = StatusColors.overdue)
                TextButton(onClick = { PhoneLocation.openAppSettings(ctx) }) { Text("Open app settings") }
            }
            // BR-39: Android lets the app follow a class while closed only with unrestricted battery use.
            if (resumed >= 0 && settings.autoAttendanceOn && PhoneLocation.hasBackground(ctx) && PhoneLocation.hasPrecise(ctx)) {
                if (PhoneLocation.batteryUnrestricted(ctx)) {
                    Text(stringResource(R.string.class_times_on), style = MaterialTheme.typography.bodySmall, color = StatusColors.held)
                } else {
                    Text(stringResource(R.string.class_times_need_battery), style = MaterialTheme.typography.bodySmall, color = StatusColors.overdue)
                    TextButton(onClick = { PhoneLocation.openAppSettings(ctx) }) { Text(stringResource(R.string.open_app_settings)) }
                }
            }
            Text("Your location stays on this phone. The app keeps no location history.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsCard("Google Drive backup") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Back up every day")
                    Text(
                        "A backup file goes to the \"Tuition Manager backups\" folder in your Google Drive. The last 7 are kept.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(settings.driveBackupOn, { on ->
                    if (!on) vm.updateSettings { it.copy(driveBackupOn = false) }
                    else connectDrive { vm.updateSettings { it.copy(driveBackupOn = true) }; driveBackupNow() }
                })
            }
            Text(
                if (settings.driveLastBackupAt.isBlank()) "No Drive backup yet" else "Last backup: ${Dates.showStamp(settings.driveLastBackupAt)}",
                style = MaterialTheme.typography.labelLarge,
                color = if (settings.driveLastBackupAt.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else StatusColors.held,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = !driveBusy, onClick = { connectDrive { driveBackupNow() } }) { Text("Back up now") }
                OutlinedButton(enabled = !driveBusy, onClick = {
                    connectDrive {
                        scope.launch {
                            driveBusy = true
                            runCatching { DriveBackup.list(app) }
                                .onSuccess { driveFiles = it; if (it.isEmpty()) vm.toast("No backups in Google Drive yet") }
                                .onFailure { vm.toast("Could not read Google Drive") }
                            driveBusy = false
                        }
                    }
                }) { Text("Restore") }
                if (driveBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
        SettingsCard("Backup to a file") {
            Text("Save a backup file to Files or a pen drive. Restore it on any phone.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportLauncher.launch("tuition-backup-${Dates.today()}.zip") }) { Text("Back up now") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Restore") }
            }
        }
        // E2: after a restore, the data from just before it can be put back.
        if (BackupManager.beforeRestoreFile(ctx).exists()) {
            SettingsCard("Undo last restore") {
                Text("Puts back the data that was on this phone before the last restore.", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { confirmUndo = true }) { Text("Undo last restore") }
            }
        }
        Text("Tuition Manager ${BuildConfig.VERSION_NAME} · Free and open source (Apache 2.0) · Goel Infosys, Lucknow",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
    }

    driveFiles?.takeIf { it.isNotEmpty() }?.let { files ->
        AlertDialog(
            onDismissRequest = { driveFiles = null },
            title = { Text("Restore from Google Drive") },
            text = {
                Column {
                    files.forEach { f ->
                        TextButton(onClick = { driveFiles = null; confirmDrive = f }, modifier = Modifier.fillMaxWidth()) {
                            Text(Dates.showStamp(f.createdTime).ifBlank { f.name } + "  ·  " + (f.size / 1024).coerceAtLeast(1) + " KB",
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { driveFiles = null }) { Text("Close") } },
        )
    }
    confirmDrive?.let { f ->
        AlertDialog(
            onDismissRequest = { confirmDrive = null },
            title = { Text("Restore this backup?") },
            text = { Text("All data on this phone will be replaced by the backup from ${Dates.showStamp(f.createdTime)}. A copy of your current data is kept, so you can undo it from Settings.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDrive = null
                    scope.launch {
                        driveBusy = true
                        val ok = runCatching { DriveBackup.restore(app, f) }.getOrDefault(false)
                        driveBusy = false
                        if (ok) {
                            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                            Runtime.getRuntime().exit(0)
                        } else vm.toast(BackupManager.lastError ?: "Could not restore that backup")
                    }
                }) { Text("Replace my data") }
            },
            dismissButton = { TextButton(onClick = { confirmDrive = null }) { Text("Cancel") } },
        )
    }
    if (confirmUndo) {
        AlertDialog(
            onDismissRequest = { confirmUndo = false },
            title = { Text("Undo last restore?") },
            text = { Text("The data now on this phone will be replaced by the data from before the last restore.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUndo = false
                    scope.launch {
                        val ok = runCatching { BackupManager.undoRestore(app) }.getOrDefault(false)
                        if (ok) {
                            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                            Runtime.getRuntime().exit(0)
                        } else vm.toast(BackupManager.lastError ?: "Could not undo the restore")
                    }
                }) { Text("Undo restore") }
            },
            dismissButton = { TextButton(onClick = { confirmUndo = false }) { Text("Cancel") } },
        )
    }
    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("All data on this phone will be replaced by the backup. A copy of your current data is kept, so you can undo it from Settings.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = null
                    scope.launch {
                        val ok = runCatching { BackupManager.restore(app, uri) }.getOrDefault(false)
                        if (ok) {
                            // Start fresh so every screen reads the restored data.
                            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                            Runtime.getRuntime().exit(0)
                        } else vm.toast(BackupManager.lastError ?: "That file is not a Tuition Manager backup")
                    }
                }) { Text("Replace my data") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } },
        )
    }
}
