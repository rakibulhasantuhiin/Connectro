package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.StoryRepository
import com.example.data.UserRepository
import com.example.data.VerificationAndAdminRepository
import com.example.data.unwrapFirestoreMessage
import com.example.model.Block
import com.example.model.FollowRequest
import com.example.model.Story
import com.example.model.StoryReaction
import com.example.model.StoryReactionType
import com.example.model.StoryView
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SocialViewModel(
    private val userRepo: UserRepository,
    private val chatRepo: ChatRepository,
    private val storyRepo: StoryRepository,
    private val verifRepo: VerificationAndAdminRepository,
    val currentUserId: String
) : ViewModel() {

    private val _searchResults = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Loading)
    val searchResults: StateFlow<UiState<List<UserProfile>>> = _searchResults.asStateFlow()

    private var cachedDiscoverableUsers: List<UserProfile>? = null
    private var lastSubmittedQuery: String = ""

    val myVerificationRequest: StateFlow<VerificationRequest?> = verifRepo.observeMyVerificationRequest(currentUserId)
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val blockedUsers: StateFlow<List<Block>> = userRepo.observeBlockedUsers(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedProfile = MutableStateFlow<UiState<UserProfile?>>(UiState.Loading)
    val selectedProfile: StateFlow<UiState<UserProfile?>> = _selectedProfile.asStateFlow()

    private val _relationshipStatus = MutableStateFlow("NONE")
    val relationshipStatus: StateFlow<String> = _relationshipStatus.asStateFlow()

    private val _followersList = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Loading)
    val followersList: StateFlow<UiState<List<UserProfile>>> = _followersList.asStateFlow()

    private val _followingList = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Loading)
    val followingList: StateFlow<UiState<List<UserProfile>>> = _followingList.asStateFlow()

    private val _storyViewers = MutableStateFlow<List<StoryView>>(emptyList())
    val storyViewers: StateFlow<List<StoryView>> = _storyViewers.asStateFlow()

    private val _storyReactions = MutableStateFlow<List<StoryReaction>>(emptyList())
    val storyReactions: StateFlow<List<StoryReaction>> = _storyReactions.asStateFlow()

    private val _myStoryReaction = MutableStateFlow<StoryReactionType?>(null)
    val myStoryReaction: StateFlow<StoryReactionType?> = _myStoryReaction.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _phoneContacts = MutableStateFlow<List<UserProfile>>(emptyList())
    val phoneContacts: StateFlow<List<UserProfile>> = _phoneContacts.asStateFlow()

    init {
        refreshDiscoverableUsers(force = true)
    }

    fun syncPhoneContacts(context: android.content.Context) {
        viewModelScope.launch {
            try {
                val list = userRepo.getRegisteredContactsByPhone(context)
                _phoneContacts.value = list
            } catch (_: Exception) {}
        }
    }

    private fun filterUsersLocally(all: List<UserProfile>, query: String): List<UserProfile> {
        val trimmed = query.trim().lowercase().removePrefix("@")
        return if (trimmed.isBlank()) {
            all
        } else {
            all.filter {
                it.displayNameLower.contains(trimmed) ||
                    it.username.contains(trimmed) ||
                    it.uid.lowercase() == trimmed
            }
        }
    }

    fun searchUsers(query: String) {
        lastSubmittedQuery = query
        val cached = cachedDiscoverableUsers
        if (cached != null) {
            _searchResults.value = UiState.Success(filterUsersLocally(cached, query))
            return
        }
        refreshDiscoverableUsers(force = false)
    }

    fun refreshDiscoverableUsers(force: Boolean = true) {
        viewModelScope.launch {
            if (cachedDiscoverableUsers == null) {
                _searchResults.value = UiState.Loading
            } else if (!force) {
                return@launch
            }
            userRepo.searchDiscoverableUsers("", currentUserId)
                .onSuccess { allUsers ->
                    cachedDiscoverableUsers = allUsers
                    _searchResults.value = UiState.Success(filterUsersLocally(allUsers, lastSubmittedQuery))
                }
                .onFailure {
                    if (cachedDiscoverableUsers == null) {
                        _searchResults.value = UiState.Error(it.message ?: "Failed to load people")
                    }
                }
        }
    }

    fun loadUserProfile(targetUid: String) {
        viewModelScope.launch {
            _selectedProfile.value = UiState.Loading
            userRepo.getUser(targetUid)
                .onSuccess { profile ->
                    _selectedProfile.value = UiState.Success(profile)
                    if (profile != null && targetUid != currentUserId) {
                        _relationshipStatus.value = userRepo.getRelationshipStatus(currentUserId, targetUid)
                    }
                }
                .onFailure { _selectedProfile.value = UiState.Error(it.message ?: "Failed to load profile") }
        }
    }

    fun toggleFollow(currentUser: UserProfile, target: UserProfile) {
        viewModelScope.launch {
            when (_relationshipStatus.value) {
                "FOLLOWING" -> {
                    userRepo.unfollowUser(target.uid)
                        .onSuccess {
                            _relationshipStatus.value = "NONE"
                            loadUserProfile(target.uid)
                        }
                        .onFailure { _feedbackMessage.value = it.message }
                }
                "REQUESTED" -> {
                    userRepo.cancelFollowRequest(target.uid)
                        .onSuccess { _relationshipStatus.value = "NONE" }
                        .onFailure { _feedbackMessage.value = it.message }
                }
                else -> {
                    userRepo.followOrRequestUser(currentUser, target)
                        .onSuccess { status ->
                            _relationshipStatus.value = status
                            loadUserProfile(target.uid)
                        }
                        .onFailure { _feedbackMessage.value = it.message }
                }
            }
        }
    }

    fun loadConnections(targetUid: String, isPublic: Boolean) {
        viewModelScope.launch {
            _followersList.value = UiState.Loading
            _followingList.value = UiState.Loading
            userRepo.getFollowers(targetUid, currentUserId, isPublic)
                .onSuccess { _followersList.value = UiState.Success(it) }
                .onFailure { _followersList.value = UiState.Error(it.message ?: "Restricted") }
            userRepo.getFollowing(targetUid, currentUserId, isPublic)
                .onSuccess { _followingList.value = UiState.Success(it) }
                .onFailure { _followingList.value = UiState.Error(it.message ?: "Restricted") }
        }
    }

    fun respondFollowRequest(req: FollowRequest, accept: Boolean, currentUser: UserProfile) {
        viewModelScope.launch {
            userRepo.respondToFollowRequest(req, accept, currentUser)
                .onSuccess {
                    _feedbackMessage.value = if (accept) "Accepted @${req.fromUsername}" else "Declined request"
                }
                .onFailure { _feedbackMessage.value = it.message }
        }
    }

    fun unblockUser(blockedUid: String) {
        viewModelScope.launch {
            userRepo.unblockUser(blockedUid)
                .onSuccess { _feedbackMessage.value = "User unblocked" }
                .onFailure { _feedbackMessage.value = it.message }
        }
    }

    fun blockUser(target: UserProfile) {
        viewModelScope.launch {
            userRepo.blockUser(target)
                .onSuccess { _feedbackMessage.value = "@${target.username} blocked" }
                .onFailure { _feedbackMessage.value = it.message }
        }
    }

    fun reportUser(target: UserProfile, reason: String, details: String) {
        viewModelScope.launch {
            chatRepo.reportUser(target.uid, target.username, reason, details)
                .onSuccess { _feedbackMessage.value = "Report submitted for admin review" }
                .onFailure { _feedbackMessage.value = it.message }
        }
    }

    fun submitVerification(user: UserProfile, category: String, reason: String, refLink: String) {
        viewModelScope.launch {
            verifRepo.submitVerificationRequest(user, category, reason, refLink)
                .onSuccess { _feedbackMessage.value = "Verification request submitted" }
                .onFailure { _feedbackMessage.value = it.message }
        }
    }

    fun recordStoryView(story: Story, viewer: UserProfile) {
        viewModelScope.launch {
            storyRepo.recordStoryView(story, viewer)
        }
    }

    fun loadStoryViewers(storyId: String) {
        viewModelScope.launch {
            storyRepo.getStoryViewers(storyId)
                .onSuccess { _storyViewers.value = it }
            storyRepo.getStoryReactions(storyId)
                .onSuccess { _storyReactions.value = it }
        }
    }

    fun loadMyStoryReaction(storyId: String) {
        viewModelScope.launch {
            _myStoryReaction.value = storyRepo.getMyStoryReaction(storyId)
        }
    }

    fun reactToStory(
        story: Story,
        reactor: UserProfile,
        reactionType: StoryReactionType,
        onComplete: (StoryReactionType?) -> Unit = {}
    ) {
        val previous = _myStoryReaction.value
        _myStoryReaction.value = if (previous == reactionType) null else reactionType
        viewModelScope.launch {
            storyRepo.reactToStory(story, reactor, reactionType)
                .onSuccess { resultType ->
                    _myStoryReaction.value = resultType
                    onComplete(resultType)
                }
                .onFailure {
                    _myStoryReaction.value = previous
                    _feedbackMessage.value = it.message
                }
        }
    }

    fun replyToStory(
        story: Story,
        sender: UserProfile,
        replyText: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            chatRepo.sendStoryReply(story, sender, replyText)
                .onSuccess { chatId -> onSuccess(chatId) }
                .onFailure { onError(it.message ?: "Failed to send reply") }
        }
    }

    fun deleteStory(storyId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            storyRepo.deleteStory(storyId)
                .onSuccess { onDeleted() }
                .onFailure { _feedbackMessage.value = it.message }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }
}
