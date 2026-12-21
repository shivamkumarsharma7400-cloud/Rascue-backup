package com.rescuebackup.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rescuebackup.app.R
import com.rescuebackup.app.backup.BackupPathHelper
import com.rescuebackup.app.backup.BackupProgress
import com.rescuebackup.app.backup.BackupStep
import com.rescuebackup.app.ui.components.BlinkingCursor
import com.rescuebackup.app.ui.components.SegmentedTerminalProgressBar
import com.rescuebackup.app.ui.components.StatusPulseDot
import com.rescuebackup.app.ui.components.TerminalCard
import com.rescuebackup.app.ui.theme.CoderColors

@Composable
fun ProgressScreen(
    progress: BackupProgress,
    onCancel: () -> Unit,
    onBackHome: () -> Unit,
    onTryAgain: () -> Unit
) {
    var showCancelConfirm by rememberSaveable { mutableStateOf(false) }

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            containerColor = CoderColors.SurfaceElevated,
            title = { Text(stringResource(R.string.progress_cancel_confirm_title)) },
            text = { Text(stringResource(R.string.progress_cancel_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCancelConfirm = false
                        onCancel()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.progress_cancel_yes),
                        color = CoderColors.Danger
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) {
                    Text(stringResource(R.string.progress_cancel_no))
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (progress.step == BackupStep.ERROR) {
                Text(
                    text = stringResource(R.string.error_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = CoderColors.Danger,
                    textAlign = TextAlign.Center
                )
                TerminalCard(
                    headerTitle = "// error.log",
                    borderColor = CoderColors.Danger,
                    containerColor = CoderColors.DangerDim.copy(alpha = 0.85f),
                    trailingBadge = "FAIL"
                ) {
                    Text(
                        text = progress.errorMessage ?: stringResource(R.string.error_default),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                Button(
                    onClick = onTryAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CoderColors.Amber,
                        contentColor = CoderColors.Background
                    )
                ) {
                    Text(stringResource(R.string.error_try_again))
                }
                OutlinedButton(
                    onClick = onBackHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(stringResource(R.string.error_back_home))
                }
                return@Column
            }

            val stepLabel = when (progress.step) {
                BackupStep.CONTACTS -> stringResource(R.string.progress_step_contacts)
                BackupStep.WHATSAPP -> stringResource(R.string.progress_step_whatsapp)
                BackupStep.PHOTOS -> stringResource(R.string.progress_step_photos)
                BackupStep.VIDEOS -> stringResource(R.string.progress_step_videos)
                BackupStep.AUDIO -> stringResource(R.string.progress_step_audio)
                BackupStep.DOCUMENTS -> stringResource(R.string.progress_step_documents)
                BackupStep.ACTIVITY_REPORT -> stringResource(R.string.progress_step_activity)
                BackupStep.FINALIZING -> stringResource(R.string.progress_step_finalizing)
                BackupStep.CANCELLING -> stringResource(R.string.progress_step_cancelling)
                else -> stringResource(R.string.progress_step_preparing)
            }

            val indeterminate = progress.step == BackupStep.PREPARING ||
                progress.step == BackupStep.FINALIZING ||
                progress.step == BackupStep.CANCELLING

            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPulseDot(
                    color = if (progress.step == BackupStep.CANCELLING) {
                        CoderColors.Amber
                    } else {
                        CoderColors.TerminalGreen
                    }
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.progress_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = CoderColors.TextPrimary
                )
                BlinkingCursor(color = CoderColors.TerminalGreen)
            }

            Text(
                text = "> $stepLabel",
                fontFamily = FontFamily.Monospace,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = CoderColors.Cyan,
                textAlign = TextAlign.Center
            )

            SegmentedTerminalProgressBar(
                progress = progress.progressFraction,
                indeterminate = indeterminate
            )

            // Live terminal log console
            TerminalCard(
                headerTitle = stringResource(R.string.progress_terminal_log),
                borderColor = CoderColors.TerminalGreen.copy(alpha = 0.45f),
                trailingBadge = "RUN"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LogRow(
                        tag = "[OK]",
                        tagColor = CoderColors.TerminalGreen,
                        message = "offline_mode=true // fsync_enabled=true"
                    )
                    if (progress.contactsTotal > 0 || progress.step == BackupStep.CONTACTS) {
                        LogRow(
                            tag = "[VCF]",
                            tagColor = CoderColors.Cyan,
                            message = stringResource(
                                R.string.progress_contacts_count,
                                progress.contactsDone,
                                progress.contactsTotal
                            )
                        )
                    }
                    if (progress.whatsappTotal > 0 || progress.step == BackupStep.WHATSAPP) {
                        LogRow(
                            tag = "[WA]",
                            tagColor = CoderColors.TerminalGreen,
                            message = stringResource(
                                R.string.progress_whatsapp_count,
                                progress.whatsappDone,
                                progress.whatsappTotal
                            )
                        )
                    }
                    if (progress.photosTotal > 0 || progress.step == BackupStep.PHOTOS) {
                        LogRow(
                            tag = "[IMG]",
                            tagColor = CoderColors.Cyan,
                            message = stringResource(
                                R.string.progress_photos_count,
                                progress.photosDone,
                                progress.photosTotal
                            )
                        )
                    }
                    if (progress.videosTotal > 0 || progress.step == BackupStep.VIDEOS) {
                        LogRow(
                            tag = "[VID]",
                            tagColor = CoderColors.Amber,
                            message = stringResource(
                                R.string.progress_videos_count,
                                progress.videosDone,
                                progress.videosTotal
                            )
                        )
                    }
                    if (progress.audioTotal > 0 || progress.step == BackupStep.AUDIO) {
                        LogRow(
                            tag = "[AUD]",
                            tagColor = CoderColors.Cyan,
                            message = stringResource(
                                R.string.progress_audio_count,
                                progress.audioDone,
                                progress.audioTotal
                            )
                        )
                    }
                    if (progress.documentsTotal > 0 || progress.step == BackupStep.DOCUMENTS) {
                        LogRow(
                            tag = "[DOC]",
                            tagColor = CoderColors.TerminalGreen,
                            message = stringResource(
                                R.string.progress_documents_count,
                                progress.documentsDone,
                                progress.documentsTotal
                            )
                        )
                    }
                    if (progress.currentEntryName.isNotBlank()) {
                        Text(
                            text = ">> ${progress.currentEntryName}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = CoderColors.Amber,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LogRow(
                        tag = "[IO]",
                        tagColor = CoderColors.TerminalGreen,
                        message = stringResource(
                            R.string.progress_written_size,
                            BackupPathHelper.formatBytes(progress.bytesWritten)
                        )
                    )
                    if (progress.estimatedTotalBytes > 0L) {
                        Text(
                            text = stringResource(
                                R.string.progress_estimated_size,
                                BackupPathHelper.formatBytes(progress.estimatedTotalBytes)
                            ),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = CoderColors.TextMuted
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.progress_keep_on),
                style = MaterialTheme.typography.bodyMedium,
                color = CoderColors.TextSecondary,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(4.dp))

            OutlinedButton(
                onClick = { showCancelConfirm = true },
                enabled = progress.step != BackupStep.CANCELLING,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = CoderColors.Danger
                )
            ) {
                Text(
                    text = stringResource(R.string.progress_cancel),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun LogRow(
    tag: String,
    tagColor: androidx.compose.ui.graphics.Color,
    message: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = tag,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = tagColor,
            modifier = Modifier.width(48.dp)
        )
        Text(
            text = message,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = CoderColors.TextPrimary
        )
    }
}
