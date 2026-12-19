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
import android.os.Looper
import android.util.Base64
import android.util.LruCache
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.model.AppReleaseInfo
import com.example.model.UserProfile
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

object ConnectroNotificationManager {
    const val CHANNEL_MESSAGES = "connectro_messages_v2"
    private const val LEGACY_CHANNEL_MESSAGES = "connectro_messages"
    const val CHANNEL_SOCIAL = "connectro_social"
    const val CHANNEL_UPDATES = "connectro_updates"
    const val CHANNEL_SYNC = "connectro_sync"
    const val CHANNEL_SYNC_QUIET = "connectro_bg_quiet"
    const val CHANNEL_CALLS = "connectro_calls_v3"
    private const val LEGACY_CHANNEL_CALLS = "connectro_calls"
    private const val LEGACY_CHANNEL_CALLS_V2 = "connectro_calls_v2"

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

    private const val CONNECTRO_ACCENT = 0xFF1E6FFF.toInt()
    private const val CONVERSATION_CATEGORY = "android.shortcut.conversation"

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
    private val avatarBitmapCache = object : LruCache<String, Bitmap>(64) {}

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        try {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_MESSAGES)
            manager.deleteNotificationChannel(CHANNEL_SYNC)
        } catch (_: Exception) {}

        val messageSoundUri = com.example.audio.ConnectroSoundEffects.getMessageReceiveUri(context)
        val messageSoundAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val messagesChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Instant message notifications with quick reply"
            enableVibration(true)
            setSound(messageSoundUri, messageSoundAttrs)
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

        val syncQuietChannel = NotificationChannel(
            CHANNEL_SYNC_QUIET,
            "Background Connection (Can hide)",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps instant calls & messages active. You may turn off this channel only to hide it."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_SECRET
        }

        try {
            manager.deleteNotificationChannel(LEGACY_CHANNEL_CALLS)
            manager.deleteNotificationChannel(LEGACY_CHANNEL_CALLS_V2)
        } catch (_: Exception) {}

        val ringtoneUri = com.example.audio.ConnectroSoundEffects.getIncomingRingUri(context)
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
            listOf(messagesChannel, socialChannel, updatesChannel, syncQuietChannel, callsChannel)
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
        return NotificationCompat.Builder(context, CHANNEL_SYNC_QUIET)
            .setSmallIcon(R.drawable.ic_notif_message)
            .setColor(CONNECTRO_ACCENT)
            .setContentTitle("Connectro")
            .setContentText("Connected")
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setSilent(true)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_DEFERRED)
            .build()
    }

    fun cancelLegacySyncNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(SYNC_NOTIFICATION_ID)
        } catch (_: SecurityException) {
        } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.deleteNotificationChannel(CHANNEL_SYNC)
            } catch (_: Exception) {}
        }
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

    private fun pushConversationShortcut(
        context: Context,
        chatId: String,
        title: String,
        person: Person?,
        avatarBitmap: Bitmap?
    ): String {
        val shortcutId = "chat_$chatId"
        try {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_VIEW
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_CHAT_ID, chatId)
            }
            val builder = ShortcutInfoCompat.Builder(context, shortcutId)
                .setShortLabel(title.ifBlank { "Connectro" })
                .setLongLived(true)
                .setCategories(setOf(CONVERSATION_CATEGORY))
                .setIntent(openIntent)
            if (person != null) {
                builder.setPerson(person)
            }
            if (avatarBitmap != null) {
                builder.setIcon(IconCompat.createWithBitmap(avatarBitmap))
            }
            ShortcutManagerCompat.pushDynamicShortcut(context, builder.build())
        } catch (_: Exception) {}
        return shortcutId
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
        var latestSenderPerson: Person? = null
        var latestMessageText = ""
        synchronized(buffer) {
            for (item in buffer) {
                if (item.avatarBitmap != null) latestAvatar = item.avatarBitmap
                latestMessageText = item.text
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
                if (senderPerson != null) {
                    latestSenderPerson = senderPerson
                }
                style.addMessage(item.text, item.timestampMs, senderPerson)
            }
        }

        val resolvedAvatar = latestAvatar ?: createInitialsBitmap(title)
        val shortcutPerson = latestSenderPerson ?: Person.Builder()
            .setName(title)
            .setKey(chatId)
            .setIcon(IconCompat.createWithBitmap(resolvedAvatar))
            .build()
        val shortcutId = pushConversationShortcut(
            context = context,
            chatId = chatId,
            title = title,
            person = shortcutPerson,
            avatarBitmap = resolvedAvatar
        )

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
            R.drawable.ic_notif_reply,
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
            R.drawable.ic_notif_check,
            "Mark read",
            markReadPending
        ).build()

        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_notif_message)
            .setColor(CONNECTRO_ACCENT)
            .setContentTitle(title)
            .setContentText(latestMessageText.ifBlank { "New message" })
            .setLargeIcon(resolvedAvatar)
            .setShortcutId(shortcutId)
            .setLocusId(LocusIdCompat(shortcutId))
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(if (silentUpdate) 0 else NotificationCompat.DEFAULT_ALL)
            .setOnlyAlertOnce(silentUpdate)
            .setAutoCancel(true)
            .setContentIntent(contentPending)
            .addAction(replyAction)
            .addAction(markReadAction)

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
            .setSmallIcon(R.drawable.ic_notif_message)
            .setColor(CONNECTRO_ACCENT)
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
            .setSmallIcon(R.drawable.ic_notif_message)
            .setColor(CONNECTRO_ACCENT)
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
            .setSmallIcon(R.drawable.ic_notif_message)
            .setColor(CONNECTRO_ACCENT)
            .setContentTitle("${release.title} (v${release.versionName})")
            .setContentText(release.changelog)
            .setStyle(NotificationCompat.BigTextStyle().bigText(release.changelog))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                R.drawable.ic_notif_check,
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
        val trimmed = base64OrUrl.trim()
        val cacheKey = if (trimmed.isNotEmpty()) {
            "${trimmed.length}_${trimmed.take(24)}_${trimmed.takeLast(24)}"
        } else {
            null
        }
        if (cacheKey != null) {
            synchronized(avatarBitmapCache) {
                avatarBitmapCache.get(cacheKey)
            }?.let { return it }
        }

        val decodedBitmap: Bitmap? = when {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> {
                if (Looper.myLooper() != Looper.getMainLooper()) {
                    downloadSampledBitmap(trimmed, 192)
                } else {
                    null
                }
            }
            trimmed.isNotBlank() -> {
                try {
                    val payload = trimmed.substringAfter("base64,", trimmed)
                    val bytes = Base64.decode(payload, Base64.DEFAULT)
                    decodeSampledByteArray(bytes, 192)
                } catch (_: Exception) {
                    null
                }
            }
            else -> null
        }

        val source = decodedBitmap ?: createInitialsBitmap(fallbackName)
        val size = 144
        val circular = toCircularCenterCrop(source, size)
        if (decodedBitmap != null && cacheKey != null) {
            synchronized(avatarBitmapCache) {
                avatarBitmapCache.put(cacheKey, circular)
            }
        }
        return circular
    }

    private fun downloadSampledBitmap(urlString: String, targetSize: Int): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 3_000
                readTimeout = 3_000
                instanceFollowRedirects = true
                doInput = true
            }
            if (conn.responseCode !in 200..299) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            decodeSampledByteArray(bytes, targetSize)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun decodeSampledByteArray(bytes: ByteArray, targetSize: Int): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetSize && bounds.outHeight / (sample * 2) >= targetSize) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun toCircularCenterCrop(src: Bitmap, size: Int): Bitmap {
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawARGB(0, 0, 0, 0)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

        val minEdge = minOf(src.width, src.height).coerceAtLeast(1)
        val left = ((src.width - minEdge) / 2).coerceAtLeast(0)
        val top = ((src.height - minEdge) / 2).coerceAtLeast(0)
        val srcRect = Rect(left, top, left + minEdge, top + minEdge)
        val dstRect = Rect(0, 0, size, size)
        canvas.drawBitmap(src, srcRect, dstRect, paint)
        return output
    }

    private fun createInitialsBitmap(name: String): Bitmap {
        val size = 144
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(37, 99, 235)
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
        val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "C"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 62f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        val yPos = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(initial, size / 2f, yPos, textPaint)
        return bmp
    }
}
