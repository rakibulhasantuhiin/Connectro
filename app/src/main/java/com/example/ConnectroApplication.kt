package com.example

import android.app.Application
import com.example.notifications.ConnectroLiveSyncManager
import com.example.notifications.ConnectroNotificationManager
import com.example.notifications.ConnectroSyncJobService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Ensures legacy persistent sync notifications are removed immediately whenever the process
 * wakes up (even via boot or JobScheduler) and keeps silent background sync active.
 */
class ConnectroApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ConnectroNotificationManager.ensureChannels(this)
        ConnectroNotificationManager.cancelLegacySyncNotification(this)

        if (ConnectroLiveSyncManager.isBackgroundSyncEnabled(this)) {
            val uid = try {
                Firebase.auth.currentUser?.uid
            } catch (_: Exception) {
                null
            }
            if (!uid.isNullOrBlank()) {
                ConnectroLiveSyncManager.start(this, uid)
                ConnectroSyncJobService.scheduleAll(this)
            }
        }
    }
}
