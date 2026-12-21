package com.rescuebackup.app.backup

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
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
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class BackupCancelledException : Exception("Backup cancelled by user")

private data class MediaItem(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val dateTakenMillis: Long?,
    val modifiedMillis: Long,
    val bucketName: String?,
    val mimeType: String
)

class BackupEngine(private val context: Context) {

    companion object {
        // 1 MB buffer dramatically reduces syscall overhead on flash/USB OTG storage
        private const val IO_BUFFER_SIZE = 1024 * 1024
        private const val PROGRESS_EMIT_INTERVAL_MS = 180L
    }

    fun runBackup(
        options: BackupOptions,
        isCancelled: () -> Boolean,
        onProgress: (BackupProgress) -> Unit
    ): BackupResult {
        if (options.mode == BackupMode.FOLDER) {
            return runFolderBackup(options, isCancelled, onProgress)
        }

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
        val dashboardContacts = mutableListOf<ContactRecord>()
        val dashboardMedia = mutableListOf<DashboardMediaRef>()
        val dashboardChats = mutableListOf<DashboardChatPayload>()
        var activityBundle: ActivityReportBundle? = null
        val bytesWritten = AtomicLong(0L)
        var lastEmitElapsed = 0L

        var currentStep = BackupStep.PREPARING
        var contactsDone = 0
        var contactsTotal = 0
        var whatsappDone = 0
        var whatsappTotal = 0
        var photosDone = 0
        var photosTotal = 0
        var videosDone = 0
        var videosTotal = 0
        var audioDone = 0
        var audioTotal = 0
        var documentsDone = 0
        var documentsTotal = 0
        var contactsSaved = 0
        var whatsappSaved = 0
        var photosSaved = 0
        var videosSaved = 0
        var audioSaved = 0
        var documentsSaved = 0
        var totalMediaBytes = 0L
        var estimatedTotalBytes = 0L
        var currentEntryName = ""

        fun emit(force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastEmitElapsed < PROGRESS_EMIT_INTERVAL_MS) return
            lastEmitElapsed = now
            onProgress(
                BackupProgress(
                    mode = BackupMode.ZIP,
                    step = currentStep,
                    contactsDone = contactsDone,
                    contactsTotal = contactsTotal,
                    whatsappDone = whatsappDone,
                    whatsappTotal = whatsappTotal,
                    photosDone = photosDone,
                    photosTotal = photosTotal,
                    videosDone = videosDone,
                    videosTotal = videosTotal,
                    audioDone = audioDone,
                    audioTotal = audioTotal,
                    documentsDone = documentsDone,
                    documentsTotal = documentsTotal,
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
            val photos = if (options.includePhotos) {
                queryMediaItems(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg")
                    .filter { item ->
                        val b = item.bucketName?.trim()?.ifEmpty { "Other" } ?: "Other"
                        b !in options.excludedPhotoBuckets
                    }
            } else {
                emptyList()
            }
            checkCancelled()

            val videos = if (options.includeVideos) {
                queryMediaItems(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4")
                    .filter { item ->
                        val b = item.bucketName?.trim()?.ifEmpty { "Other" } ?: "Other"
                        b !in options.excludedVideoBuckets
                    }
            } else {
                emptyList()
            }
            checkCancelled()

            val audioItems = if (options.includeAudio) {
                queryAudioItems()
            } else {
                emptyList()
            }
            checkCancelled()

            val documentUris = if (options.includeDocuments) {
                options.documentUris.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
            } else {
                emptyList()
            }

            val chatUris = if (options.includeWhatsAppChats) {
                options.whatsAppChatUris.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
            } else {
                emptyList()
            }

            contactsTotal = if (options.includeContacts) {
                ContactsExporter.countContacts(context)
            } else {
                0
            }
            whatsappTotal = chatUris.size
            photosTotal = photos.size
            videosTotal = videos.size
            audioTotal = audioItems.size
            documentsTotal = documentUris.size

            estimatedTotalBytes = (contactsTotal * 4096L) +
                photos.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
                videos.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
                audioItems.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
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
                // README_RESTORE.txt
                currentEntryName = "README_RESTORE.txt"
                writeTextEntry(
                    zos = zos,
                    path = "README_RESTORE.txt",
                    content = BackupPathHelper.buildRestoreReadmeText(),
                    modifiedMillis = startWallMillis,
                    isEncrypted = isEncrypted
                )

                // Contacts
                if (options.includeContacts) {
                    currentStep = BackupStep.CONTACTS
                    currentEntryName = "Contacts/contacts.vcf"
                    emit(force = true)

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
                        onBytesWritten = { added -> bytesWritten.addAndGet(added) },
                        onSkipped = { skipped -> skippedFiles.add(skipped) }
                    )
                    checkCancelled()
                    zos.closeEntry()

                    val records = ContactsExporter.loadContactRecords(context)
                    dashboardContacts.addAll(records)
                    checkCancelled()

                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Contacts/contacts.csv",
                            content = BackupPathHelper.buildContactsCsv(records),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Contacts/contacts_readable.txt",
                            content = BackupPathHelper.buildContactsReadableText(records),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    if (contactsDone < contactsTotal) contactsDone = contactsTotal
                    emit(force = true)
                }

                // WhatsApp Chats (text only)
                if (options.includeWhatsAppChats && chatUris.isNotEmpty()) {
                    currentStep = BackupStep.WHATSAPP
                    emit(force = true)
                    val summaries = mutableListOf<WhatsAppChatSummary>()
                    val usedChatNames = HashSet<String>()

                    for ((index, uri) in chatUris.withIndex()) {
                        checkCancelled()
                        val result = exportSingleWhatsAppChat(
                            uri = uri,
                            usedNames = usedChatNames,
                            onSkipped = { skippedFiles.add(it) }
                        )
                        if (result != null) {
                            val (summary, rawText, csvText) = result
                            currentEntryName = "WhatsApp_Chats/raw/${summary.chatName}.txt"
                            dashboardChats.add(
                                DashboardChatPayload(
                                    chatName = summary.chatName,
                                    messageCount = summary.messageCount,
                                    messages = WhatsAppChatParser.parseMessages(rawText)
                                )
                            )
                            bytesWritten.addAndGet(
                                writeTextEntry(
                                    zos = zos,
                                    path = "WhatsApp_Chats/raw/${summary.chatName}.txt",
                                    content = rawText,
                                    modifiedMillis = startWallMillis,
                                    isEncrypted = isEncrypted
                                )
                            )
                            bytesWritten.addAndGet(
                                writeTextEntry(
                                    zos = zos,
                                    path = "WhatsApp_Chats/parsed/${summary.chatName}.csv",
                                    content = csvText,
                                    modifiedMillis = startWallMillis,
                                    isEncrypted = isEncrypted
                                )
                            )
                            summaries.add(summary)
                            whatsappSaved++
                        }
                        whatsappDone = index + 1
                        emit()
                    }
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "WhatsApp_Chats/chats_index.txt",
                            content = WhatsAppChatParser.buildChatsIndexText(summaries),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    emit(force = true)
                }

                // Photos (STORED / level 0)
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
                            onSkipped = { skipped -> skippedFiles.add(skipped) }
                        )
                        if (written != null) {
                            photosSaved++
                            totalMediaBytes += written
                            dashboardMedia.add(
                                DashboardMediaRef(
                                    path = entryPath,
                                    name = entryPath.substringAfterLast('/'),
                                    folder = entryPath.substringBeforeLast('/'),
                                    sizeBytes = written,
                                    isVideo = false
                                )
                            )
                        }
                        photosDone = index + 1
                        emit()
                    }
                    emit(force = true)
                }

                // Videos (optional, STORED / level 0)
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
                            onSkipped = { skipped -> skippedFiles.add(skipped) }
                        )
                        if (written != null) {
                            videosSaved++
                            totalMediaBytes += written
                            dashboardMedia.add(
                                DashboardMediaRef(
                                    path = entryPath,
                                    name = entryPath.substringAfterLast('/'),
                                    folder = entryPath.substringBeforeLast('/'),
                                    sizeBytes = written,
                                    isVideo = true
                                )
                            )
                        }
                        videosDone = index + 1
                        emit()
                    }
                    emit(force = true)
                }

                // Audio files (optional, STORED / level 0)
                if (options.includeAudio) {
                    currentStep = BackupStep.AUDIO
                    emit(force = true)
                    val usedAudioPaths = HashSet<String>(audioItems.size * 2)

                    for ((index, item) in audioItems.withIndex()) {
                        checkCancelled()
                        val entryPath = BackupPathHelper.buildMediaZipPath(
                            rootFolder = "Audio",
                            bucketName = item.bucketName,
                            dateTakenMillis = item.dateTakenMillis,
                            originalName = item.displayName,
                            usedPaths = usedAudioPaths,
                            fallbackExtension = "mp3"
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
                            onSkipped = { skipped -> skippedFiles.add(skipped) }
                        )
                        if (written != null) {
                            audioSaved++
                            totalMediaBytes += written
                        }
                        audioDone = index + 1
                        emit()
                    }
                    emit(force = true)
                }

                // Documents (optional, user-selected files via SAF)
                if (options.includeDocuments && documentUris.isNotEmpty()) {
                    currentStep = BackupStep.DOCUMENTS
                    emit(force = true)
                    val usedDocPaths = HashSet<String>(documentUris.size * 2)

                    for ((index, uri) in documentUris.withIndex()) {
                        checkCancelled()
                        val rawName = queryDisplayName(uri) ?: "document_${index + 1}"
                        val entryPath = BackupPathHelper.buildMediaZipPath(
                            rootFolder = "Documents",
                            bucketName = null,
                            dateTakenMillis = startWallMillis,
                            originalName = rawName,
                            usedPaths = usedDocPaths
                        )
                        currentEntryName = entryPath
                        val docItem = MediaItem(
                            uri = uri,
                            displayName = rawName,
                            sizeBytes = -1L,
                            dateTakenMillis = startWallMillis,
                            modifiedMillis = startWallMillis,
                            bucketName = null,
                            mimeType = "application/octet-stream"
                        )
                        val written = streamMediaEntry(
                            zos = zos,
                            item = docItem,
                            entryPath = entryPath,
                            isEncrypted = isEncrypted,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            },
                            onSkipped = { skipped -> skippedFiles.add(skipped) }
                        )
                        if (written != null) {
                            documentsSaved++
                            totalMediaBytes += written
                        }
                        documentsDone = index + 1
                        emit()
                    }
                    emit(force = true)
                }

                // Activity Reports (optional)
                if (options.includeActivityReports) {
                    currentStep = BackupStep.ACTIVITY_REPORT
                    currentEntryName = "Activity_Reports/device_info.txt"
                    emit(force = true)
                    val bundle = ActivityReportCollector.collect(context)
                    activityBundle = bundle
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Activity_Reports/device_info.txt",
                            content = ActivityReportCollector.formatDeviceInfoText(bundle),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Activity_Reports/screen_time_summary.txt",
                            content = ActivityReportCollector.formatScreenTimeSummary(bundle),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Activity_Reports/screen_time_7d.csv",
                            content = ActivityReportCollector.formatScreenTimeCsv(bundle.screenTime7Days),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Activity_Reports/screen_time_30d.csv",
                            content = ActivityReportCollector.formatScreenTimeCsv(bundle.screenTime30Days),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Activity_Reports/data_usage.txt",
                            content = ActivityReportCollector.formatDataUsageText(bundle.dataUsage),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                    bytesWritten.addAndGet(
                        writeTextEntry(
                            zos = zos,
                            path = "Activity_Reports/installed_apps.csv",
                            content = ActivityReportCollector.formatInstalledAppsCsv(bundle.installedApps),
                            modifiedMillis = startWallMillis,
                            isEncrypted = isEncrypted
                        )
                    )
                }

                // Offline Laptop Dashboard (OPEN_DASHBOARD.html + dashboard_data.js)
                currentStep = BackupStep.FINALIZING
                currentEntryName = "OPEN_DASHBOARD.html"
                emit(force = true)
                val dashboardJs = OfflineDashboardGenerator.buildDashboardDataJs(
                    createdAtMillis = startWallMillis,
                    backupModeLabel = "ZIP (Zip64)",
                    deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}",
                    androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    contacts = dashboardContacts,
                    media = dashboardMedia,
                    chats = dashboardChats,
                    activityReport = activityBundle,
                    skippedFiles = skippedFiles
                )
                bytesWritten.addAndGet(
                    writeTextEntry(
                        zos = zos,
                        path = "dashboard_data.js",
                        content = dashboardJs,
                        modifiedMillis = startWallMillis,
                        isEncrypted = isEncrypted
                    )
                )
                bytesWritten.addAndGet(
                    writeTextEntry(
                        zos = zos,
                        path = "OPEN_DASHBOARD.html",
                        content = OfflineDashboardGenerator.buildDashboardHtml(),
                        modifiedMillis = startWallMillis,
                        isEncrypted = isEncrypted
                    )
                )

                // backup_info.txt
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
                    skippedFiles = skippedFiles,
                    whatsappChatsCount = whatsappSaved,
                    backupModeLabel = "ZIP (Zip64)"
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
            val footerVerified = BackupPathHelper.hasValidZipFooter(zipFile)
            if (!footerVerified) {
                zipFile.delete()
                throw IllegalStateException("ZIP integrity check failed: missing End of Central Directory footer.")
            }

            val durationMillis = (SystemClock.elapsedRealtime() - startElapsed).coerceAtLeast(0L)
            return BackupResult(
                mode = BackupMode.ZIP,
                filePath = zipFile.absolutePath,
                fileName = zipFileName,
                contactsSaved = contactsSaved,
                whatsappChatsSaved = whatsappSaved,
                photosSaved = photosSaved,
                videosSaved = videosSaved,
                audioSaved = audioSaved,
                documentsSaved = documentsSaved,
                skippedCount = skippedFiles.size,
                zipSizeBytes = zipFile.length(),
                durationMillis = durationMillis,
                isEncrypted = isEncrypted,
                footerVerified = true,
                activityReportIncluded = activityBundle != null,
                dashboardIncluded = true
            )
        } catch (cancelled: BackupCancelledException) {
            zipFile.delete()
            throw cancelled
        } catch (t: Throwable) {
            zipFile.delete()
            throw t
        }
    }

    /**
     * Direct Folder Backup (No ZIP): writes organized folders directly to the user-selected
     * SAF tree URI (e.g. USB OTG pen drive, SD card, Downloads). Zero extra phone storage needed,
     * no extract required on PC, and previously copied files stay safe if unplugged early.
     */
    private fun runFolderBackup(
        options: BackupOptions,
        isCancelled: () -> Boolean,
        onProgress: (BackupProgress) -> Unit
    ): BackupResult {
        val treeUriString = options.targetFolderUri
            ?: throw IllegalStateException("No target folder selected for Direct Folder backup.")
        val treeUri = Uri.parse(treeUriString)

        val startWallMillis = System.currentTimeMillis()
        val startElapsed = SystemClock.elapsedRealtime()
        val rootFolderName = BackupPathHelper.formatBackupFileName(startWallMillis).removeSuffix(".zip")

        val writer = SafFolderWriter(context, treeUri, rootFolderName)
        val skippedFiles = mutableListOf<SkippedFile>()
        val dashboardContacts = mutableListOf<ContactRecord>()
        val dashboardMedia = mutableListOf<DashboardMediaRef>()
        val dashboardChats = mutableListOf<DashboardChatPayload>()
        var activityBundle: ActivityReportBundle? = null
        val bytesWritten = AtomicLong(0L)
        var lastEmitElapsed = 0L

        var currentStep = BackupStep.PREPARING
        var contactsDone = 0
        var contactsTotal = 0
        var whatsappDone = 0
        var whatsappTotal = 0
        var photosDone = 0
        var photosTotal = 0
        var videosDone = 0
        var videosTotal = 0
        var audioDone = 0
        var audioTotal = 0
        var documentsDone = 0
        var documentsTotal = 0
        var contactsSaved = 0
        var whatsappSaved = 0
        var photosSaved = 0
        var videosSaved = 0
        var audioSaved = 0
        var documentsSaved = 0
        var totalMediaBytes = 0L
        var estimatedTotalBytes = 0L
        var currentEntryName = ""

        fun emit(force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastEmitElapsed < PROGRESS_EMIT_INTERVAL_MS) return
            lastEmitElapsed = now
            onProgress(
                BackupProgress(
                    mode = BackupMode.FOLDER,
                    step = currentStep,
                    contactsDone = contactsDone,
                    contactsTotal = contactsTotal,
                    whatsappDone = whatsappDone,
                    whatsappTotal = whatsappTotal,
                    photosDone = photosDone,
                    photosTotal = photosTotal,
                    videosDone = videosDone,
                    videosTotal = videosTotal,
                    audioDone = audioDone,
                    audioTotal = audioTotal,
                    documentsDone = documentsDone,
                    documentsTotal = documentsTotal,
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

        val photos = if (options.includePhotos) {
            queryMediaItems(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/jpeg")
                .filter { item ->
                    val b = item.bucketName?.trim()?.ifEmpty { "Other" } ?: "Other"
                    b !in options.excludedPhotoBuckets
                }
        } else {
            emptyList()
        }
        checkCancelled()

        val videos = if (options.includeVideos) {
            queryMediaItems(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video/mp4")
                .filter { item ->
                    val b = item.bucketName?.trim()?.ifEmpty { "Other" } ?: "Other"
                    b !in options.excludedVideoBuckets
                }
        } else {
            emptyList()
        }
        checkCancelled()

        val audioItems = if (options.includeAudio) queryAudioItems() else emptyList()
        checkCancelled()

        val documentUris = if (options.includeDocuments) {
            options.documentUris.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
        } else {
            emptyList()
        }

        val chatUris = if (options.includeWhatsAppChats) {
            options.whatsAppChatUris.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
        } else {
            emptyList()
        }

        contactsTotal = if (options.includeContacts) ContactsExporter.countContacts(context) else 0
        whatsappTotal = chatUris.size
        photosTotal = photos.size
        videosTotal = videos.size
        audioTotal = audioItems.size
        documentsTotal = documentUris.size
        estimatedTotalBytes = (contactsTotal * 4096L) +
            photos.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
            videos.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
            audioItems.sumOf { it.sizeBytes.coerceAtLeast(0L) } +
            16_384L
        emit(force = true)

        val buffer = ByteArray(IO_BUFFER_SIZE)

        // README_RESTORE.txt
        currentEntryName = "README_RESTORE.txt"
        writer.writeBytes(
            "README_RESTORE.txt",
            "text/plain",
            BackupPathHelper.buildRestoreReadmeText().toByteArray(StandardCharsets.UTF_8)
        )

        // Contacts
        if (options.includeContacts) {
            currentStep = BackupStep.CONTACTS
            currentEntryName = "Contacts/contacts.vcf"
            emit(force = true)
            val vcfUri = writer.createStreamingFile("Contacts/contacts.vcf", "text/x-vcard")
            val vcfOut = context.contentResolver.openOutputStream(vcfUri)
            if (vcfOut != null) {
                vcfOut.use { out ->
                    contactsSaved = ContactsExporter.exportVCardStream(
                        context = context,
                        outputStream = out,
                        isCancelled = isCancelled,
                        onContactProcessed = { done, total ->
                            contactsDone = done
                            contactsTotal = total
                            emit()
                        },
                        onBytesWritten = { added -> bytesWritten.addAndGet(added) },
                        onSkipped = { skipped -> skippedFiles.add(skipped) }
                    )
                    out.flush()
                }
            }
            checkCancelled()
            val records = ContactsExporter.loadContactRecords(context)
            dashboardContacts.addAll(records)
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Contacts/contacts.csv",
                    "text/csv",
                    BackupPathHelper.buildContactsCsv(records).toByteArray(StandardCharsets.UTF_8)
                )
            )
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Contacts/contacts_readable.txt",
                    "text/plain",
                    BackupPathHelper.buildContactsReadableText(records).toByteArray(StandardCharsets.UTF_8)
                )
            )
            if (contactsDone < contactsTotal) contactsDone = contactsTotal
            emit(force = true)
        }

        // WhatsApp Chats (text only)
        if (options.includeWhatsAppChats && chatUris.isNotEmpty()) {
            currentStep = BackupStep.WHATSAPP
            emit(force = true)
            val summaries = mutableListOf<WhatsAppChatSummary>()
            val usedChatNames = HashSet<String>()

            for ((index, uri) in chatUris.withIndex()) {
                checkCancelled()
                val result = exportSingleWhatsAppChat(
                    uri = uri,
                    usedNames = usedChatNames,
                    onSkipped = { skippedFiles.add(it) }
                )
                if (result != null) {
                    val (summary, rawText, csvText) = result
                    currentEntryName = "WhatsApp_Chats/raw/${summary.chatName}.txt"
                    dashboardChats.add(
                        DashboardChatPayload(
                            chatName = summary.chatName,
                            messageCount = summary.messageCount,
                            messages = WhatsAppChatParser.parseMessages(rawText)
                        )
                    )
                    bytesWritten.addAndGet(
                        writer.writeBytes(
                            "WhatsApp_Chats/raw/${summary.chatName}.txt",
                            "text/plain",
                            rawText.toByteArray(StandardCharsets.UTF_8)
                        )
                    )
                    bytesWritten.addAndGet(
                        writer.writeBytes(
                            "WhatsApp_Chats/parsed/${summary.chatName}.csv",
                            "text/csv",
                            csvText.toByteArray(StandardCharsets.UTF_8)
                        )
                    )
                    summaries.add(summary)
                    whatsappSaved++
                }
                whatsappDone = index + 1
                emit()
            }
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "WhatsApp_Chats/chats_index.txt",
                    "text/plain",
                    WhatsAppChatParser.buildChatsIndexText(summaries).toByteArray(StandardCharsets.UTF_8)
                )
            )
            emit(force = true)
        }

        // Photos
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
                try {
                    context.contentResolver.openInputStream(item.uri)?.use { input ->
                        val written = writer.writeStream(
                            relativePath = entryPath,
                            mimeType = item.mimeType,
                            input = input,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            }
                        )
                        photosSaved++
                        totalMediaBytes += written
                        dashboardMedia.add(
                            DashboardMediaRef(
                                path = entryPath,
                                name = entryPath.substringAfterLast('/'),
                                folder = entryPath.substringBeforeLast('/'),
                                sizeBytes = written,
                                isVideo = false
                            )
                        )
                    } ?: skippedFiles.add(SkippedFile(entryPath, "Input stream unavailable"))
                } catch (cancelled: BackupCancelledException) {
                    throw cancelled
                } catch (e: Exception) {
                    skippedFiles.add(SkippedFile(entryPath, e.message ?: "Copy error"))
                }
                photosDone = index + 1
                emit()
            }
            emit(force = true)
        }

        // Videos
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
                try {
                    context.contentResolver.openInputStream(item.uri)?.use { input ->
                        val written = writer.writeStream(
                            relativePath = entryPath,
                            mimeType = item.mimeType,
                            input = input,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            }
                        )
                        videosSaved++
                        totalMediaBytes += written
                        dashboardMedia.add(
                            DashboardMediaRef(
                                path = entryPath,
                                name = entryPath.substringAfterLast('/'),
                                folder = entryPath.substringBeforeLast('/'),
                                sizeBytes = written,
                                isVideo = true
                            )
                        )
                    } ?: skippedFiles.add(SkippedFile(entryPath, "Input stream unavailable"))
                } catch (cancelled: BackupCancelledException) {
                    throw cancelled
                } catch (e: Exception) {
                    skippedFiles.add(SkippedFile(entryPath, e.message ?: "Copy error"))
                }
                videosDone = index + 1
                emit()
            }
            emit(force = true)
        }

        // Audio files (optional)
        if (options.includeAudio) {
            currentStep = BackupStep.AUDIO
            emit(force = true)
            val usedAudioPaths = HashSet<String>(audioItems.size * 2)
            for ((index, item) in audioItems.withIndex()) {
                checkCancelled()
                val entryPath = BackupPathHelper.buildMediaZipPath(
                    rootFolder = "Audio",
                    bucketName = item.bucketName,
                    dateTakenMillis = item.dateTakenMillis,
                    originalName = item.displayName,
                    usedPaths = usedAudioPaths,
                    fallbackExtension = "mp3"
                )
                currentEntryName = entryPath
                try {
                    context.contentResolver.openInputStream(item.uri)?.use { input ->
                        val written = writer.writeStream(
                            relativePath = entryPath,
                            mimeType = item.mimeType,
                            input = input,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            }
                        )
                        audioSaved++
                        totalMediaBytes += written
                    } ?: skippedFiles.add(SkippedFile(entryPath, "Input stream unavailable"))
                } catch (cancelled: BackupCancelledException) {
                    throw cancelled
                } catch (e: Exception) {
                    skippedFiles.add(SkippedFile(entryPath, e.message ?: "Copy error"))
                }
                audioDone = index + 1
                emit()
            }
            emit(force = true)
        }

        // Documents (optional)
        if (options.includeDocuments && documentUris.isNotEmpty()) {
            currentStep = BackupStep.DOCUMENTS
            emit(force = true)
            val usedDocPaths = HashSet<String>(documentUris.size * 2)
            for ((index, uri) in documentUris.withIndex()) {
                checkCancelled()
                val rawName = queryDisplayName(uri) ?: "document_${index + 1}"
                val entryPath = BackupPathHelper.buildMediaZipPath(
                    rootFolder = "Documents",
                    bucketName = null,
                    dateTakenMillis = startWallMillis,
                    originalName = rawName,
                    usedPaths = usedDocPaths
                )
                currentEntryName = entryPath
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val written = writer.writeStream(
                            relativePath = entryPath,
                            mimeType = "application/octet-stream",
                            input = input,
                            buffer = buffer,
                            isCancelled = isCancelled,
                            onBytesWritten = { added ->
                                bytesWritten.addAndGet(added)
                                emit()
                            }
                        )
                        documentsSaved++
                        totalMediaBytes += written
                    } ?: skippedFiles.add(SkippedFile(entryPath, "Input stream unavailable"))
                } catch (cancelled: BackupCancelledException) {
                    throw cancelled
                } catch (e: Exception) {
                    skippedFiles.add(SkippedFile(entryPath, e.message ?: "Copy error"))
                }
                documentsDone = index + 1
                emit()
            }
            emit(force = true)
        }

        // Activity Reports (optional)
        if (options.includeActivityReports) {
            currentStep = BackupStep.ACTIVITY_REPORT
            currentEntryName = "Activity_Reports/device_info.txt"
            emit(force = true)
            val bundle = ActivityReportCollector.collect(context)
            activityBundle = bundle
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Activity_Reports/device_info.txt",
                    "text/plain",
                    ActivityReportCollector.formatDeviceInfoText(bundle).toByteArray(StandardCharsets.UTF_8)
                )
            )
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Activity_Reports/screen_time_summary.txt",
                    "text/plain",
                    ActivityReportCollector.formatScreenTimeSummary(bundle).toByteArray(StandardCharsets.UTF_8)
                )
            )
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Activity_Reports/screen_time_7d.csv",
                    "text/csv",
                    ActivityReportCollector.formatScreenTimeCsv(bundle.screenTime7Days).toByteArray(StandardCharsets.UTF_8)
                )
            )
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Activity_Reports/screen_time_30d.csv",
                    "text/csv",
                    ActivityReportCollector.formatScreenTimeCsv(bundle.screenTime30Days).toByteArray(StandardCharsets.UTF_8)
                )
            )
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Activity_Reports/data_usage.txt",
                    "text/plain",
                    ActivityReportCollector.formatDataUsageText(bundle.dataUsage).toByteArray(StandardCharsets.UTF_8)
                )
            )
            bytesWritten.addAndGet(
                writer.writeBytes(
                    "Activity_Reports/installed_apps.csv",
                    "text/csv",
                    ActivityReportCollector.formatInstalledAppsCsv(bundle.installedApps).toByteArray(StandardCharsets.UTF_8)
                )
            )
        }

        // Offline Laptop Dashboard
        currentStep = BackupStep.FINALIZING
        currentEntryName = "OPEN_DASHBOARD.html"
        emit(force = true)
        val dashboardJs = OfflineDashboardGenerator.buildDashboardDataJs(
            createdAtMillis = startWallMillis,
            backupModeLabel = "DIRECT FOLDER (No ZIP)",
            deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            contacts = dashboardContacts,
            media = dashboardMedia,
            chats = dashboardChats,
            activityReport = activityBundle,
            skippedFiles = skippedFiles
        )
        bytesWritten.addAndGet(
            writer.writeBytes(
                "dashboard_data.js",
                "application/javascript",
                dashboardJs.toByteArray(StandardCharsets.UTF_8)
            )
        )
        bytesWritten.addAndGet(
            writer.writeBytes(
                "OPEN_DASHBOARD.html",
                "text/html",
                OfflineDashboardGenerator.buildDashboardHtml().toByteArray(StandardCharsets.UTF_8)
            )
        )

        // backup_info.txt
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
            isEncrypted = false,
            skippedFiles = skippedFiles,
            whatsappChatsCount = whatsappSaved,
            backupModeLabel = "DIRECT FOLDER (No ZIP)"
        )
        writer.writeBytes(
            "backup_info.txt",
            "text/plain",
            infoText.toByteArray(StandardCharsets.UTF_8)
        )

        val durationMillis = (SystemClock.elapsedRealtime() - startElapsed).coerceAtLeast(0L)
        return BackupResult(
            mode = BackupMode.FOLDER,
            filePath = treeUriString,
            fileName = rootFolderName,
            contactsSaved = contactsSaved,
            whatsappChatsSaved = whatsappSaved,
            photosSaved = photosSaved,
            videosSaved = videosSaved,
            audioSaved = audioSaved,
            documentsSaved = documentsSaved,
            skippedCount = skippedFiles.size,
            zipSizeBytes = bytesWritten.get(),
            durationMillis = durationMillis,
            isEncrypted = false,
            footerVerified = true,
            activityReportIncluded = activityBundle != null,
            dashboardIncluded = true
        )
    }

    private fun exportSingleWhatsAppChat(
        uri: Uri,
        usedNames: MutableSet<String>,
        onSkipped: (SkippedFile) -> Unit
    ): Triple<WhatsAppChatSummary, String, String>? {
        val displayName = queryDisplayName(uri) ?: "WhatsApp_Chat.txt"
        if (!WhatsAppChatParser.isAllowedChatFileName(displayName)) {
            onSkipped(SkippedFile("WhatsApp_Chats/$displayName", "Skipped non-text file (only .txt allowed)"))
            return null
        }

        return try {
            val rawText = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(StandardCharsets.UTF_8).readText()
            } ?: run {
                onSkipped(SkippedFile("WhatsApp_Chats/$displayName", "Cannot open text file"))
                return null
            }

            val baseName = WhatsAppChatParser.cleanChatName(displayName)
            var uniqueName = baseName
            var counter = 1
            while (!usedNames.add(uniqueName.lowercase(Locale.US))) {
                uniqueName = "${baseName}_$counter"
                counter++
            }

            val messages = WhatsAppChatParser.parseMessages(rawText)
            val csvText = WhatsAppChatParser.buildChatCsv(messages)
            val firstDate = messages.firstOrNull { it.date.isNotBlank() }?.date.orEmpty()
            val lastDate = messages.lastOrNull { it.date.isNotBlank() }?.date.orEmpty()
            val summary = WhatsAppChatSummary(
                chatName = uniqueName,
                rawFileName = displayName,
                messageCount = messages.size,
                firstDate = firstDate,
                lastDate = lastDate
            )
            Triple(summary, rawText, csvText)
        } catch (e: Exception) {
            onSkipped(SkippedFile("WhatsApp_Chats/$displayName", e.message ?: "Read error"))
            null
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0) cursor.getString(col) else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun queryAudioItems(): List<MediaItem> {
        return queryMediaItems(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio/mpeg")
    }

    private fun queryMediaItems(collectionUri: Uri, defaultMimeType: String): List<MediaItem> {
        val items = ArrayList<MediaItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE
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
                val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val contentUri = ContentUris.withAppendedId(collectionUri, id)
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "file_$id" else "file_$id"
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else -1L
                    val dateTaken = if (takenCol >= 0 && !cursor.isNull(takenCol)) cursor.getLong(takenCol) else 0L
                    val dateAddedSec = if (addedCol >= 0 && !cursor.isNull(addedCol)) cursor.getLong(addedCol) else 0L
                    val dateModifiedSec = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol) else null
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: defaultMimeType else defaultMimeType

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
                            bucketName = bucket,
                            mimeType = mime
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            // Permission revoked or missing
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
        val afd = try {
            context.contentResolver.openAssetFileDescriptor(item.uri, "r")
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
                        compressionMethod = CompressionMethod.STORE
                        entrySize = exactSize
                    } else {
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
            // Best effort
        }
        super.close()
    }
}
