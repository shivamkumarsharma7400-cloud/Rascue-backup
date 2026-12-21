package com.rescuebackup.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rescuebackup.app.R
import com.rescuebackup.app.backup.BackupMode
import com.rescuebackup.app.backup.BackupPathHelper
import com.rescuebackup.app.backup.MediaBucketInfo
import com.rescuebackup.app.ui.HomeValidationError
import com.rescuebackup.app.ui.MainUiState
import com.rescuebackup.app.ui.components.BlinkingCursor
import com.rescuebackup.app.ui.components.StatusPulseDot
import com.rescuebackup.app.ui.components.TerminalCard
import com.rescuebackup.app.ui.theme.CoderColors

@Composable
fun HomeScreen(
    state: MainUiState,
    currentLanguageTag: String,
    onLanguageSelected: (String) -> Unit,
    onModeSelected: (BackupMode) -> Unit,
    onPickTargetFolder: () -> Unit,
    onToggleContacts: (Boolean) -> Unit,
    onTogglePhotos: (Boolean) -> Unit,
    onToggleVideos: (Boolean) -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onToggleDocuments: (Boolean) -> Unit,
    onPickDocuments: () -> Unit,
    onOpenBucketPicker: () -> Unit,
    onDismissBucketPicker: () -> Unit,
    onToggleBucket: (MediaBucketInfo) -> Unit,
    onSelectAllBuckets: () -> Unit,
    onSkipAllBuckets: () -> Unit,
    onToggleWhatsApp: (Boolean) -> Unit,
    onPickWhatsAppFiles: () -> Unit,
    onToggleActivityReports: (Boolean) -> Unit,
    onOpenUsageAccess: () -> Unit,
    onTogglePassword: (Boolean) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onStartRescue: () -> Unit,
    onOpenRestore: () -> Unit
) {
    val scrollState = rememberScrollState()
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val options = state.toBackupOptions()
    val estimatedBytes = state.estimate.estimatedZipBytes(options)
    val lowStorage = state.backupMode == BackupMode.ZIP && state.estimate.isLowStorage(options)
    val hasAnyGranted = state.permissions.contactsGranted ||
        state.estimate.photoCount != null ||
        state.estimate.videoCount != null
    val languageSwitchDesc = stringResource(R.string.language_switch_desc)

    if (state.showBucketPicker) {
        AlertDialog(
            onDismissRequest = onDismissBucketPicker,
            containerColor = CoderColors.SurfaceElevated,
            title = { Text(stringResource(R.string.albums_picker_title)) },
            text = {
                if (state.availableBuckets.isEmpty()) {
                    Text(
                        text = stringResource(R.string.albums_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoderColors.TextSecondary
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = onSelectAllBuckets) {
                                Text(stringResource(R.string.albums_select_all))
                            }
                            TextButton(onClick = onSkipAllBuckets) {
                                Text(stringResource(R.string.albums_skip_all), color = CoderColors.Danger)
                            }
                        }
                        for (bucket in state.availableBuckets) {
                            val excluded = if (bucket.isVideo) {
                                bucket.name in state.excludedVideoBuckets
                            } else {
                                bucket.name in state.excludedPhotoBuckets
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = !excluded,
                                    onCheckedChange = { onToggleBucket(bucket) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = CoderColors.TerminalGreen,
                                        checkmarkColor = CoderColors.Background
                                    )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (bucket.isVideo) "${bucket.name} (VID)" else bucket.name,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = "${bucket.itemCount} files • ${BackupPathHelper.formatBytes(bucket.totalBytes)}",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = CoderColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissBucketPicker) {
                    Text(stringResource(R.string.albums_done), color = CoderColors.TerminalGreen)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top stealth status bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = CoderColors.TerminalGreenDim.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, CoderColors.TerminalGreen.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPulseDot(color = CoderColors.TerminalGreen)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = "SYS://NO_NET",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = CoderColors.TerminalGreen
                        )
                    }
                }

                Row(
                    modifier = Modifier.semantics { contentDescription = languageSwitchDesc },
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = currentLanguageTag != "hi",
                        onClick = { onLanguageSelected("en") },
                        label = {
                            Text(
                                text = stringResource(R.string.language_english),
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoderColors.TerminalGreenDim,
                            selectedLabelColor = CoderColors.TerminalGreen
                        )
                    )
                    FilterChip(
                        selected = currentLanguageTag == "hi",
                        onClick = { onLanguageSelected("hi") },
                        label = { Text(stringResource(R.string.language_hindi)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoderColors.TerminalGreenDim,
                            selectedLabelColor = CoderColors.TerminalGreen
                        )
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Stealth CLI header
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = stringResource(R.string.app_logo_desc),
                modifier = Modifier.size(66.dp)
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "root@vault:~# ",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = CoderColors.TerminalGreen
                )
                Text(
                    text = "core_dump",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = CoderColors.TextPrimary
                )
                Spacer(Modifier.width(4.dp))
                BlinkingCursor(color = CoderColors.TerminalGreen)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "v1.2 // 0x7F-LOCAL // NO-CLOUD-SYNC",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = CoderColors.TextMuted,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(16.dp))

            // Giant Start button (simple, locked behind 7-digit OTP gate)
            Button(
                onClick = onStartRescue,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 68.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoderColors.Amber,
                    contentColor = CoderColors.Background
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_start_rescue),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
            }

            if (state.homeError != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when (state.homeError) {
                        HomeValidationError.NONE_SELECTED ->
                            stringResource(R.string.home_select_something)
                        HomeValidationError.PASSWORD_EMPTY ->
                            stringResource(R.string.home_password_empty)
                        HomeValidationError.PASSWORD_MISMATCH ->
                            stringResource(R.string.home_password_mismatch)
                        HomeValidationError.FOLDER_NOT_SELECTED ->
                            stringResource(R.string.home_target_folder_missing)
                        HomeValidationError.WHATSAPP_NOT_SELECTED ->
                            stringResource(R.string.home_whatsapp_missing)
                        HomeValidationError.DOCUMENTS_NOT_SELECTED ->
                            stringResource(R.string.home_documents_missing)
                    },
                    color = CoderColors.Danger,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }

            val lowBattery = state.batteryPercent != null && state.batteryPercent in 1..14
            if (lowBattery) {
                Spacer(Modifier.height(10.dp))
                TerminalCard(
                    borderColor = CoderColors.Amber,
                    containerColor = CoderColors.AmberDim.copy(alpha = 0.75f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = CoderColors.Amber
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.home_low_battery_warning, state.batteryPercent ?: 0),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoderColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // MOD_0x01: Output Mode (ZIP vs Direct Folder)
            TerminalCard(
                headerTitle = stringResource(R.string.home_terminal_mode),
                trailingBadge = if (state.backupMode == BackupMode.ZIP) "ZIP64" else "DIR"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.backupMode == BackupMode.ZIP,
                        onClick = { onModeSelected(BackupMode.ZIP) },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                text = stringResource(R.string.home_mode_zip),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoderColors.TerminalGreenDim,
                            selectedLabelColor = CoderColors.TerminalGreen
                        )
                    )
                    FilterChip(
                        selected = state.backupMode == BackupMode.FOLDER,
                        onClick = { onModeSelected(BackupMode.FOLDER) },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                text = stringResource(R.string.home_mode_folder),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoderColors.TerminalGreenDim,
                            selectedLabelColor = CoderColors.TerminalGreen
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        if (state.backupMode == BackupMode.ZIP) {
                            R.string.home_mode_zip_hint
                        } else {
                            R.string.home_mode_folder_hint
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = CoderColors.TextSecondary
                )
                if (state.backupMode == BackupMode.FOLDER) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onPickTargetFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.targetFolderUri != null) {
                                stringResource(
                                    R.string.home_target_folder_set,
                                    state.targetFolderLabel.ifBlank { "Selected Folder" }
                                )
                            } else {
                                stringResource(R.string.home_pick_folder)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // MOD_0x02: Payload toggles (Contacts, Photos, Videos, WhatsApp Text)
            TerminalCard(
                headerTitle = stringResource(R.string.home_terminal_manifest),
                trailingBadge = "IO_READ"
            ) {
                ToggleRow(
                    checked = state.includeContacts,
                    onCheckedChange = onToggleContacts,
                    icon = Icons.Outlined.Contacts,
                    label = stringResource(R.string.home_include_contacts),
                    codeTag = "vcf+csv"
                )
                ToggleRow(
                    checked = state.includePhotos,
                    onCheckedChange = onTogglePhotos,
                    icon = Icons.Outlined.PhotoLibrary,
                    label = stringResource(R.string.home_include_photos),
                    codeTag = "STORE"
                )
                ToggleRow(
                    checked = state.includeVideos,
                    onCheckedChange = onToggleVideos,
                    icon = Icons.Outlined.Videocam,
                    label = stringResource(R.string.home_include_videos),
                    codeTag = "LARGE"
                )
                val skippedAlbumCount = state.excludedPhotoBuckets.size + state.excludedVideoBuckets.size
                if (state.includePhotos || state.includeVideos) {
                    OutlinedButton(
                        onClick = onOpenBucketPicker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (skippedAlbumCount > 0) {
                                "${stringResource(R.string.home_select_skip_albums)} (${
                                    stringResource(R.string.home_albums_skipped_badge, skippedAlbumCount)
                                })"
                            } else {
                                stringResource(R.string.home_select_skip_albums)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
                ToggleRow(
                    checked = state.includeAudio,
                    onCheckedChange = onToggleAudio,
                    icon = Icons.Outlined.AudioFile,
                    label = stringResource(R.string.home_include_audio),
                    codeTag = "AUD"
                )
                ToggleRow(
                    checked = state.includeDocuments,
                    onCheckedChange = onToggleDocuments,
                    icon = Icons.Outlined.Description,
                    label = stringResource(R.string.home_include_documents),
                    codeTag = "DOC"
                )
                if (state.includeDocuments) {
                    OutlinedButton(
                        onClick = onPickDocuments,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.documentUris.isNotEmpty()) {
                                stringResource(R.string.home_documents_selected, state.documentUris.size)
                            } else {
                                stringResource(R.string.home_pick_documents)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                ToggleRow(
                    checked = state.includeWhatsAppChats,
                    onCheckedChange = onToggleWhatsApp,
                    icon = Icons.Outlined.Chat,
                    label = stringResource(R.string.home_include_whatsapp),
                    codeTag = "TXT"
                )
                if (state.includeWhatsAppChats) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_whatsapp_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoderColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onPickWhatsAppFiles,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 46.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.whatsAppChatUris.isNotEmpty()) {
                                stringResource(
                                    R.string.home_whatsapp_selected,
                                    state.whatsAppChatUris.size
                                )
                            } else {
                                stringResource(R.string.home_whatsapp_pick_files)
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
                ToggleRow(
                    checked = state.includeActivityReports,
                    onCheckedChange = onToggleActivityReports,
                    icon = Icons.Outlined.Assessment,
                    label = stringResource(R.string.home_include_activity),
                    codeTag = "SYS"
                )
                if (state.includeActivityReports) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.home_activity_usage_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = CoderColors.TextSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    if (state.usageAccessGranted) {
                        Text(
                            text = "● ${stringResource(R.string.home_usage_access_ok)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CoderColors.TerminalGreen,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    } else {
                        OutlinedButton(
                            onClick = onOpenUsageAccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.home_open_usage_access),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // MOD_0x03: Estimate console
            TerminalCard(
                headerTitle = stringResource(R.string.home_terminal_estimate),
                trailingBadge = if (state.estimate.isLoading) "SCAN" else "OK"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.home_estimate_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = CoderColors.Cyan
                        )
                        if (state.estimate.isLoading) {
                            Spacer(Modifier.width(10.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = CoderColors.TerminalGreen
                            )
                        }
                    }

                    if (!hasAnyGranted) {
                        Text(
                            text = stringResource(R.string.home_estimate_grant_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoderColors.TextSecondary
                        )
                    } else {
                        if (state.includeContacts && state.estimate.contactCount != null) {
                            StatLine(
                                "$ ",
                                stringResource(R.string.home_estimate_contacts, state.estimate.contactCount)
                            )
                        }
                        if (state.includePhotos && state.estimate.photoCount != null) {
                            StatLine(
                                "$ ",
                                stringResource(
                                    R.string.home_estimate_photos,
                                    state.estimate.photoCount,
                                    BackupPathHelper.formatBytes(state.estimate.photoBytes)
                                )
                            )
                        }
                        if (state.includeVideos && state.estimate.videoCount != null) {
                            StatLine(
                                "$ ",
                                stringResource(
                                    R.string.home_estimate_videos,
                                    state.estimate.videoCount,
                                    BackupPathHelper.formatBytes(state.estimate.videoBytes)
                                )
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.home_estimate_total,
                                BackupPathHelper.formatBytes(estimatedBytes)
                            ),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CoderColors.TerminalGreen
                        )
                    }

                    if (state.estimate.freeStorageBytes > 0L) {
                        Text(
                            text = stringResource(
                                R.string.home_estimate_free,
                                BackupPathHelper.formatBytes(state.estimate.freeStorageBytes)
                            ),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = CoderColors.TextSecondary
                        )
                    }
                }
            }

            if (hasAnyGranted && lowStorage) {
                Spacer(Modifier.height(12.dp))
                TerminalCard(
                    borderColor = CoderColors.Danger,
                    containerColor = CoderColors.DangerDim.copy(alpha = 0.85f)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = CoderColors.Danger,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(
                                R.string.home_low_storage_warning,
                                BackupPathHelper.formatBytes((estimatedBytes * 1.15).toLong()),
                                BackupPathHelper.formatBytes(state.estimate.freeStorageBytes)
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Optional AES-256 card (ZIP mode only)
            if (state.backupMode == BackupMode.ZIP) {
                Spacer(Modifier.height(12.dp))
                TerminalCard(
                    headerTitle = stringResource(R.string.home_terminal_crypto),
                    trailingBadge = if (state.protectWithPassword) "ON" else "OFF"
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = CoderColors.TerminalGreen
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.home_password_toggle),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        Switch(
                            checked = state.protectWithPassword,
                            onCheckedChange = onTogglePassword
                        )
                    }

                    if (state.protectWithPassword) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.home_password_warning),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CoderColors.Danger,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(10.dp))
                        val visual = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        }
                        OutlinedTextField(
                            value = state.password,
                            onValueChange = onPasswordChange,
                            label = { Text(stringResource(R.string.home_password_label)) },
                            singleLine = true,
                            visualTransformation = visual,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) {
                                            Icons.Outlined.VisibilityOff
                                        } else {
                                            Icons.Outlined.Visibility
                                        },
                                        contentDescription = stringResource(
                                            if (showPassword) {
                                                R.string.home_hide_password
                                            } else {
                                                R.string.home_show_password
                                            }
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = state.confirmPassword,
                            onValueChange = onConfirmPasswordChange,
                            label = { Text(stringResource(R.string.home_password_confirm_label)) },
                            singleLine = true,
                            visualTransformation = visual,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = onOpenRestore,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.HelpOutline,
                    contentDescription = null,
                    tint = CoderColors.Cyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_how_to_restore),
                    style = MaterialTheme.typography.labelLarge,
                    color = CoderColors.Cyan
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StatLine(prefix: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = prefix,
            fontFamily = FontFamily.Monospace,
            color = CoderColors.TerminalGreen,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            color = CoderColors.TextPrimary
        )
    }
}

@Composable
private fun ToggleRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    codeTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = CoderColors.TerminalGreen,
                checkmarkColor = CoderColors.Background
            )
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) CoderColors.TerminalGreen else CoderColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = codeTag,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = if (checked) CoderColors.Cyan else CoderColors.TextMuted
        )
    }
}
