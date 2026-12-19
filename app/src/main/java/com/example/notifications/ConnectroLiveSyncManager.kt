package com.example.notifications

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.calls.ConnectroCallManager
import com.example.data.ContactSyncStore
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
import kotlin.math.abs

object ActiveChatTracker {
    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    @Volatile
    private var appInForeground: Boolean = true

    fun setActiveChat(chatId: String?) {
        _activeChatId.value = chatId
    }

    fun setAppInForeground(inForeground: Boolean) {
        appInForeground = inForeground
    }

    fun isActivelyViewing(chatId: String): Boolean {
        return appInForeground && _activeChatId.value == chatId
    }
}

object ConnectroLiveSyncManager {
    private const val PREFS_NAME = "connectro_notif_state"
    private const val KEY_WATERMARK_MS = "watermark_ms"
    private const val KEY_NOTIFIED_KEYS = "notified_keys"
    private const val KEY_NOTIFIED_UPDATE_VERSION = "notified_update_version"
    private const val KEY_BACKGROUND_SYNC_ENABLED = "background_sync_enabled"
    private const val KEY_MUTED_CHAT_IDS = "muted_chat_ids"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var appContextRef: Context? = null
    private var currentUid: String? = null
    private var chatsListener: ListenerRegistration? = null
    private var notificationsListener: ListenerRegistration? = null
    private var releaseListener: ListenerRegistration? = null
    private var callsListener: ListenerRegistration? = null
    private val contactWatchListeners = mutableListOf<ListenerRegistration>()
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private const val PROFILE_CACHE_TTL_MS = 120_000L

    private data class CachedProfile(
        val profile: UserProfile,
        val fetchedAtMs: Long
    )

    private val profileCache = ConcurrentHashMap<String, CachedProfile>()
    private val recentMessageSignatures = ConcurrentHashMap<String, Pair<String, Long>>()
    private val mutedChatIds = ConcurrentHashMap.newKeySet<String>()

