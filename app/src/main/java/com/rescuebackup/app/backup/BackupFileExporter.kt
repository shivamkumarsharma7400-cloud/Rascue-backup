package com.rescuebackup.app.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream

object BackupFileExporter {

    private const val COPY_BUFFER_SIZE = 64 * 1024
    private const val BACKUPS_SUBDIR = "backups"

    fun getTempBackupDir(context: Context): File {
        val external = context.getExternalFilesDir(BACKUPS_SUBDIR)
        val chosen = external ?: File(context.filesDir, BACKUPS_SUBDIR)
        if (!chosen.exists()) {
            chosen.mkdirs()
        }
        return chosen
    }

    fun cleanupOldTempBackups(context: Context) {
        if (BackupStateHolder.progress.value.isRunning) return
        val dirs = listOfNotNull(
            context.getExternalFilesDir(BACKUPS_SUBDIR),
            File(context.filesDir, BACKUPS_SUBDIR),
            File(context.cacheDir, BACKUPS_SUBDIR)
        )
        for (dir in dirs) {
            if (!dir.exists()) continue
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".zip", ignoreCase = true) ||
                        file.name.endsWith(".part", ignoreCase = true))
                ) {
                    try {
                        file.delete()
                    } catch (_: Exception) {
                        // Best effort cleanup
                    }
                }
            }
        }
    }

    fun deleteFile(path: String): Boolean {
        return try {
            val file = File(path)
            if (file.exists()) file.delete() else true
        } catch (_: Exception) {
            false
        }
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun copyToUri(context: Context, sourceFile: File, destinationUri: Uri) {
        val out = context.contentResolver.openOutputStream(destinationUri)
            ?: throw IllegalStateException("Cannot open destination location")
        val buffer = ByteArray(COPY_BUFFER_SIZE)
        FileInputStream(sourceFile).use { input ->
            out.use { output ->
                var read: Int
                while (input.read(buffer).also { read = it } != -1) {
                    output.write(buffer, 0, read)
                }
                output.flush()
            }
        }
    }

    /**
     * Saves the ZIP to the public Downloads folder via [MediaStore.Downloads] on Android 10+.
     * Returns the saved file display name.
     */
    fun saveToDownloads(context: Context, sourceFile: File, fileName: String): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            throw UnsupportedOperationException("Direct save to Downloads requires Android 10+")
        }

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }

        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create entry in Downloads")

        try {
            copyToUri(context, sourceFile, uri)
            val completed = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(uri, completed, null, null)
            return fileName
        } catch (e: Exception) {
            try {
                resolver.delete(uri, null, null)
            } catch (_: Exception) {
                // Best effort
            }
            throw e
        }
    }
}
