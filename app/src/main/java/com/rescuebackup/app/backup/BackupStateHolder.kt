package com.rescuebackup.app.backup

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object BackupStateHolder {
    private val _progress = MutableStateFlow(BackupProgress())
    val progress: StateFlow<BackupProgress> = _progress.asStateFlow()

    @Volatile
    var cancelRequested: Boolean = false

    fun update(newState: BackupProgress) {
        _progress.value = newState
    }

    fun reset() {
        cancelRequested = false
        _progress.value = BackupProgress()
    }
}
