package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FeedRepository
import com.example.model.FeedPost
import com.example.model.PostComment
import com.example.model.PostReaction
import com.example.model.PostReactionType
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModel(
    private val feedRepo: FeedRepository,
    private val currentUid: String
) : ViewModel() {

    private val pageLimit = MutableStateFlow(25L)

    val postsState: StateFlow<UiState<List<FeedPost>>> = pageLimit
        .flatMapLatest { limit ->
            feedRepo.observePublicPosts(currentUid, limit)
                .map<List<FeedPost>, UiState<List<FeedPost>>> { UiState.Success(it) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(UiState.Error(fe?.localizedMessage ?: error.localizedMessage ?: "Failed to load feed."))
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = UiState.Loading
        )

    private val _myReactions = MutableStateFlow<Map<String, PostReactionType>>(emptyMap())
    val myReactions: StateFlow<Map<String, PostReactionType>> = _myReactions.asStateFlow()
    private val fetchedReactionPostIds = mutableSetOf<String>()
    private val reactionInFlightPostIds = mutableSetOf<String>()

    private val _isCreatingPost = MutableStateFlow(false)
    val isCreatingPost: StateFlow<Boolean> = _isCreatingPost.asStateFlow()

    private val _activeComments = MutableStateFlow<List<PostComment>>(emptyList())
    val activeComments: StateFlow<List<PostComment>> = _activeComments.asStateFlow()
    private var commentsJob: Job? = null

    private val _activeReactors = MutableStateFlow<List<PostReaction>>(emptyList())
    val activeReactors: StateFlow<List<PostReaction>> = _activeReactors.asStateFlow()
    private var reactorsJob: Job? = null

    private val _isLoadingComments = MutableStateFlow(false)
    val isLoadingComments: StateFlow<Boolean> = _isLoadingComments.asStateFlow()

    private val _isLoadingReactors = MutableStateFlow(false)
    val isLoadingReactors: StateFlow<Boolean> = _isLoadingReactors.asStateFlow()

    fun loadMorePosts() {
        val current = pageLimit.value
        if (current < 100L) {
            pageLimit.value = (current + 25L).coerceAtMost(100L)
        }
    }

    fun ensureMyReactionLoaded(postId: String, reactionsCount: Long = -1L) {
        if (postId.isBlank() || currentUid.isBlank()) return
        if (reactionsCount == 0L) return
        if (!fetchedReactionPostIds.add(postId)) return
        viewModelScope.launch {
            val reaction = feedRepo.getMyReaction(postId, currentUid)
            if (reaction != null) {
                _myReactions.value = _myReactions.value + (postId to reaction)
            }
        }
    }

    fun createPost(
        author: UserProfile,
        text: String,
        mediaData: String,
        moodTag: String,
        feeling: String = "",
        location: String = "",
        cardTheme: String = "",
        onResult: (Result<String>) -> Unit
    ) {
        if (_isCreatingPost.value) return
        _isCreatingPost.value = true
        viewModelScope.launch {
            val res = feedRepo.createPost(
                author = author,
                text = text,
                mediaData = mediaData,
                moodTag = moodTag,
                feeling = feeling,
                location = location,
                cardTheme = cardTheme
            )
            _isCreatingPost.value = false
            onResult(res)
        }
    }

    fun deletePost(postId: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = feedRepo.deletePost(postId)
            onResult(res)
        }
    }

    fun toggleOrSetReaction(
        post: FeedPost,
        reactor: UserProfile,
        type: PostReactionType,
        forceSetWithoutToggleOff: Boolean = false,
        onError: (String) -> Unit = {}
    ) {
        if (post.id.isBlank()) return
        if (!reactionInFlightPostIds.add(post.id)) return

        val previous = _myReactions.value[post.id]
        val optimisticNext = if (previous == type && !forceSetWithoutToggleOff) null else type
        _myReactions.value = if (optimisticNext == null) {
            _myReactions.value - post.id
        } else {
            _myReactions.value + (post.id to optimisticNext)
        }
        fetchedReactionPostIds.add(post.id)

        viewModelScope.launch {
            val res = feedRepo.toggleOrSetReaction(
                post = post,
                reactor = reactor,
                requestedType = type,
                forceSetWithoutToggleOff = forceSetWithoutToggleOff
            )
            reactionInFlightPostIds.remove(post.id)
            res.onSuccess { confirmed ->
                _myReactions.value = if (confirmed == null) {
                    _myReactions.value - post.id
                } else {
                    _myReactions.value + (post.id to confirmed)
                }
            }.onFailure { err ->
                // Roll back optimistic state on failure
                _myReactions.value = if (previous == null) {
                    _myReactions.value - post.id
                } else {
                    _myReactions.value + (post.id to previous)
                }
                onError(err.localizedMessage ?: "Could not save reaction.")
            }
        }
    }

    fun openComments(postId: String) {
        commentsJob?.cancel()
        _activeComments.value = emptyList()
        _isLoadingComments.value = true
        commentsJob = viewModelScope.launch {
            feedRepo.observePostComments(postId)
                .catch {
                    _isLoadingComments.value = false
                }
                .collect { list ->
                    _activeComments.value = list
                    _isLoadingComments.value = false
                }
        }
    }

    fun closeComments() {
        commentsJob?.cancel()
        commentsJob = null
        _activeComments.value = emptyList()
        _isLoadingComments.value = false
    }

    fun submitComment(
        post: FeedPost,
        author: UserProfile,
        text: String,
        onResult: (Result<Boolean>) -> Unit
    ) {
        viewModelScope.launch {
            val res = feedRepo.upsertComment(post, author, text)
            onResult(res)
        }
    }

    fun deleteComment(postId: String, commentOwnerUid: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = feedRepo.deleteComment(postId, commentOwnerUid)
            onResult(res)
        }
    }

    fun openReactors(postId: String) {
        reactorsJob?.cancel()
        _activeReactors.value = emptyList()
        _isLoadingReactors.value = true
        reactorsJob = viewModelScope.launch {
            feedRepo.observePostReactions(postId)
                .catch {
                    _isLoadingReactors.value = false
                }
                .collect { list ->
                    _activeReactors.value = list
                    _isLoadingReactors.value = false
                }
        }
    }

    fun closeReactors() {
        reactorsJob?.cancel()
        reactorsJob = null
        _activeReactors.value = emptyList()
        _isLoadingReactors.value = false
    }

    fun recordShare(postId: String) {
        viewModelScope.launch {
            feedRepo.incrementShareCount(postId)
        }
    }

    fun observePost(postId: String) = feedRepo.observePostById(postId)

    fun observePostsByAuthor(authorUid: String) = feedRepo.observePostsByAuthor(authorUid)
}
