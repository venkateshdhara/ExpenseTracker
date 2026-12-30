package com.rupeeorbit.app.data

import android.accounts.Account
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Direct privacy-first Google Drive REST API v3 client (no third-party backend).
 * Saves and overwrites backups strictly inside the selected Gmail account's personal Drive:
 * My Drive / Rupee Orbit Wallet Backup / RupeeOrbit_Backup.json
 */
object GoogleDriveApiClient {
    const val BACKUP_FOLDER_NAME = "Rupee Orbit Wallet Backup"
    private const val LEGACY_BACKUP_FOLDER_NAME = "RupeeOrbit_backup"
    const val BACKUP_FILE_NAME = "RupeeOrbit_Backup.json"
    private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    private const val JSON_MIME = "application/json"

    /** Returns true ONLY if the SAF document URI belongs to Google Drive (never local Downloads/storage). */
    fun isGoogleDriveDocumentUri(uri: Uri?): Boolean {
        val authority = uri?.authority?.lowercase() ?: return false
        return authority.contains("com.google.android.apps.docs")
    }

    /** Computes the live signing certificate SHA-1 of this installed APK (for Google Cloud Android OAuth Client ID). */
    @Suppress("DEPRECATION")
    fun getAppSigningSha1(context: Context): String {
        return runCatching {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                info.signingInfo?.let {
                    if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
                }
            } else {
                val info = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
                info.signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return "Unavailable"
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrDefault("Unavailable")
    }

    fun buildAuthorizationRequest(googleEmail: String): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
        if (googleEmail.isNotBlank()) {
            builder.setAccount(Account(googleEmail, "com.google"))
        }
        return builder.build()
    }

    /** Attempts silent token acquisition (works for background 8:00 AM backups once consent was granted). */
    fun authorizeBlocking(context: Context, googleEmail: String): AuthorizationResult {
        val client = Identity.getAuthorizationClient(context)
        return Tasks.await(client.authorize(buildAuthorizationRequest(googleEmail)))
    }

    data class DriveBackupResult(
        val folderId: String,
        val fileId: String,
        val folderCreated: Boolean,
        val fileOverwritten: Boolean
    )

    /**
     * Ensures folder "Rupee Orbit Wallet Backup" exists inside My Drive of the selected Gmail account
     * (reuses existing or creates new at Drive root), then creates or overwrites "RupeeOrbit_Backup.json" inside it.
     */
    fun uploadBackupToFolder(accessToken: String, jsonContent: String): DriveBackupResult {
        var folderCreated = false
        val existingFolderId = findFolderId(accessToken, BACKUP_FOLDER_NAME, rootOnly = true)
            ?: findFolderId(accessToken, BACKUP_FOLDER_NAME, rootOnly = false)
        val folderId = if (existingFolderId != null) {
            existingFolderId
        } else {
            folderCreated = true
            createFolder(accessToken, BACKUP_FOLDER_NAME)
        }

        val existingFileId = findFileInFolder(accessToken, folderId, BACKUP_FILE_NAME)
        val (fileId, overwritten) = if (existingFileId != null) {
            overwriteFileContent(accessToken, existingFileId, jsonContent)
            existingFileId to true
        } else {
            val newId = createFileInFolder(accessToken, folderId, BACKUP_FILE_NAME, jsonContent)
            newId to false
        }
        return DriveBackupResult(folderId, fileId, folderCreated, overwritten)
    }

