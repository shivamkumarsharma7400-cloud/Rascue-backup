package com.rescuebackup.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import com.rescuebackup.app.ui.components.OtpPinGateDialog
import com.rescuebackup.app.ui.components.TerminalGridBackground
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rescuebackup.app.backup.BackupFileExporter
import com.rescuebackup.app.ui.AppScreen
import com.rescuebackup.app.ui.MainViewModel
import com.rescuebackup.app.ui.PermissionHelper
import com.rescuebackup.app.ui.screens.DoneScreen
import com.rescuebackup.app.ui.screens.HomeScreen
import com.rescuebackup.app.ui.screens.PermissionScreen
import com.rescuebackup.app.ui.screens.ProgressScreen
import com.rescuebackup.app.ui.screens.RestoreScreen
import com.rescuebackup.app.ui.theme.RescueBackupTheme
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private var onResumeCallback: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val viewModel: MainViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val progress by viewModel.backupProgress.collectAsStateWithLifecycle()

            var currentLanguageTag by remember {
                mutableStateOf(resolveCurrentLanguageTag())
            }

            DisposableEffect(viewModel) {
                onResumeCallback = {
                    viewModel.refreshPermissionsAndEstimate()
                    currentLanguageTag = resolveCurrentLanguageTag()
                }
                onDispose {
                    onResumeCallback = null
                }
            }

            // Keep screen on while the progress screen is visible
            DisposableEffect(state.currentScreen) {
                if (state.currentScreen == AppScreen.PROGRESS) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { results ->
                val permanentlyDenied = results.entries.any { (permission, granted) ->
                    !granted && !ActivityCompat.shouldShowRequestPermissionRationale(this, permission)
                }
                viewModel.onPermissionsResult(permanentlyDenied = permanentlyDenied)
            }

            val createZipLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/zip")
            ) { destinationUri ->
                if (destinationUri != null) {
                    viewModel.saveZipToUri(destinationUri)
                }
            }

            val pickFolderLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri ->
                if (treeUri != null) {
                    try {
                        contentResolver.takePersistableUriPermission(
                            treeUri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        )
                    } catch (_: SecurityException) {
                        // Non-persistable provider; still valid for current session
                    }
                    val label = treeUri.lastPathSegment
                        ?.substringAfterLast(':')
                        ?.ifBlank { "Folder" }
                        ?: "Folder"
                    viewModel.setTargetFolder(treeUri, label)
                }
            }

            val pickWhatsAppChatsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    for (uri in uris) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: SecurityException) {
                            // Session-only grant is fine
                        }
                    }
                    viewModel.setWhatsAppChatUris(uris)
                }
            }

            val pickDocumentsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris ->
                if (uris.isNotEmpty()) {
                    for (uri in uris) {
                        try {
                            contentResolver.takePersistableUriPermission(
                                uri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        } catch (_: SecurityException) {
                            // Session-only grant is fine
                        }
                    }
                    viewModel.setDocumentUris(uris)
                }
            }

            if (state.showPinGate) {
                OtpPinGateDialog(
                    pinError = state.pinError,
                    onClearError = viewModel::clearPinError,
                    onSubmitPin = viewModel::submitPin,
                    onDismiss = viewModel::dismissPinGate
                )
            }

            RescueBackupTheme {
                TerminalGridBackground(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                ) {
                    AnimatedContent(
                        targetState = state.currentScreen,
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { it / 12 }) togetherWith
                                (fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { -it / 16 })
                        },
                        label = "screen_transition"
                    ) { screen ->
                    when (screen) {
                        AppScreen.HOME -> HomeScreen(
                            state = state,
                            currentLanguageTag = currentLanguageTag,
                            onLanguageSelected = { tag ->
                                currentLanguageTag = tag
                                AppCompatDelegate.setApplicationLocales(
                                    LocaleListCompat.forLanguageTags(tag)
                                )
                            },
                            onModeSelected = viewModel::setBackupMode,
                            onPickTargetFolder = { pickFolderLauncher.launch(null) },
                            onToggleContacts = viewModel::setIncludeContacts,
                            onTogglePhotos = viewModel::setIncludePhotos,
                            onToggleVideos = viewModel::setIncludeVideos,
                            onToggleAudio = viewModel::setIncludeAudio,
                            onToggleDocuments = viewModel::setIncludeDocuments,
                            onPickDocuments = {
                                pickDocumentsLauncher.launch(arrayOf("*/*"))
                            },
                            onOpenBucketPicker = viewModel::openBucketPicker,
                            onDismissBucketPicker = viewModel::dismissBucketPicker,
                            onToggleBucket = viewModel::toggleBucketIncluded,
                            onSelectAllBuckets = viewModel::selectAllBuckets,
                            onSkipAllBuckets = viewModel::skipAllBuckets,
                            onToggleWhatsApp = viewModel::setIncludeWhatsAppChats,
                            onPickWhatsAppFiles = {
                                pickWhatsAppChatsLauncher.launch(arrayOf("text/plain"))
                            },
                            onToggleActivityReports = viewModel::setIncludeActivityReports,
                            onOpenUsageAccess = { openUsageAccessSettings() },
                            onTogglePassword = viewModel::setProtectWithPassword,
                            onPasswordChange = viewModel::setPassword,
                            onConfirmPasswordChange = viewModel::setConfirmPassword,
                            onStartRescue = viewModel::onStartRescueClicked,
                            onOpenRestore = viewModel::openRestoreScreen
                        )

                        AppScreen.PERMISSIONS -> PermissionScreen(
                            state = state,
                            onRequestPermissions = {
                                val perms = PermissionHelper.requiredPermissionsFor(
                                    includeContacts = state.includeContacts,
                                    includePhotos = state.includePhotos,
                                    includeVideos = state.includeVideos,
                                    includeAudio = state.includeAudio
                                )
                                if (perms.isNotEmpty()) {
                                    permissionLauncher.launch(perms)
                                } else {
                                    viewModel.onPermissionsResult(permanentlyDenied = false)
                                }
                            },
                            onOpenSettings = { openAppSettings() },
                            onContinueBackup = viewModel::startBackup,
                            onBack = viewModel::backToHome
                        )

                        AppScreen.PROGRESS -> ProgressScreen(
                            progress = progress,
                            onCancel = viewModel::cancelBackup,
                            onBackHome = viewModel::backToHome,
                            onTryAgain = viewModel::startBackup
                        )

                        AppScreen.DONE -> {
                            val result = progress.result
                            if (result != null) {
                                DoneScreen(
                                    result = result,
                                    isExportingCopy = state.isExportingCopy,
                                    exportBanner = state.exportBanner,
                                    tempFileDeleted = state.tempFileDeleted,
                                    onDownloadZip = {
                                        createZipLauncher.launch(result.fileName)
                                    },
                                    onSaveToDownloads = viewModel::saveZipToDownloads,
                                    onShare = {
                                        shareZipFile(result.filePath, result.fileName)
                                    },
                                    onOpenRestore = viewModel::openRestoreScreen,
                                    onDeleteTemp = viewModel::deleteTempBackup,
                                    onStartNewBackup = viewModel::startNewBackup
                                )
                            } else {
                                HomeScreen(
                                    state = state,
                                    currentLanguageTag = currentLanguageTag,
                                    onLanguageSelected = { tag ->
                                        currentLanguageTag = tag
                                        AppCompatDelegate.setApplicationLocales(
                                            LocaleListCompat.forLanguageTags(tag)
                                        )
                                    },
                                    onModeSelected = viewModel::setBackupMode,
                                    onPickTargetFolder = { pickFolderLauncher.launch(null) },
                                    onToggleContacts = viewModel::setIncludeContacts,
                                    onTogglePhotos = viewModel::setIncludePhotos,
                                    onToggleVideos = viewModel::setIncludeVideos,
                                    onToggleAudio = viewModel::setIncludeAudio,
                                    onToggleDocuments = viewModel::setIncludeDocuments,
                                    onPickDocuments = {
                                        pickDocumentsLauncher.launch(arrayOf("*/*"))
                                    },
                                    onOpenBucketPicker = viewModel::openBucketPicker,
                                    onDismissBucketPicker = viewModel::dismissBucketPicker,
                                    onToggleBucket = viewModel::toggleBucketIncluded,
                                    onSelectAllBuckets = viewModel::selectAllBuckets,
                                    onSkipAllBuckets = viewModel::skipAllBuckets,
                                    onToggleWhatsApp = viewModel::setIncludeWhatsAppChats,
                                    onPickWhatsAppFiles = {
                                        pickWhatsAppChatsLauncher.launch(arrayOf("text/plain"))
                                    },
                                    onToggleActivityReports = viewModel::setIncludeActivityReports,
                                    onOpenUsageAccess = { openUsageAccessSettings() },
                                    onTogglePassword = viewModel::setProtectWithPassword,
                                    onPasswordChange = viewModel::setPassword,
                                    onConfirmPasswordChange = viewModel::setConfirmPassword,
                                    onStartRescue = viewModel::onStartRescueClicked,
                                    onOpenRestore = viewModel::openRestoreScreen
                                )
                            }
                        }

                        AppScreen.RESTORE -> RestoreScreen(
                            onBack = viewModel::closeRestoreScreen
                        )
                    }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        onResumeCallback?.invoke()
    }

    private fun resolveCurrentLanguageTag(): String {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        val lang = if (!appLocales.isEmpty) {
            appLocales[0]?.language
        } else {
            Locale.getDefault().language
        }
        return if (lang == "hi") "hi" else "en"
    }

    private fun openAppSettings() {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (_: Exception) {
            // Safe fallback if Settings screen cannot be resolved
        }
    }

    private fun openUsageAccessSettings() {
        try {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        } catch (_: Exception) {
            openAppSettings()
        }
    }

    private fun shareZipFile(filePath: String, fileName: String) {
        val file = File(filePath)
        if (!file.exists()) return
        try {
            val uri = BackupFileExporter.getShareUri(this, file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, getString(R.string.done_share_chooser)))
        } catch (_: Exception) {
            // Safe fallback
        }
    }
}
