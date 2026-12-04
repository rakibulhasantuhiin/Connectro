package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.VerificationAndAdminRepository
import com.example.model.AdminDashboardMetrics
import com.example.model.AdminLog
import com.example.model.AdminUserRow
import com.example.model.RtcRelayConfig
import com.example.model.UiState
import com.example.model.UserReport
import com.example.model.VerificationRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminViewModel(
    private val adminRepo: VerificationAndAdminRepository
) : ViewModel() {

    private val _dashboardState = MutableStateFlow<UiState<AdminDashboardMetrics>>(UiState.Loading)
    val dashboardState: StateFlow<UiState<AdminDashboardMetrics>> = _dashboardState.asStateFlow()

    private val _usersState = MutableStateFlow<UiState<List<AdminUserRow>>>(UiState.Loading)
    val usersState: StateFlow<UiState<List<AdminUserRow>>> = _usersState.asStateFlow()

    private val _verifState = MutableStateFlow<UiState<List<VerificationRequest>>>(UiState.Loading)
    val verifState: StateFlow<UiState<List<VerificationRequest>>> = _verifState.asStateFlow()

    private val _reportsState = MutableStateFlow<UiState<List<UserReport>>>(UiState.Loading)
    val reportsState: StateFlow<UiState<List<UserReport>>> = _reportsState.asStateFlow()

    private val _logsState = MutableStateFlow<UiState<List<AdminLog>>>(UiState.Loading)
    val logsState: StateFlow<UiState<List<AdminLog>>> = _logsState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _rtcConfigState = MutableStateFlow<RtcRelayConfig?>(null)
    val rtcConfigState: StateFlow<RtcRelayConfig?> = _rtcConfigState.asStateFlow()

    private var lastUserQuery = ""

    fun loadDashboard() {
        viewModelScope.launch {
            _dashboardState.value = UiState.Loading
            adminRepo.loadAdminDashboard()
                .onSuccess { _dashboardState.value = UiState.Success(it) }
                .onFailure { _dashboardState.value = UiState.Error(it.message ?: "Admin authorization required") }
        }
    }

    fun loadUsers(query: String = lastUserQuery) {
        lastUserQuery = query
        viewModelScope.launch {
            _usersState.value = UiState.Loading
            adminRepo.loadAdminUsers(query)
                .onSuccess { _usersState.value = UiState.Success(it) }
                .onFailure { _usersState.value = UiState.Error(it.message ?: "Failed to load users") }
        }
    }

    fun toggleVerifyUser(uid: String, verified: Boolean) {
        viewModelScope.launch {
            adminRepo.setUserVerified(uid, verified)
                .onSuccess {
                    _actionMessage.value = if (verified) "User verified" else "Verification removed"
                    loadUsers()
                    loadDashboard()
                }
                .onFailure { _actionMessage.value = it.message }
        }
    }

    fun toggleBanUser(uid: String, banned: Boolean) {
        viewModelScope.launch {
            adminRepo.setUserBanned(uid, banned)
                .onSuccess {
                    _actionMessage.value = if (banned) "User banned" else "User unbanned"
                    loadUsers()
                    loadDashboard()
                }
                .onFailure { _actionMessage.value = it.message }
        }
    }

    fun loadVerificationRequests() {
        viewModelScope.launch {
            _verifState.value = UiState.Loading
            adminRepo.loadVerificationRequests()
                .onSuccess { _verifState.value = UiState.Success(it) }
                .onFailure { _verifState.value = UiState.Error(it.message ?: "Failed to load requests") }
        }
    }

    fun reviewVerification(req: VerificationRequest, approve: Boolean, note: String) {
        viewModelScope.launch {
            adminRepo.reviewVerificationRequest(req, approve, note)
                .onSuccess {
                    _actionMessage.value = if (approve) "Approved @${req.username}" else "Rejected @${req.username}"
                    loadVerificationRequests()
                    loadDashboard()
                }
                .onFailure { _actionMessage.value = it.message }
        }
    }

    fun loadReportsAndLogs() {
        viewModelScope.launch {
            _reportsState.value = UiState.Loading
            _logsState.value = UiState.Loading
            adminRepo.loadUserReports()
                .onSuccess { _reportsState.value = UiState.Success(it) }
                .onFailure { _reportsState.value = UiState.Error(it.message ?: "Failed to load reports") }
            adminRepo.loadAdminLogs()
                .onSuccess { _logsState.value = UiState.Success(it) }
                .onFailure { _logsState.value = UiState.Error(it.message ?: "Failed to load logs") }
        }
    }

    fun resolveReport(report: UserReport, status: String, actionNote: String, banUser: Boolean) {
        viewModelScope.launch {
            adminRepo.resolveReport(report, status, actionNote, banUser)
                .onSuccess {
                    _actionMessage.value = "Report marked $status"
                    loadReportsAndLogs()
                    loadDashboard()
                }
                .onFailure { _actionMessage.value = it.message }
        }
    }

    fun publishAppRelease(
        versionCode: Long,
        versionName: String,
        title: String,
        changelog: String,
        downloadUrl: String,
        mandatory: Boolean,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            adminRepo.publishAppRelease(
                versionCode = versionCode,
                versionName = versionName,
                title = title,
                changelog = changelog,
                downloadUrl = downloadUrl,
                mandatory = mandatory
            ).onSuccess {
                _actionMessage.value = "Update v$versionName pushed to all devices!"
                onSuccess()
            }.onFailure {
                _actionMessage.value = it.message ?: "Failed to publish app update"
            }
        }
    }

    fun loadRtcRelayConfig() {
        viewModelScope.launch {
            adminRepo.loadRtcRelayConfig()
                .onSuccess { _rtcConfigState.value = it }
                .onFailure { _actionMessage.value = it.message ?: "Failed to load TURN relay settings" }
        }
    }

    fun saveRtcRelayConfig(
        meteredDomain: String,
        meteredApiKey: String,
        turnUrls: String,
        turnUsername: String,
        turnCredential: String,
        forceRelay: Boolean,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            adminRepo.saveRtcRelayConfig(
                meteredDomain = meteredDomain,
                meteredApiKey = meteredApiKey,
                turnUrls = turnUrls,
                turnUsername = turnUsername,
                turnCredential = turnCredential,
                forceRelay = forceRelay
            ).onSuccess {
                _actionMessage.value = "Cross-network TURN relay updated for all devices!"
                loadRtcRelayConfig()
                onSuccess()
            }.onFailure {
                _actionMessage.value = it.message ?: "Failed to save TURN relay settings"
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }
}
