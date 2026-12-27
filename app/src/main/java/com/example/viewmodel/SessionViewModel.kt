package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserRepository
import com.example.data.UsernameGenerator
import com.example.data.unwrapFirestoreMessage
import com.example.model.AccountPrivacy
import com.example.model.AppNotification
import com.example.model.FollowRequest
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class SessionViewModel(
    private val userRepo: UserRepository,
    val currentUserId: String
) : ViewModel() {

    val sessionId: String = UUID.randomUUID().toString().take(16)
    private var heartbeatJob: Job? = null

    val userState: StateFlow<UiState<UserProfile?>> = userRepo.observeUser(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load user profile")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val notificationsState: StateFlow<UiState<List<AppNotification>>> = userRepo.observeNotifications(currentUserId)
        .map<List<AppNotification>, UiState<List<AppNotification>>> { UiState.Success(it) }
        .catch { error ->
            emit(UiState.Error(unwrapFirestoreMessage(error, "Failed to load notifications")))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val incomingFollowRequests: StateFlow<List<FollowRequest>> = userRepo.observeIncomingFollowRequests(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _usernameAvailable = MutableStateFlow<Boolean?>(null)
    val usernameAvailable: StateFlow<Boolean?> = _usernameAvailable.asStateFlow()

    private val _usernameCheckMessage = MutableStateFlow<String?>(null)
    val usernameCheckMessage: StateFlow<String?> = _usernameCheckMessage.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _savingProfile = MutableStateFlow(false)
    val savingProfile: StateFlow<Boolean> = _savingProfile.asStateFlow()

    private val _profileError = MutableStateFlow<String?>(null)
    val profileError: StateFlow<String?> = _profileError.asStateFlow()

    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            val firebaseUser = Firebase.auth.currentUser
            if (firebaseUser != null && firebaseUser.uid == currentUserId) {
                userRepo.ensureUserBootstrap(firebaseUser)
                _isAdmin.value = userRepo.checkIsAdmin(currentUserId)
                refreshSuggestions(firebaseUser.displayName)
            }
        }
    }

    fun refreshSuggestions(displayName: String?) {
        _suggestions.value = UsernameGenerator.generateSuggestions(displayName, currentUserId)
    }

    fun checkUsername(raw: String) {
        val normalized = UsernameGenerator.normalize(raw)
        val validation = UsernameGenerator.validate(normalized)
        if (validation != null) {
            _usernameAvailable.value = false
            _usernameCheckMessage.value = validation
            checkJob?.cancel()
            return
        }
        _usernameAvailable.value = null
        _usernameCheckMessage.value = "Checking availability..."
        checkJob?.cancel()
        checkJob = viewModelScope.launch {
            delay(300L)
            userRepo.isUsernameAvailable(normalized, currentUserId)
                .onSuccess { available ->
                    _usernameAvailable.value = available
                    _usernameCheckMessage.value = if (available) {
                        "@$normalized is available!"
                    } else {
                        "@$normalized is already taken. Try another or pick a suggestion."
                    }
                }
                .onFailure { err ->
                    _usernameAvailable.value = null
                    _usernameCheckMessage.value = err.message ?: "Unable to verify username"
                }
        }
    }

    fun saveProfile(
        displayName: String,
        username: String,
        oldUsername: String,
        birthDay: Int = 1,
        birthMonth: Int = 1,
        birthYear: Int,
        bio: String,
        avatarData: String,
        privacy: AccountPrivacy,
        isBanned: Boolean,
        phoneNumber: String = "",
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _savingProfile.value = true
            _profileError.value = null
            userRepo.saveProfileAndReserveUsername(
                displayName = displayName,
                newUsername = username,
                oldUsername = oldUsername,
                birthDay = birthDay,
                birthMonth = birthMonth,
                birthYear = birthYear,
                bio = bio,
                avatarData = avatarData,
                privacy = privacy,
                isBanned = isBanned,
                phoneNumber = phoneNumber
            ).onSuccess {
                _savingProfile.value = false
                onSuccess()
            }.onFailure { err ->
                _savingProfile.value = false
                _profileError.value = err.message ?: "Failed to save profile"
            }
        }
    }

    fun updateAccountPrivacy(privacy: AccountPrivacy, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            _profileError.value = null
            val res = userRepo.updateAccountPrivacy(privacy)
            res.onFailure { err ->
                _profileError.value = err.message ?: "Failed to update account privacy"
            }
            onResult(res)
        }
    }

    fun updateCoverPhoto(coverData: String, onResult: (Result<Unit>) -> Unit = {}) {
        viewModelScope.launch {
            _profileError.value = null
            val res = userRepo.updateCoverPhoto(coverData)
            res.onFailure { err ->
                _profileError.value = err.message ?: "Failed to update cover photo"
            }
            onResult(res)
        }
    }

    fun startPresenceHeartbeat() {
        if (heartbeatJob?.isActive == true) return
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                val profile = (userState.value as? UiState.Success)?.data
                userRepo.updatePresence(
                    online = true,
                    sessionId = sessionId,
                    knownBanned = profile?.banned == true
                )
                delay(600_000L)
            }
        }
    }

    fun stopPresenceHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        viewModelScope.launch {
            val profile = (userState.value as? UiState.Success)?.data
            userRepo.updatePresence(
                online = false,
                sessionId = sessionId,
                knownBanned = profile?.banned == true,
                knownActiveSessionId = profile?.activeSessionId.orEmpty()
            )
        }
    }

    suspend fun markOfflineBeforeSignOut() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        val profile = (userState.value as? UiState.Success)?.data
        userRepo.updatePresence(
            online = false,
            sessionId = sessionId,
            knownBanned = profile?.banned == true,
            knownActiveSessionId = profile?.activeSessionId.orEmpty(),
            force = true
        )
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            userRepo.markNotificationRead(id)
        }
    }

    fun deleteMyAccount(username: String, onDeleted: () -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            heartbeatJob?.cancel()
            userRepo.deleteAccount(username)
                .onSuccess { onDeleted() }
                .onFailure { onError(it.message ?: "Re-authenticate with Google before deleting your account.") }
        }
    }

    fun clearProfileError() {
        _profileError.value = null
    }
}
