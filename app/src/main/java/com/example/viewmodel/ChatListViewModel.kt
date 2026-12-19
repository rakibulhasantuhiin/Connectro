package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.LocalCacheStore
import com.example.data.MediaUtils
import com.example.data.MessageMemoryCache
import com.example.data.StoryRepository
import com.example.data.UserRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.MessageType
import com.example.model.Chat
import com.example.model.ChatMember
import com.example.model.Story
import com.example.model.StoryMediaType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VoiceCall
import kotlinx.coroutines.Dispatchers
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

class ChatListViewModel(
    private val chatRepo: ChatRepository,
    private val userRepo: UserRepository,
    private val storyRepo: StoryRepository,
    private val currentUserId: String,
    appContext: Context? = null
) : ViewModel() {

    private val localCache = appContext?.let { LocalCacheStore(it, currentUserId) }
    private val initialCachedChats = MessageMemoryCache.getChats(currentUserId)
    private val initialCachedMembers = MessageMemoryCache.getChatMembers(currentUserId)
    private val initialCachedProfiles = MessageMemoryCache.getProfiles(currentUserId)

    private val _diskChats = MutableStateFlow(initialCachedChats)
    private val _diskMembers = MutableStateFlow(initialCachedMembers)

    val chatsState: StateFlow<UiState<List<Chat>>> = combine(
        chatRepo.observeChats(currentUserId),
        _diskChats
    ) { live, disk ->
        if (live.isNotEmpty()) {
            MessageMemoryCache.putChats(currentUserId, live)
            viewModelScope.launch(Dispatchers.IO) { localCache?.saveChats(live) }
            UiState.Success(live) as UiState<List<Chat>>
        } else if (disk.isNotEmpty()) {
            UiState.Success(disk) as UiState<List<Chat>>
        } else {
            UiState.Success(emptyList<Chat>()) as UiState<List<Chat>>
        }
    }.catch { error ->
        val cached = _diskChats.value
        if (cached.isNotEmpty()) {
            emit(UiState.Success(cached))
        } else {
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load chats")))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        if (initialCachedChats.isNotEmpty()) UiState.Success(initialCachedChats) else UiState.Loading
    )

    val chatMembersMap: StateFlow<Map<String, ChatMember>> = combine(
        chatRepo.observeChatMembers(currentUserId),
        _diskMembers
    ) { live, disk ->
        val resolved = if (live.isNotEmpty()) {
            MessageMemoryCache.putChatMembers(currentUserId, live)
            viewModelScope.launch(Dispatchers.IO) { localCache?.saveChatMembers(live) }
            live
        } else {
            disk
        }
        resolved.forEach { (chatId, member) ->
            com.example.notifications.ConnectroLiveSyncManager.setChatMutedLocal(chatId, member.muted)
        }
        resolved
    }.catch { emit(_diskMembers.value) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialCachedMembers)

    private val _followedPrivateStories = MutableStateFlow<List<Story>>(emptyList())

    val storiesState: StateFlow<UiState<List<Story>>> = combine(
        storyRepo.observePublicStories(currentUserId),
        storyRepo.observeOwnStories(currentUserId),
        _followedPrivateStories
    ) { pubStories, ownStories, privStories ->
        val merged = (ownStories + privStories + pubStories)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        UiState.Success(merged) as UiState<List<Story>>
    }.catch { error ->
        emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load stories")))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _peerProfiles = MutableStateFlow<Map<String, UserProfile>>(initialCachedProfiles)
    val peerProfiles: StateFlow<Map<String, UserProfile>> = _peerProfiles.asStateFlow()

    val callHistory: StateFlow<List<VoiceCall>> = chatRepo.observeCallHistory(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private var prefetchedChatIds = HashSet<String>()
    private val profileFetchedAt = HashMap<String, Long>()
    private val profileRefreshTtlMs = 10L * 60L * 1000L

    init {
        if (initialCachedChats.isEmpty() || initialCachedMembers.isEmpty() || initialCachedProfiles.isEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                if (initialCachedChats.isEmpty()) {
                    val diskChats = localCache?.loadChats().orEmpty()
                    if (diskChats.isNotEmpty()) {
                        MessageMemoryCache.putChats(currentUserId, diskChats)
                        _diskChats.value = diskChats
                    }
                }
                if (initialCachedMembers.isEmpty()) {
                    val diskMembers = localCache?.loadChatMembers().orEmpty()
                    if (diskMembers.isNotEmpty()) {
                        MessageMemoryCache.putChatMembers(currentUserId, diskMembers)
                        _diskMembers.value = diskMembers
                    }
                }
                if (initialCachedProfiles.isEmpty()) {
                    val diskProfiles = localCache?.loadProfiles().orEmpty()
                    if (diskProfiles.isNotEmpty()) {
                        MessageMemoryCache.putProfiles(currentUserId, diskProfiles)
                        _peerProfiles.value = diskProfiles + _peerProfiles.value
                        val avatars = diskProfiles.values.mapNotNull {
                            it.avatarData.takeIf { av -> av.isNotBlank() }?.let { av -> av to 192 }
                        }.take(25)
                        if (avatars.isNotEmpty()) MediaUtils.prewarmThumbnails(avatars)
                    }
                }
            }
        }
        refreshPrivateStories()
        viewModelScope.launch(Dispatchers.IO) {
            storyRepo.cleanupExpiredOwnStories(currentUserId)
        }
        viewModelScope.launch {
            callHistory.collect { calls ->
                val now = System.currentTimeMillis()
                val callPeerIds = calls.flatMap { it.memberUids }.filter { it.isNotBlank() && it != currentUserId }.distinct()
                val needed = callPeerIds.filter { uid ->
                    !_peerProfiles.value.containsKey(uid) ||
                        (now - (profileFetchedAt[uid] ?: 0L)) > profileRefreshTtlMs
                }.take(25)
                if (needed.isNotEmpty()) {
                    needed.forEach { profileFetchedAt[it] = now }
                    val loaded = userRepo.getUsersByIds(needed)
                    if (loaded.isNotEmpty()) {
                        val merged = _peerProfiles.value + loaded
                        _peerProfiles.value = merged
                        MessageMemoryCache.putProfiles(currentUserId, merged)
                        launch(Dispatchers.IO) { localCache?.saveProfiles(merged) }
                    }
                }
            }
        }
        viewModelScope.launch {
            chatsState.collect { state ->
                if (state is UiState.Success) {
                    val now = System.currentTimeMillis()
                    val neededIds = state.data.flatMap { it.memberUids }
                        .filter { it.isNotBlank() && it != currentUserId }
                        .distinct()
                    val missingOrStale = neededIds.filter { uid ->
                        !_peerProfiles.value.containsKey(uid) ||
                            (now - (profileFetchedAt[uid] ?: 0L)) > profileRefreshTtlMs
                    }
                    val refreshIds = missingOrStale.take(25)
                    if (refreshIds.isNotEmpty()) {
                        refreshIds.forEach { profileFetchedAt[it] = now }
                        val loaded = userRepo.getUsersByIds(refreshIds)
                        if (loaded.isNotEmpty()) {
                            val merged = _peerProfiles.value + loaded
                            _peerProfiles.value = merged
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
                    // Pre-warm top 6 recent chats + thumbnails in background so opening any inbox is 0ms instant
                    val toPrefetch = state.data.take(6).map { it.id }.filter { prefetchedChatIds.add(it) }
                    if (toPrefetch.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            toPrefetch.forEach { cid ->
                                if (MessageMemoryCache.get(cid) == null) {
                                    val disk = localCache?.loadMessages(cid).orEmpty()
                                    if (disk.isNotEmpty()) MessageMemoryCache.put(cid, disk)
                                }
                                val fresh = chatRepo.prefetchLatestMessages(cid, currentUserId)
                                if (fresh.isNotEmpty()) {
                                    localCache?.saveMessages(cid, fresh)
                                    val imgs = fresh.asSequence()
                                        .filter { MessageType.safeValueOf(it.type) == MessageType.IMAGE && it.mediaData.isNotBlank() }
                                        .take(6)
                                        .map { it.mediaData to 640 }
                                        .toList()
                                    if (imgs.isNotEmpty()) {
                                        MediaUtils.prewarmThumbnails(imgs)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    fun openDirectChat(peerUid: String, fallbackChatId: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val resolved = chatRepo.getOrCreateDirectChat(peerUid).getOrDefault(fallbackChatId)
            if (resolved.isNotBlank()) {
                onReady(resolved)
            }
        }
    }

    fun updateSearch(q: String) {
        _searchQuery.value = q
    }

    fun refreshPrivateStories() {
        viewModelScope.launch {
            storyRepo.loadFollowedPrivateStories(currentUserId)
                .onSuccess { _followedPrivateStories.value = it }
        }
    }

    fun createStory(
        author: UserProfile,
        mediaType: StoryMediaType,
        mediaData: String,
        caption: String,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = storyRepo.createStory(author, mediaType, mediaData, caption)
            onComplete(res)
        }
    }

    fun publishFullHdStoryImage(
        author: UserProfile,
        sourceBitmap: android.graphics.Bitmap,
        textOverlays: List<com.example.data.StoryTextOverlay>,
        stickerOverlays: List<com.example.data.StoryStickerOverlay>,
        caption: String,
        onComplete: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val rendered = com.example.data.MediaUtils.renderStoryBitmapWithOverlays(
                    source = sourceBitmap,
                    textOverlays = textOverlays,
                    stickerOverlays = stickerOverlays
                )
                val fullHdBytes = com.example.data.MediaUtils.encodeBitmapToJpegBytes(rendered, quality = 93)
                val storageUrl = com.example.data.StorageRepository()
                    .uploadStoryImage(author.uid, fullHdBytes)
                    .getOrNull()

                val finalMediaData = if (!storageUrl.isNullOrBlank()) {
                    storageUrl
                } else {
                    val encoded = com.example.data.MediaUtils.encodeBitmapToDataUri(
                        bitmap = rendered,
                        maxDimension = 1920,
                        maxBytes = 580_000
                    ).getOrElse { err ->
                        if (rendered != sourceBitmap) rendered.recycle()
                        onComplete(Result.failure(err))
                        return@launch
                    }
                    encoded.dataUriOrBase64
                }
                if (rendered != sourceBitmap) rendered.recycle()

                val res = storyRepo.createStory(
                    author = author,
                    mediaType = StoryMediaType.IMAGE,
                    mediaData = finalMediaData,
                    caption = caption
                )
                onComplete(res)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                onComplete(Result.failure(e))
            }
        }
    }

    fun startDirectChat(otherUid: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onResult(chatRepo.getOrCreateDirectChat(otherUid))
        }
    }

    fun acceptMessageRequest(chat: Chat, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onResult(chatRepo.acceptMessageRequest(chat.id, chat.memberUids))
        }
    }

    fun declineMessageRequest(chatId: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            onResult(chatRepo.declineMessageRequest(chatId))
        }
    }

    fun createGroupChat(title: String, memberUids: List<String>, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onResult(chatRepo.createGroupChat(title, memberUids))
        }
    }

    fun toggleChatPin(chat: Chat, pinned: Boolean, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = chatRepo.setChatPinned(chat.id, chat.memberUids, pinned)
            if (res.isSuccess) {
                val currentMap = _diskMembers.value.ifEmpty { MessageMemoryCache.getChatMembers(currentUserId) }
                val existing = currentMap[chat.id]
                if (existing != null) {
                    val updated = existing.copy(
                        pinned = pinned,
                        pinnedAt = if (pinned) com.google.firebase.Timestamp.now() else null
                    )
                    val nextMap = currentMap + (chat.id to updated)
                    _diskMembers.value = nextMap
                    MessageMemoryCache.putChatMembers(currentUserId, nextMap)
                    viewModelScope.launch(Dispatchers.IO) { localCache?.saveChatMembers(nextMap) }
                }
            }
            onResult(res)
        }
    }

    fun toggleChatMute(chat: Chat, muted: Boolean, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            val res = chatRepo.setChatMuted(chat.id, chat.memberUids, muted)
            if (res.isSuccess) {
                com.example.notifications.ConnectroLiveSyncManager.setChatMutedLocal(chat.id, muted)
                val currentMap = _diskMembers.value.ifEmpty { MessageMemoryCache.getChatMembers(currentUserId) }
                val existing = currentMap[chat.id]
                if (existing != null) {
                    val nextMap = currentMap + (chat.id to existing.copy(muted = muted))
                    _diskMembers.value = nextMap
                    MessageMemoryCache.putChatMembers(currentUserId, nextMap)
                    viewModelScope.launch(Dispatchers.IO) { localCache?.saveChatMembers(nextMap) }
                }
            }
            onResult(res)
        }
    }
}
