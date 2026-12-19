package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Automatically re-arms Connectro's silent background sync after device reboot,
 * fast boot, or app update—with zero persistent notification.
 */
class ConnectroBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != ACTION_QUICKBOOT_POWERON &&
            action != ACTION_HTC_QUICKBOOT_POWERON
        ) {
            return
        }

        val appCtx = context.applicationContext
        ConnectroNotificationManager.ensureChannels(appCtx)
        ConnectroNotificationManager.cancelLegacySyncNotification(appCtx)

        if (!ConnectroLiveSyncManager.isBackgroundSyncEnabled(appCtx)) {
            ConnectroSyncJobService.cancelAll(appCtx)
            return
        }

        val uid = try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        } ?: return

        ConnectroSyncJobService.scheduleAll(appCtx)
        ConnectroSyncJobService.scheduleImmediateCheck(appCtx, delayMs = 2_000L)

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ConnectroLiveSyncManager.refreshOnce(appCtx, uid, maxWaitMs = 7_000L)
            } catch (_: Exception) {
            } finally {
                try {
                    pendingResult.finish()
                } catch (_: Exception) {}
            }
        }
    }

    companion object {
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        private const val ACTION_HTC_QUICKBOOT_POWERON = "com.htc.intent.action.QUICKBOOT_POWERON"
    }
}
