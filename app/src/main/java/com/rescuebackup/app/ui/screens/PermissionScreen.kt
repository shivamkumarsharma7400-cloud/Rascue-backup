package com.rescuebackup.app.ui.screens

import android.os.Build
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
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rescuebackup.app.R
import com.rescuebackup.app.ui.MainUiState
import com.rescuebackup.app.ui.MediaAccessLevel

@Composable
fun PermissionScreen(
    state: MainUiState,
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit,
    onContinueBackup: () -> Unit,
    onBack: () -> Unit
) {
    val permissions = state.permissions
    val hasRequired = permissions.hasRequiredPermissions(
        includeContacts = state.includeContacts,
        includePhotos = state.includePhotos,
        includeVideos = state.includeVideos,
        includeAudio = state.includeAudio
    )
    val hasPartial = permissions.hasPartialMediaAccess(
        includePhotos = state.includePhotos,
        includeVideos = state.includeVideos
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.perm_title),
                style = MaterialTheme.typography.headlineLarge
            )
            Text(
                text = stringResource(R.string.perm_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (state.includeContacts) {
                PermissionCard(
                    icon = Icons.Outlined.Contacts,
                    title = stringResource(R.string.perm_contacts_title),
                    description = stringResource(R.string.perm_contacts_desc),
                    statusText = if (permissions.contactsGranted) {
                        stringResource(R.string.perm_status_granted)
                    } else {
                        stringResource(R.string.perm_status_needed)
                    },
                    isGranted = permissions.contactsGranted
                )
            }

            if (state.includePhotos) {
                PermissionCard(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = stringResource(R.string.perm_photos_title),
                    description = stringResource(R.string.perm_photos_desc),
                    statusText = when (permissions.photosAccess) {
                        MediaAccessLevel.FULL -> stringResource(R.string.perm_status_granted)
                        MediaAccessLevel.PARTIAL -> stringResource(R.string.perm_status_partial)
                        MediaAccessLevel.NONE -> stringResource(R.string.perm_status_needed)
                    },
                    isGranted = permissions.photosAccess == MediaAccessLevel.FULL
                )
            }

            if (state.includeVideos) {
                PermissionCard(
                    icon = Icons.Outlined.Videocam,
                    title = stringResource(R.string.perm_videos_title),
                    description = stringResource(R.string.perm_videos_desc),
                    statusText = when (permissions.videosAccess) {
                        MediaAccessLevel.FULL -> stringResource(R.string.perm_status_granted)
                        MediaAccessLevel.PARTIAL -> stringResource(R.string.perm_status_partial)
                        MediaAccessLevel.NONE -> stringResource(R.string.perm_status_needed)
                    },
                    isGranted = permissions.videosAccess == MediaAccessLevel.FULL
                )
            }

            if (state.includeAudio) {
                PermissionCard(
                    icon = Icons.Outlined.AudioFile,
                    title = stringResource(R.string.perm_audio_title),
                    description = stringResource(R.string.perm_audio_desc),
                    statusText = if (permissions.audioGranted) {
                        stringResource(R.string.perm_status_granted)
                    } else {
                        stringResource(R.string.perm_status_needed)
                    },
                    isGranted = permissions.audioGranted
                )
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionCard(
                    icon = Icons.Outlined.Notifications,
                    title = stringResource(R.string.perm_notifications_title),
                    description = stringResource(R.string.perm_notifications_desc),
                    statusText = if (permissions.notificationsGranted) {
                        stringResource(R.string.perm_status_granted)
                    } else {
                        stringResource(R.string.perm_status_optional)
                    },
                    isGranted = permissions.notificationsGranted
                )
            }

            if (hasPartial) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.perm_partial_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.perm_partial_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.perm_open_settings))
                        }
                    }
                }
            }

            if (state.permanentlyDenied && !hasRequired) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.perm_denied_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = stringResource(R.string.perm_denied_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Button(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.perm_open_settings))
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (hasRequired) {
                Button(
                    onClick = onContinueBackup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Text(
                        text = if (hasPartial) {
                            stringResource(R.string.perm_continue_partial_button)
                        } else {
                            stringResource(R.string.perm_continue_button)
                        },
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            } else {
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text(
                        text = stringResource(R.string.perm_allow_button),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }

            TextButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.perm_back))
            }
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusText: String,
    isGranted: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Outlined.CheckCircle else icon,
                contentDescription = null,
                tint = if (isGranted) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isGranted) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        }
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
