package com.example.calls

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.MainActivity
import com.example.data.ChatRepository
import com.example.data.FirestoreProvider
import com.example.model.CallStatus
import com.example.model.UserProfile
import com.example.model.VoiceCall
import com.example.notifications.ConnectroNotificationManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.webrtc.EglBase
import org.webrtc.VideoTrack
import java.util.UUID

data class ActiveCallUiState(
    val callId: String,
    val chatId: String,
    val peerUid: String,
    val peerName: String,
    val peerUsername: String,
    val peerAvatar: String,
    val peerVerified: Boolean,
    val isIncoming: Boolean,
    val status: CallStatus,
    val isVideo: Boolean = false,
    val isCameraOn: Boolean = true,
    val isFrontCamera: Boolean = true,
    val offerSdp: String = "",
    val connectedAtMs: Long? = null,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isMinimizedInApp: Boolean = false,
    val errorMessage: String? = null
)

object ConnectroCallManager {
    private const val TAG = "ConnectroCallManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

    private val _callDurationSeconds = MutableStateFlow(0L)
    val callDurationSeconds: StateFlow<Long> = _callDurationSeconds.asStateFlow()

    private val _isAppInForeground = MutableStateFlow(false)
    val isAppInForeground: StateFlow<Boolean> = _isAppInForeground.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    val eglContext: EglBase.Context?
        get() = webRtcClient?.eglContext

    private var callDocListener: ListenerRegistration? = null
    private var candidatesListener: ListenerRegistration? = null
    private var webRtcClient: WebRtcAudioClient? = null
    private var ringtonePlayer: MediaPlayer? = null
    private var timerJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private val seenCandidateIds = HashSet<String>()
    private val handledCallIds = HashSet<String>()

    fun onAppForegroundChanged(inForeground: Boolean) {
        _isAppInForeground.value = inForeground
    }

    fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val locked = km?.isKeyguardLocked == true
        val interactive = pm?.isInteractive ?: true
        return locked || !interactive
    }

    fun startOutgoingCall(
        context: Context,
        currentUser: UserProfile,
        targetUser: UserProfile,
        chatId: String = "",
        isVideo: Boolean = false
    ) {
        val existing = _activeCall.value
        if (existing != null && existing.status in listOf(CallStatus.RINGING, CallStatus.ACCEPTED)) {
            openCallActivity(context)
            return
        }

        val appContext = context.applicationContext
        cleanupInternal(appContext)

        val resolvedChatId = chatId.ifBlank {
            val sorted = listOf(currentUser.uid, targetUser.uid).sorted()
            "dm_${sorted[0].take(40)}_${sorted[1].take(40)}"
        }
        val callId = "call_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        handledCallIds.add(callId)

        _activeCall.value = ActiveCallUiState(
            callId = callId,
            chatId = resolvedChatId,
            peerUid = targetUser.uid,
            peerName = targetUser.displayName.ifBlank { "Connectro User" },
            peerUsername = targetUser.username,
            peerAvatar = targetUser.avatarData,
            peerVerified = targetUser.verified,
            isIncoming = false,
            status = CallStatus.RINGING,
            isVideo = isVideo,
            isCameraOn = isVideo,
            isFrontCamera = true,
            isSpeakerOn = isVideo,
            isMinimizedInApp = false
        )

        val client = WebRtcAudioClient(
            context = appContext,
            isVideo = isVideo,
            onLocalVideoTrack = { track -> _localVideoTrack.value = track },
            onRemoteVideoTrack = { track -> _remoteVideoTrack.value = track },
            onCameraFacingChanged = { isFront ->
                _activeCall.value = _activeCall.value?.copy(isFrontCamera = isFront)
            }
        )
        webRtcClient = client

        client.createOffer(
            onIceCandidate = { candidate ->
                writeIceCandidate(appContext, callId, currentUser.uid, candidate)
            },
            onOfferCreated = { offerSdp ->
                scope.launch {
                    try {
                        val db = FirestoreProvider.getInstance(appContext)
                        val payload = mutableMapOf<String, Any>(
                            "callId" to callId,
                            "chatId" to resolvedChatId,
                            "callerUid" to currentUser.uid,
                            "callerName" to currentUser.displayName.ifBlank { "Connectro User" }.take(80),
                            "callerUsername" to currentUser.username.take(30),
                            "callerVerified" to currentUser.verified,
                            "calleeUid" to targetUser.uid,
                            "calleeName" to targetUser.displayName.ifBlank { "Connectro User" }.take(80),
                            "calleeUsername" to targetUser.username.take(30),
                            "calleeVerified" to targetUser.verified,
                            "memberUids" to listOf(currentUser.uid, targetUser.uid),
                            "status" to CallStatus.RINGING.name,
                            "offerSdp" to offerSdp.take(28_000),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (currentUser.avatarData.isNotBlank()) {
                            payload["callerAvatar"] = currentUser.avatarData.take(160_000)
                        }
                        if (targetUser.avatarData.isNotBlank()) {
                            payload["calleeAvatar"] = targetUser.avatarData.take(160_000)
                        }
                        db.collection("calls").document(callId).set(payload).await()
                        attachSignalingListeners(appContext, callId, currentUser.uid, isIncoming = false)
                        startRingingTimeout(appContext, callId, isCaller = true)
                        CallForegroundService.startOngoing(appContext)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to create call doc", e)
                        _activeCall.value = _activeCall.value?.copy(errorMessage = e.localizedMessage ?: "Call setup failed")
                        delay(1500L)
                        cleanupInternal(appContext)
                    }
                }
            },
            onIceConnected = {
                markConnected(appContext)
            },
            onConnectionClosed = {
                scope.launch { endCall(appContext) }
            },
            onError = { msg ->
                _activeCall.value = _activeCall.value?.copy(errorMessage = msg)
            }
        )

        openCallActivity(appContext)
    }

    fun onIncomingCallReceived(context: Context, call: VoiceCall, currentUserId: String) {
        if (call.callId.isBlank() || call.calleeUid != currentUserId) return
        if (CallStatus.safeValueOf(call.status) != CallStatus.RINGING) return

        val createdMs = call.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        if (System.currentTimeMillis() - createdMs > 55_000L) return

        if (handledCallIds.contains(call.callId)) return
        val current = _activeCall.value
        if (current != null && current.status in listOf(CallStatus.RINGING, CallStatus.ACCEPTED)) {
            return
        }

        handledCallIds.add(call.callId)
        val appContext = context.applicationContext
        val showBannerOnlyInApp = _isAppInForeground.value && !isDeviceLockedOrScreenOff(appContext)
        val isVideo = call.offerSdp.contains("m=video", ignoreCase = true)

        _activeCall.value = ActiveCallUiState(
            callId = call.callId,
            chatId = call.chatId,
            peerUid = call.callerUid,
            peerName = call.callerName.ifBlank { "Connectro User" },
            peerUsername = call.callerUsername,
            peerAvatar = call.callerAvatar,
            peerVerified = call.callerVerified,
            isIncoming = true,
            status = CallStatus.RINGING,
            isVideo = isVideo,
            isCameraOn = isVideo,
            isFrontCamera = true,
            isSpeakerOn = isVideo,
            offerSdp = call.offerSdp,
            isMinimizedInApp = showBannerOnlyInApp
        )

        startRingtoneAndVibration(appContext)
        attachSignalingListeners(appContext, call.callId, currentUserId, isIncoming = true)
        startRingingTimeout(appContext, call.callId, isCaller = false)

        // Start foreground call banner/fullScreenIntent notification when outside Connectro or screen locked/off
        CallForegroundService.startIncoming(appContext)
        if (!showBannerOnlyInApp) {
            openCallActivity(appContext)
        }
    }

    fun acceptIncomingCall(context: Context) {
        val state = _activeCall.value ?: return
        if (!state.isIncoming || state.status != CallStatus.RINGING) return
        val myUid = Firebase.auth.currentUser?.uid ?: return
        val appContext = context.applicationContext

        stopRingtoneAndVibration(appContext)
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null

        _activeCall.value = state.copy(
            status = CallStatus.ACCEPTED,
            isMinimizedInApp = false,
            errorMessage = null
        )

        val client = WebRtcAudioClient(
            context = appContext,
            isVideo = state.isVideo,
            onLocalVideoTrack = { track -> _localVideoTrack.value = track },
            onRemoteVideoTrack = { track -> _remoteVideoTrack.value = track },
            onCameraFacingChanged = { isFront ->
                _activeCall.value = _activeCall.value?.copy(isFrontCamera = isFront)
            }
        )
        webRtcClient = client

        client.acceptOffer(
            offerSdp = state.offerSdp,
            onIceCandidate = { candidate ->
                writeIceCandidate(appContext, state.callId, myUid, candidate)
            },
            onAnswerCreated = { answerSdp ->
                scope.launch {
                    try {
                        val db = FirestoreProvider.getInstance(appContext)
                        db.collection("calls").document(state.callId).update(
                            mapOf(
                                "status" to CallStatus.ACCEPTED.name,
                                "answerSdp" to answerSdp.take(28_000),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        CallForegroundService.startOngoing(appContext)
                        markConnected(appContext)
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to publish answer SDP", e)
                        _activeCall.value = _activeCall.value?.copy(errorMessage = e.localizedMessage)
                    }
                }
            },
            onIceConnected = {
                markConnected(appContext)
            },
            onConnectionClosed = {
                scope.launch { endCall(appContext) }
            },
            onError = { err ->
                _activeCall.value = _activeCall.value?.copy(errorMessage = err)
            }
        )
    }

    fun declineIncomingCall(context: Context) {
        val state = _activeCall.value ?: return
        val appContext = context.applicationContext
        stopRingtoneAndVibration(appContext)
        scope.launch {
            try {
                FirestoreProvider.getInstance(appContext)
                    .collection("calls").document(state.callId)
                    .update(
                        mapOf(
                            "status" to CallStatus.DECLINED.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            } catch (_: Exception) {}
            cleanupInternal(appContext)
        }
    }

    fun endCall(context: Context) {
        val state = _activeCall.value
        val appContext = context.applicationContext
        stopRingtoneAndVibration(appContext)
        if (state == null) {
            cleanupInternal(appContext)
            return
        }
        val finalStatus = if (state.status == CallStatus.RINGING && state.isIncoming) {
            CallStatus.DECLINED.name
        } else {
            CallStatus.ENDED.name
        }
        scope.launch {
            try {
                FirestoreProvider.getInstance(appContext)
                    .collection("calls").document(state.callId)
                    .update(
                        mapOf(
                            "status" to finalStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            } catch (_: Exception) {}
            cleanupInternal(appContext)
        }
    }

    fun toggleMute(context: Context) {
        val cur = _activeCall.value ?: return
        val nextMuted = !cur.isMuted
        webRtcClient?.setMuted(nextMuted)
        _activeCall.value = cur.copy(isMuted = nextMuted)
        if (cur.status == CallStatus.ACCEPTED) {
            CallForegroundService.startOngoing(context.applicationContext)
        }
    }

    fun toggleSpeaker(context: Context) {
        val cur = _activeCall.value ?: return
        val nextSpeaker = !cur.isSpeakerOn
        webRtcClient?.setSpeakerphone(nextSpeaker)
        _activeCall.value = cur.copy(isSpeakerOn = nextSpeaker)
    }

    fun toggleCamera() {
        val cur = _activeCall.value ?: return
        if (!cur.isVideo) return
        val nextCameraOn = !cur.isCameraOn
        webRtcClient?.setVideoEnabled(nextCameraOn)
        _activeCall.value = cur.copy(isCameraOn = nextCameraOn)
    }

    fun switchCamera() {
        val cur = _activeCall.value ?: return
        if (!cur.isVideo) return
        webRtcClient?.switchCamera()
    }

    fun setMinimizedInApp(minimized: Boolean) {
        val cur = _activeCall.value ?: return
        _activeCall.value = cur.copy(isMinimizedInApp = minimized)
    }

    fun openCallActivity(context: Context, autoAccept: Boolean = false) {
        val state = _activeCall.value ?: return
        _activeCall.value = state.copy(isMinimizedInApp = false)
        val intent = Intent(context, CallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(CallActivity.EXTRA_AUTO_ACCEPT, autoAccept)
        }
        context.startActivity(intent)
    }

    fun openChatForActiveCall(context: Context) {
        val state = _activeCall.value ?: return
        _activeCall.value = state.copy(isMinimizedInApp = true)
        scope.launch {
            val chatId = if (state.chatId.isNotBlank()) {
                val res = ChatRepository(context.applicationContext).getOrCreateDirectChat(state.peerUid)
                res.getOrDefault(state.chatId)
            } else {
                ChatRepository(context.applicationContext).getOrCreateDirectChat(state.peerUid).getOrNull().orEmpty()
            }
            if (chatId.isNotBlank()) {
                val mainIntent = Intent(context.applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(ConnectroNotificationManager.EXTRA_OPEN_CHAT_ID, chatId)
                }
                context.applicationContext.startActivity(mainIntent)
            }
        }
    }

    private fun attachSignalingListeners(
        appContext: Context,
        callId: String,
        myUid: String,
        isIncoming: Boolean
    ) {
        val db = FirestoreProvider.getInstance(appContext)
        callDocListener?.remove()
        callDocListener = db.collection("calls").document(callId)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null || !snap.exists()) return@addSnapshotListener
                val call = snap.toObject(VoiceCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@addSnapshotListener
                val status = CallStatus.safeValueOf(call.status)
                when (status) {
                    CallStatus.ACCEPTED -> {
                        if (!isIncoming && call.answerSdp.isNotBlank()) {
                            stopRingtoneAndVibration(appContext)
                            ringTimeoutJob?.cancel()
                            webRtcClient?.setRemoteAnswer(call.answerSdp) { errMsg ->
                                _activeCall.value = _activeCall.value?.copy(errorMessage = errMsg)
                            }
                            markConnected(appContext)
                        }
                    }
                    CallStatus.DECLINED, CallStatus.ENDED, CallStatus.MISSED -> {
                        cleanupInternal(appContext)
                    }
                    CallStatus.RINGING -> {}
                }
            }

        candidatesListener?.remove()
        candidatesListener = db.collection("calls").document(callId)
            .collection("candidates")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                for (doc in snap.documents) {
                    if (!seenCandidateIds.add(doc.id)) continue
                    val senderUid = doc.getString("senderUid").orEmpty()
                    if (senderUid == myUid || senderUid.isBlank()) continue
                    val sdpMid = doc.getString("sdpMid").orEmpty()
                    val sdpMLineIndex = (doc.getLong("sdpMLineIndex") ?: 0L).toInt()
                    val cand = doc.getString("candidate").orEmpty()
                    if (cand.isNotBlank()) {
                        webRtcClient?.addRemoteIceCandidate(sdpMid, sdpMLineIndex, cand)
                    }
                }
            }
    }

    private fun writeIceCandidate(
        appContext: Context,
        callId: String,
        senderUid: String,
        candidate: org.webrtc.IceCandidate
    ) {
        scope.launch {
            try {
                val candId = "ice_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
                FirestoreProvider.getInstance(appContext)
                    .collection("calls").document(callId)
                    .collection("candidates").document(candId)
                    .set(
                        mapOf(
                            "senderUid" to senderUid,
                            "sdpMid" to (candidate.sdpMid ?: "0").take(64),
                            "sdpMLineIndex" to candidate.sdpMLineIndex.coerceIn(0, 32),
                            "candidate" to candidate.sdp.take(2000),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            } catch (_: Exception) {}
        }
    }

    private fun markConnected(appContext: Context) {
        val cur = _activeCall.value ?: return
        if (cur.connectedAtMs == null) {
            val now = System.currentTimeMillis()
            _activeCall.value = cur.copy(
                status = CallStatus.ACCEPTED,
                connectedAtMs = now
            )
            startCallTimer(now)
            CallForegroundService.startOngoing(appContext)
        }
    }

    private fun startCallTimer(connectedAtMs: Long) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                _callDurationSeconds.value = ((System.currentTimeMillis() - connectedAtMs) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    private fun startRingingTimeout(appContext: Context, callId: String, isCaller: Boolean) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = scope.launch {
            delay(45_000L)
            val cur = _activeCall.value
            if (cur != null && cur.callId == callId && cur.status == CallStatus.RINGING) {
                if (isCaller) {
                    try {
                        FirestoreProvider.getInstance(appContext)
                            .collection("calls").document(callId)
                            .update(
                                mapOf(
                                    "status" to CallStatus.MISSED.name,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                    } catch (_: Exception) {}
                }
                cleanupInternal(appContext)
            }
        }
    }

    private fun startRingtoneAndVibration(context: Context) {
        stopRingtoneAndVibration(context)
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                ringtonePlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            }
        } catch (_: Exception) {}
        try {
            val pattern = longArrayOf(0L, 650L, 650L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(pattern, 0)
                }
            }
        } catch (_: Exception) {}
    }

    private fun stopRingtoneAndVibration(context: Context) {
        try {
            ringtonePlayer?.stop()
            ringtonePlayer?.release()
        } catch (_: Exception) {
            try { ringtonePlayer?.release() } catch (_: Exception) {}
        }
        ringtonePlayer = null
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.cancel()
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.cancel()
            }
        } catch (_: Exception) {}
    }

    private fun cleanupInternal(appContext: Context) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        timerJob?.cancel()
        timerJob = null
        callDocListener?.remove()
        callDocListener = null
        candidatesListener?.remove()
        candidatesListener = null
        seenCandidateIds.clear()
        stopRingtoneAndVibration(appContext)
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        webRtcClient?.close()
        webRtcClient = null
        _callDurationSeconds.value = 0L
        _activeCall.value = null
        CallForegroundService.stop(appContext)
    }
}
