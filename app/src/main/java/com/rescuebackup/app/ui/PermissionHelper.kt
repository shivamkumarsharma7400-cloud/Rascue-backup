package com.rescuebackup.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

enum class MediaAccessLevel {
    FULL,
    PARTIAL,
    NONE
}

data class PermissionSnapshot(
    val contactsGranted: Boolean,
    val photosAccess: MediaAccessLevel,
    val videosAccess: MediaAccessLevel,
    val audioGranted: Boolean = false,
    val notificationsGranted: Boolean
) {
    fun hasRequiredPermissions(
        includeContacts: Boolean,
        includePhotos: Boolean,
        includeVideos: Boolean,
        includeAudio: Boolean = false
    ): Boolean {
        if (includeContacts && !contactsGranted) return false
        if (includePhotos && photosAccess == MediaAccessLevel.NONE) return false
        if (includeVideos && videosAccess == MediaAccessLevel.NONE) return false
        if (includeAudio && !audioGranted) return false
        return true
    }

    fun hasPartialMediaAccess(includePhotos: Boolean, includeVideos: Boolean): Boolean {
        return (includePhotos && photosAccess == MediaAccessLevel.PARTIAL) ||
            (includeVideos && videosAccess == MediaAccessLevel.PARTIAL)
    }
}

object PermissionHelper {

    fun isGranted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun getSnapshot(context: Context): PermissionSnapshot {
        val contacts = isGranted(context, Manifest.permission.READ_CONTACTS)
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val partialSelected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            isGranted(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        } else {
            false
        }

        val photosAccess = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                when {
                    isGranted(context, Manifest.permission.READ_MEDIA_IMAGES) -> MediaAccessLevel.FULL
                    partialSelected -> MediaAccessLevel.PARTIAL
                    else -> MediaAccessLevel.NONE
                }
            }
            isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE) -> MediaAccessLevel.FULL
            else -> MediaAccessLevel.NONE
        }

        val videosAccess = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                when {
                    isGranted(context, Manifest.permission.READ_MEDIA_VIDEO) -> MediaAccessLevel.FULL
                    partialSelected -> MediaAccessLevel.PARTIAL
                    else -> MediaAccessLevel.NONE
                }
            }
            isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE) -> MediaAccessLevel.FULL
            else -> MediaAccessLevel.NONE
        }

        val audioGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        return PermissionSnapshot(
            contactsGranted = contacts,
            photosAccess = photosAccess,
            videosAccess = videosAccess,
            audioGranted = audioGranted,
            notificationsGranted = notifications
        )
    }

    fun requiredPermissionsFor(
        includeContacts: Boolean,
        includePhotos: Boolean,
        includeVideos: Boolean,
        includeAudio: Boolean = false
    ): Array<String> {
        val list = linkedSetOf<String>()
        if (includeContacts) {
            list.add(Manifest.permission.READ_CONTACTS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (includePhotos) {
                list.add(Manifest.permission.READ_MEDIA_IMAGES)
            }
            if (includeVideos) {
                list.add(Manifest.permission.READ_MEDIA_VIDEO)
            }
            if (includeAudio) {
                list.add(Manifest.permission.READ_MEDIA_AUDIO)
            }
            if ((includePhotos || includeVideos) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ) {
                list.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            }
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            if (includePhotos || includeVideos || includeAudio) {
                list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        return list.toTypedArray()
    }
}
