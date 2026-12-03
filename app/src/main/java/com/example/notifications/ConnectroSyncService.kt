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

class ConnectroSyncService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val uid = intent?.getStringExtra(EXTRA_UID) ?: Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            runningUid = null
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val notification = ConnectroNotificationManager.buildSyncServiceNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ConnectroNotificationManager.SYNC_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(ConnectroNotificationManager.SYNC_NOTIFICATION_ID, notification)
        }

        runningUid = uid
        ConnectroLiveSyncManager.start(applicationContext, uid)
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        runningUid = null
        stopSelf(startId)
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
                // Fallback to in-process live sync if OS restricts background FGS start
                ConnectroLiveSyncManager.start(appCtx, uid)
            }
        }

        fun stop(context: Context) {
            runningUid = null
            try {
                context.applicationContext.stopService(Intent(context.applicationContext, ConnectroSyncService::class.java))
            } catch (_: Exception) {}
        }
    }
}
