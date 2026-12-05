package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Base64
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AppReleaseInfo
import com.example.model.UserProfile
import java.util.concurrent.ConcurrentHashMap

object ConnectroNotificationManager {
    const val CHANNEL_MESSAGES = "connectro_messages"
    const val CHANNEL_SOCIAL = "connectro_social"
    const val CHANNEL_UPDATES = "connectro_updates"
    const val CHANNEL_SYNC = "connectro_sync"
    const val CHANNEL_CALLS = "connectro_calls_v2"
    private const val LEGACY_CHANNEL_CALLS = "connectro_calls"

    const val SYNC_NOTIFICATION_ID = 1001
    const val UPDATE_NOTIFICATION_ID = 1002

    const val KEY_TEXT_REPLY = "key_connectro_text_reply"
    const val ACTION_REPLY = "com.example.notifications.ACTION_REPLY"
    const val ACTION_MARK_READ = "com.example.notifications.ACTION_MARK_READ"

    const val EXTRA_CHAT_ID = "extra_chat_id"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_OPEN_CHAT_ID = "extra_open_chat_id"
    const val EXTRA_OPEN_USER_UID = "extra_open_user_uid"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_OPEN_UPDATE_SHEET = "extra_open_update_sheet"

    private data class BufferedChatMessage(
        val senderUid: String,
        val senderName: String,
        val text: String,
        val timestampMs: Long,
        val avatarBitmap: Bitmap?
    )

