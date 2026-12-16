package com.example.calls

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R
import com.example.notifications.ConnectroNotificationManager

class CallForegroundService : Service() {

    companion object {
        const val CALL_NOTIFICATION_ID = 4001
        const val EXTRA_MODE = "extra_call_fgs_mode"
        const val MODE_INCOMING = "INCOMING"
        const val MODE_ONGOING = "ONGOING"

        fun startIncoming(context: Context): Boolean =
            startWithMode(context, MODE_INCOMING)

        fun startOngoing(context: Context): Boolean =
            startWithMode(context, MODE_ONGOING)

        private fun startWithMode(context: Context, mode: String): Boolean {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, CallForegroundService::class.java).apply {
                putExtra(EXTRA_MODE, mode)
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
                true
            } catch (_: Exception) {
                if (mode == MODE_INCOMING) {
                    val state = ConnectroCallManager.activeCall.value
                    if (state != null) {
                        try {
                            ConnectroNotificationManager.ensureChannels(appCtx)
                            val fallbackNotif = buildCallNotification(appCtx, state, MODE_INCOMING)
                            NotificationManagerCompat.from(appCtx).notify(CALL_NOTIFICATION_ID, fallbackNotif)
                        } catch (_: SecurityException) {
                        } catch (_: Exception) {}
                    }
                }
                false
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            try {
                appCtx.stopService(Intent(appCtx, CallForegroundService::class.java))
            } catch (_: Exception) {}
            try {
                NotificationManagerCompat.from(appCtx).cancel(CALL_NOTIFICATION_ID)
            } catch (_: SecurityException) {
            } catch (_: Exception) {}
        }

        fun buildCallNotification(
            context: Context,
            state: ActiveCallUiState,
            mode: String
        ): Notification {
            ConnectroNotificationManager.ensureChannels(context.applicationContext)

            val callerAvatar = ConnectroNotificationManager.decodeCircularAvatarBitmap(state.peerAvatar, state.peerName)
            val callerPerson = Person.Builder()
                .setName(state.peerName)
                .setKey(state.peerUid)
                .setImportant(true)
                .apply {
                    if (callerAvatar != null) {
                        setIcon(IconCompat.createWithBitmap(callerAvatar))
                    }
                }
                .build()

            val fullScreenIntent = Intent(context, CallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val fullScreenPending = PendingIntent.getActivity(
                context,
                4010,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(context, ConnectroNotificationManager.CHANNEL_CALLS)
                .setSmallIcon(R.drawable.ic_notif_call)
                .setColor(0xFF1E6FFF.toInt())
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setContentIntent(fullScreenPending)
                .addPerson(callerPerson)

            if (mode == MODE_INCOMING && state.isIncoming) {
                val declineIntent = Intent(context, CallNotificationReceiver::class.java).apply {
                    action = CallNotificationReceiver.ACTION_DECLINE
                }
                val declinePending = PendingIntent.getBroadcast(
                    context,
                    4011,
                    declineIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val answerIntent = Intent(context, CallNotificationReceiver::class.java).apply {
                    action = CallNotificationReceiver.ACTION_ANSWER
                }
                val answerPending = PendingIntent.getBroadcast(
                    context,
                    4012,
                    answerIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                builder.setStyle(
                    NotificationCompat.CallStyle.forIncomingCall(callerPerson, declinePending, answerPending)
                )
                    .setFullScreenIntent(fullScreenPending, true)
                    .setOnlyAlertOnce(false)
                    .setContentTitle(state.peerName)
                    .setContentText(
                        if (state.isVideo) "Incoming Connectro video call" else "Incoming Connectro voice call"
                    )
            } else {
                val hangupIntent = Intent(context, CallNotificationReceiver::class.java).apply {
                    action = CallNotificationReceiver.ACTION_HANGUP
                }
                val hangupPending = PendingIntent.getBroadcast(
                    context,
                    4013,
                    hangupIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val muteIntent = Intent(context, CallNotificationReceiver::class.java).apply {
                    action = CallNotificationReceiver.ACTION_TOGGLE_MUTE
                }
                val mutePending = PendingIntent.getBroadcast(
                    context,
                    4014,
                    muteIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                builder.setStyle(
                    NotificationCompat.CallStyle.forOngoingCall(callerPerson, hangupPending)
                )
                builder.addAction(
                    R.drawable.ic_notif_call,
                    if (state.isMuted) "Unmute" else "Mute",
                    mutePending
                )
                builder.setContentTitle(state.peerName)
                builder.setContentText(
                    when {
                        state.connectedAtMs != null -> if (state.isVideo) "Video call active" else "Voice call active"
                        else -> if (state.isVideo) "Video calling..." else "Calling..."
                    }
                )
                builder.setSilent(true)
                builder.setOnlyAlertOnce(true)
            }

            val notification = builder.build()
            if (mode == MODE_INCOMING && state.isIncoming) {
                notification.flags = notification.flags or Notification.FLAG_INSISTENT
            }
            return notification
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val state = ConnectroCallManager.activeCall.value
        if (state == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_INCOMING
        val notification = buildCallNotification(this, state, mode)
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && hasMicPermission && mode == MODE_ONGOING) {
                if (state.isVideo && hasCameraPermission) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
            startForeground(CALL_NOTIFICATION_ID, notification, fgsType)
        } else {
            startForeground(CALL_NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf(startId)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {}
        try {
            NotificationManagerCompat.from(applicationContext).cancel(CALL_NOTIFICATION_ID)
        } catch (_: SecurityException) {}
    }
}
