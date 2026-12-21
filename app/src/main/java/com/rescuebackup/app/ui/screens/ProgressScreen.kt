package com.rescuebackup.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rescuebackup.app.R
import com.rescuebackup.app.backup.BackupPathHelper
import com.rescuebackup.app.backup.BackupProgress
import com.rescuebackup.app.backup.BackupStep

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
                        color = MaterialTheme.colorScheme.error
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
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (progress.step == BackupStep.ERROR) {
                Text(
                    text = stringResource(R.string.error_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = progress.errorMessage ?: stringResource(R.string.error_default),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                Button(
                    onClick = onTryAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(stringResource(R.string.error_try_again))
                }
                OutlinedButton(
                    onClick = onBackHome,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(stringResource(R.string.error_back_home))
                }
                return@Column
            }

            val percent = (progress.progressFraction * 100f).toInt().coerceIn(0, 100)
            val stepLabel = when (progress.step) {
                BackupStep.CONTACTS -> stringResource(R.string.progress_step_contacts)
                BackupStep.PHOTOS -> stringResource(R.string.progress_step_photos)
                BackupStep.VIDEOS -> stringResource(R.string.progress_step_videos)
                BackupStep.FINALIZING -> stringResource(R.string.progress_step_finalizing)
                BackupStep.CANCELLING -> stringResource(R.string.progress_step_cancelling)
                else -> stringResource(R.string.progress_step_preparing)
            }

            Text(
                text = stringResource(R.string.progress_title),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )

            Text(
                text = stepLabel,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            if (progress.step == BackupStep.PREPARING ||
                progress.step == BackupStep.FINALIZING ||
                progress.step == BackupStep.CANCELLING
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Text(
                    text = stringResource(R.string.progress_percent, percent),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (progress.contactsTotal > 0 || progress.step == BackupStep.CONTACTS) {
                        Text(
                            text = stringResource(
                                R.string.progress_contacts_count,
                                progress.contactsDone,
                                progress.contactsTotal
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (progress.photosTotal > 0 || progress.step == BackupStep.PHOTOS) {
                        Text(
                            text = stringResource(
                                R.string.progress_photos_count,
                                progress.photosDone,
                                progress.photosTotal
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (progress.videosTotal > 0 || progress.step == BackupStep.VIDEOS) {
                        Text(
                            text = stringResource(
                                R.string.progress_videos_count,
                                progress.videosDone,
                                progress.videosTotal
                            ),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.progress_written_size,
                            BackupPathHelper.formatBytes(progress.bytesWritten)
                        ),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (progress.estimatedTotalBytes > 0L) {
                        Text(
                            text = stringResource(
                                R.string.progress_estimated_size,
                                BackupPathHelper.formatBytes(progress.estimatedTotalBytes)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.progress_keep_on),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            OutlinedButton(
                onClick = { showCancelConfirm = true },
                enabled = progress.step != BackupStep.CANCELLING,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text(
                    text = stringResource(R.string.progress_cancel),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}
