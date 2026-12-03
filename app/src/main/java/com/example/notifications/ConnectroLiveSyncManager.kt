package com.example.notifications

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.calls.ConnectroCallManager
import com.example.data.FirestoreProvider
import com.example.data.UserRepository
import com.example.model.AppNotification
import com.example.model.AppReleaseInfo
import com.example.model.CallStatus
import com.example.model.Chat
import com.example.model.ChatType
import com.example.model.UserProfile
import com.example.model.VoiceCall
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

object ActiveChatTracker {
    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    fun setActiveChat(chatId: String?) {
        _activeChatId.value = chatId
    }
}

object ConnectroLiveSyncManager {
    private const val PREFS_NAME = "connectro_notif_state"
    private const val KEY_WATERMARK_MS = "watermark_ms"
    private const val KEY_NOTIFIED_KEYS = "notified_keys"
    private const val KEY_NOTIFIED_UPDATE_VERSION = "notified_update_version"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentUid: String? = null
    private var chatsListener: ListenerRegistration? = null
    private var notificationsListener: ListenerRegistration? = null
    private var releaseListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private val profileCache = ConcurrentHashMap<String, UserProfile>()

    private val _availableUpdate = MutableStateFlow<AppReleaseInfo?>(null)
    val availableUpdate: StateFlow<AppReleaseInfo?> = _availableUpdate.asStateFlow()

    @Synchronized
    fun start(context: Context, uid: String) {
        if (uid.isBlank()) return
        if (currentUid == uid && chatsListener != null) return
        stop()

        val appContext = context.applicationContext
        currentUid = uid
        ConnectroNotificationManager.ensureChannels(appContext)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_WATERMARK_MS)) {
            prefs.edit().putLong(KEY_WATERMARK_MS, System.currentTimeMillis() - 4_000L).apply()
        }

        val db = FirestoreProvider.getInstance(appContext)
        val userRepo = UserRepository(db)

        chatsListener = db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val chats = snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val watermark = prefs.getLong(KEY_WATERMARK_MS, 0L)
                for (chat in chats) {
                    val senderId = chat.lastMessageSenderId
                    val msgTime = chat.lastMessageAt?.toDate()?.time ?: 0L
                    if (senderId.isBlank() || senderId == uid) continue
                    if (chat.lastMessageText.isBlank()) continue
                    if (msgTime < watermark) continue
                    if (ActiveChatTracker.activeChatId.value == chat.id) continue

                    val eventKey = "msg_${chat.id}_${msgTime}_${senderId}_${chat.lastMessageText.hashCode()}"
                    if (!markKeyIfNew(prefs, eventKey)) continue

                    scope.launch {
                        val sender = profileCache[senderId] ?: userRepo.getUser(senderId).getOrNull()?.also {
                            profileCache[senderId] = it
                        }
                        val senderName = sender?.displayName?.ifBlank { "Connectro User" } ?: "Connectro User"
                        val isGroup = ChatType.safeValueOf(chat.type) == ChatType.GROUP
                        val chatTitle = if (isGroup) chat.title.ifBlank { "Group Chat" } else senderName
                        ConnectroNotificationManager.showMessageNotification(
                            context = appContext,
                            chatId = chat.id,
                            senderUid = senderId,
                            senderName = senderName,
                            senderAvatarBase64 = sender?.avatarData.orEmpty(),
                            chatTitle = chatTitle,
                            messageText = chat.lastMessageText,
                            isGroup = isGroup,
                            timestampMs = if (msgTime > 0L) msgTime else System.currentTimeMillis()
                        )
                    }
                }
            }

        notificationsListener = db.collection("notifications")
            .whereEqualTo("userId", uid)
            .limit(40)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val watermark = prefs.getLong(KEY_WATERMARK_MS, 0L)
                for (notif in list) {
                    if (notif.read) continue
                    val createdMs = notif.createdAt?.toDate()?.time ?: 0L
                    if (createdMs < watermark) continue
                    val eventKey = "notif_${notif.id}"
                    if (!markKeyIfNew(prefs, eventKey)) continue

                    ConnectroNotificationManager.showFollowNotification(
                        context = appContext,
                        notificationDocId = notif.id,
                        actorUid = notif.actorUid,
                        actorName = notif.actorName.ifBlank { "Connectro" },
                        actorAvatarBase64 = notif.actorAvatar,
                        title = notif.title.ifBlank { "Connectro Alert" },
                        body = notif.body,
                        isFollowRequest = notif.type == "FOLLOW_REQUEST"
                    )
                }
            }

        releaseListener = db.collection("appConfig").document("latestRelease")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null || !snap.exists()) {
                    _availableUpdate.value = null
                    return@addSnapshotListener
                }
                val release = snap.toObject(AppReleaseInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (release != null && release.versionCode > BuildConfig.VERSION_CODE.toLong()) {
                    _availableUpdate.value = release
                    val lastNotifiedVersion = prefs.getLong(KEY_NOTIFIED_UPDATE_VERSION, 0L)
                    if (release.versionCode > lastNotifiedVersion) {
                        prefs.edit().putLong(KEY_NOTIFIED_UPDATE_VERSION, release.versionCode).apply()
                        ConnectroNotificationManager.showAppUpdateNotification(appContext, release)
                    }
                } else {
                    _availableUpdate.value = null
                }
            }
        callsListener = db.collection("calls")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val calls = snap.toObjects(VoiceCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                for (call in calls) {
                    ConnectroCallManager.onCallSnapshotUpdated(appContext, call, uid)
                    if (call.calleeUid == uid && CallStatus.safeValueOf(call.status) == CallStatus.RINGING) {
                        ConnectroCallManager.onIncomingCallReceived(appContext, call, uid)
                    }
                }
            }
    }

    @Synchronized
    fun stop() {
        chatsListener?.remove()
        chatsListener = null
        notificationsListener?.remove()
        notificationsListener = null
        releaseListener?.remove()
        releaseListener = null
        callsListener?.remove()
        callsListener = null
        currentUid = null
        _availableUpdate.value = null
        profileCache.clear()
    }

    private fun markKeyIfNew(prefs: SharedPreferences, key: String): Boolean {
        synchronized(prefs) {
            val existing = prefs.getStringSet(KEY_NOTIFIED_KEYS, emptySet())?.toMutableSet() ?: mutableSetOf()
            if (existing.contains(key)) return false
            if (existing.size > 120) {
                val trimmed = existing.toList().takeLast(60).toMutableSet()
                trimmed.add(key)
                prefs.edit()
                    .putStringSet(KEY_NOTIFIED_KEYS, trimmed)
                    .putLong(KEY_WATERMARK_MS, System.currentTimeMillis() - 60_000L)
                    .apply()
            } else {
                existing.add(key)
                prefs.edit().putStringSet(KEY_NOTIFIED_KEYS, existing).apply()
            }
            return true
        }
    }
}