    private val chatMessageBuffers = ConcurrentHashMap<String, MutableList<BufferedChatMessage>>()
    private val chatTitles = ConcurrentHashMap<String, String>()
    private val chatGroupFlags = ConcurrentHashMap<String, Boolean>()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Instant message notifications with quick reply"
            enableVibration(true)
            setShowBadge(true)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }

        val socialChannel = NotificationChannel(
            CHANNEL_SOCIAL,
            "Follows & Activity",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "New followers, follow requests, and profile alerts"
            enableVibration(true)
            setShowBadge(true)
        }

        val updatesChannel = NotificationChannel(
            CHANNEL_UPDATES,
            "App Updates",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "New Connectro release announcements"
            setShowBadge(true)
        }

        val syncChannel = NotificationChannel(
            CHANNEL_SYNC,
            "Live Connection",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps real-time messages and follow alerts active"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        try {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_CALLS)
        } catch (_: Exception) {}

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ringtoneAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val callsChannel = NotificationChannel(
            CHANNEL_CALLS,
            "Voice & Video Calls",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming and ongoing Connectro voice & video calls"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 650L, 650L)
            enableLights(true)
            setSound(ringtoneUri, ringtoneAttrs)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }

        manager.createNotificationChannels(
            listOf(messagesChannel, socialChannel, updatesChannel, syncChannel, callsChannel)
        )
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun buildSyncServiceNotification(context: Context): android.app.Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Connectro")
            .setContentText("Instant messages & alerts active")
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    fun showMessageNotification(
        context: Context,
        chatId: String,
        senderUid: String,
        senderName: String,
        senderAvatarBase64: String,
        chatTitle: String,
        messageText: String,
        isGroup: Boolean,
        timestampMs: Long
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notifId = chatNotificationId(chatId)
        val avatarBmp = decodeCircularAvatar(senderAvatarBase64, senderName)
        chatTitles[chatId] = chatTitle
        chatGroupFlags[chatId] = isGroup

        val buffer = chatMessageBuffers.getOrPut(chatId) { mutableListOf() }
        synchronized(buffer) {
            val last = buffer.lastOrNull()
            if (last != null &&
                last.senderUid == senderUid &&
                last.text == messageText &&
                kotlin.math.abs(timestampMs - last.timestampMs) <= 20_000L
            ) {
                return
            }
            buffer.add(
                BufferedChatMessage(
                    senderUid = senderUid,
                    senderName = senderName,
                    text = messageText,
                    timestampMs = timestampMs,
                    avatarBitmap = avatarBmp
                )
            )
            if (buffer.size > 6) {
                buffer.removeAt(0)
            }
        }

        postChatStyleNotification(context, chatId, notifId)
    }

    fun appendSelfReplyAndUpdate(
        context: Context,
        chatId: String,
        replyText: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val notifId = chatNotificationId(chatId)
        val buffer = chatMessageBuffers.getOrPut(chatId) { mutableListOf() }
        synchronized(buffer) {
            buffer.add(
                BufferedChatMessage(
                    senderUid = "__self__",
                    senderName = "You",
                    text = replyText,
                    timestampMs = System.currentTimeMillis(),
                    avatarBitmap = null
                )
            )
            if (buffer.size > 6) {
                buffer.removeAt(0)
            }
        }
        postChatStyleNotification(context, chatId, notifId, silentUpdate = true)
    }

    fun clearChatNotification(context: Context, chatId: String) {
        chatMessageBuffers.remove(chatId)
        try {
            NotificationManagerCompat.from(context).cancel(chatNotificationId(chatId))
        } catch (_: SecurityException) {}
    }

    private fun postChatStyleNotification(
        context: Context,
        chatId: String,
        notifId: Int,
        silentUpdate: Boolean = false
    ) {
        val isGroup = chatGroupFlags[chatId] ?: false
        val title = chatTitles[chatId] ?: "Connectro"
        val selfPerson = Person.Builder().setName("You").build()
        val style = NotificationCompat.MessagingStyle(selfPerson)
        style.setGroupConversation(isGroup)
        if (isGroup) {
            style.setConversationTitle(title)
        }

        val buffer = chatMessageBuffers[chatId] ?: return
        var latestAvatar: Bitmap? = null
        synchronized(buffer) {
            for (item in buffer) {
                if (item.avatarBitmap != null) latestAvatar = item.avatarBitmap
                val senderPerson = if (item.senderUid == "__self__") {
                    null
                } else {
                    Person.Builder()
                        .setName(item.senderName)
                        .setKey(item.senderUid)
                        .apply {
                            if (item.avatarBitmap != null) {
                                setIcon(IconCompat.createWithBitmap(item.avatarBitmap))
                            }
                        }
                        .build()
                }
                style.addMessage(item.text, item.timestampMs, senderPerson)
            }
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
        }
        val contentPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("Reply...")
            .build()

        val replyIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = ACTION_REPLY
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPending = PendingIntent.getBroadcast(
            context,
            notifId + 10_000,
            replyIntent,
            replyFlags
        )

        val replyAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            "Reply",
            replyPending
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val markReadIntent = Intent(context, NotificationReplyReceiver::class.java).apply {
            action = ACTION_MARK_READ
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val markReadPending = PendingIntent.getBroadcast(
            context,
            notifId + 20_000,
            markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val markReadAction = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher_foreground,
            "Mark read",
            markReadPending
        ).build()

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(if (silentUpdate) 0 else NotificationCompat.DEFAULT_ALL)
            .setOnlyAlertOnce(silentUpdate)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .addAction(replyAction)
            .addAction(markReadAction)

        if (latestAvatar != null) {
            builder.setLargeIcon(latestAvatar)
        } else {
            val fallbackAvatar = buffer.lastOrNull()?.avatarBitmap
            if (fallbackAvatar != null) {
                builder.setLargeIcon(fallbackAvatar)
            }
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {}
    }

    fun showFollowNotification(
        context: Context,
        notificationDocId: String,
        actorUid: String,
        actorName: String,
        actorAvatarBase64: String,
        title: String,
        body: String,
        isFollowRequest: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notifId = 50_000 + (notificationDocId.hashCode() and 0x7FFF)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_USER_UID, actorUid)
            if (isFollowRequest) {
                putExtra(EXTRA_OPEN_TAB, "notifications")
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val avatarBmp = decodeCircularAvatar(actorAvatarBase64, actorName)
        val builder = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (avatarBmp != null) {
            builder.setLargeIcon(avatarBmp)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {}
    }

    fun showContactJoinedNotification(context: Context, contact: UserProfile) {
        if (!hasNotificationPermission(context) || contact.uid.isBlank()) return
        ensureChannels(context)

        val notifId = 60_000 + (contact.uid.hashCode() and 0x7FFF)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, "contacts")
            putExtra(EXTRA_OPEN_USER_UID, contact.uid)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val name = contact.displayName.ifBlank { "@${contact.username}" }.ifBlank { "Your contact" }
        val title = "$name joined Connectro"
        val body = "From your phone contacts — tap to view and add in People."
        val avatarBmp = decodeCircularAvatar(contact.avatarData, name)

        val builder = NotificationCompat.Builder(context, CHANNEL_SOCIAL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (avatarBmp != null) {
            builder.setLargeIcon(avatarBmp)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {}
    }

    fun showAppUpdateNotification(context: Context, release: AppReleaseInfo) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_SHEET, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${release.title} (v${release.versionName})")
            .setContentText(release.changelog)
            .setStyle(NotificationCompat.BigTextStyle().bigText(release.changelog))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.ic_launcher_foreground,
                "Update Now",
                pendingIntent
            )

        try {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {}
    }

    fun chatNotificationId(chatId: String): Int = 20_000 + (chatId.hashCode() and 0x7FFF)

    fun decodeCircularAvatarBitmap(base64OrUrl: String, fallbackName: String): Bitmap? =
        decodeCircularAvatar(base64OrUrl, fallbackName)

    private fun decodeCircularAvatar(base64OrUrl: String, fallbackName: String): Bitmap? {
        val rawBitmap = if (base64OrUrl.isNotBlank() && !base64OrUrl.startsWith("http")) {
            try {
                val payload = base64OrUrl.substringAfter("base64,", base64OrUrl)
                val bytes = Base64.decode(payload, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        } ?: createInitialsBitmap(fallbackName)

        val size = 128
        val scaled = Bitmap.createScaledBitmap(rawBitmap, size, size, true)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, size, size)
        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, rect, rect, paint)
        return output
    }

    private fun createInitialsBitmap(name: String): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(37, 99, 235)
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
        val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 56f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val yPos = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(initial, size / 2f, yPos, textPaint)
        return bmp
    }
}