    /** Downloads "Rupee Orbit Wallet Backup/RupeeOrbit_Backup.json" from Google Drive (with legacy folder fallback). */
    fun downloadBackupFromFolder(accessToken: String): String? {
        val folderId = findFolderId(accessToken, BACKUP_FOLDER_NAME, rootOnly = true)
            ?: findFolderId(accessToken, BACKUP_FOLDER_NAME, rootOnly = false)
            ?: findFolderId(accessToken, LEGACY_BACKUP_FOLDER_NAME, rootOnly = false)
            ?: return null
        val fileId = findFileInFolder(accessToken, folderId, BACKUP_FILE_NAME) ?: return null
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $accessToken")
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Google Drive download failed (HTTP $code): ${readStream(conn.errorStream)}")
            }
            readStream(conn.inputStream)
        } finally {
            conn.disconnect()
        }
    }

    private fun findFolderId(accessToken: String, folderName: String, rootOnly: Boolean): String? {
        val parentClause = if (rootOnly) " and 'root' in parents" else ""
        val q = "name='${folderName.replace("'", "\\'")}' and mimeType='$FOLDER_MIME'$parentClause and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files?q=$encodedQ&spaces=drive&fields=files(id,name)&pageSize=1")
        val resp = httpJson(url, "GET", accessToken, null)
        val files = resp.optJSONArray("files") ?: return null
        return if (files.length() > 0) files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() } else null
    }

    private fun createFolder(accessToken: String, folderName: String): String {
        val url = URL("https://www.googleapis.com/drive/v3/files?fields=id")
        val body = JSONObject().apply {
            put("name", folderName)
            put("mimeType", FOLDER_MIME)
            put("parents", JSONArray().put("root"))
        }.toString()
        val resp = httpJson(url, "POST", accessToken, body)
        return resp.optString("id").takeIf { it.isNotBlank() }
            ?: error("Could not create Google Drive folder $folderName")
    }

    private fun findFileInFolder(accessToken: String, folderId: String, fileName: String): String? {
        val q = "name='${fileName.replace("'", "\\'")}' and '$folderId' in parents and trashed=false"
        val encodedQ = URLEncoder.encode(q, "UTF-8")
        val url = URL("https://www.googleapis.com/drive/v3/files?q=$encodedQ&spaces=drive&fields=files(id,name)&pageSize=1")
        val resp = httpJson(url, "GET", accessToken, null)
        val files = resp.optJSONArray("files") ?: return null
        return if (files.length() > 0) files.getJSONObject(0).optString("id").takeIf { it.isNotBlank() } else null
    }

    private fun overwriteFileContent(accessToken: String, fileId: String, jsonContent: String) {
        val url = URL("https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "PATCH"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "$JSON_MIME; charset=UTF-8")
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        try {
            conn.outputStream.use { out ->
                out.write(jsonContent.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                error("Google Drive overwrite failed (HTTP $code): ${readStream(conn.errorStream)}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun createFileInFolder(accessToken: String, folderId: String, fileName: String, jsonContent: String): String {
        val boundary = "RupeeOrbitBoundary_${System.currentTimeMillis()}"
        val metadata = JSONObject().apply {
            put("name", fileName)
            put("mimeType", JSON_MIME)
            put("parents", JSONArray().put(folderId))
        }.toString()

        val payload = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata)
            append("\r\n--$boundary\r\n")
            append("Content-Type: $JSON_MIME; charset=UTF-8\r\n\r\n")
            append(jsonContent)
            append("\r\n--$boundary--\r\n")
        }

        val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            connectTimeout = 15_000
            readTimeout = 20_000
        }
        return try {
            conn.outputStream.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val text = if (code in 200..299) readStream(conn.inputStream) else readStream(conn.errorStream)
            if (code !in 200..299) {
                error("Google Drive upload failed (HTTP $code): $text")
            }
            JSONObject(text).optString("id").takeIf { it.isNotBlank() }
                ?: error("Missing file id from Google Drive response")
        } finally {
            conn.disconnect()
        }
    }

    private fun httpJson(url: URL, method: String, accessToken: String, body: String?): JSONObject {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", JSON_MIME)
            connectTimeout = 15_000
            readTimeout = 20_000
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "$JSON_MIME; charset=UTF-8")
            }
        }
        return try {
            if (body != null) {
                conn.outputStream.use { out ->
                    out.write(body.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
            val code = conn.responseCode
            val text = if (code in 200..299) readStream(conn.inputStream) else readStream(conn.errorStream)
            if (code !in 200..299) {
                error("Google Drive API error (HTTP $code): $text")
            }
            JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun readStream(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
}
