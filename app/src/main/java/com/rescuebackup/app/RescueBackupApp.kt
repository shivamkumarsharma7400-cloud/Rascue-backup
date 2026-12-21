package com.rescuebackup.app

import android.app.Application
import com.rescuebackup.app.backup.BackupFileExporter
import com.rescuebackup.app.backup.BackupForegroundService

class RescueBackupApp : Application() {
    override fun onCreate() {
        super.onCreate()
        BackupForegroundService.createNotificationChannel(this)
        BackupFileExporter.cleanupOldTempBackups(this)
    }
}
