package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Legacy service kept purely to gracefully retire any previous foreground sync notification
 * from earlier builds and delegate silent background syncing to ConnectroSyncJobService +
 * ConnectroLiveSyncManager without showing a persistent notification.
 */
class ConnectroSyncService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {}
        } else {
            @Suppress("DEPRECATION")
            try {
                stopForeground(true)
            } catch (_: Exception) {}
        }
        ConnectroNotificationManager.cancelLegacySyncNotification(applicationContext)

        val uid = intent?.getStringExtra(EXTRA_UID) ?: Firebase.auth.currentUser?.uid
        if (!uid.isNullOrBlank() && ConnectroLiveSyncManager.isBackgroundSyncEnabled(applicationContext)) {
            ConnectroLiveSyncManager.start(applicationContext, uid)
            ConnectroSyncJobService.scheduleAll(applicationContext)
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        private const val EXTRA_UID = "extra_uid"

        fun start(context: Context, uid: String) {
            if (uid.isBlank()) return
            val appCtx = context.applicationContext
            ConnectroNotificationManager.cancelLegacySyncNotification(appCtx)
            ConnectroLiveSyncManager.setBackgroundSyncEnabled(appCtx, true)
            ConnectroLiveSyncManager.start(appCtx, uid)
            ConnectroSyncJobService.scheduleAll(appCtx)
            try {
                appCtx.stopService(Intent(appCtx, ConnectroSyncService::class.java))
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            ConnectroNotificationManager.cancelLegacySyncNotification(appCtx)
            ConnectroSyncJobService.cancelAll(appCtx)
            try {
                appCtx.stopService(Intent(appCtx, ConnectroSyncService::class.java))
            } catch (_: Exception) {}
        }
    }
}
