package com.dairyfeed.billing.backup

import android.content.Context
import android.content.IntentSender
import androidx.sqlite.db.SimpleSQLiteQuery
import com.dairyfeed.billing.data.local.AppDatabase
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume

data class DriveBackupFile(val id: String, val name: String, val createdTime: String, val sizeBytes: Long)
data class BackupStatusInfo(val isGoogleLinked: Boolean, val lastSuccessTimeMillis: Long?, val lastBackupFailed: Boolean, val lastErrorMessage: String?)

sealed class AuthCheckResult {
    data class Ready(val accessToken: String) : AuthCheckResult()
    data class NeedsConsent(val intentSender: IntentSender) : AuthCheckResult()
    data class Error(val message: String) : AuthCheckResult()
}

class DriveBackupManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("backup_prefs", Context.MODE_PRIVATE)
    private val driveScope = Scope("https://www.googleapis.com/auth/drive.file")
    private val folderName = "DairyFeedBilling_Backups"
    private val dbName = "dairy_feed_billing.db"
    private val maxBackupsToKeep = 30

    fun getStatusInfo(): BackupStatusInfo = BackupStatusInfo(
        isGoogleLinked = prefs.getBoolean("google_linked", false),
        lastSuccessTimeMillis = prefs.getLong("last_success_ms", -1L).takeIf { it > 0 },
        lastBackupFailed = prefs.getBoolean("last_failed", false),
        lastErrorMessage = prefs.getString("last_error", null)
    )

    fun markGoogleLinked(linked: Boolean) { prefs.edit().putBoolean("google_linked", linked).apply() }

    private fun recordSuccess() {
        prefs.edit().putBoolean("google_linked", true).putLong("last_success_ms", System.currentTimeMillis())
            .putBoolean("last_failed", false).remove("last_error").apply()
    }

    fun recordFailure(error: String) {
        prefs.edit().putBoolean("last_failed", true).putString("last_error", error).apply()
    }

    suspend fun authorizeDrive(): AuthCheckResult = suspendCancellableCoroutine { cont ->
        val req = AuthorizationRequest.builder().setRequestedScopes(listOf(driveScope)).build()
        Identity.getAuthorizationClient(context).authorize(req)
            .addOnSuccessListener { result: AuthorizationResult ->
                when {
                    result.hasResolution() && result.pendingIntent != null -> cont.resume(AuthCheckResult.NeedsConsent(result.pendingIntent!!.intentSender))
                    !result.accessToken.isNullOrBlank() -> { markGoogleLinked(true); cont.resume(AuthCheckResult.Ready(result.accessToken!!)) }
                    else -> cont.resume(AuthCheckResult.Error("Could not obtain Drive token"))
                }
            }
            .addOnFailureListener { e -> cont.resume(AuthCheckResult.Error(e.localizedMessage ?: "Google Sign-In failed")) }
    }

    suspend fun backupNow(accessToken: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val db = AppDatabase.getInstance(context)
            db.maintenanceDao().checkpoint(SimpleSQLiteQuery("PRAGMA wal_checkpoint(FULL)"))
            val dbFile = context.getDatabasePath(dbName)
            if (!dbFile.exists()) return@withContext Result.failure(IllegalStateException("Database file not found"))

            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ENGLISH).format(Date())
            val backupFileName = "dairy_backup_$stamp.db"
            val tempCopy = File(context.cacheDir, backupFileName)
            dbFile.copyTo(tempCopy, overwrite = true)

            val folderId = getOrCreateBackupFolder(accessToken)
            uploadFileToDrive(accessToken, folderId, backupFileName, tempCopy)
            tempCopy.delete()
            pruneOldBackups(accessToken, folderId)
            recordSuccess()
            Result.success(backupFileName)
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Backup failed"
            recordFailure(msg)
            Result.failure(e)
        }
    }

    suspend fun listDriveBackups(accessToken: String): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        try {
            val folderId = getOrCreateBackupFolder(accessToken)
            Result.success(queryBackupFiles(accessToken, folderId))
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun restoreFromDrive(accessToken: String, fileId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val tempRestore = File(context.cacheDir, "restore_temp.db")
            downloadFileFromDrive(accessToken, fileId, tempRestore)
            val header = ByteArray(15)
            FileInputStream(tempRestore).use { it.read(header) }
            if (!String(header).startsWith("SQLite format 3")) {
                tempRestore.delete()
                return@withContext Result.failure(IllegalStateException("Invalid backup file"))
            }
            AppDatabase.closeForRestore()
            val dbFile = context.getDatabasePath(dbName)
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
            tempRestore.copyTo(dbFile, overwrite = true)
            tempRestore.delete()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun getOrCreateBackupFolder(token: String): String {
        val q = URLEncoder.encode("name='$folderName' and mimeType='application/vnd.google-apps.folder' and trashed=false", "UTF-8")
        val conn = (URL("https://www.googleapis.com/drive/v3/files?q=$q&fields=files(id,name)").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
        }
        val files = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("files") ?: JSONArray()
        if (files.length() > 0) return files.getJSONObject(0).getString("id")

        val createConn = (URL("https://www.googleapis.com/drive/v3/files").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json")
        }
        val meta = JSONObject().put("name", folderName).put("mimeType", "application/vnd.google-apps.folder").toString()
        createConn.outputStream.use { it.write(meta.toByteArray()) }
        return JSONObject(createConn.inputStream.bufferedReader().readText()).getString("id")
    }

    private fun uploadFileToDrive(token: String, folderId: String, fileName: String, file: File) {
        val boundary = "===DairyBackupBoundary_${System.currentTimeMillis()}==="
        val conn = (URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; doOutput = true
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        val metadata = JSONObject().put("name", fileName).put("parents", JSONArray().put(folderId)).toString()
        DataOutputStream(conn.outputStream).use { out ->
            out.writeBytes("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
            out.write(metadata.toByteArray())
            out.writeBytes("\r\n--$boundary\r\nContent-Type: application/octet-stream\r\n\r\n")
            FileInputStream(file).use { it.copyTo(out) }
            out.writeBytes("\r\n--$boundary--\r\n")
        }
        if (conn.responseCode !in 200..299) throw IOException("Drive upload failed (${conn.responseCode})")
    }

    private fun queryBackupFiles(token: String, folderId: String): List<DriveBackupFile> {
        val q = URLEncoder.encode("'$folderId' in parents and trashed=false", "UTF-8")
        val conn = (URL("https://www.googleapis.com/drive/v3/files?q=$q&orderBy=createdTime desc&pageSize=100&fields=files(id,name,createdTime,size)").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
        }
        val arr = JSONObject(conn.inputStream.bufferedReader().readText()).optJSONArray("files") ?: JSONArray()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(DriveBackupFile(obj.getString("id"), obj.getString("name"), obj.optString("createdTime", ""), obj.optString("size", "0").toLongOrNull() ?: 0L))
            }
        }
    }

    private fun pruneOldBackups(token: String, folderId: String) {
        val files = queryBackupFiles(token, folderId)
        if (files.size <= maxBackupsToKeep) return
        files.drop(maxBackupsToKeep).forEach { old ->
            val conn = (URL("https://www.googleapis.com/drive/v3/files/${old.id}").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"; setRequestProperty("Authorization", "Bearer $token")
            }
            conn.responseCode; conn.disconnect()
        }
    }

    private fun downloadFileFromDrive(token: String, fileId: String, dest: File) {
        val conn = (URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media").openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
        }
        if (conn.responseCode !in 200..299) throw IOException("Download failed (${conn.responseCode})")
        conn.inputStream.use { input -> FileOutputStream(dest).use { output -> input.copyTo(output) } }
    }
}