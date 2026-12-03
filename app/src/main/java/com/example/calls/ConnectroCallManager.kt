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
import java.util.concurrent.ConcurrentHashMap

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

    private val _eglContext = MutableStateFlow<EglBase.Context?>(null)
    val eglContextFlow: StateFlow<EglBase.Context?> = _eglContext.asStateFlow()

    val eglContext: EglBase.Context?
        get() = _eglContext.value ?: webRtcClient?.eglContext

    private var callDocListener: ListenerRegistration? = null
    private var candidatesListener: ListenerRegistration? = null
    private var webRtcClient: WebRtcAudioClient? = null
    private var ringtonePlayer: MediaPlayer? = null
    private var timerJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private val seenCandidateIds = HashSet<String>()
    private val bufferedCandidates = mutableListOf<Triple<String, Int, String>>()
    private val candidateLock = Any()
    private val handledCallIds = ConcurrentHashMap.newKeySet<String>()
    private val cancelledCallIds = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var appContextRef: Context? = null

    fun onAppForegroundChanged(inForeground: Boolean, context: Context? = null) {
        if (context != null) {
            appContextRef = context.applicationContext
        }
        _isAppInForeground.value = inForeground
        val ctx = appContextRef ?: return
        val cur = _activeCall.value ?: return
        if (cur.isIncoming && cur.status == CallStatus.RINGING) {
            if (!inForeground) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    stopRingtoneAndVibration(ctx)
                }
                CallForegroundService.startIncoming(ctx)
            } else if (cur.isMinimizedInApp && !isDeviceLockedOrScreenOff(ctx)) {
                CallForegroundService.stop(ctx)
                if (ringtonePlayer == null) {
                    startRingtoneAndVibration(ctx)
                }
            }
        } else if (!inForeground && cur.status == CallStatus.ACCEPTED) {
            CallForegroundService.startOngoing(ctx)
        }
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

        val client = WebRtcAudioClient(
            context = appContext,
            isVideo = isVideo,
            onLocalVideoTrack = { track -> _localVideoTrack.value = track },
            onRemoteVideoTrack = { track -> _remoteVideoTrack.value = track },
            onCameraFacingChanged = { isFront ->
                _activeCall.value = _activeCall.value?.copy(isFrontCamera = isFront)
            },
            onIceStateMessage = { msg ->
                _activeCall.value = _activeCall.value?.copy(errorMessage = msg)
            }
        )
        webRtcClient = client
        _eglContext.value = client.eglContext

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

        client.createOffer(
            onIceCandidate = { candidate ->
                if (!cancelledCallIds.contains(callId)) {
                    writeIceCandidate(appContext, callId, currentUser.uid, candidate)
                }
            },
            onOfferCreated = { offerSdp ->
                scope.launch {
                    if (cancelledCallIds.contains(callId) || _activeCall.value?.callId != callId) {
                        return@launch
                    }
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
                            "offerSdp" to offerSdp.take(29_500),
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
                        if (cancelledCallIds.contains(callId) || _activeCall.value?.callId != callId) {
                            db.collection("calls").document(callId).update(
                                mapOf(
                                    "status" to CallStatus.ENDED.name,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                            return@launch
                        }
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
                endCall(appContext)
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

        if (cancelledCallIds.contains(call.callId)) return
        val current = _activeCall.value
        if (current != null && current.status in listOf(CallStatus.RINGING, CallStatus.ACCEPTED)) {
            return
        }
        if (!handledCallIds.add(call.callId)) return

        val appContext = context.applicationContext
        appContextRef = appContext
        val showBannerOnlyInApp = _isAppInForeground.value && !isDeviceLockedOrScreenOff(appContext)
        val isVideo = call.offerSdp.contains("m=video", ignoreCase = true)

        synchronized(candidateLock) {
            seenCandidateIds.clear()
            bufferedCandidates.clear()
        }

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

        attachSignalingListeners(appContext, call.callId, currentUserId, isIncoming = true)
        startRingingTimeout(appContext, call.callId, isCaller = false)

        if (showBannerOnlyInApp) {
            // In-app floating banner only (no duplicate OS heads-up call notification)
            startRingtoneAndVibration(appContext)
        } else {
            acquireBriefWakeLock(appContext)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                startRingtoneAndVibration(appContext)
            }
            CallForegroundService.startIncoming(appContext)
            openCallActivity(appContext)
        }
    }

    private fun acquireBriefWakeLock(context: Context) {
        try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            @Suppress("DEPRECATION")
            val wl = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "connectro:incoming_call_wake"
            )
            wl.setReferenceCounted(false)
            wl.acquire(5_000L)
        } catch (_: Exception) {}
    }

    fun onCallSnapshotUpdated(context: Context, call: VoiceCall, currentUserId: String) {
        val current = _activeCall.value ?: return
        if (current.callId != call.callId) return
        val status = CallStatus.safeValueOf(call.status)
        val appContext = context.applicationContext
        when (status) {
            CallStatus.DECLINED, CallStatus.ENDED, CallStatus.MISSED -> {
                cancelledCallIds.add(call.callId)
                cleanupInternal(appContext)
            }
            CallStatus.ACCEPTED -> {
                // If another signed-in device of the callee answered while this device is still ringing without WebRTC, dismiss locally
                if (current.isIncoming && current.status == CallStatus.RINGING && webRtcClient == null && call.calleeUid == currentUserId) {
                    cleanupInternal(appContext)
                }
            }
            CallStatus.RINGING -> {}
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

        val client = WebRtcAudioClient(
            context = appContext,
            isVideo = state.isVideo,
            onLocalVideoTrack = { track -> _localVideoTrack.value = track },
            onRemoteVideoTrack = { track -> _remoteVideoTrack.value = track },
            onCameraFacingChanged = { isFront ->
                _activeCall.value = _activeCall.value?.copy(isFrontCamera = isFront)
            },
            onIceStateMessage = { msg ->
                _activeCall.value = _activeCall.value?.copy(errorMessage = msg)
            }
        )
        webRtcClient = client
        _eglContext.value = client.eglContext

        _activeCall.value = state.copy(
            status = CallStatus.ACCEPTED,
            isMinimizedInApp = false,
            errorMessage = null
        )

        client.acceptOffer(
            offerSdp = state.offerSdp,
            onIceCandidate = { candidate ->
                if (!cancelledCallIds.contains(state.callId)) {
                    writeIceCandidate(appContext, state.callId, myUid, candidate)
                }
            },
            onAnswerCreated = { answerSdp ->
                scope.launch {
                    if (cancelledCallIds.contains(state.callId) || _activeCall.value?.callId != state.callId) {
                        return@launch
                    }
                    try {
                        val db = FirestoreProvider.getInstance(appContext)
                        db.collection("calls").document(state.callId).update(
                            mapOf(
                                "status" to CallStatus.ACCEPTED.name,
                                "answerSdp" to answerSdp.take(29_500),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        CallForegroundService.startOngoing(appContext)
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
                endCall(appContext)
            },
            onError = { err ->
                _activeCall.value = _activeCall.value?.copy(errorMessage = err)
            }
        )

        // Flush any ICE candidates received from caller while phone was ringing!
        val earlyCandidates = synchronized(candidateLock) {
            val copy = bufferedCandidates.toList()
            bufferedCandidates.clear()
            copy
        }
        for ((sdpMid, mLine, cand) in earlyCandidates) {
            client.addRemoteIceCandidate(sdpMid, mLine, cand)
        }
    }

    fun declineIncomingCall(context: Context) {
        val state = _activeCall.value
        val appContext = context.applicationContext
        if (state != null) {
            cancelledCallIds.add(state.callId)
        }
        cleanupInternal(appContext)
        if (state != null) {
            pushTerminalCallStatus(appContext, state.callId, CallStatus.DECLINED.name)
        }
    }

    fun endCall(context: Context) {
        val state = _activeCall.value ?: return
        val appContext = context.applicationContext
        cancelledCallIds.add(state.callId)
        val finalStatus = if (state.status == CallStatus.RINGING && state.isIncoming) {
            CallStatus.DECLINED.name
        } else {
            CallStatus.ENDED.name
        }
        // Immediately close UI, ringtone, service & clear active call so hanging up NEVER lags or freezes!
        cleanupInternal(appContext)
        pushTerminalCallStatus(appContext, state.callId, finalStatus)
    }

    private fun pushTerminalCallStatus(appContext: Context, callId: String, finalStatus: String) {
        scope.launch {
            val ref = FirestoreProvider.getInstance(appContext).collection("calls").document(callId)
            val updateMap = mapOf(
                "status" to finalStatus,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            try {
                ref.update(updateMap).await()
            } catch (_: Exception) {
                // Retry once shortly in case set() from startOutgoingCall was still in-flight
                delay(450L)
                try {
                    ref.update(updateMap).await()
                } catch (_: Exception) {}
            }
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
        try {
            context.startActivity(intent)
        } catch (_: Exception) {}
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
        var sawRemoteDoc = false
        callDocListener = db.collection("calls").document(callId)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                if (!snap.exists()) {
                    if (sawRemoteDoc) {
                        cancelledCallIds.add(callId)
                        cleanupInternal(appContext)
                    }
                    return@addSnapshotListener
                }
                sawRemoteDoc = true
                val call = snap.toObject(VoiceCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return@addSnapshotListener
                val status = CallStatus.safeValueOf(call.status)
                when (status) {
                    CallStatus.ACCEPTED -> {
                        val cur = _activeCall.value
                        if (isIncoming && cur != null && cur.callId == callId && cur.status == CallStatus.RINGING && webRtcClient == null) {
                            // Answered on another device
                            cleanupInternal(appContext)
                            return@addSnapshotListener
                        }
                        if (!isIncoming && call.answerSdp.isNotBlank()) {
                            stopRingtoneAndVibration(appContext)
                            ringTimeoutJob?.cancel()
                            if (cur != null && cur.status == CallStatus.RINGING) {
                                _activeCall.value = cur.copy(status = CallStatus.ACCEPTED, errorMessage = null)
                            }
                            webRtcClient?.setRemoteAnswer(call.answerSdp) { errMsg ->
                                _activeCall.value = _activeCall.value?.copy(errorMessage = errMsg)
                            }
                        }
                    }
                    CallStatus.DECLINED, CallStatus.ENDED, CallStatus.MISSED -> {
                        cancelledCallIds.add(callId)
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
                    val senderUid = doc.getString("senderUid").orEmpty()
                    if (senderUid == myUid || senderUid.isBlank()) continue
                    val cand = doc.getString("candidate").orEmpty()
                    if (cand.isBlank()) continue
                    val sdpMid = doc.getString("sdpMid").orEmpty()
                    val sdpMLineIndex = (doc.getLong("sdpMLineIndex") ?: 0L).toInt()

                    synchronized(candidateLock) {
                        if (!seenCandidateIds.add(doc.id)) continue
                        val client = webRtcClient
                        if (client == null) {
                            bufferedCandidates.add(Triple(sdpMid, sdpMLineIndex, cand))
                        } else {
                            client.addRemoteIceCandidate(sdpMid, sdpMLineIndex, cand)
                        }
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
                connectedAtMs = now,
                errorMessage = null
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
        synchronized(candidateLock) {
            seenCandidateIds.clear()
            bufferedCandidates.clear()
        }
        stopRingtoneAndVibration(appContext)
        _localVideoTrack.value = null
        _remoteVideoTrack.value = null
        _eglContext.value = null
        _callDurationSeconds.value = 0L
        _activeCall.value = null
        CallForegroundService.stop(appContext)

        val clientToClose = webRtcClient
        webRtcClient = null
        if (clientToClose != null) {
            scope.launch {
                // Allow Compose SurfaceViewRenderer onDispose to detach sinks cleanly before EglBase.release()
                delay(150L)
                clientToClose.close()
            }
        }
    }
}
