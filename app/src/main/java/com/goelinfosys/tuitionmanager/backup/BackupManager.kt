package com.goelinfosys.tuitionmanager.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.sqlite.db.SimpleSQLiteQuery
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.core.Photos
import com.goelinfosys.tuitionmanager.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * FR-64: one backup file (zip) holding the database and settings.
 * The teacher saves it anywhere through Android's file picker (Drive, Files, pen drive).
 */
object BackupManager {
    private const val DB_ENTRY = "tuition.db"
    private const val SETTINGS_ENTRY = "settings.preferences_pb"
    private const val MARKER = "tuition-manager-backup.txt"
    private const val PHOTO_PREFIX = "photos/"

    /** Why the last restore failed, in words for the teacher. */
    @Volatile var lastError: String? = null
        private set

    /** Copy of the data as it was just before the last restore, so the restore can be undone. */
    fun beforeRestoreFile(c: Context) = File(c.filesDir, "before-restore.zip")

    /** Puts back the data as it was before the last restore. */
    suspend fun undoRestore(app: TuitionApp): Boolean = withContext(Dispatchers.IO) {
        val f = beforeRestoreFile(app)
        if (!f.exists()) return@withContext false
        val tmp = File(app.cacheDir, "undo-restore.zip")
        f.copyTo(tmp, overwrite = true)
        tmp.inputStream().use { restoreFrom(app, it, keepUndo = false) }.also { if (it) f.delete(); tmp.delete() }
    }

    /**
     * E2: checks a backup database before it replaces the phone's data: it must open, pass SQLite's integrity
     * check, have the app's tables, and not come from a newer app version.
     */
    private fun check(db: File): String? = runCatching {
        SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            val ok = d.rawQuery("PRAGMA integrity_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
            if (!ok) return@use "The backup file is damaged."
            if (d.version > AppDatabase.VERSION) return@use "This backup is from a newer version of the app. Update the app first."
            val tables = d.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            if (!tables.containsAll(listOf("student", "enrolment", "payment"))) "That file is not a Tuition Manager backup." else null
        }
    }.getOrElse { "The backup file could not be opened." }

    private fun settingsFile(c: Context) = File(c.filesDir, "datastore/settings.preferences_pb")

    suspend fun export(app: TuitionApp, target: Uri) =
        withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(target)!!.use { exportTo(app, it) } }

    suspend fun restore(app: TuitionApp, source: Uri): Boolean =
        withContext(Dispatchers.IO) { app.contentResolver.openInputStream(source)!!.use { restoreFrom(app, it) } }

    suspend fun exportTo(app: TuitionApp, out: OutputStream) = withContext(Dispatchers.IO) {
        // Move WAL contents into the main file so one file has everything.
        app.db.openHelper.writableDatabase.query(SimpleSQLiteQuery("PRAGMA wal_checkpoint(FULL)")).use { it.moveToFirst() }
        val dbFile = app.getDatabasePath(AppDatabase.FILE_NAME)
        run {
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry(MARKER)); zip.write("Tuition Manager backup, schema 1\n".toByteArray()); zip.closeEntry()
                zip.putNextEntry(ZipEntry(DB_ENTRY)); dbFile.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                val sf = settingsFile(app)
                if (sf.exists()) { zip.putNextEntry(ZipEntry(SETTINGS_ENTRY)); sf.inputStream().use { it.copyTo(zip) }; zip.closeEntry() }
                // FR-01, FR-61: student photos and the logo.
                Photos.dir(app).listFiles()?.filter { it.isFile }?.forEach { f ->
                    zip.putNextEntry(ZipEntry(PHOTO_PREFIX + f.name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                }
            }
        }
    }

    /** Replaces all data with the backup. Returns false if the file is not a Tuition Manager backup. */
    suspend fun restoreFrom(app: TuitionApp, source: InputStream, keepUndo: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        lastError = null
        val tmp = File(app.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var valid = false
        run {
            ZipInputStream(source).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val name = File(e.name).name // no paths from the archive
                    if (name == MARKER) valid = true
                    if (e.name.startsWith(PHOTO_PREFIX) && name.isNotBlank() && !e.isDirectory) {
                        File(tmp, "photos").apply { mkdirs() }.let { File(it, name) }.outputStream().use { zip.copyTo(it) }
                    } else if (name in setOf(DB_ENTRY, SETTINGS_ENTRY)) File(tmp, name).outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val newDb = File(tmp, DB_ENTRY)
        if (!valid || !newDb.exists()) { lastError = "That file is not a Tuition Manager backup."; tmp.deleteRecursively(); return@withContext false }
        check(newDb)?.let { lastError = it; tmp.deleteRecursively(); return@withContext false }
        // Keep today's data first, so "Undo last restore" can bring it back.
        if (keepUndo) {
            val undo = beforeRestoreFile(app)
            runCatching { undo.outputStream().use { exportTo(app, it) } }.onFailure {
                undo.delete(); lastError = "Could not keep a copy of the current data, so nothing was changed."
                tmp.deleteRecursively(); return@withContext false
            }
        }
        app.db.close()
        val dbFile = app.getDatabasePath(AppDatabase.FILE_NAME)
        File(dbFile.path + "-wal").delete(); File(dbFile.path + "-shm").delete()
        newDb.copyTo(dbFile, overwrite = true)
        File(tmp, SETTINGS_ENTRY).takeIf { it.exists() }?.copyTo(settingsFile(app), overwrite = true)
        // Photos come with the data they belong to; an older backup without photos leaves none behind.
        Photos.dir(app).deleteRecursively()
        File(tmp, "photos").listFiles()?.forEach { it.copyTo(File(Photos.dir(app), it.name), overwrite = true) }
        tmp.deleteRecursively()
        true
    }
}
