package com.rupeeorbit.app.data

import android.net.Uri

/**
 * Google Drive backup target constants & URI validator.
 * Ensures backups are stored strictly inside personal Google Drive (never local Downloads/storage).
 */
object GoogleDriveApiClient {
    const val BACKUP_FOLDER_NAME = "Rupee Orbit Wallet Backup"
    const val BACKUP_FILE_NAME = "RupeeOrbit_Backup.json"

    /** Returns true ONLY if the SAF document URI belongs to Google Drive (never local Downloads/storage). */
    fun isGoogleDriveDocumentUri(uri: Uri?): Boolean {
        val authority = uri?.authority?.lowercase() ?: return false
        return authority.contains("com.google.android.apps.docs")
    }
}
