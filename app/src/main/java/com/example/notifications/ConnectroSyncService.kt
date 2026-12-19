package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

/**
 * Keeps Connectro's real-time Firestore listeners alive in the background so messages,
 * voice/video calls, and social alerts arrive instantly even when the app is closed or the
 * screen is off. Uses an ultra-minimal, silent, lock-screen-hidden IMPORTANCE_MIN channel
 * with FOREGROUND_SERVICE_DEFERRED that users can safely mute/hide in Android notification
 * settings without affecting Messages or Calls.
 */
class ConnectroSyncService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val appCtx = applicationContext
        val uid = intent?.getStringExtra(EXTRA_UID) ?: try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        }
        if (uid.isNullOrBlank() || !ConnectroLiveSyncManager.isBackgroundSyncEnabled(appCtx)) {
            runningUid = null
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val notification = ConnectroNotificationManager.buildSyncServiceNotification(appCtx)
        val started = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    ConnectroNotificationManager.SYNC_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(ConnectroNotificationManager.SYNC_NOTIFICATION_ID, notification)
            }
            true
        } catch (_: Exception) {
            false
        }

        runningUid = uid
        ConnectroLiveSyncManager.start(appCtx, uid)
        ConnectroSyncJobService.scheduleAll(appCtx)

        if (!started) {
            ConnectroSyncJobService.scheduleImmediateCheck(appCtx, delayMs = 2_000L)
            runningUid = null
            stopSelf(startId)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        runningUid = null
        ConnectroSyncJobService.scheduleImmediateCheck(applicationContext, delayMs = 1_500L)
        stopSelf(startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val appCtx = applicationContext
        if (ConnectroLiveSyncManager.isBackgroundSyncEnabled(appCtx)) {
            ConnectroSyncJobService.scheduleAll(appCtx)
            ConnectroSyncJobService.scheduleImmediateCheck(appCtx, delayMs = 1_500L)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        runningUid = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_UID = "extra_uid"

        @Volatile
        private var runningUid: String? = null

        fun start(context: Context, uid: String) {
            if (uid.isBlank()) return
            val appCtx = context.applicationContext
            if (!ConnectroLiveSyncManager.isBackgroundSyncEnabled(appCtx)) return
            ConnectroSyncJobService.scheduleAll(appCtx)
            if (runningUid == uid) {
                ConnectroLiveSyncManager.start(appCtx, uid)
                return
            }
            val intent = Intent(appCtx, ConnectroSyncService::class.java).apply {
                putExtra(EXTRA_UID, uid)
            }
            try {
                ContextCompat.startForegroundService(appCtx, intent)
            } catch (_: Exception) {
                // OS temporarily blocked background FGS start; keep listeners running + schedule JobScheduler retry
                ConnectroLiveSyncManager.start(appCtx, uid)
                ConnectroSyncJobService.scheduleImmediateCheck(appCtx, delayMs = 2_000L)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            runningUid = null
            ConnectroSyncJobService.cancelAll(appCtx)
            ConnectroNotificationManager.cancelLegacySyncNotification(appCtx)
            try {
                appCtx.stopService(Intent(appCtx, ConnectroSyncService::class.java))
            } catch (_: Exception) {}
        }
    }
}
