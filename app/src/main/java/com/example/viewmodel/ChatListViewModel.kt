package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.StoryRepository
import com.example.data.UserRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.Chat
import com.example.model.ChatMember
import com.example.model.Story
import com.example.model.StoryMediaType
import com.example.model.UiState
import com.example.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ChatListViewModel(
    private val chatRepo: ChatRepository,
    private val userRepo: UserRepository,
    private val storyRepo: StoryRepository,
    private val currentUserId: String
) : ViewModel() {

    val chatsState: StateFlow<UiState<List<Chat>>> = chatRepo.observeChats(currentUserId)
        .map<List<Chat>, UiState<List<Chat>>> { UiState.Success(it) }
        .catch { error ->
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load chats")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val chatMembersMap: StateFlow<Map<String, ChatMember>> = chatRepo.observeChatMembers(currentUserId)
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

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

    private val _peerProfiles = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val peerProfiles: StateFlow<Map<String, UserProfile>> = _peerProfiles.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    init {
        refreshPrivateStories()
        viewModelScope.launch {
            storyRepo.cleanupExpiredOwnStories(currentUserId)
        }
        viewModelScope.launch {
            chatsState.collect { state ->
                if (state is UiState.Success) {
                    val neededIds = state.data.flatMap { it.memberUids }.distinct()
                    val missing = neededIds.filter { !_peerProfiles.value.containsKey(it) }
                    if (missing.isNotEmpty()) {
                        val loaded = userRepo.getUsersByIds(missing)
                        _peerProfiles.value = _peerProfiles.value + loaded
                    }
                }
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

    fun createGroupChat(title: String, memberUids: List<String>, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            onResult(chatRepo.createGroupChat(title, memberUids))
        }
    }
}
