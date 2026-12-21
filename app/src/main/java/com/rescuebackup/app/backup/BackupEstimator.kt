package com.rescuebackup.app.backup

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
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

    suspend fun scanMediaBuckets(
        context: Context,
        canReadImages: Boolean,
        canReadVideos: Boolean
    ): List<MediaBucketInfo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<MediaBucketInfo>()
        if (canReadImages) {
            result.addAll(
                queryBuckets(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false)
            )
        }
        if (canReadVideos) {
            result.addAll(
                queryBuckets(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)
            )
        }
        result.sortedWith(compareBy<MediaBucketInfo> { it.isVideo }.thenByDescending { it.itemCount })
    }

    fun getBatteryLevelPercent(context: Context): Int? {
        return try {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return null
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            if (level >= 0) (level * 100) / scale else null
        } catch (_: Exception) {
            null
        }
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

    private fun queryBuckets(context: Context, uri: Uri, isVideo: Boolean): List<MediaBucketInfo> {
        val counts = HashMap<String, Int>()
        val sizes = HashMap<String, Long>()
        val projection = arrayOf(
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE
        )
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                while (cursor.moveToNext()) {
                    val bucket = (if (bucketCol >= 0) cursor.getString(bucketCol) else null)
                        ?.trim()
                        ?.ifEmpty { "Other" }
                        ?: "Other"
                    val sz = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    counts[bucket] = (counts[bucket] ?: 0) + 1
                    sizes[bucket] = (sizes[bucket] ?: 0L) + sz
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return counts.entries.map { (name, count) ->
            MediaBucketInfo(
                name = name,
                itemCount = count,
                totalBytes = sizes[name] ?: 0L,
                isVideo = isVideo
            )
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
            )?.use { cursor -> cursor.count } ?: 0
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
        } catch (_: Exception) {
            return count to totalSize
        }
        return count to totalSize
    }
}
