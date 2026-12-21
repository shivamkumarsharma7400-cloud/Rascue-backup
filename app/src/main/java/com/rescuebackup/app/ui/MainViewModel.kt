package com.rescuebackup.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rescuebackup.app.backup.AccessPinHelper
import com.rescuebackup.app.backup.ActivityReportCollector
import com.rescuebackup.app.backup.BackupEstimate
import com.rescuebackup.app.backup.BackupEstimator
import com.rescuebackup.app.backup.BackupFileExporter
import com.rescuebackup.app.backup.BackupForegroundService
import com.rescuebackup.app.backup.BackupMode
import com.rescuebackup.app.backup.BackupOptions
import com.rescuebackup.app.backup.BackupProgress
import com.rescuebackup.app.backup.BackupStateHolder
import com.rescuebackup.app.backup.BackupStep
import com.rescuebackup.app.backup.MediaBucketInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class AppScreen {
    HOME,
    PERMISSIONS,
    PROGRESS,
    DONE,
    RESTORE
}

enum class ExportMessageKind {
    SAVED_SAF,
    SAVED_DOWNLOADS,
    SAVE_ERROR,
    TEMP_DELETED
}

data class ExportBanner(
    val kind: ExportMessageKind,
    val detail: String = ""
)

enum class HomeValidationError {
    NONE_SELECTED,
    PASSWORD_EMPTY,
    PASSWORD_MISMATCH,
    FOLDER_NOT_SELECTED,
    WHATSAPP_NOT_SELECTED,
    DOCUMENTS_NOT_SELECTED
}

