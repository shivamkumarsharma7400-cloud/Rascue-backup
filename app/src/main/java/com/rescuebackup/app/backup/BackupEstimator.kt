package com.rescuebackup.app.backup

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.ContactsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BackupEstimator {

    suspend fun estimate(
        context: Context,
        canReadContacts: Boolean,
        canReadImages: Boolean,
        canReadVideos: Boolean
    ): BackupEstimate = withContext(Dispatchers.IO) {
        val freeBytes = getAvailableStorageBytes(context)

        val contacts = if (canReadContacts) {
            queryRowCount(context, ContactsContract.Contacts.CONTENT_URI)
        } else {
            null
        }

        val (photoCount, photoBytes) = if (canReadImages) {
            queryMediaCountAndSize(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        } else {
            null to 0L
        }

        val (videoCount, videoBytes) = if (canReadVideos) {
            queryMediaCountAndSize(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
        } else {
            null to 0L
        }

        BackupEstimate(
            contactCount = contacts,
            photoCount = photoCount,
            photoBytes = photoBytes,
            videoCount = videoCount,
            videoBytes = videoBytes,
            freeStorageBytes = freeBytes,
            isLoading = false
        )
    }

    fun getAvailableStorageBytes(context: Context): Long {
        return try {
            val dir = BackupFileExporter.getTempBackupDir(context)
            StatFs(dir.absolutePath).availableBytes
        } catch (_: Exception) {
            try {
                StatFs(context.filesDir.absolutePath).availableBytes
            } catch (_: Exception) {
                0L
            }
        }
    }

    private fun queryRowCount(context: Context, uri: Uri): Int {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts._ID),
                null,
                null,
                null
            )?.use { cursor ->
                cursor.count
            } ?: 0
        } catch (_: SecurityException) {
            0
        } catch (_: Exception) {
            0
        }
    }

    private fun queryMediaCountAndSize(context: Context, uri: Uri): Pair<Int, Long> {
        var count = 0
        var totalSize = 0L
        try {
            val projection = arrayOf(MediaStore.MediaColumns.SIZE)
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    count++
                    if (sizeCol >= 0) {
                        val size = cursor.getLong(sizeCol)
                        if (size > 0L) totalSize += size
                    }
                }
            }
        } catch (_: SecurityException) {
            return 0 to 0L
        } catch (_: Exception) {
            return count to totalSize
        }
        return count to totalSize
    }
}
