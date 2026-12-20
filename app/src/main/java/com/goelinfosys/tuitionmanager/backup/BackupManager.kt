package com.goelinfosys.tuitionmanager.backup

import android.content.Context
import android.net.Uri
import androidx.sqlite.db.SimpleSQLiteQuery
import com.goelinfosys.tuitionmanager.TuitionApp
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
            }
        }
    }

    /** Replaces all data with the backup. Returns false if the file is not a Tuition Manager backup. */
    suspend fun restoreFrom(app: TuitionApp, source: InputStream): Boolean = withContext(Dispatchers.IO) {
        val tmp = File(app.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        var valid = false
        run {
            ZipInputStream(source).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val name = File(e.name).name // no paths from the archive
                    if (name == MARKER) valid = true
                    if (name in setOf(DB_ENTRY, SETTINGS_ENTRY)) File(tmp, name).outputStream().use { zip.copyTo(it) }
                }
            }
        }
        val newDb = File(tmp, DB_ENTRY)
        if (!valid || !newDb.exists()) return@withContext false
        app.db.close()
        val dbFile = app.getDatabasePath(AppDatabase.FILE_NAME)
        File(dbFile.path + "-wal").delete(); File(dbFile.path + "-shm").delete()
        newDb.copyTo(dbFile, overwrite = true)
        File(tmp, SETTINGS_ENTRY).takeIf { it.exists() }?.copyTo(settingsFile(app), overwrite = true)
        tmp.deleteRecursively()
        true
    }
}
