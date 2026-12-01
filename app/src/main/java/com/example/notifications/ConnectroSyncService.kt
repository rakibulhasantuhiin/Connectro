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
            stopSelf()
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

        ConnectroLiveSyncManager.start(applicationContext, uid)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_UID = "extra_uid"

        fun start(context: Context, uid: String) {
            val intent = Intent(context, ConnectroSyncService::class.java).apply {
                putExtra(EXTRA_UID, uid)
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Fallback to in-process live sync if OS restricts background FGS start
                ConnectroLiveSyncManager.start(context, uid)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ConnectroSyncService::class.java))
            } catch (_: Exception) {}
        }
    }
}
