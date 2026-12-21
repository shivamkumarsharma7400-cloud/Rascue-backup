package com.rescuebackup.app.backup

enum class BackupMode {
    ZIP,
    FOLDER
}

object AccessPinHelper {
    const val REQUIRED_PIN_LENGTH = 7
    private const val ACCESS_PIN = "2868170"

    fun verify(input: String): Boolean = input == ACCESS_PIN
}

data class MediaBucketInfo(
    val name: String,
    val itemCount: Int,
    val totalBytes: Long,
    val isVideo: Boolean
)

data class BackupOptions(
    val mode: BackupMode = BackupMode.ZIP,
    val includeContacts: Boolean = true,
    val includePhotos: Boolean = true,
    val includeVideos: Boolean = false,
    val includeAudio: Boolean = false,
    val includeDocuments: Boolean = false,
    val includeWhatsAppChats: Boolean = false,
    val includeActivityReports: Boolean = false,
    val whatsAppChatUris: List<String> = emptyList(),
    val documentUris: List<String> = emptyList(),
    val excludedPhotoBuckets: Set<String> = emptySet(),
    val excludedVideoBuckets: Set<String> = emptySet(),
    val targetFolderUri: String? = null,
    val password: String? = null
) {
    val isEncrypted: Boolean get() = mode == BackupMode.ZIP && !password.isNullOrEmpty()
}

data class BackupEstimate(
    val contactCount: Int? = null,
    val photoCount: Int? = null,
    val photoBytes: Long = 0L,
    val videoCount: Int? = null,
    val videoBytes: Long = 0L,
    val freeStorageBytes: Long = 0L,
    val isLoading: Boolean = false
) {
    fun estimatedZipBytes(options: BackupOptions): Long {
        var total = 0L
        if (options.includeContacts) {
            total += ((contactCount ?: 0) * 4096L).coerceAtLeast(1024L)
        }
        if (options.includePhotos) {
            total += photoBytes
        }
        if (options.includeVideos) {
            total += videoBytes
        }
        // Small overhead for ZIP headers, metadata text files, etc.
        return total + (total / 50L) + 16_384L
    }

    fun isLowStorage(options: BackupOptions): Boolean {
        if (freeStorageBytes <= 0L) return false
        val needed = (estimatedZipBytes(options) * 1.15).toLong() + 100L * 1024L * 1024L
        return freeStorageBytes < needed
    }
}

enum class BackupStep {
    IDLE,
    PREPARING,
    CONTACTS,
    WHATSAPP,
    PHOTOS,
    VIDEOS,
    AUDIO,
    DOCUMENTS,
    ACTIVITY_REPORT,
    FINALIZING,
    CANCELLING,
    COMPLETED,
    CANCELLED,
    ERROR
}

data class ContactRecord(
    val displayName: String,
    val phones: List<String>,
    val emails: List<String>,
    val organization: String
)

data class SkippedFile(
    val relativePath: String,
    val reason: String
)

data class BackupResult(
    val mode: BackupMode = BackupMode.ZIP,
    val filePath: String,
    val fileName: String,
    val contactsSaved: Int,
    val whatsappChatsSaved: Int = 0,
    val photosSaved: Int,
    val videosSaved: Int,
    val audioSaved: Int = 0,
    val documentsSaved: Int = 0,
    val skippedCount: Int,
    val zipSizeBytes: Long,
    val durationMillis: Long,
    val isEncrypted: Boolean,
    val footerVerified: Boolean = false,
    val activityReportIncluded: Boolean = false,
    val dashboardIncluded: Boolean = true
)

data class BackupProgress(
    val mode: BackupMode = BackupMode.ZIP,
    val step: BackupStep = BackupStep.IDLE,
    val contactsDone: Int = 0,
    val contactsTotal: Int = 0,
    val whatsappDone: Int = 0,
    val whatsappTotal: Int = 0,
    val photosDone: Int = 0,
    val photosTotal: Int = 0,
    val videosDone: Int = 0,
    val videosTotal: Int = 0,
    val audioDone: Int = 0,
    val audioTotal: Int = 0,
    val documentsDone: Int = 0,
    val documentsTotal: Int = 0,
    val bytesWritten: Long = 0L,
    val estimatedTotalBytes: Long = 0L,
    val currentEntryName: String = "",
    val result: BackupResult? = null,
    val errorMessage: String? = null
) {
    val isRunning: Boolean
        get() = step == BackupStep.PREPARING ||
            step == BackupStep.CONTACTS ||
            step == BackupStep.WHATSAPP ||
            step == BackupStep.PHOTOS ||
            step == BackupStep.VIDEOS ||
            step == BackupStep.AUDIO ||
            step == BackupStep.DOCUMENTS ||
            step == BackupStep.ACTIVITY_REPORT ||
            step == BackupStep.FINALIZING ||
            step == BackupStep.CANCELLING

    val progressFraction: Float
        get() {
            val totalItems = contactsTotal + whatsappTotal + photosTotal + videosTotal + audioTotal + documentsTotal
            if (step == BackupStep.COMPLETED) return 1f
            if (totalItems <= 0) {
                return if (step == BackupStep.FINALIZING) 0.95f else 0f
            }
            val doneItems = contactsDone + whatsappDone + photosDone + videosDone + audioDone + documentsDone
            return (doneItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 0.99f)
        }
}
