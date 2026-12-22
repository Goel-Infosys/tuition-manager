package com.goelinfosys.tuitionmanager.backup

import android.app.PendingIntent
import android.content.Context
import com.goelinfosys.tuitionmanager.TuitionApp
import com.goelinfosys.tuitionmanager.core.Dates
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class DriveFile(val id: String, val name: String, val createdTime: String, val size: Long)

/** Asked when Google needs the teacher to choose an account or give consent again. */
class DriveConsentNeeded(val pendingIntent: PendingIntent) : Exception("Google Drive sign-in needed")

/**
 * FR-67: daily backup file in a "Tuition Manager backups" folder of the teacher's Google Drive.
 * Uses the drive.file scope, so the app sees only the files it created. Plain HTTPS calls to the
 * Drive v3 REST API; no Drive client library.
 */
object DriveBackup {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val FOLDER = "Tuition Manager backups"
    private const val API = "https://www.googleapis.com/drive/v3/files"
    private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id"
    const val KEEP = 7

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
    }

    suspend fun authorize(context: Context): AuthorizationResult =
        Identity.getAuthorizationClient(context).authorize(request()).await()

    fun resultFromIntent(context: Context, data: android.content.Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)

    /** Access token, or throws DriveConsentNeeded when the teacher must act first. */
    suspend fun token(context: Context): String {
        val r = authorize(context)
        if (r.hasResolution()) throw DriveConsentNeeded(r.pendingIntent!!)
        return r.accessToken ?: error("No access token from Google")
    }

    private fun open(url: String, token: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("Authorization", "Bearer $token")
        }

    private fun HttpURLConnection.body(): String {
        val code = responseCode
        val stream = if (code in 200..299) inputStream else errorStream
        val text = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) error("Google Drive error $code: ${text.take(200)}")
        return text
    }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun folderId(token: String): String {
        val query = "name = '$FOLDER' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val found = JSONObject(open("$API?q=${q(query)}&fields=files(id)", token).body()).getJSONArray("files")
        if (found.length() > 0) return found.getJSONObject(0).getString("id")
        val c = open("$API?fields=id", token, "POST").apply {
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        c.outputStream.use {
            it.write(JSONObject().put("name", FOLDER).put("mimeType", "application/vnd.google-apps.folder").toString().toByteArray())
        }
        return JSONObject(c.body()).getString("id")
    }

    suspend fun list(context: Context): List<DriveFile> = withContext(Dispatchers.IO) {
        val token = token(context)
        val folder = folderId(token)
        val query = "'$folder' in parents and trashed = false"
        val arr = JSONObject(open("$API?q=${q(query)}&orderBy=createdTime%20desc&fields=files(id,name,createdTime,size)", token).body())
            .getJSONArray("files")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DriveFile(o.getString("id"), o.getString("name"), o.optString("createdTime"), o.optString("size", "0").toLongOrNull() ?: 0)
        }
    }

    /** Uploads a fresh backup and keeps only the newest [KEEP]. Returns the file name. */
    suspend fun backupNow(app: TuitionApp): String = withContext(Dispatchers.IO) {
        val token = token(app)
        val folder = folderId(token)
        val bytes = ByteArrayOutputStream().also { BackupManager.exportTo(app, it) }.toByteArray()
        val name = "tuition-backup-" + Dates.nowUtc().take(16).replace(':', '-') + ".zip"
        val boundary = "tm" + System.nanoTime()
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put(folder)).toString()
        val c = open(UPLOAD, token, "POST").apply {
            doOutput = true
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        c.outputStream.use { out ->
            out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n".toByteArray())
            out.write("--$boundary\r\nContent-Type: application/zip\r\n\r\n".toByteArray())
            out.write(bytes)
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }
        c.body()
        // Keep the newest KEEP files only.
        val query = "'$folder' in parents and trashed = false"
        val arr = JSONObject(open("$API?q=${q(query)}&orderBy=createdTime%20desc&fields=files(id)", token).body()).getJSONArray("files")
        for (i in KEEP until arr.length()) open("$API/${arr.getJSONObject(i).getString("id")}", token, "DELETE").body()
        app.settings.update { it.copy(driveLastBackupAt = Dates.nowUtc()) }
        name
    }

    /** Downloads one backup and replaces all data with it (same checks as a file restore). */
    suspend fun restore(app: TuitionApp, file: DriveFile): Boolean = withContext(Dispatchers.IO) {
        val token = token(app)
        val tmp = File(app.cacheDir, "drive-restore.zip")
        open("$API/${file.id}?alt=media", token).let { c ->
            if (c.responseCode !in 200..299) c.body()
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        }
        tmp.inputStream().use { BackupManager.restoreFrom(app, it) }.also { tmp.delete() }
    }
}