data class MainUiState(
    val currentScreen: AppScreen = AppScreen.HOME,
    val restoreReturnScreen: AppScreen = AppScreen.HOME,
    val backupMode: BackupMode = BackupMode.ZIP,
    val includeContacts: Boolean = true,
    val includePhotos: Boolean = true,
    val includeVideos: Boolean = false,
    val includeAudio: Boolean = false,
    val includeDocuments: Boolean = false,
    val includeWhatsAppChats: Boolean = false,
    val includeActivityReports: Boolean = false,
    val usageAccessGranted: Boolean = false,
    val whatsAppChatUris: List<String> = emptyList(),
    val documentUris: List<String> = emptyList(),
    val availableBuckets: List<MediaBucketInfo> = emptyList(),
    val excludedPhotoBuckets: Set<String> = emptySet(),
    val excludedVideoBuckets: Set<String> = emptySet(),
    val showBucketPicker: Boolean = false,
    val batteryPercent: Int? = null,
    val targetFolderUri: String? = null,
    val targetFolderLabel: String = "",
    val protectWithPassword: Boolean = false,
    val password: String = "",
    val confirmPassword: String = "",
    val showPinGate: Boolean = false,
    val pinError: Boolean = false,
    val estimate: BackupEstimate = BackupEstimate(isLoading = true),
    val permissions: PermissionSnapshot = PermissionSnapshot(
        contactsGranted = false,
        photosAccess = MediaAccessLevel.NONE,
        videosAccess = MediaAccessLevel.NONE,
        notificationsGranted = false
    ),
    val permissionRequestedOnce: Boolean = false,
    val permanentlyDenied: Boolean = false,
    val isExportingCopy: Boolean = false,
    val exportBanner: ExportBanner? = null,
    val tempFileDeleted: Boolean = false,
    val homeError: HomeValidationError? = null
) {
    fun toBackupOptions(): BackupOptions = BackupOptions(
        mode = backupMode,
        includeContacts = includeContacts,
        includePhotos = includePhotos,
        includeVideos = includeVideos,
        includeAudio = includeAudio,
        includeDocuments = includeDocuments,
        includeWhatsAppChats = includeWhatsAppChats,
        includeActivityReports = includeActivityReports,
        whatsAppChatUris = whatsAppChatUris,
        documentUris = documentUris,
        excludedPhotoBuckets = excludedPhotoBuckets,
        excludedVideoBuckets = excludedVideoBuckets,
        targetFolderUri = targetFolderUri,
        password = if (backupMode == BackupMode.ZIP && protectWithPassword && password.isNotEmpty()) {
            password
        } else {
            null
        }
    )
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val backupProgress: StateFlow<BackupProgress> = BackupStateHolder.progress

    init {
        refreshPermissionsAndEstimate()
        viewModelScope.launch {
            BackupStateHolder.progress.collect { progress ->
                when (progress.step) {
                    BackupStep.PREPARING,
                    BackupStep.CONTACTS,
                    BackupStep.WHATSAPP,
                    BackupStep.PHOTOS,
                    BackupStep.VIDEOS,
                    BackupStep.AUDIO,
                    BackupStep.DOCUMENTS,
                    BackupStep.ACTIVITY_REPORT,
                    BackupStep.FINALIZING,
                    BackupStep.CANCELLING -> {
                        if (_uiState.value.currentScreen != AppScreen.PROGRESS &&
                            _uiState.value.currentScreen != AppScreen.RESTORE
                        ) {
                            _uiState.update { it.copy(currentScreen = AppScreen.PROGRESS) }
                        }
                    }

                    BackupStep.COMPLETED -> {
                        if (_uiState.value.currentScreen == AppScreen.PROGRESS) {
                            _uiState.update {
                                it.copy(
                                    currentScreen = AppScreen.DONE,
                                    exportBanner = null,
                                    tempFileDeleted = false
                                )
                            }
                        }
                    }

                    BackupStep.CANCELLED -> {
                        if (_uiState.value.currentScreen == AppScreen.PROGRESS) {
                            BackupStateHolder.reset()
                            _uiState.update { it.copy(currentScreen = AppScreen.HOME) }
                            refreshPermissionsAndEstimate()
                        }
                    }

                    BackupStep.ERROR,
                    BackupStep.IDLE -> Unit
                }
            }
        }
    }

    fun refreshPermissionsAndEstimate() {
        val context = getApplication<Application>()
        val snapshot = PermissionHelper.getSnapshot(context)
        val usageGranted = ActivityReportCollector.hasUsageAccess(context)
        val battery = BackupEstimator.getBatteryLevelPercent(context)
        _uiState.update {
            it.copy(
                permissions = snapshot,
                usageAccessGranted = usageGranted,
                batteryPercent = battery,
                estimate = it.estimate.copy(isLoading = true)
            )
        }
        viewModelScope.launch {
            val estimate = BackupEstimator.estimate(
                context = context,
                canReadContacts = snapshot.contactsGranted,
                canReadImages = snapshot.photosAccess != MediaAccessLevel.NONE,
                canReadVideos = snapshot.videosAccess != MediaAccessLevel.NONE
            )
            val buckets = BackupEstimator.scanMediaBuckets(
                context = context,
                canReadImages = snapshot.photosAccess != MediaAccessLevel.NONE,
                canReadVideos = snapshot.videosAccess != MediaAccessLevel.NONE
            )
            _uiState.update { it.copy(estimate = estimate, availableBuckets = buckets) }
        }
    }

    fun setBackupMode(mode: BackupMode) {
        _uiState.update {
            it.copy(
                backupMode = mode,
                protectWithPassword = if (mode == BackupMode.FOLDER) false else it.protectWithPassword,
                homeError = null
            )
        }
    }

    fun setTargetFolder(uri: Uri, label: String) {
        _uiState.update {
            it.copy(
                targetFolderUri = uri.toString(),
                targetFolderLabel = label,
                homeError = null
            )
        }
    }

    fun setIncludeContacts(enabled: Boolean) {
        _uiState.update { it.copy(includeContacts = enabled, homeError = null) }
    }

    fun setIncludePhotos(enabled: Boolean) {
        _uiState.update { it.copy(includePhotos = enabled, homeError = null) }
    }

    fun setIncludeVideos(enabled: Boolean) {
        _uiState.update { it.copy(includeVideos = enabled, homeError = null) }
    }

    fun setIncludeAudio(enabled: Boolean) {
        _uiState.update { it.copy(includeAudio = enabled, homeError = null) }
    }

    fun setIncludeDocuments(enabled: Boolean) {
        _uiState.update { it.copy(includeDocuments = enabled, homeError = null) }
    }

    fun setDocumentUris(uris: List<Uri>) {
        _uiState.update {
            it.copy(
                includeDocuments = if (uris.isNotEmpty()) true else it.includeDocuments,
                documentUris = uris.map { u -> u.toString() },
                homeError = null
            )
        }
    }

    fun openBucketPicker() {
        _uiState.update { it.copy(showBucketPicker = true) }
    }

    fun dismissBucketPicker() {
        _uiState.update { it.copy(showBucketPicker = false) }
    }

    fun toggleBucketIncluded(bucket: MediaBucketInfo) {
        _uiState.update { state ->
            if (bucket.isVideo) {
                val next = state.excludedVideoBuckets.toMutableSet()
                if (!next.add(bucket.name)) next.remove(bucket.name)
                state.copy(excludedVideoBuckets = next)
            } else {
                val next = state.excludedPhotoBuckets.toMutableSet()
                if (!next.add(bucket.name)) next.remove(bucket.name)
                state.copy(excludedPhotoBuckets = next)
            }
        }
    }

    fun selectAllBuckets() {
        _uiState.update { it.copy(excludedPhotoBuckets = emptySet(), excludedVideoBuckets = emptySet()) }
    }

    fun skipAllBuckets() {
        _uiState.update { state ->
            state.copy(
                excludedPhotoBuckets = state.availableBuckets.filter { !it.isVideo }.map { it.name }.toSet(),
                excludedVideoBuckets = state.availableBuckets.filter { it.isVideo }.map { it.name }.toSet()
            )
        }
    }

    fun setIncludeWhatsAppChats(enabled: Boolean) {
        _uiState.update { it.copy(includeWhatsAppChats = enabled, homeError = null) }
    }

    fun setIncludeActivityReports(enabled: Boolean) {
        _uiState.update {
            it.copy(
                includeActivityReports = enabled,
                usageAccessGranted = ActivityReportCollector.hasUsageAccess(getApplication()),
                homeError = null
            )
        }
    }

    fun setWhatsAppChatUris(uris: List<Uri>) {
        _uiState.update {
            it.copy(
                includeWhatsAppChats = if (uris.isNotEmpty()) true else it.includeWhatsAppChats,
                whatsAppChatUris = uris.map { u -> u.toString() },
                homeError = null
            )
        }
    }

    fun setProtectWithPassword(enabled: Boolean) {
        _uiState.update {
            it.copy(
                protectWithPassword = enabled,
                password = if (enabled) it.password else "",
                confirmPassword = if (enabled) it.confirmPassword else "",
                homeError = null
            )
        }
    }

    fun setPassword(value: String) {
        _uiState.update { it.copy(password = value, homeError = null) }
    }

    fun setConfirmPassword(value: String) {
        _uiState.update { it.copy(confirmPassword = value, homeError = null) }
    }

    fun onStartRescueClicked() {
        val state = _uiState.value
        if (!state.includeContacts &&
            !state.includePhotos &&
            !state.includeVideos &&
            !state.includeAudio &&
            !state.includeDocuments &&
            !state.includeWhatsAppChats &&
            !state.includeActivityReports
        ) {
            _uiState.update { it.copy(homeError = HomeValidationError.NONE_SELECTED) }
            return
        }
        if (state.includeDocuments && state.documentUris.isEmpty()) {
            _uiState.update { it.copy(homeError = HomeValidationError.DOCUMENTS_NOT_SELECTED) }
            return
        }
        if (state.includeWhatsAppChats && state.whatsAppChatUris.isEmpty()) {
            _uiState.update { it.copy(homeError = HomeValidationError.WHATSAPP_NOT_SELECTED) }
            return
        }
        if (state.backupMode == BackupMode.FOLDER && state.targetFolderUri.isNullOrBlank()) {
            _uiState.update { it.copy(homeError = HomeValidationError.FOLDER_NOT_SELECTED) }
            return
        }
        if (state.backupMode == BackupMode.ZIP && state.protectWithPassword) {
            if (state.password.isBlank()) {
                _uiState.update { it.copy(homeError = HomeValidationError.PASSWORD_EMPTY) }
                return
            }
            if (state.password != state.confirmPassword) {
                _uiState.update { it.copy(homeError = HomeValidationError.PASSWORD_MISMATCH) }
                return
            }
        }

        // Open 7-digit OTP-style access gate before proceeding
        _uiState.update { it.copy(showPinGate = true, pinError = false, homeError = null) }
    }

    fun dismissPinGate() {
        _uiState.update { it.copy(showPinGate = false, pinError = false) }
    }

    fun submitPin(pin: String): Boolean {
        return if (AccessPinHelper.verify(pin)) {
            val snapshot = PermissionHelper.getSnapshot(getApplication())
            _uiState.update {
                it.copy(
                    showPinGate = false,
                    pinError = false,
                    permissions = snapshot,
                    permanentlyDenied = false,
                    currentScreen = AppScreen.PERMISSIONS
                )
            }
            true
        } else {
            _uiState.update { it.copy(pinError = true) }
            false
        }
    }

    fun clearPinError() {
        if (_uiState.value.pinError) {
            _uiState.update { it.copy(pinError = false) }
        }
    }

    fun onPermissionsResult(permanentlyDenied: Boolean) {
        val context = getApplication<Application>()
        val snapshot = PermissionHelper.getSnapshot(context)
        val state = _uiState.value
        val hasAllNeeded = snapshot.hasRequiredPermissions(
            includeContacts = state.includeContacts,
            includePhotos = state.includePhotos,
            includeVideos = state.includeVideos,
            includeAudio = state.includeAudio
        )
        _uiState.update {
            it.copy(
                permissions = snapshot,
                permissionRequestedOnce = true,
                permanentlyDenied = !hasAllNeeded && permanentlyDenied
            )
        }
        refreshPermissionsAndEstimate()
    }

    fun startBackup() {
        val state = _uiState.value
        val context = getApplication<Application>()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.PROGRESS,
                exportBanner = null,
                tempFileDeleted = false
            )
        }
        BackupForegroundService.start(context, state.toBackupOptions())
    }

    fun cancelBackup() {
        BackupForegroundService.cancel(getApplication())
    }

    fun backToHome() {
        val step = BackupStateHolder.progress.value.step
        if (step == BackupStep.ERROR || step == BackupStep.CANCELLED) {
            BackupStateHolder.reset()
        }
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.HOME,
                exportBanner = null
            )
        }
        refreshPermissionsAndEstimate()
    }

    fun openRestoreScreen() {
        _uiState.update {
            it.copy(
                restoreReturnScreen = it.currentScreen,
                currentScreen = AppScreen.RESTORE
            )
        }
    }

    fun closeRestoreScreen() {
        _uiState.update {
            it.copy(currentScreen = it.restoreReturnScreen)
        }
    }

    fun saveZipToUri(destinationUri: Uri) {
        val result = backupProgress.value.result ?: return
        val source = File(result.filePath)
        if (!source.exists()) {
            _uiState.update {
                it.copy(exportBanner = ExportBanner(ExportMessageKind.SAVE_ERROR, "File missing"))
            }
            return
        }
        _uiState.update { it.copy(isExportingCopy = true, exportBanner = null) }
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    BackupFileExporter.copyToUri(getApplication(), source, destinationUri)
                }
                _uiState.update {
                    it.copy(
                        isExportingCopy = false,
                        exportBanner = ExportBanner(ExportMessageKind.SAVED_SAF)
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExportingCopy = false,
                        exportBanner = ExportBanner(
                            ExportMessageKind.SAVE_ERROR,
                            e.message ?: "Error"
                        )
                    )
                }
            }
        }
    }

    fun saveZipToDownloads() {
        val result = backupProgress.value.result ?: return
        val source = File(result.filePath)
        if (!source.exists()) {
            _uiState.update {
                it.copy(exportBanner = ExportBanner(ExportMessageKind.SAVE_ERROR, "File missing"))
            }
            return
        }
        _uiState.update { it.copy(isExportingCopy = true, exportBanner = null) }
        viewModelScope.launch {
            try {
                val savedName = withContext(Dispatchers.IO) {
                    BackupFileExporter.saveToDownloads(getApplication(), source, result.fileName)
                }
                _uiState.update {
                    it.copy(
                        isExportingCopy = false,
                        exportBanner = ExportBanner(ExportMessageKind.SAVED_DOWNLOADS, savedName)
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isExportingCopy = false,
                        exportBanner = ExportBanner(
                            ExportMessageKind.SAVE_ERROR,
                            e.message ?: "Error"
                        )
                    )
                }
            }
        }
    }

    fun deleteTempBackup() {
        val result = backupProgress.value.result ?: return
        if (result.mode == BackupMode.FOLDER) return
        viewModelScope.launch(Dispatchers.IO) {
            BackupFileExporter.deleteFile(result.filePath)
            _uiState.update {
                it.copy(
                    tempFileDeleted = true,
                    exportBanner = ExportBanner(ExportMessageKind.TEMP_DELETED)
                )
            }
        }
    }

    fun startNewBackup() {
        BackupStateHolder.reset()
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.HOME,
                exportBanner = null,
                tempFileDeleted = false
            )
        }
        refreshPermissionsAndEstimate()
    }
}
