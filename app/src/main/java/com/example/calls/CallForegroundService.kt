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

        fun startIncoming(context: Context) {
            startWithMode(context, MODE_INCOMING)
        }

        fun startOngoing(context: Context) {
            startWithMode(context, MODE_ONGOING)
        }

        private fun startWithMode(context: Context, mode: String) {
            val intent = Intent(context.applicationContext, CallForegroundService::class.java).apply {
                putExtra(EXTRA_MODE, mode)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.applicationContext.startForegroundService(intent)
                } else {
                    context.applicationContext.startService(intent)
                }
            } catch (_: Exception) {}
        }

        fun stop(context: Context) {
            try {
                context.applicationContext.stopService(Intent(context.applicationContext, CallForegroundService::class.java))
            } catch (_: Exception) {}
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val state = ConnectroCallManager.activeCall.value
        if (state == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        ConnectroNotificationManager.ensureChannels(applicationContext)
        val mode = intent?.getStringExtra(EXTRA_MODE) ?: MODE_INCOMING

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

        val fullScreenIntent = Intent(this, CallActivity::class.java).apply {
            this.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPending = PendingIntent.getActivity(
            this,
            4010,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, ConnectroNotificationManager.CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreenPending)
            .addPerson(callerPerson)

        if (mode == MODE_INCOMING && state.isIncoming) {
            val declineIntent = Intent(this, CallNotificationReceiver::class.java).apply {
                action = CallNotificationReceiver.ACTION_DECLINE
            }
            val declinePending = PendingIntent.getBroadcast(
                this,
                4011,
                declineIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val answerIntent = Intent(this, CallNotificationReceiver::class.java).apply {
                action = CallNotificationReceiver.ACTION_ANSWER
            }
            val answerPending = PendingIntent.getBroadcast(
                this,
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
            val hangupIntent = Intent(this, CallNotificationReceiver::class.java).apply {
                action = CallNotificationReceiver.ACTION_HANGUP
            }
            val hangupPending = PendingIntent.getBroadcast(
                this,
                4013,
                hangupIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val muteIntent = Intent(this, CallNotificationReceiver::class.java).apply {
                action = CallNotificationReceiver.ACTION_TOGGLE_MUTE
            }
            val mutePending = PendingIntent.getBroadcast(
                this,
                4014,
                muteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder.setStyle(
                NotificationCompat.CallStyle.forOngoingCall(callerPerson, hangupPending)
            )
            builder.addAction(
                R.drawable.ic_launcher_foreground,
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
