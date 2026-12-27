package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SavedMessagesRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.ChatType
import com.example.model.FeedPost
import com.example.model.Message
import com.example.model.SavedMessage
import com.example.model.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SavedMessagesViewModel(
    private val savedRepo: SavedMessagesRepository,
    val currentUserId: String
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow("ALL")
    val selectedFilter: StateFlow<String> = _selectedFilter.asStateFlow()

    private val _optimisticAdded = MutableStateFlow<Set<String>>(emptySet())
    private val _optimisticRemoved = MutableStateFlow<Set<String>>(emptySet())
    private val inFlightIds = HashSet<String>()

    val savedMessagesState: StateFlow<UiState<List<SavedMessage>>> =
        savedRepo.observeSavedMessages(currentUserId)
            .map<List<SavedMessage>, UiState<List<SavedMessage>>> { list ->
                UiState.Success(list)
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(UiState.Error(unwrapFirestoreMessage(fe ?: error, "Failed to load Saved Messages")))
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, UiState.Loading)

    val savedIds: StateFlow<Set<String>> = combine(
        savedMessagesState,
        _optimisticAdded,
        _optimisticRemoved
    ) { state, added, removed ->
        val remoteIds = (state as? UiState.Success)?.data?.map { it.id }?.toSet().orEmpty()
        (remoteIds + added) - removed
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val savedCount: StateFlow<Int> = savedIds
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: String) {
        _selectedFilter.value = filter
    }

    fun isBookmarkIdSaved(chatId: String, messageId: String): Boolean {
        return savedIds.value.contains(SavedMessagesRepository.bookmarkIdFor(chatId, messageId))
    }

    fun toggleBookmark(
        message: Message,
        chatTitle: String,
        chatType: ChatType,
        onResult: (Result<Boolean>) -> Unit = {}
    ) {
        val bookmarkId = SavedMessagesRepository.bookmarkIdFor(message.chatId, message.id)
        if (!inFlightIds.add(bookmarkId)) return

        val wasSaved = savedIds.value.contains(bookmarkId)
        if (wasSaved) {
            _optimisticRemoved.value = _optimisticRemoved.value + bookmarkId
            _optimisticAdded.value = _optimisticAdded.value - bookmarkId
        } else {
            _optimisticAdded.value = _optimisticAdded.value + bookmarkId
            _optimisticRemoved.value = _optimisticRemoved.value - bookmarkId
        }

        viewModelScope.launch {
            val result = savedRepo.toggleBookmark(
                message = message,
                chatTitle = chatTitle,
                chatType = chatType
            )
            inFlightIds.remove(bookmarkId)
            _optimisticAdded.value = _optimisticAdded.value - bookmarkId
            _optimisticRemoved.value = _optimisticRemoved.value - bookmarkId
            onResult(result)
        }
    }

    fun isPostSaved(postId: String): Boolean {
        return savedIds.value.contains(SavedMessagesRepository.postBookmarkIdFor(postId))
    }

    fun togglePostBookmark(
        post: FeedPost,
        onResult: (Result<Boolean>) -> Unit = {}
    ) {
        val bookmarkId = SavedMessagesRepository.postBookmarkIdFor(post.id)
        if (!inFlightIds.add(bookmarkId)) return

        val wasSaved = savedIds.value.contains(bookmarkId)
        if (wasSaved) {
            _optimisticRemoved.value = _optimisticRemoved.value + bookmarkId
            _optimisticAdded.value = _optimisticAdded.value - bookmarkId
        } else {
            _optimisticAdded.value = _optimisticAdded.value + bookmarkId
            _optimisticRemoved.value = _optimisticRemoved.value - bookmarkId
        }

        viewModelScope.launch {
            val result = savedRepo.togglePostBookmark(post)
            inFlightIds.remove(bookmarkId)
            _optimisticAdded.value = _optimisticAdded.value - bookmarkId
            _optimisticRemoved.value = _optimisticRemoved.value - bookmarkId
            onResult(result)
        }
    }

    fun removeSaved(
        bookmarkId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!inFlightIds.add(bookmarkId)) return
        _optimisticRemoved.value = _optimisticRemoved.value + bookmarkId
        _optimisticAdded.value = _optimisticAdded.value - bookmarkId

        viewModelScope.launch {
            val result = savedRepo.removeSavedMessage(bookmarkId)
            inFlightIds.remove(bookmarkId)
            _optimisticRemoved.value = _optimisticRemoved.value - bookmarkId
            onResult(result)
        }
    }
}
