package com.goelinfosys.tuitionmanager.data.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "settings")

enum class Palette { INDIGO, TEAL, SAFFRON, ROSE, DEVICE }
enum class DarkMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val setupDone: Boolean = false,
    val teacherName: String = "",
    val instituteName: String = "",
    val phone: String = "",
    val address: String = "",
    val palette: Palette = Palette.INDIGO,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    val remindersOn: Boolean = true,
    val reminderHour: Int = 9,
    val autoAttendanceOn: Boolean = false,
    val driveBackupOn: Boolean = false,
    val driveLastBackupAt: String = "",
    /** FR-83: the order last chosen for the Students list (StudentSort). */
    val studentSort: String = "",
)

class SettingsRepository(private val context: Context) {
    private object K {
        val setupDone = booleanPreferencesKey("setup_done")
        val teacherName = stringPreferencesKey("teacher_name")
        val instituteName = stringPreferencesKey("institute_name")
        val phone = stringPreferencesKey("phone")
        val address = stringPreferencesKey("address")
        val palette = stringPreferencesKey("palette")
        val darkMode = stringPreferencesKey("dark_mode")
        val remindersOn = booleanPreferencesKey("reminders_on")
        val reminderHour = intPreferencesKey("reminder_hour")
        val autoAttendanceOn = booleanPreferencesKey("auto_attendance_on")
        val driveBackupOn = booleanPreferencesKey("drive_backup_on")
        val driveLastBackupAt = stringPreferencesKey("drive_last_backup_at")
        val studentSort = stringPreferencesKey("student_sort")
    }

    private fun read(p: Preferences) = Settings(
            setupDone = p[K.setupDone] ?: false,
            teacherName = p[K.teacherName] ?: "",
            instituteName = p[K.instituteName] ?: "",
            phone = p[K.phone] ?: "",
            address = p[K.address] ?: "",
            palette = p[K.palette]?.let { runCatching { Palette.valueOf(it) }.getOrNull() } ?: Palette.INDIGO,
            darkMode = p[K.darkMode]?.let { runCatching { DarkMode.valueOf(it) }.getOrNull() } ?: DarkMode.SYSTEM,
            remindersOn = p[K.remindersOn] ?: true,
            reminderHour = p[K.reminderHour] ?: 9,
            autoAttendanceOn = p[K.autoAttendanceOn] ?: false,
            driveBackupOn = p[K.driveBackupOn] ?: false,
            driveLastBackupAt = p[K.driveLastBackupAt] ?: "",
            studentSort = p[K.studentSort] ?: "",
        )

    val settings: Flow<Settings> = context.store.data.map { read(it) }

    suspend fun current(): Settings = settings.first()

    /** E6: read, change and write in one step, so two saves at the same moment never undo each other. */
    suspend fun update(change: (Settings) -> Settings) {
        context.store.edit { p ->
            val s = change(read(p))
            p[K.setupDone] = s.setupDone
            p[K.teacherName] = s.teacherName
            p[K.instituteName] = s.instituteName
            p[K.phone] = s.phone
            p[K.address] = s.address
            p[K.palette] = s.palette.name
            p[K.darkMode] = s.darkMode.name
            p[K.remindersOn] = s.remindersOn
            p[K.reminderHour] = s.reminderHour
            p[K.autoAttendanceOn] = s.autoAttendanceOn
            p[K.driveBackupOn] = s.driveBackupOn
            p[K.driveLastBackupAt] = s.driveLastBackupAt
            p[K.studentSort] = s.studentSort
        }
    }
}
