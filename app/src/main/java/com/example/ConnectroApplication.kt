package com.example

import android.app.Application
import com.example.notifications.ConnectroLiveSyncManager
import com.example.notifications.ConnectroNotificationManager
import com.example.notifications.ConnectroSyncService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Ensures real-time background messaging and calling listeners start automatically
 * whenever the OS launches the Connectro process (including after reboot or updates).
 */
class ConnectroApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ConnectroNotificationManager.ensureChannels(this)

        if (ConnectroLiveSyncManager.isBackgroundSyncEnabled(this)) {
            val uid = try {
                Firebase.auth.currentUser?.uid
            } catch (_: Exception) {
                null
            }
            if (!uid.isNullOrBlank()) {
                ConnectroLiveSyncManager.start(this, uid)
                ConnectroSyncService.start(this, uid)
            }
        }
    }
}
