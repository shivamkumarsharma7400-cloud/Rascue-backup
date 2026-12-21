package com.rescuebackup.app.backup

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import com.rescuebackup.app.BuildConfig
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicLong

class BackupCancelledException : Exception("Backup cancelled by user")

private data class MediaItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val dateTakenMillis: Long?,
    val modifiedMillis: Long,
    val bucketName: String?
)

class BackupEngine(private val context: Context) {

    companion object {
        private const val IO_BUFFER_SIZE = 64 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 200L
    }

    fun runBackup(
        options: BackupOptions,
        isCancelled: () -> Boolean,
        onProgress: (BackupProgress) -> Unit
    ): BackupResult {
        val startWallMillis = System.currentTimeMillis()
        val startElapsed = SystemClock.elapsedRealtime()

        val zipFileName = BackupPathHelper.formatBackupFileName(startWallMillis)
        val backupDir = BackupFileExporter.getTempBackupDir(context)
        if (!backupDir.exists()) {
            backupDir.mkdirs()
        }
        val zipFile = File(backupDir, zipFileName)
        if (zipFile.exists()) {
            zipFile.delete()
        }

        val skippedFiles = mutableListOf<SkippedFile>()
        val bytesWritten = AtomicLong(0L)
        var lastEmitElapsed = 0L

        var currentStep = BackupStep.PREPARING
        var contactsDone = 0
        var contactsTotal = 0
        var photosDone = 0
        var photosTotal = 0
        var videosDone = 0
        var videosTotal = 0
        var contactsSaved = 0
        var photosSaved = 0
        var videosSaved = 0
        var totalMediaBytes = 0L
        var estimatedTotalBytes = 0L
        var currentEntryName = ""

        fun emit(force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastEmitElapsed < PROGRESS_EMIT_INTERVAL_MS) return
            lastEmitElapsed = now
            onProgress(
                BackupProgress(
                    step = currentStep,
                    contactsDone = contactsDone,
                    contactsTotal = contactsTotal,
                    photosDone = photosDone,
                    photosTotal = photosTotal,
                    videosDone = videosDone,
                    videosTotal = videosTotal,
                    bytesWritten = bytesWritten.get(),
                    estimatedTotalBytes = estimatedTotalBytes,
                    currentEntryName = currentEntryName
                )
            )
        }

        fun checkCancelled() {
            if (isCancelled()) throw BackupCancelledException()
        }

        emit(force = true)