    fun isBackgroundSyncEnabled(context: Context): Boolean {
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BACKGROUND_SYNC_ENABLED, true)
    }

    fun setBackgroundSyncEnabled(context: Context, enabled: Boolean) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_BACKGROUND_SYNC_ENABLED, enabled)
            .apply()
    }

    fun setChatMutedLocal(chatId: String, muted: Boolean) {
        if (muted) mutedChatIds.add(chatId) else mutedChatIds.remove(chatId)
        appContextRef?.let { ctx ->
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            synchronized(prefs) {
                val updated = prefs.getStringSet(KEY_MUTED_CHAT_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
                if (muted) updated.add(chatId) else updated.remove(chatId)
                prefs.edit().putStringSet(KEY_MUTED_CHAT_IDS, updated).apply()
            }
        }
    }

    private val _availableUpdate = MutableStateFlow<AppReleaseInfo?>(null)
    val availableUpdate: StateFlow<AppReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _phoneContactsRefreshSignal = MutableStateFlow(0L)
    val phoneContactsRefreshSignal: StateFlow<Long> = _phoneContactsRefreshSignal.asStateFlow()

    @Synchronized
    fun start(context: Context, uid: String) {
        if (uid.isBlank()) return
        if (currentUid == uid && chatsListener != null) return
        stop()

        val appContext = context.applicationContext
        appContextRef = appContext
        currentUid = uid
        com.example.audio.ConnectroSoundEffects.warmup(appContext)
        ConnectroNotificationManager.ensureChannels(appContext)
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_WATERMARK_MS)) {
            prefs.edit().putLong(KEY_WATERMARK_MS, System.currentTimeMillis() - 4_000L).apply()
        }
        val savedMuted = prefs.getStringSet(KEY_MUTED_CHAT_IDS, emptySet()).orEmpty()
        mutedChatIds.addAll(savedMuted)

        val db = FirestoreProvider.getInstance(appContext)
        try {
            db.enableNetwork()
        } catch (_: Exception) {}
        registerNetworkReconnect(appContext)
        scope.launch {
            com.example.calls.RtcIceServerProvider.warmup(appContext)
        }
        val userRepo = UserRepository(db)

        chatsListener = db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .limit(50)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val chats = snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val watermark = prefs.getLong(KEY_WATERMARK_MS, 0L)
                for (chat in chats) {
                    val senderId = chat.lastMessageSenderId
                    val msgTime = chat.lastMessageAt?.toDate()?.time
                        ?: chat.updatedAt?.toDate()?.time
                        ?: 0L
                    if (senderId.isBlank() || senderId == uid) continue
                    if (chat.lastMessageType == "CALL") continue
                    if (chat.lastMessageText.isBlank()) continue
                    if (msgTime < watermark) continue
                    if (ActiveChatTracker.isActivelyViewing(chat.id)) continue
                    val cachedMuted = com.example.data.MessageMemoryCache.getChatMembers(uid)[chat.id]?.muted == true
                    if (mutedChatIds.contains(chat.id) || cachedMuted) continue

                    val sig = "${senderId}_${chat.lastMessageText.hashCode()}"
                    val prevSig = recentMessageSignatures[chat.id]
                    if (prevSig != null && prevSig.first == sig && abs(msgTime - prevSig.second) <= 5_000L) {
                        continue
                    }

                    val eventKey = "msg_${chat.id}_${msgTime}_${senderId}_${chat.lastMessageText.hashCode()}"
                    if (!markKeyIfNew(prefs, eventKey)) continue
                    recentMessageSignatures[chat.id] = sig to msgTime
                    acquireSyncWakeLock(appContext)

                    scope.launch {
                        val now = System.currentTimeMillis()
                        val cached = profileCache[senderId]
                        val isFresh = cached != null &&
                            (now - cached.fetchedAtMs) < PROFILE_CACHE_TTL_MS &&
                            (cached.profile.avatarData.isNotBlank() || (now - cached.fetchedAtMs) < 15_000L)
                        val sender = if (isFresh) {
                            cached!!.profile
                        } else {
                            userRepo.getUser(senderId).getOrNull()?.also {
                                profileCache[senderId] = CachedProfile(it, now)
                            } ?: cached?.profile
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
                    .sortedByDescending {
                        maxOf(
                            it.createdAt?.toDate()?.time ?: 0L,
                            it.updatedAt?.toDate()?.time ?: 0L
                        )
                    }
                for (call in calls) {
                    ConnectroCallManager.onCallSnapshotUpdated(appContext, call, uid)
                    if (call.calleeUid == uid && CallStatus.safeValueOf(call.status) == CallStatus.RINGING) {
                        acquireSyncWakeLock(appContext)
                        ConnectroCallManager.onIncomingCallReceived(appContext, call, uid)
                    }
                }
            }

        refreshContactWatchers(appContext, uid)
    }

    /**
     * Ensures live listeners are attached and briefly wakes network sync so
     * JobScheduler/boot wakeups can deliver missed messages, calls, and alerts
     * silently without displaying a persistent foreground notification.
     */
    suspend fun refreshOnce(context: Context, uid: String, maxWaitMs: Long = 6_500L) {
        if (uid.isBlank()) return
        val appContext = context.applicationContext
        start(appContext, uid)
        try {
            FirestoreProvider.getInstance(appContext).enableNetwork()
        } catch (_: Exception) {}
        kotlinx.coroutines.delay(maxWaitMs.coerceIn(1_500L, 12_000L))
    }

    fun refreshContactWatchers(context: Context, uid: String) {
        if (uid.isBlank()) return
        val appContext = context.applicationContext
        val hasContactsPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContactsPerm) return

        scope.launch {
            val db = FirestoreProvider.getInstance(appContext)
            val userRepo = UserRepository(db)
            val store = ContactSyncStore(appContext, uid)
            val extracted = try {
                userRepo.extractPhoneHashesFromDevice(appContext)
            } catch (_: Exception) {
                store.getSavedHashes()
            }
            if (extracted.isEmpty() || currentUid != uid) return@launch

            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            synchronized(contactWatchListeners) {
                contactWatchListeners.forEach { it.remove() }
                contactWatchListeners.clear()
                extracted.chunked(30).take(10).forEach { chunk ->
                    val reg = db.collection("users")
                        .whereEqualTo("discoverable", true)
                        .whereIn("phoneHash", chunk)
                        .addSnapshotListener { snap, err ->
                            if (err != null || snap == null) return@addSnapshotListener
                            val matched = snap.toObjects(
                                UserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            ).filter { it.uid != uid && !it.banned && extracted.contains(it.phoneHash) }
                            val newlyJoined = store.markSeededAndGetNewMatches(matched)
                            if (matched.isNotEmpty() || newlyJoined.isNotEmpty()) {
                                _phoneContactsRefreshSignal.value = System.currentTimeMillis()
                            }
                            for (contact in newlyJoined) {
                                val eventKey = "contact_joined_${contact.uid}"
                                if (markKeyIfNew(prefs, eventKey)) {
                                    acquireSyncWakeLock(appContext)
                                    ConnectroNotificationManager.showContactJoinedNotification(appContext, contact)
                                }
                            }
                        }
                    contactWatchListeners.add(reg)
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        unregisterNetworkReconnect()
        chatsListener?.remove()
        chatsListener = null
        notificationsListener?.remove()
        notificationsListener = null
        releaseListener?.remove()
        releaseListener = null
        callsListener?.remove()
        callsListener = null
        synchronized(contactWatchListeners) {
            contactWatchListeners.forEach { it.remove() }
            contactWatchListeners.clear()
        }
        currentUid = null
        _availableUpdate.value = null
        profileCache.clear()
        recentMessageSignatures.clear()
    }

    private fun registerNetworkReconnect(appContext: Context) {
        unregisterNetworkReconnect()
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                try {
                    FirestoreProvider.getInstance(appContext).enableNetwork()
                } catch (_: Exception) {}
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val hasInternet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (hasInternet) {
                    try {
                        FirestoreProvider.getInstance(appContext).enableNetwork()
                    } catch (_: Exception) {}
                }
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cm.registerDefaultNetworkCallback(cb)
            } else {
                val req = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(req, cb)
            }
            connectivityManager = cm
            networkCallback = cb
        } catch (_: Exception) {}
    }

    private fun unregisterNetworkReconnect() {
        val cb = networkCallback ?: return
        try {
            connectivityManager?.unregisterNetworkCallback(cb)
        } catch (_: Exception) {}
        networkCallback = null
        connectivityManager = null
    }

    private fun acquireSyncWakeLock(appContext: Context) {
        try {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "connectro:live_sync_wake")
            wl.setReferenceCounted(false)
            wl.acquire(4_000L)
        } catch (_: Exception) {}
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
