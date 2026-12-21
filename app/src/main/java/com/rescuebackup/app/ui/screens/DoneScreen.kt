package com.rescuebackup.app.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rescuebackup.app.R
import com.rescuebackup.app.backup.BackupMode
import com.rescuebackup.app.backup.BackupPathHelper
import com.rescuebackup.app.backup.BackupResult
import com.rescuebackup.app.ui.ExportBanner
import com.rescuebackup.app.ui.ExportMessageKind
import com.rescuebackup.app.ui.components.TerminalCard
import com.rescuebackup.app.ui.theme.CoderColors

@Composable
fun DoneScreen(
    result: BackupResult,
    isExportingCopy: Boolean,
    exportBanner: ExportBanner?,
    tempFileDeleted: Boolean,
    onDownloadZip: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onShare: () -> Unit,
    onOpenRestore: () -> Unit,
    onDeleteTemp: () -> Unit,
    onStartNewBackup: () -> Unit
) {
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CoderColors.SurfaceElevated,
            title = { Text(stringResource(R.string.done_delete_temp_confirm_title)) },
            text = { Text(stringResource(R.string.done_delete_temp_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTemp()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.done_delete_confirm_yes),
                        color = CoderColors.Danger
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.done_delete_confirm_no))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = CoderColors.TerminalGreen,
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = if (result.mode == BackupMode.FOLDER) {
                    stringResource(R.string.done_folder_saved_title)
                } else {
                    stringResource(R.string.done_title)
                },
                style = MaterialTheme.typography.headlineLarge,
                color = CoderColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            if (result.footerVerified) {
                Surface(
                    color = CoderColors.TerminalGreenDim.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, CoderColors.TerminalGreen.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = CoderColors.TerminalGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.done_verified_badge),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = CoderColors.TerminalGreen
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.done_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = CoderColors.TextSecondary,
                textAlign = TextAlign.Center
            )

            // Summary terminal card
            TerminalCard(
                headerTitle = stringResource(R.string.done_terminal_summary),
                borderColor = CoderColors.TerminalGreen.copy(alpha = 0.5f),
                trailingBadge = "EXIT 0"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.done_file_name, result.fileName),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = CoderColors.Cyan
                    )
                    Text(
                        text = stringResource(R.string.done_contacts_saved, result.contactsSaved),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    )
                    if (result.whatsappChatsSaved > 0) {
                        Text(
                            text = stringResource(R.string.done_whatsapp_saved, result.whatsappChatsSaved),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp,
                            color = CoderColors.TerminalGreen
                        )
                    }
                    if (result.activityReportIncluded) {
                        Text(
                            text = stringResource(R.string.done_activity_included),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = CoderColors.Cyan
                        )
                    }
                    Text(
                        text = stringResource(R.string.done_photos_saved, result.photosSaved),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp
                    )
                    if (result.videosSaved > 0) {
                        Text(
                            text = stringResource(R.string.done_videos_saved, result.videosSaved),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp
                        )
                    }
                    if (result.audioSaved > 0) {
                        Text(
                            text = stringResource(R.string.done_audio_saved, result.audioSaved),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp
                        )
                    }
                    if (result.documentsSaved > 0) {
                        Text(
                            text = stringResource(R.string.done_documents_saved, result.documentsSaved),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 14.sp
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.done_zip_size,
                            BackupPathHelper.formatBytes(result.zipSizeBytes)
                        ),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CoderColors.TerminalGreen
                    )
                    Text(
                        text = stringResource(
                            R.string.done_time_taken,
                            BackupPathHelper.formatDuration(result.durationMillis)
                        ),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = CoderColors.TextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.done_dashboard_tip),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoderColors.Cyan
                    )
                    if (result.isEncrypted) {
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = CoderColors.Amber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.done_encrypted_note),
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoderColors.Amber
                            )
                        }
                    }
                }
            }

            if (result.skippedCount > 0) {
                TerminalCard(
                    borderColor = CoderColors.Amber,
                    containerColor = CoderColors.AmberDim.copy(alpha = 0.7f)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = CoderColors.Amber
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.done_skipped_warning, result.skippedCount),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (exportBanner != null) {
                val isError = exportBanner.kind == ExportMessageKind.SAVE_ERROR
                TerminalCard(
                    borderColor = if (isError) CoderColors.Danger else CoderColors.TerminalGreen,
                    containerColor = if (isError) {
                        CoderColors.DangerDim
                    } else {
                        CoderColors.TerminalGreenDim
                    }
                ) {
                    Text(
                        text = when (exportBanner.kind) {
                            ExportMessageKind.SAVED_SAF ->
                                stringResource(R.string.done_saved_success)
                            ExportMessageKind.SAVED_DOWNLOADS ->
                                stringResource(R.string.done_saved_downloads_success, exportBanner.detail)
                            ExportMessageKind.SAVE_ERROR ->
                                stringResource(R.string.done_save_failed, exportBanner.detail)
                            ExportMessageKind.TEMP_DELETED ->
                                stringResource(R.string.done_temp_deleted)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            CoderColors.TerminalGreen
                        }
                    )
                }
            }

            if (isExportingCopy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = CoderColors.TerminalGreen
                    )
                    Text(
                        text = stringResource(R.string.done_saving),
                        fontFamily = FontFamily.Monospace,
                        color = CoderColors.Cyan
                    )
                }
            }

            if (result.mode == BackupMode.FOLDER) {
                TerminalCard(
                    borderColor = CoderColors.TerminalGreen.copy(alpha = 0.6f),
                    containerColor = CoderColors.TerminalGreenDim.copy(alpha = 0.55f)
                ) {
                    Text(
                        text = stringResource(R.string.done_folder_saved_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoderColors.TextPrimary
                    )
                }
            } else {
                // Primary action: SAF Download backup (ZIP)
                Button(
                    onClick = onDownloadZip,
                    enabled = !tempFileDeleted && !isExportingCopy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoderColors.Amber,
                        contentColor = CoderColors.Background
                    )
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.done_download_zip),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Text(
                    text = stringResource(R.string.done_usb_eject_tip),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoderColors.TextSecondary,
                    textAlign = TextAlign.Center
                )

                // One-tap Save to Downloads (Android 10+)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    OutlinedButton(
                        onClick = onSaveToDownloads,
                        enabled = !tempFileDeleted && !isExportingCopy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.done_save_downloads),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                // Share button
                Button(
                    onClick = onShare,
                    enabled = !tempFileDeleted && !isExportingCopy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoderColors.TerminalGreen,
                        contentColor = CoderColors.Background
                    )
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.done_share),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            // Open how to restore
            OutlinedButton(
                onClick = onOpenRestore,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.HelpOutline, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.done_how_to_restore),
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (result.mode == BackupMode.ZIP && !tempFileDeleted) {
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = CoderColors.Danger
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.done_delete_temp),
                        color = CoderColors.Danger
                    )
                }
            }

            TextButton(
                onClick = onStartNewBackup,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = stringResource(R.string.done_new_backup),
                    color = CoderColors.Cyan
                )
            }
        }
    }
}
