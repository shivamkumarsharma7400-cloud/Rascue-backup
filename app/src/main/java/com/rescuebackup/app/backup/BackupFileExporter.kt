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
import java.io.FileOutputStream
import java.io.IOException

object BackupFileExporter {

    private const val COPY_BUFFER_SIZE = 1024 * 1024 // 1 MB buffer for faster USB / flash I/O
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

    /**
     * Copies [sourceFile] to [destinationUri], forces [java.io.FileDescriptor.sync] so USB OTG
     * pendrives and SD cards flush all buffered bytes, and verifies exact byte count before returning.
     */
    fun copyToUri(context: Context, sourceFile: File, destinationUri: Uri) {
        val expectedBytes = sourceFile.length()
        if (expectedBytes <= 0L || !BackupPathHelper.hasValidZipFooter(sourceFile)) {
            throw IOException("Source ZIP is incomplete or corrupted.")
        }

        val buffer = ByteArray(COPY_BUFFER_SIZE)
        var copiedBytes = 0L

        val pfd = try {
            context.contentResolver.openFileDescriptor(destinationUri, "w")
        } catch (_: Exception) {
            null
        }

        if (pfd != null) {
            pfd.use { descriptor ->
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(descriptor.fileDescriptor).use { output ->
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            copiedBytes += read
                        }
                        output.flush()
                        try {
                            descriptor.fileDescriptor.sync()
                        } catch (_: Exception) {
                            // Some cloud/virtual SAF providers do not support fsync
                        }
                    }
                }
            }
        } else {
            val out = context.contentResolver.openOutputStream(destinationUri)
                ?: throw IllegalStateException("Cannot open destination location")
            FileInputStream(sourceFile).use { input ->
                out.use { output ->
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        copiedBytes += read
                    }
                    output.flush()
                }
            }
        }

        if (copiedBytes != expectedBytes) {
            throw IOException(
                "Incomplete copy: wrote $copiedBytes of $expectedBytes bytes. Please try again and keep the USB drive connected."
            )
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
