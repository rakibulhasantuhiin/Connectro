package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.ConnectroSoundEffects
import com.example.data.ChatRepository
import com.example.data.LocalCacheStore
import com.example.data.MediaUtils
import com.example.data.MessageMemoryCache
import com.example.data.UserRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.Chat
import com.example.model.ChatType
import com.example.model.Message
import com.example.model.MessageType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VoiceCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatDetailViewModel(
    private val chatRepo: ChatRepository,
    private val userRepo: UserRepository,
    val chatId: String,
    val currentUserId: String,
    private val appContext: Context? = null
) : ViewModel() {

    private val localCache = appContext?.let { LocalCacheStore(it, currentUserId) }
    private val initialCachedChats = MessageMemoryCache.getChats(currentUserId)
    private val initialCachedChat = initialCachedChats.firstOrNull { it.id == chatId }
    private val initialCachedProfiles = MessageMemoryCache.getProfiles(currentUserId)
    private val initialCachedMessages = MessageMemoryCache.get(chatId).orEmpty()

    val chatState: StateFlow<Chat?> = chatRepo.observeChat(chatId)
        .catch { emit(initialCachedChat) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialCachedChat)

    private val initialMember = MessageMemoryCache.getChatMembers(currentUserId)[chatId]
    private val initialIsChatPinned = initialMember?.pinned == true
    private val initialIsChatMuted = initialMember?.muted == true
    private val chatMemberState = chatRepo.observeChatMember(chatId, currentUserId)
        .onEach { member ->
            if (member != null) {
                com.example.notifications.ConnectroLiveSyncManager.setChatMutedLocal(chatId, member.muted)
            }
        }
        .catch { emit(initialMember) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialMember)

    val isChatPinned: StateFlow<Boolean> = chatMemberState
        .map { it?.pinned == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialIsChatPinned)

    val isChatMuted: StateFlow<Boolean> = chatMemberState
        .map { it?.muted == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialIsChatMuted)

    val userChats: StateFlow<List<Chat>> = chatRepo.observeChats(currentUserId)
        .onEach { chats ->
            MessageMemoryCache.putChats(currentUserId, chats)
            viewModelScope.launch(Dispatchers.IO) { localCache?.saveChats(chats) }
        }
        .catch { emit(initialCachedChats) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialCachedChats)

    val chatCallHistory: StateFlow<List<VoiceCall>> = combine(
        chatRepo.observeCallHistory(currentUserId),
        chatState
    ) { allCalls, chat ->
        val isGroup = chat != null && ChatType.safeValueOf(chat.type) == ChatType.GROUP
        val peerUid = chat?.memberUids?.firstOrNull { it != currentUserId }
        allCalls.filter { call ->
            call.chatId == chatId ||
                (!isGroup && !peerUid.isNullOrBlank() && call.memberUids.contains(peerUid))
        }
    }.catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val prefs = appContext?.getSharedPreferences("connectro_deleted_for_me_$currentUserId", Context.MODE_PRIVATE)
    private val _deletedForMeIds = MutableStateFlow<Set<String>>(
        prefs?.getStringSet("deleted_$chatId", emptySet())?.toSet() ?: emptySet()
    )
    val deletedForMeIds: StateFlow<Set<String>> = _deletedForMeIds.asStateFlow()

    private val _olderMessages = MutableStateFlow<List<Message>>(emptyList())
    private val _hasMoreOlder = MutableStateFlow(true)
    val hasMoreOlder: StateFlow<Boolean> = _hasMoreOlder.asStateFlow()

    private val _loadingOlder = MutableStateFlow(false)
    val loadingOlder: StateFlow<Boolean> = _loadingOlder.asStateFlow()

    private val _memberProfiles = MutableStateFlow<Map<String, UserProfile>>(initialCachedProfiles)
    val memberProfiles: StateFlow<Map<String, UserProfile>> = _memberProfiles.asStateFlow()

    private val _replyTo = MutableStateFlow<Message?>(null)
    val replyTo: StateFlow<Message?> = _replyTo.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    private var typingResetJob: Job? = null

    private val _diskCachedMessages = MutableStateFlow(initialCachedMessages)
    private var prewarmedSignature: String = ""
    private var hasSeenLiveMessagesSnapshot = false
    private val seenLiveMessageIds = HashSet<String>().apply {
        initialCachedMessages.forEach { add(it.id) }
    }

    val messagesState: StateFlow<UiState<List<Message>>> = combine(
        chatRepo.observeLatestMessages(chatId, currentUserId, pageSize = 35),
        _olderMessages,
        _deletedForMeIds,
        _diskCachedMessages
    ) { latest, older, deletedForMe, diskFallback ->
        if (latest.isNotEmpty()) {
            if (!hasSeenLiveMessagesSnapshot) {
                hasSeenLiveMessagesSnapshot = true
                latest.forEach { seenLiveMessageIds.add(it.id) }
            } else {
                val nowMs = System.currentTimeMillis()
                val shouldChime = !isChatMuted.value && latest.any { msg ->
                    val isNew = seenLiveMessageIds.add(msg.id)
                    val msgMs = msg.createdAt?.toDate()?.time ?: nowMs
                    isNew &&
                        !msg.deleted &&
                        !msg.isPendingSync &&
                        msg.senderId.isNotBlank() &&
                        msg.senderId != currentUserId &&
                        MessageType.safeValueOf(msg.type) != MessageType.CALL &&
                        (nowMs - msgMs) <= 20_000L
                }
                if (shouldChime) {
                    appContext?.let { ConnectroSoundEffects.playMessageReceive(it) }
                }
            }
        }
        val sourceLatest = if (latest.isNotEmpty()) {
            MessageMemoryCache.put(chatId, latest)
            viewModelScope.launch(Dispatchers.IO) { localCache?.saveMessages(chatId, latest) }
            latest
        } else {
            diskFallback
        }
        val merged = (sourceLatest + older)
            .distinctBy { it.id }
            .filter { !deletedForMe.contains(it.id) }
        val sig = merged.take(12).joinToString(",") { "${it.id}_${it.mediaData.length}" }
        if (sig != prewarmedSignature && merged.isNotEmpty()) {
            prewarmedSignature = sig
            val toWarm = merged.asSequence()
                .filter { MessageType.safeValueOf(it.type) == MessageType.IMAGE && it.mediaData.isNotBlank() }
                .take(16)
                .map { it.mediaData to 640 }
                .toList()
            if (toWarm.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.Default) {
                    MediaUtils.prewarmThumbnails(toWarm)
                }
            }
        }
        UiState.Success(merged) as UiState<List<Message>>
    }.catch { error ->
        val cachedFiltered = _diskCachedMessages.value.filter { !_deletedForMeIds.value.contains(it.id) }
        if (cachedFiltered.isNotEmpty()) {
            emit(UiState.Success(cachedFiltered))
        } else {
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load messages")))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        if (initialCachedMessages.isNotEmpty()) {
            UiState.Success(initialCachedMessages.filter { !_deletedForMeIds.value.contains(it.id) })
        } else {
            UiState.Loading
        }
    )

    private val fetchedMemberAt = HashMap<String, Long>()
    private var observedPeerUid: String? = null
    private var peerObserveJob: Job? = null

    init {
        appContext?.let { ConnectroSoundEffects.warmup(it) }
        if (initialCachedMessages.isEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                val diskMsgs = localCache?.loadMessages(chatId).orEmpty()
                if (diskMsgs.isNotEmpty()) {
                    MessageMemoryCache.put(chatId, diskMsgs)
                    _diskCachedMessages.value = diskMsgs
                } else {
                    val prefetched = chatRepo.prefetchLatestMessages(chatId, currentUserId)
                    if (prefetched.isNotEmpty()) {
                        MessageMemoryCache.put(chatId, prefetched)
                        _diskCachedMessages.value = prefetched
                        localCache?.saveMessages(chatId, prefetched)
                    }
                }
            }
        }
        if (initialCachedProfiles.isEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                val diskProfiles = localCache?.loadProfiles().orEmpty()
                if (diskProfiles.isNotEmpty()) {
                    MessageMemoryCache.putProfiles(currentUserId, diskProfiles)
                    _memberProfiles.value = diskProfiles + _memberProfiles.value
                }
            }
        }
        viewModelScope.launch {
            chatState.collect { chat ->
                if (chat != null) {
                    val isGroup = ChatType.safeValueOf(chat.type) == ChatType.GROUP
                    val peerUid = if (!isGroup) chat.memberUids.firstOrNull { it != currentUserId } else null
                    if (!peerUid.isNullOrBlank() && peerUid != observedPeerUid) {
                        observedPeerUid = peerUid
                        peerObserveJob?.cancel()
                        peerObserveJob = launch {
                            userRepo.observeUser(peerUid).collect { livePeer ->
                                if (livePeer != null) {
                                    fetchedMemberAt[peerUid] = System.currentTimeMillis()
                                    val merged = _memberProfiles.value + (peerUid to livePeer)
                                    _memberProfiles.value = merged
                                    MessageMemoryCache.putProfiles(currentUserId, merged)
                                    launch(Dispatchers.Default) {
                                        if (livePeer.avatarData.isNotBlank()) {
                                            MediaUtils.prewarmThumbnails(listOf(livePeer.avatarData to 192))
                                        }
                                    }
                                    launch(Dispatchers.IO) { localCache?.saveProfiles(merged) }
                                }
                            }
                        }
                    }

                    val now = System.currentTimeMillis()
                    val toFetch = chat.memberUids.filter { uid ->
                        uid != observedPeerUid && (
                            !_memberProfiles.value.containsKey(uid) ||
                                (now - (fetchedMemberAt[uid] ?: 0L)) > 10L * 60L * 1000L
                            )
                    }
                    if (toFetch.isNotEmpty()) {
                        toFetch.forEach { fetchedMemberAt[it] = now }
                        val loaded = userRepo.getUsersByIds(toFetch)
                        if (loaded.isNotEmpty()) {
                            val merged = _memberProfiles.value + loaded
                            _memberProfiles.value = merged
                            MessageMemoryCache.putProfiles(currentUserId, merged)
                            launch(Dispatchers.Default) {
                                val avatars = loaded.values.mapNotNull {
                                    it.avatarData.takeIf { av -> av.isNotBlank() }?.let { av -> av to 192 }
                                }
                                if (avatars.isNotEmpty()) MediaUtils.prewarmThumbnails(avatars)
                            }
                            launch(Dispatchers.IO) { localCache?.saveProfiles(merged) }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            userChats.collect { chats ->
                val now = System.currentTimeMillis()
                val allIds = chats.flatMap { it.memberUids }.distinct()
                val missing = allIds.filter { uid ->
                    !_memberProfiles.value.containsKey(uid) &&
                        (now - (fetchedMemberAt[uid] ?: 0L)) > 10L * 60L * 1000L
                }
                if (missing.isNotEmpty()) {
                    missing.forEach { fetchedMemberAt[it] = now }
                    val loaded = userRepo.getUsersByIds(missing)
                    if (loaded.isNotEmpty()) {
                        val merged = _memberProfiles.value + loaded
                        _memberProfiles.value = merged
                        MessageMemoryCache.putProfiles(currentUserId, merged)
                        launch(Dispatchers.IO) { localCache?.saveProfiles(merged) }
                    }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val cachedMem = MessageMemoryCache.getChatMembers(currentUserId)
            val initialUnread = (if (cachedMem.isNotEmpty()) cachedMem else localCache?.loadChatMembers().orEmpty())[chatId]?.unreadCount
            messagesState.collect { state ->
                if (state is UiState.Success && state.data.isNotEmpty()) {
                    chatRepo.markChatSeen(chatId, state.data, initialUnread)
                }
            }
        }
    }

    fun loadMoreOlderMessages(currentMessages: List<Message>) {
        if (_loadingOlder.value || !_hasMoreOlder.value) return
        val lastId = currentMessages.lastOrNull()?.id ?: return
        viewModelScope.launch {
            _loadingOlder.value = true
            chatRepo.loadOlderMessages(chatId, currentUserId, lastId, pageSize = 30)
                .onSuccess { older ->
                    if (older.size < 30) _hasMoreOlder.value = false
                    _olderMessages.value = (_olderMessages.value + older).distinctBy { it.id }
                }
                .onFailure { err ->
                    _actionError.value = err.message ?: "Failed to load older messages"
                }
            _loadingOlder.value = false
        }
    }

    fun setReplyTarget(message: Message?) {
        _replyTo.value = message
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    private var typingActiveSent = false
    private var lastTypingSentMs = 0L

    fun onTypingChanged(text: String) {
        typingResetJob?.cancel()
        val now = System.currentTimeMillis()
        if (text.isNotBlank()) {
            if (!typingActiveSent || now - lastTypingSentMs >= 4500L) {
                typingActiveSent = true
                lastTypingSentMs = now
                viewModelScope.launch { chatRepo.setTyping(chatId, true) }
            }
            typingResetJob = viewModelScope.launch {
                delay(4000L)
                typingActiveSent = false
                chatRepo.setTyping(chatId, false)
            }
        } else if (typingActiveSent) {
            typingActiveSent = false
            viewModelScope.launch { chatRepo.setTyping(chatId, false) }
        }
    }

    fun sendText(sender: UserProfile, text: String) {
        val chat = chatState.value ?: return
        typingResetJob?.cancel()
        if (typingActiveSent) {
            typingActiveSent = false
            viewModelScope.launch { chatRepo.setTyping(chatId, false) }
        }
        if (text.trim().isNotEmpty()) {
            appContext?.let { ConnectroSoundEffects.playMessageSend(it) }
        }
        viewModelScope.launch {
            chatRepo.sendMessage(
                chat = chat,
                sender = sender,
                type = MessageType.TEXT,
                text = text,
                replyTo = _replyTo.value
            ).onSuccess {
                _replyTo.value = null
                launch {
                    userRepo.touchPresenceIfStale(
                        sessionId = sender.activeSessionId.ifBlank { "android" },
                        knownBanned = sender.banned
                    )
                }
            }.onFailure { err ->
                _actionError.value = err.message ?: "Failed to send message"
            }
        }
    }

    fun sendVoice(sender: UserProfile, audioBytes: ByteArray, durationMs: Long, waveform: List<Long>) {
        val chat = chatState.value ?: return
        viewModelScope.launch {
            val storageRepo = com.example.data.StorageRepository()
            storageRepo.uploadVoiceMessage(chat.id, audioBytes)
                .onSuccess { downloadUrl ->
                    chatRepo.sendMessage(
                        chat = chat,
                        sender = sender,
                        type = MessageType.VOICE,
                        text = "Voice message",
                        mediaData = downloadUrl,
                        mediaMimeType = "audio/mp4",
                        mediaSizeBytes = audioBytes.size.toLong(),
                        audioDurationMs = durationMs,
                        waveform = waveform,
                        replyTo = _replyTo.value
                    ).onSuccess {
                        _replyTo.value = null
                        appContext?.let { ConnectroSoundEffects.playMessageSend(it) }
                    }.onFailure { err ->
                        _actionError.value = err.message ?: "Failed to send voice message"
                    }
                }
                .onFailure { err ->
                    _actionError.value = err.message ?: "Failed to upload voice message to Firebase Storage"
                }
        }
    }

    fun sendImage(sender: UserProfile, dataUri: String, sizeBytes: Long) {
        val chat = chatState.value ?: return
        appContext?.let { ConnectroSoundEffects.playMessageSend(it) }
        viewModelScope.launch {
            chatRepo.sendMessage(
                chat = chat,
                sender = sender,
                type = MessageType.IMAGE,
                text = "Photo",
                mediaData = dataUri,
                mediaMimeType = "image/jpeg",
                mediaSizeBytes = sizeBytes,
                replyTo = _replyTo.value
            ).onSuccess {
                _replyTo.value = null
            }.onFailure { err ->
                _actionError.value = err.message ?: "Failed to send photo"
            }
        }
    }

    fun sendFile(sender: UserProfile, base64: String, fileName: String, mimeType: String, sizeBytes: Long) {
        val chat = chatState.value ?: return
        appContext?.let { ConnectroSoundEffects.playMessageSend(it) }
        viewModelScope.launch {
            chatRepo.sendMessage(
                chat = chat,
                sender = sender,
                type = MessageType.FILE,
                text = fileName,
                mediaData = base64,
                mediaMimeType = mimeType,
                fileName = fileName,
                mediaSizeBytes = sizeBytes,
                replyTo = _replyTo.value
            ).onSuccess {
                _replyTo.value = null
            }.onFailure { err ->
                _actionError.value = err.message ?: "Failed to send file"
            }
        }
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            chatRepo.deleteMessage(chatId, messageId)
                .onFailure { err -> _actionError.value = err.message ?: "Failed to delete message" }
        }
    }

    fun deleteMessageForEveryone(messageId: String) {
        deleteMessage(messageId)
    }

    fun deleteMessageForMe(messageId: String) {
        val next = _deletedForMeIds.value + messageId
        _deletedForMeIds.value = next
        prefs?.edit()?.putStringSet("deleted_$chatId", next)?.apply()
    }

    fun toggleReaction(message: Message, emoji: String) {
        if (message.deleted || emoji.isBlank()) return
        viewModelScope.launch {
            chatRepo.toggleMessageReaction(
                chatId = chatId,
                messageId = message.id,
                currentReactions = message.reactions,
                emoji = emoji
            ).onFailure { err ->
                _actionError.value = err.message ?: "Failed to update reaction"
            }
        }
    }

    fun acceptMessageRequest(chat: Chat) {
        viewModelScope.launch {
            chatRepo.acceptMessageRequest(chat.id, chat.memberUids)
                .onFailure { err -> _actionError.value = err.message ?: "Failed to accept request" }
        }
    }

    fun declineMessageRequest(onDeclined: () -> Unit) {
        viewModelScope.launch {
            chatRepo.declineMessageRequest(chatId)
                .onSuccess { onDeclined() }
                .onFailure { err -> _actionError.value = err.message ?: "Failed to decline request" }
        }
    }

    fun forwardMessage(
        targetChat: Chat,
        sender: UserProfile,
        sourceMessage: Message,
        onComplete: (Result<Unit>) -> Unit = {}
    ) {
        if (sourceMessage.deleted) {
            onComplete(Result.failure(IllegalStateException("Cannot forward a deleted message")))
            return
        }
        viewModelScope.launch {
            val type = MessageType.safeValueOf(sourceMessage.type)
            val res = chatRepo.sendMessage(
                chat = targetChat,
                sender = sender,
                type = type,
                text = sourceMessage.text,
                mediaData = sourceMessage.mediaData,
                mediaMimeType = sourceMessage.mediaMimeType,
                fileName = sourceMessage.fileName,
                mediaSizeBytes = sourceMessage.mediaSizeBytes,
                audioDurationMs = sourceMessage.audioDurationMs,
                waveform = sourceMessage.waveform
            )
            res.onFailure { err ->
                _actionError.value = err.message ?: "Failed to forward message"
            }
            onComplete(res)
        }
    }

    fun forwardMessageToTargets(
        targetChats: List<Chat>,
        sender: UserProfile,
        sourceMessage: Message,
        customMessage: String = "",
        onComplete: (Result<Int>) -> Unit = {}
    ) {
        if (sourceMessage.deleted) {
            onComplete(Result.failure(IllegalStateException("Cannot forward a deleted message")))
            return
        }
        if (targetChats.isEmpty()) {
            onComplete(Result.failure(IllegalArgumentException("Select at least one conversation")))
            return
        }
        viewModelScope.launch {
            val type = MessageType.safeValueOf(sourceMessage.type)
            val trimmedNote = customMessage.trim()
            var sentCount = 0
            var firstError: Throwable? = null
            for (targetChat in targetChats) {
                val res = chatRepo.sendMessage(
                    chat = targetChat,
                    sender = sender,
                    type = type,
                    text = sourceMessage.text,
                    mediaData = sourceMessage.mediaData,
                    mediaMimeType = sourceMessage.mediaMimeType,
                    fileName = sourceMessage.fileName,
                    mediaSizeBytes = sourceMessage.mediaSizeBytes,
                    audioDurationMs = sourceMessage.audioDurationMs,
                    waveform = sourceMessage.waveform
                )
                if (res.isSuccess) {
                    sentCount++
                    if (trimmedNote.isNotEmpty()) {
                        chatRepo.sendMessage(
                            chat = targetChat,
                            sender = sender,
                            type = MessageType.TEXT,
                            text = trimmedNote
                        )
                    }
                } else if (firstError == null) {
                    firstError = res.exceptionOrNull()
                }
            }
            if (sentCount > 0) {
                onComplete(Result.success(sentCount))
            } else {
                val err = firstError ?: IllegalStateException("Failed to forward message")
                _actionError.value = err.message ?: "Failed to forward message"
                onComplete(Result.failure(err))
            }
        }
    }

    fun blockUser(target: UserProfile, onBlocked: () -> Unit) {
        viewModelScope.launch {
            userRepo.blockUser(target)
                .onSuccess { onBlocked() }
                .onFailure { err -> _actionError.value = err.message ?: "Failed to block user" }
        }
    }

    fun reportUser(target: UserProfile, reason: String, details: String, messageId: String = "", onReported: () -> Unit) {
        viewModelScope.launch {
            chatRepo.reportUser(
                reportedUid = target.uid,
                reportedUsername = target.username,
                reason = reason,
                details = details,
                chatId = chatId,
                messageId = messageId
            ).onSuccess { onReported() }
                .onFailure { err -> _actionError.value = err.message ?: "Failed to submit report" }
        }
    }

    fun togglePin(onResult: (Result<Unit>) -> Unit = {}) {
        val targetPinned = !isChatPinned.value
        val members = chatState.value?.memberUids.orEmpty()
        viewModelScope.launch {
            val res = chatRepo.setChatPinned(chatId, members, targetPinned)
            if (res.isSuccess) {
                val cached = MessageMemoryCache.getChatMembers(currentUserId)
                val existing = cached[chatId]
                if (existing != null) {
                    val nextMap = cached + (chatId to existing.copy(
                        pinned = targetPinned,
                        pinnedAt = if (targetPinned) com.google.firebase.Timestamp.now() else null
                    ))
                    MessageMemoryCache.putChatMembers(currentUserId, nextMap)
                    viewModelScope.launch(Dispatchers.IO) { localCache?.saveChatMembers(nextMap) }
                }
            } else {
                _actionError.value = res.exceptionOrNull()?.message ?: "Failed to update pin"
            }
            onResult(res)
        }
    }

    fun toggleMute(onResult: (Result<Unit>) -> Unit = {}) {
        val targetMuted = !isChatMuted.value
        val members = chatState.value?.memberUids.orEmpty()
        viewModelScope.launch {
            val res = chatRepo.setChatMuted(chatId, members, targetMuted)
            if (res.isSuccess) {
                com.example.notifications.ConnectroLiveSyncManager.setChatMutedLocal(chatId, targetMuted)
                val cached = MessageMemoryCache.getChatMembers(currentUserId)
                val existing = cached[chatId]
                if (existing != null) {
                    val nextMap = cached + (chatId to existing.copy(muted = targetMuted))
                    MessageMemoryCache.putChatMembers(currentUserId, nextMap)
                    viewModelScope.launch(Dispatchers.IO) { localCache?.saveChatMembers(nextMap) }
                }
            } else {
                _actionError.value = res.exceptionOrNull()?.message ?: "Failed to update mute"
            }
            onResult(res)
        }
    }

    fun setChatTheme(themeId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = chatRepo.updateChatTheme(chatId, themeId)
            res.onFailure { _actionError.value = it.message ?: "Failed to update theme" }
            onResult(res)
        }
    }

    fun setQuickEmoji(emoji: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = chatRepo.updateQuickEmoji(chatId, emoji)
            res.onFailure { _actionError.value = it.message ?: "Failed to update quick emoji" }
            onResult(res)
        }
    }

    fun setNickname(targetUid: String, nickname: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = chatRepo.updateChatNickname(chatId, targetUid, nickname)
            res.onFailure { _actionError.value = it.message ?: "Failed to update nickname" }
            onResult(res)
        }
    }

    fun editMessage(message: Message, newText: String, isLatest: Boolean, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = chatRepo.editMessage(chatId, message.id, newText, updateChatPreview = isLatest)
            res.onFailure { _actionError.value = it.message ?: "Failed to edit message" }
            onResult(res)
        }
    }

    fun sendQuickEmoji(sender: UserProfile) {
        val emoji = chatState.value?.quickEmoji?.takeIf { it.isNotBlank() } ?: "👍"
        sendText(sender, emoji)
    }

    fun clearError() {
        _actionError.value = null
    }
}
