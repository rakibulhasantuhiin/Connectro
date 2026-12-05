package com.example.viewmodel

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ChatRepository
import com.example.data.LocalCacheStore
import com.example.data.StoryRepository
import com.example.data.UserRepository
import com.example.data.VerificationAndAdminRepository
import com.example.model.Block
import com.example.model.FollowRequest
import com.example.model.Story
import com.example.model.StoryReaction
import com.example.model.StoryReactionType
import com.example.model.StoryView
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VerificationRequest
import com.example.notifications.ConnectroLiveSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SocialViewModel(
    private val userRepo: UserRepository,
    private val chatRepo: ChatRepository,
    private val storyRepo: StoryRepository,
    private val verifRepo: VerificationAndAdminRepository,
    val currentUserId: String,
    appContext: Context? = null
) : ViewModel() {

    private val localCache = appContext?.let { LocalCacheStore(it, currentUserId) }
    private val _searchResults = MutableStateFlow<UiState<List<UserProfile>>>(UiState.Loading)
    val searchResults: StateFlow<UiState<List<UserProfile>>> = _searchResults.asStateFlow()

    private var cachedDiscoverableUsers: List<UserProfile>? = null
    private var directoryCacheFresh: Boolean = false
    private var lastSubmittedQuery: String = ""
    private var searchLookupJob: Job? = null
    private var profileObserveJob: Job? = null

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

    private val _phoneContactsSyncing = MutableStateFlow(false)
    val phoneContactsSyncing: StateFlow<Boolean> = _phoneContactsSyncing.asStateFlow()

    private val _phoneContactsError = MutableStateFlow<String?>(null)
    val phoneContactsError: StateFlow<String?> = _phoneContactsError.asStateFlow()

    private val _phoneContactsSyncedOnce = MutableStateFlow(false)
    val phoneContactsSyncedOnce: StateFlow<Boolean> = _phoneContactsSyncedOnce.asStateFlow()

    init {
        val (diskUsers, isFresh) = localCache?.loadDirectoryCache() ?: (emptyList<UserProfile>() to false)
        if (diskUsers.isNotEmpty()) {
            cachedDiscoverableUsers = diskUsers
            directoryCacheFresh = isFresh
            _searchResults.value = UiState.Success(filterUsersLocally(diskUsers, lastSubmittedQuery))
        }
        if (!isFresh) {
            refreshDiscoverableUsers(force = false)
        }
        if (appContext != null) {
            val appCtx = appContext.applicationContext
            viewModelScope.launch {
                ConnectroLiveSyncManager.phoneContactsRefreshSignal.collect { signal ->
                    if (signal > 0L) {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            appCtx,
                            Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            syncPhoneContacts(appCtx)
                        }
                    }
                }
            }
        }
    }

    fun syncPhoneContacts(context: android.content.Context) {
        viewModelScope.launch {
            _phoneContactsSyncing.value = true
            _phoneContactsError.value = null
            userRepo.getRegisteredContactsByPhone(context)
                .onSuccess { list ->
                    _phoneContacts.value = list
                    _phoneContactsSyncedOnce.value = true
                    ConnectroLiveSyncManager.refreshContactWatchers(context, currentUserId)
                }
                .onFailure { err ->
                    _phoneContactsError.value = err.message ?: "Unable to sync phone contacts"
                }
            _phoneContactsSyncing.value = false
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
        searchLookupJob?.cancel()
        val cached = cachedDiscoverableUsers
        if (cached != null) {
            val localMatches = filterUsersLocally(cached, query)
            _searchResults.value = UiState.Success(localMatches)
            val clean = query.trim().lowercase().removePrefix("@")
            if (localMatches.isEmpty() && clean.length >= 3) {
                searchLookupJob = viewModelScope.launch {
                    delay(300L)
                    val remoteMatch = userRepo.findUserByExactUsername(clean, currentUserId)
                    if (remoteMatch != null) {
                        val updated = (cachedDiscoverableUsers.orEmpty() + remoteMatch)
                            .distinctBy { it.uid }
                            .sortedBy { it.displayNameLower }
                        cachedDiscoverableUsers = updated
                        if (lastSubmittedQuery == query) {
                            _searchResults.value = UiState.Success(listOf(remoteMatch))
                        }
                    }
                }
            }
            return
        }
        refreshDiscoverableUsers(force = false)
    }

    fun refreshDiscoverableUsers(force: Boolean = true) {
        viewModelScope.launch {
            if (!force && directoryCacheFresh && cachedDiscoverableUsers != null) {
                return@launch
            }
            if (cachedDiscoverableUsers == null) {
                _searchResults.value = UiState.Loading
            }
            userRepo.searchDiscoverableUsers("", currentUserId)
                .onSuccess { allUsers ->
                    cachedDiscoverableUsers = allUsers
                    directoryCacheFresh = true
                    _searchResults.value = UiState.Success(filterUsersLocally(allUsers, lastSubmittedQuery))
                    launch(Dispatchers.IO) { localCache?.saveDirectoryCache(allUsers) }
                }
                .onFailure {
                    if (cachedDiscoverableUsers == null) {
                        _searchResults.value = UiState.Error(it.message ?: "Failed to load people")
                    }
                }
        }
    }

    fun loadUserProfile(targetUid: String) {
        profileObserveJob?.cancel()
        _selectedProfile.value = UiState.Loading
        profileObserveJob = viewModelScope.launch {
            if (targetUid != currentUserId) {
                launch {
                    _relationshipStatus.value = userRepo.getRelationshipStatus(currentUserId, targetUid)
                }
            }
            userRepo.observeUser(targetUid)
                .catch { err ->
                    _selectedProfile.value = UiState.Error(err.message ?: "Failed to load profile")
                }
                .collect { profile ->
                    _selectedProfile.value = UiState.Success(profile)
                }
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
        _myStoryReaction.value = reactionType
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
