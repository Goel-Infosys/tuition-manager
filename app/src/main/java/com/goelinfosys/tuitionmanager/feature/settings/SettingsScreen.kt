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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.goelinfosys.tuitionmanager.BuildConfig
import com.goelinfosys.tuitionmanager.MainActivity
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.backup.BackupManager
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
fun SettingsScreen(vm: AppViewModel, settings: Settings, padding: PaddingValues) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as TuitionApp
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(settings.teacherName) }
    var institute by remember { mutableStateOf(settings.instituteName) }
    var phone by remember { mutableStateOf(settings.phone) }
    var confirmRestore by remember { mutableStateOf<android.net.Uri?>(null) }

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
        Modifier.verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsCard("Your details") {
            OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(institute, { institute = it }, label = { Text("Institute name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(phone, { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = {
                vm.updateSettings { it.copy(teacherName = name.trim(), instituteName = institute.trim(), phone = phone.trim()) }
                vm.toast("Saved")
            }) { Text("Save details") }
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
                    else if (PhoneLocation.hasForeground(ctx)) bgPerm.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else fgPerm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                })
            }
            Text("Your location stays on this phone. The app keeps no location history.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsCard("Backup") {
            Text("Save a backup file to Google Drive, Files or a pen drive. Restore it on any phone.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { exportLauncher.launch("tuition-backup-${Dates.today()}.zip") }) { Text("Back up now") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Restore") }
            }
        }
        Text("Tuition Manager ${BuildConfig.VERSION_NAME} · Free and open source (Apache 2.0) · Goel Infosys, Lucknow",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp))
    }

    confirmRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            title = { Text("Restore this backup?") },
            text = { Text("All data on this phone will be replaced by the backup. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = null
                    scope.launch {
                        val ok = runCatching { BackupManager.restore(app, uri) }.getOrDefault(false)
                        if (ok) {
                            // Start fresh so every screen reads the restored data.
                            ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                            Runtime.getRuntime().exit(0)
                        } else vm.toast("That file is not a Tuition Manager backup")
                    }
                }) { Text("Replace my data") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = null }) { Text("Cancel") } },
        )
    }
}
