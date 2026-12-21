package com.rescuebackup.app.backup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.rescuebackup.app.MainActivity
import com.rescuebackup.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BackupForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "rescue_backup_progress"
        private const val PROGRESS_NOTIFICATION_ID = 1001
        private const val RESULT_NOTIFICATION_ID = 1002

        const val ACTION_START = "com.rescuebackup.app.action.START_BACKUP"
        const val ACTION_CANCEL = "com.rescuebackup.app.action.CANCEL_BACKUP"

        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_INCLUDE_CONTACTS = "extra_include_contacts"
        const val EXTRA_INCLUDE_PHOTOS = "extra_include_photos"
        const val EXTRA_INCLUDE_VIDEOS = "extra_include_videos"
        const val EXTRA_INCLUDE_AUDIO = "extra_include_audio"
        const val EXTRA_INCLUDE_DOCUMENTS = "extra_include_documents"
        const val EXTRA_INCLUDE_WHATSAPP = "extra_include_whatsapp"
        const val EXTRA_INCLUDE_ACTIVITY = "extra_include_activity"
        const val EXTRA_WHATSAPP_URIS = "extra_whatsapp_uris"
        const val EXTRA_DOCUMENT_URIS = "extra_document_uris"
        const val EXTRA_EXCLUDED_PHOTO_BUCKETS = "extra_excluded_photo_buckets"
        const val EXTRA_EXCLUDED_VIDEO_BUCKETS = "extra_excluded_video_buckets"
        const val EXTRA_TARGET_FOLDER_URI = "extra_target_folder_uri"
        const val EXTRA_PASSWORD = "extra_password"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = context.getString(R.string.notif_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun start(context: Context, options: BackupOptions) {
            val intent = Intent(context, BackupForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, options.mode.name)
                putExtra(EXTRA_INCLUDE_CONTACTS, options.includeContacts)
                putExtra(EXTRA_INCLUDE_PHOTOS, options.includePhotos)
                putExtra(EXTRA_INCLUDE_VIDEOS, options.includeVideos)
                putExtra(EXTRA_INCLUDE_AUDIO, options.includeAudio)
                putExtra(EXTRA_INCLUDE_DOCUMENTS, options.includeDocuments)
                putExtra(EXTRA_INCLUDE_WHATSAPP, options.includeWhatsAppChats)
                putExtra(EXTRA_INCLUDE_ACTIVITY, options.includeActivityReports)
                putStringArrayListExtra(EXTRA_WHATSAPP_URIS, ArrayList(options.whatsAppChatUris))
                putStringArrayListExtra(EXTRA_DOCUMENT_URIS, ArrayList(options.documentUris))
                putStringArrayListExtra(EXTRA_EXCLUDED_PHOTO_BUCKETS, ArrayList(options.excludedPhotoBuckets))
                putStringArrayListExtra(EXTRA_EXCLUDED_VIDEO_BUCKETS, ArrayList(options.excludedVideoBuckets))
                if (!options.targetFolderUri.isNullOrEmpty()) {
                    putExtra(EXTRA_TARGET_FOLDER_URI, options.targetFolderUri)
                }
                if (!options.password.isNullOrEmpty()) {
                    putExtra(EXTRA_PASSWORD, options.password)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, BackupForegroundService::class.java).apply {
                action = ACTION_CANCEL
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var backupJob: Job? = null
    private var lastNotificationUpdateMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                BackupStateHolder.cancelRequested = true
                val current = BackupStateHolder.progress.value
                if (current.isRunning) {
                    BackupStateHolder.update(current.copy(step = BackupStep.CANCELLING))
                    updateNotification(BackupStateHolder.progress.value, force = true)
                } else {
                    stopForegroundAndSelf()
                }
            }

            ACTION_START -> {
                if (backupJob?.isActive == true) {
                    return START_NOT_STICKY
                }
                val modeName = intent.getStringExtra(EXTRA_MODE)
                val mode = runCatching { BackupMode.valueOf(modeName ?: "ZIP") }
                    .getOrDefault(BackupMode.ZIP)
                val options = BackupOptions(
                    mode = mode,
                    includeContacts = intent.getBooleanExtra(EXTRA_INCLUDE_CONTACTS, true),
                    includePhotos = intent.getBooleanExtra(EXTRA_INCLUDE_PHOTOS, true),
                    includeVideos = intent.getBooleanExtra(EXTRA_INCLUDE_VIDEOS, false),
                    includeAudio = intent.getBooleanExtra(EXTRA_INCLUDE_AUDIO, false),
                    includeDocuments = intent.getBooleanExtra(EXTRA_INCLUDE_DOCUMENTS, false),
                    includeWhatsAppChats = intent.getBooleanExtra(EXTRA_INCLUDE_WHATSAPP, false),
                    includeActivityReports = intent.getBooleanExtra(EXTRA_INCLUDE_ACTIVITY, false),
                    whatsAppChatUris = intent.getStringArrayListExtra(EXTRA_WHATSAPP_URIS)?.toList().orEmpty(),
                    documentUris = intent.getStringArrayListExtra(EXTRA_DOCUMENT_URIS)?.toList().orEmpty(),
                    excludedPhotoBuckets = intent.getStringArrayListExtra(EXTRA_EXCLUDED_PHOTO_BUCKETS)?.toSet().orEmpty(),
                    excludedVideoBuckets = intent.getStringArrayListExtra(EXTRA_EXCLUDED_VIDEO_BUCKETS)?.toSet().orEmpty(),
                    targetFolderUri = intent.getStringExtra(EXTRA_TARGET_FOLDER_URI),
                    password = intent.getStringExtra(EXTRA_PASSWORD)
                )
                startForegroundCompat(buildProgressNotification(BackupProgress(step = BackupStep.PREPARING)))
                launchBackup(options)
            }

            else -> {
                if (backupJob?.isActive != true) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun launchBackup(options: BackupOptions) {
        BackupStateHolder.cancelRequested = false
        BackupStateHolder.update(BackupProgress(step = BackupStep.PREPARING))

        backupJob = serviceScope.launch {
            try {
                val engine = BackupEngine(applicationContext)
                val result = engine.runBackup(
                    options = options,
                    isCancelled = { BackupStateHolder.cancelRequested },
                    onProgress = { progress ->
                        BackupStateHolder.update(progress)
                        updateNotification(progress, force = false)
                    }
                )
                val doneState = BackupStateHolder.progress.value.copy(
                    step = BackupStep.COMPLETED,
                    contactsDone = BackupStateHolder.progress.value.contactsTotal,
                    whatsappDone = BackupStateHolder.progress.value.whatsappTotal,
                    photosDone = BackupStateHolder.progress.value.photosTotal,
                    videosDone = BackupStateHolder.progress.value.videosTotal,
                    result = result,
                    errorMessage = null
                )
                BackupStateHolder.update(doneState)
                postCompletionNotification(result)
            } catch (_: BackupCancelledException) {
                BackupStateHolder.update(BackupProgress(step = BackupStep.CANCELLED))
            } catch (t: Throwable) {
                val message = t.message ?: getString(R.string.error_default)
                BackupStateHolder.update(
                    BackupStateHolder.progress.value.copy(
                        step = BackupStep.ERROR,
                        errorMessage = message
                    )
                )
                postErrorNotification(message)
            } finally {
                stopForegroundAndSelf()
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, PROGRESS_NOTIFICATION_ID, notification, serviceType)
    }

    private fun updateNotification(progress: BackupProgress, force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNotificationUpdateMs < 400L) return
        lastNotificationUpdateMs = now
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(PROGRESS_NOTIFICATION_ID, buildProgressNotification(progress))
    }

    private fun buildProgressNotification(progress: BackupProgress): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BackupForegroundService::class.java).apply { action = ACTION_CANCEL },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stepText = when (progress.step) {
            BackupStep.CONTACTS -> getString(
                R.string.progress_contacts_count,
                progress.contactsDone,
                progress.contactsTotal
            )
            BackupStep.WHATSAPP -> getString(
                R.string.progress_whatsapp_count,
                progress.whatsappDone,
                progress.whatsappTotal
            )
            BackupStep.PHOTOS -> getString(
                R.string.progress_photos_count,
                progress.photosDone,
                progress.photosTotal
            )
            BackupStep.VIDEOS -> getString(
                R.string.progress_videos_count,
                progress.videosDone,
                progress.videosTotal
            )
            BackupStep.AUDIO -> getString(
                R.string.progress_audio_count,
                progress.audioDone,
                progress.audioTotal
            )
            BackupStep.DOCUMENTS -> getString(
                R.string.progress_documents_count,
                progress.documentsDone,
                progress.documentsTotal
            )
            BackupStep.ACTIVITY_REPORT -> getString(R.string.progress_step_activity)
            BackupStep.FINALIZING -> getString(R.string.progress_step_finalizing)
            BackupStep.CANCELLING -> getString(R.string.progress_step_cancelling)
            else -> getString(R.string.progress_step_preparing)
        }

        val percent = (progress.progressFraction * 100f).toInt().coerceIn(0, 100)
        val indeterminate = progress.step == BackupStep.PREPARING ||
            progress.step == BackupStep.FINALIZING ||
            progress.step == BackupStep.CANCELLING

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_rescue)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(stepText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, indeterminate)
            .addAction(0, getString(R.string.notif_cancel_action), cancelIntent)
            .build()
    }

    private fun postCompletionNotification(result: BackupResult) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openAppIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_rescue)
            .setContentTitle(getString(R.string.notif_done_title))
            .setContentText(
                getString(
                    R.string.notif_done_text,
                    result.fileName,
                    BackupPathHelper.formatBytes(result.zipSizeBytes)
                )
            )
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(RESULT_NOTIFICATION_ID, notification)
    }

    private fun postErrorNotification(message: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val openAppIntent = PendingIntent.getActivity(
            this,
            3,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_rescue)
            .setContentTitle(getString(R.string.notif_error_title))
            .setContentText(message)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .build()
        manager.notify(RESULT_NOTIFICATION_ID, notification)
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