        try {
            // 1. Gather counts and media metadata (lightweight cursor queries)
            val photos = if (options.includePhotos) {
                queryMediaItems(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            } else {
                emptyList()
            }
            checkCancelled()

            val videos = if (options.includeVideos) {
                queryMediaItems(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            } else {
                emptyList()
            }
            checkCancelled()

            contactsTotal = if (options.includeContacts) {
                ContactsExporter.countContacts(context)
            } else {
                0
            }
            photosTotal = photos.size
            videosTotal = videos.size

            estimatedTotalBytes = (contactsTotal * 4096L) +
                photos.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
                videos.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
                16_384L
            emit(force = true)

            val passwordChars = options.password?.takeIf { it.isNotEmpty() }?.toCharArray()
            val isEncrypted = passwordChars != null
            val buffer = ByteArray(IO_BUFFER_SIZE)

            val rawOut = BufferedOutputStream(SyncingFileOutputStream(zipFile), IO_BUFFER_SIZE)
            val zipOut = if (passwordChars != null) {
                ZipOutputStream(rawOut, passwordChars)
            } else {
                ZipOutputStream(rawOut)
            }

            zipOut.use { zos ->
                // 2. README_RESTORE.txt (compressed text)
                currentEntryName = "README_RESTORE.txt"
                writeTextEntry(
                    zos = zos,
                    path = "README_RESTORE.txt",
                    content = BackupPathHelper.buildRestoreReadmeText(),
                    modifiedMillis = startWallMillis,
                    isEncrypted = isEncrypted
                )

                // 3. Contacts
                if (options.includeContacts) {
                    currentStep = BackupStep.CONTACTS
                    currentEntryName = "Contacts/contacts.vcf"
                    emit(force = true)

                    // 3a. contacts.vcf (streamed directly from system vCard provider)
                    val vcfParams = createDeflateTextParams(
                        path = "Contacts/contacts.vcf",
                        modifiedMillis = startWallMillis,
                        isEncrypted = isEncrypted
                    )
                    zos.putNextEntry(vcfParams)
                    contactsSaved = ContactsExporter.exportVCardStream(
                        context = context,
                        outputStream = zos,
                        isCancelled = isCancelled,
                        onContactProcessed = { done, total ->
                            contactsDone = done
                            contactsTotal = total
                            emit()
                        },
                        onBytesWritten = { added ->
                            bytesWritten.addAndGet(added)
                        },
                        onSkipped = { skipped ->
                            skippedFiles.add(skipped)
                        }
                    )
                    checkCancelled()
                    zos.closeEntry()

                    // 3b. contacts.csv (UTF-8 with BOM) and contacts_readable.txt
                    val records = ContactsExporter.loadContactRecords(context)
                    checkCancelled()

                    val csvContent = BackupPathHelper.buildContactsCsv(records)
                    val csvSize = writeTextEntry(
                        zos = zos,
                        path = "Contacts/contacts.csv",
                        content = csvContent,
                        modifiedMillis = startWallMillis,
                        isEncrypted = isEncrypted
                    )
                    bytesWritten.addAndGet(csvSize)

                    val readableContent = BackupPathHelper.buildContactsReadableText(records)
                    val readableSize = writeTextEntry(
                        zos = zos,
                        path = "Contacts/contacts_readable.txt",
                        content = readableContent,
                        modifiedMillis = startWallMillis,
                        isEncrypted = isEncrypted
                    )
                    bytesWritten.addAndGet(readableSize)

                    if (contactsDone < contactsTotal) {
                        contactsDone = contactsTotal
                    }
                    emit(force = true)
                }

                // 4. Photos (STORED / level 0 - streamed directly without staging copy)
                if (options.includePhotos) {
                    currentStep = BackupStep.PHOTOS
                    emit(force = true)
                    val usedPhotoPaths = HashSet<String>(photos.size * 2)

                    for ((index, item) in photos.withIndex()) {
                        checkCancelled()
                        val entryPath = BackupPathHelper.buildMediaZipPath(
                            rootFolder = "Photos",
                            bucketName = item.bucketName,
                            dateTakenMillis = item.dateTakenMillis,
                            originalName = item.displayName,
                            usedPaths = usedPhotoPaths,
                            fallbackExtension = "jpg"
                        )
                        currentEntryName = entryPath
                        val written = streamMediaEntry(
                            zos = zos,
                            item = item,
                            entryPath = entryPath,
                            isEncrypted = isEncrypted,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            },
                            onSkipped = { skipped ->
                                skippedFiles.add(skipped)
                            }
                        )
                        if (written != null) {
                            photosSaved++
                            totalMediaBytes += written
                        }
                        photosDone = index + 1
                        emit()
                    }
                    emit(force = true)
                }

                // 5. Videos (optional, STORED / level 0)
                if (options.includeVideos) {
                    currentStep = BackupStep.VIDEOS
                    emit(force = true)
                    val usedVideoPaths = HashSet<String>(videos.size * 2)

                    for ((index, item) in videos.withIndex()) {
                        checkCancelled()
                        val entryPath = BackupPathHelper.buildMediaZipPath(
                            rootFolder = "Videos",
                            bucketName = item.bucketName,
                            dateTakenMillis = item.dateTakenMillis,
                            originalName = item.displayName,
                            usedPaths = usedVideoPaths,
                            fallbackExtension = "mp4"
                        )
                        currentEntryName = entryPath
                        val written = streamMediaEntry(
                            zos = zos,
                            item = item,
                            entryPath = entryPath,
                            isEncrypted = isEncrypted,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            },
                            onSkipped = { skipped ->
                                skippedFiles.add(skipped)
                            }
                        )
                        if (written != null) {
                            videosSaved++
                            totalMediaBytes += written
                        }
                        videosDone = index + 1
                        emit()
                    }
                    emit(force = true)
                }

                // 6. backup_info.txt
                currentStep = BackupStep.FINALIZING
                currentEntryName = "backup_info.txt"
                emit(force = true)
                val infoText = BackupPathHelper.buildBackupInfoText(
                    createdAtMillis = startWallMillis,
                    deviceManufacturer = Build.MANUFACTURER.orEmpty(),
                    deviceModel = Build.MODEL.orEmpty(),
                    androidVersion = Build.VERSION.RELEASE.orEmpty(),
                    sdkInt = Build.VERSION.SDK_INT,
                    appVersion = BuildConfig.VERSION_NAME,
                    contactsCount = contactsSaved,
                    photosCount = photosSaved,
                    videosCount = videosSaved,
                    totalMediaBytes = totalMediaBytes,
                    isEncrypted = isEncrypted,
                    skippedFiles = skippedFiles
                )
                writeTextEntry(
                    zos = zos,
                    path = "backup_info.txt",
                    content = infoText,
                    modifiedMillis = startWallMillis,
                    isEncrypted = isEncrypted
                )
            }

            passwordChars?.fill('\u0000')
            // Verify ZIP End of Central Directory record so truncated archives are never reported as ready
            val footerVerified = BackupPathHelper.hasValidZipFooter(zipFile)
            if (!footerVerified) {
                zipFile.delete()
                throw IllegalStateException("ZIP integrity check failed: missing End of Central Directory footer.")
            }

            val durationMillis = (SystemClock.elapsedRealtime() - startElapsed).coerceAtLeast(0L)
            return BackupResult(
                filePath = zipFile.absolutePath,
                fileName = zipFileName,
                contactsSaved = contactsSaved,
                photosSaved = photosSaved,
                videosSaved = videosSaved,
                skippedCount = skippedFiles.size,
                zipSizeBytes = zipFile.length(),
                durationMillis = durationMillis,
                isEncrypted = isEncrypted,
                footerVerified = true
            )
        } catch (cancelled: BackupCancelledException) {
            zipFile.delete()
            throw cancelled
        } catch (t: Throwable) {
            zipFile.delete()
            throw t
        }
    }

    private fun queryMediaItems(collectionUri: Uri): List<MediaItem> {
        val items = ArrayList<MediaItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        )

        try {
            context.contentResolver.query(
                collectionUri,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_TAKEN} ASC, ${MediaStore.MediaColumns._ID} ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val addedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val contentUri = ContentUris.withAppendedId(collectionUri, id)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "file_$id" else "file_$id"
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else -1L
                    val dateTaken = if (takenCol >= 0 && !cursor.isNull(takenCol)) cursor.getLong(takenCol) else 0L
                    val dateAddedSec = if (addedCol >= 0 && !cursor.isNull(addedCol)) cursor.getLong(addedCol) else 0L
                    val dateModifiedSec = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null

                    val effectiveDateMillis = when {
                        dateTaken > 0L -> dateTaken
                        dateAddedSec > 0L -> dateAddedSec * 1000L
                        dateModifiedSec > 0L -> dateModifiedSec * 1000L
                        else -> null
                    }
                    val modifiedMillis = when {
                        dateModifiedSec > 0L -> dateModifiedSec * 1000L
                        effectiveDateMillis != null -> effectiveDateMillis
                        else -> System.currentTimeMillis()
                    }

                    items.add(
                        MediaItem(
                            uri = contentUri,
                            displayName = displayName,
                            sizeBytes = size,
                            dateTakenMillis = effectiveDateMillis,
                            modifiedMillis = modifiedMillis,
                            bucketName = bucket
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission revoked or missing; return whatever was collected
        } catch (_: Exception) {
            // Return whatever was collected
        }

        return items
    }

    private fun streamMediaEntry(
        zos: ZipOutputStream,
        item: MediaItem,
        entryPath: String,
        isEncrypted: Boolean,
        buffer: ByteArray,
        isCancelled: () -> Boolean,
        onBytesWritten: (Long) -> Unit,
        onSkipped: (SkippedFile) -> Unit
    ): Long? {
        val resolver = context.contentResolver
        val afd = try {
            resolver.openAssetFileDescriptor(item.uri, "r")
        } catch (e: Exception) {
            onSkipped(SkippedFile(entryPath, e.message ?: "Cannot open file"))
            return null
        }

        if (afd == null) {
            onSkipped(SkippedFile(entryPath, "File descriptor unavailable"))
            return null
        }

        var entryOpened = false
        var copied = 0L
        return try {
            afd.use { descriptor ->
                val exactSize = descriptor.length.takeIf { it > 0L } ?: -1L
                val params = ZipParameters().apply {
                    fileNameInZip = entryPath
                    lastModifiedFileTime = item.modifiedMillis
                    if (exactSize > 0L) {
                        // Already-compressed media: STORE (level 0) requires known entrySize in zip4j
                        compressionMethod = CompressionMethod.STORE
                        entrySize = exactSize
                    } else {
                        // Unknown length stream: DEFLATE with level 0 avoids pre-declaring size and avoids recompression
                        compressionMethod = CompressionMethod.DEFLATE
                        compressionLevel = CompressionLevel.NO_COMPRESSION
                    }
                    if (isEncrypted) {
                        isEncryptFiles = true
                        encryptionMethod = EncryptionMethod.AES
                        aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                    }
                }

                descriptor.createInputStream().use { input ->
                    zos.putNextEntry(params)
                    entryOpened = true
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        if (isCancelled()) throw BackupCancelledException()
                        zos.write(buffer, 0, read)
                        copied += read
                        onBytesWritten(read.toLong())
                    }
                    zos.closeEntry()
                    entryOpened = false
                }
            }
            copied
        } catch (cancelled: BackupCancelledException) {
            throw cancelled
        } catch (e: Exception) {
            if (entryOpened) {
                try {
                    zos.closeEntry()
                } catch (_: Exception) {
                    // Best effort
                }
            }
            onSkipped(SkippedFile(entryPath, e.message ?: "Read error"))
            null
        }
    }

    private fun createDeflateTextParams(
        path: String,
        modifiedMillis: Long,
        isEncrypted: Boolean
    ): ZipParameters {
        return ZipParameters().apply {
            fileNameInZip = path
            compressionMethod = CompressionMethod.DEFLATE
            compressionLevel = CompressionLevel.NORMAL
            lastModifiedFileTime = modifiedMillis
            if (isEncrypted) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }
    }

    private fun writeTextEntry(
        zos: ZipOutputStream,
        path: String,
        content: String,
        modifiedMillis: Long,
        isEncrypted: Boolean
    ): Long {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        val params = createDeflateTextParams(path, modifiedMillis, isEncrypted)
        zos.putNextEntry(params)
        zos.write(bytes)
        zos.closeEntry()
        return bytes.size.toLong()
    }
}

/**
 * Ensures [FileDescriptor.sync] is called after flushing all ZIP central directory bytes
 * and before closing the file handle, so archives are durably written to storage.
 */
private class SyncingFileOutputStream(file: File) : FileOutputStream(file) {
    override fun close() {
        try {
            flush()
        } catch (_: Exception) {
            // Best effort
        }
        try {
            fd.sync()
        } catch (_: Exception) {
            // Best effort on virtual/emulated filesystems
        }
        super.close()
    }
}
