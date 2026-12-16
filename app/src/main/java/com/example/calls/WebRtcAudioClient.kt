package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsCollectorCallback
import org.webrtc.RTCStatsReport
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.math.abs
import kotlin.math.roundToInt

enum class NetworkQualityLevel {
    EXCELLENT,
    GOOD,
    FAIR,
    POOR
}

data class CallNetworkQuality(
    val level: NetworkQualityLevel,
    val rttMs: Int?,
    val packetLossPct: Double?,
    val usingRelay: Boolean
)

class WebRtcAudioClient(
    context: Context,
    private val isVideo: Boolean = false,
    private val iceConfig: ResolvedIceConfig = ResolvedIceConfig(
        iceServers = RtcIceServerProvider.defaultStunServers(),
        hasTurnRelay = false,
        forceRelay = false
    ),
    private val isLowDataNetwork: Boolean = false,
    private val onLocalVideoTrack: (VideoTrack?) -> Unit = {},
    private val onRemoteVideoTrack: (VideoTrack?) -> Unit = {},
    private val onCameraFacingChanged: (Boolean) -> Unit = {},
    private val onIceStateMessage: (String?) -> Unit = {},
    private val onIceRestartNeeded: () -> Unit = {},
    private val onNetworkQuality: (CallNetworkQuality?) -> Unit = {}
) {
    companion object {
        private const val TAG = "WebRtcAudioClient"
        private const val WIFI_TARGET_WIDTH = 1280
        private const val WIFI_TARGET_HEIGHT = 720
        private const val WIFI_TARGET_FPS = 30
        private const val WIFI_MAX_VIDEO_BITRATE_BPS = 1_250_000

        private const val MOBILE_TARGET_WIDTH = 854
        private const val MOBILE_TARGET_HEIGHT = 480
        private const val MOBILE_TARGET_FPS = 24
        private const val MOBILE_MAX_VIDEO_BITRATE_BPS = 550_000

        private const val MIN_VIDEO_BITRATE_BPS = 80_000
        private const val AUDIO_MAX_BITRATE_BPS = 48_000

        @Volatile
        private var factoryInitialized = false
        private val initLock = Any()

        private fun ensureFactoryInitialized(appContext: Context) {
            if (factoryInitialized) return
            synchronized(initLock) {
                if (factoryInitialized) return
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                factoryInitialized = true
            }
        }
    }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var eglBase: EglBase? = if (isVideo) EglBase.create() else null
    val eglContext: EglBase.Context? get() = eglBase?.eglBaseContext

    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerOn: Boolean = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var lastRemoteVideoTrackId: String? = null
    private var lastRemoteVideoTrackRef: VideoTrack? = null
    private var lastAppliedAnswerSdp: String? = null

    private var lastRtcConfig: PeerConnection.RTCConfiguration? = null
    private var checkingTimeoutRunnable: Runnable? = null
    private var disconnectRestartRunnable: Runnable? = null
    private var iceRestartAttempts = 0
    private var statsRunnable: Runnable? = null
    private var prevInboundLost = 0L
    private var prevInboundReceived = 0L
    private var lastReportedQuality: CallNetworkQuality? = null
    @Volatile
    private var currentIceState: PeerConnection.IceConnectionState? = null

    @Volatile
    private var remoteDescriptionSet = false

    @Volatile
    private var closed = false

    fun initializeAudioMode(speakerOn: Boolean = false) {
        try {
            previousAudioMode = audioManager.mode
            previousSpeakerOn = audioManager.isSpeakerphoneOn
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .build()
                audioFocusRequest = req
                audioManager.requestAudioFocus(req)
            }
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
            setSpeakerphone(speakerOn)
        } catch (e: Exception) {
            Log.w(TAG, "Audio mode setup failed", e)
        }
    }

    fun setMuted(muted: Boolean) {
        try {
            localAudioTrack?.setEnabled(!muted)
        } catch (_: Exception) {}
    }

    fun setSpeakerphone(speakerOn: Boolean) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speakerOn) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val device = audioManager.availableCommunicationDevices
                    .firstOrNull { it.type == targetType }
                if (device != null) {
                    audioManager.setCommunicationDevice(device)
                } else if (!speakerOn) {
                    audioManager.clearCommunicationDevice()
                }
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (e: Exception) {
            Log.w(TAG, "Speaker routing update failed", e)
        }
    }

    fun setVideoEnabled(enabled: Boolean) {
        try {
            localVideoTrack?.setEnabled(enabled)
        } catch (_: Exception) {}
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        try {
            capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                    onCameraFacingChanged(isFrontCamera)
                }

                override fun onCameraSwitchError(errorDescription: String?) {
                    Log.w(TAG, "Switch camera failed: $errorDescription")
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "Switch camera exception", e)
        }
    }

    private fun cancelCheckingTimer() {
        checkingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        checkingTimeoutRunnable = null
    }

    private fun scheduleCheckingRestart(delayMs: Long = 6_500L) {
        cancelCheckingTimer()
        val task = Runnable {
            if (closed) return@Runnable
            val state = peerConnection?.iceConnectionState()
            if (state == PeerConnection.IceConnectionState.NEW ||
                state == PeerConnection.IceConnectionState.CHECKING
            ) {
                if (iceRestartAttempts < 5) {
                    iceRestartAttempts++
                    if (iceRestartAttempts >= 2 && iceConfig.hasTurnRelay) {
                        try {
                            lastRtcConfig?.let { cfg ->
                                cfg.iceTransportsType = PeerConnection.IceTransportsType.RELAY
                                peerConnection?.setConfiguration(cfg)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to switch RTCConfiguration to RELAY", e)
                        }
                    }
                    onIceStateMessage(
                        if (iceConfig.hasTurnRelay) "Cross-network route slow, switching relay..."
                        else "Retrying cross-network route..."
                    )
                    onIceRestartNeeded()
                }
            }
        }
        checkingTimeoutRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun cancelDisconnectRestartTimer() {
        disconnectRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        disconnectRestartRunnable = null
    }

    private fun scheduleDisconnectRestart(delayMs: Long = 3_200L) {
        cancelDisconnectRestartTimer()
        val task = Runnable {
            if (closed) return@Runnable
            val state = peerConnection?.iceConnectionState()
            if (state == PeerConnection.IceConnectionState.DISCONNECTED ||
                state == PeerConnection.IceConnectionState.FAILED
            ) {
                if (iceRestartAttempts < 5) {
                    iceRestartAttempts++
                    onIceRestartNeeded()
                }
            }
        }
        disconnectRestartRunnable = task
        mainHandler.postDelayed(task, delayMs)
    }

    private fun handleRemoteVideoTrack(track: VideoTrack?) {
        if (!isVideo || closed || track == null) return
        val id = try { track.id() } catch (_: Exception) { "" }
        if (track === lastRemoteVideoTrackRef && id.isNotBlank() && id == lastRemoteVideoTrackId) return
        lastRemoteVideoTrackRef = track
        lastRemoteVideoTrackId = id
        try {
            track.setEnabled(true)
        } catch (_: Exception) {}
        onRemoteVideoTrack(track)
    }

    /**
     * Optimize Opus SDP parameters for mobile data & packet loss resilience:
     * enable in-band FEC (Forward Error Correction), keep DTX off so voice words don't clip,
     * and cap audio average bitrate to keep voice silky clear alongside video.
     */
    private fun tuneAudioSdp(sdp: String): String {
        return try {
            val lines = sdp.split("\r\n").toMutableList()
            var opusPayload: String? = null
            for (line in lines) {
                if (line.startsWith("a=rtpmap:") && line.contains("opus/48000", ignoreCase = true)) {
                    opusPayload = line.removePrefix("a=rtpmap:").substringBefore(" ").trim()
                    break
                }
            }
            if (!opusPayload.isNullOrBlank()) {
                val fmtpPrefix = "a=fmtp:$opusPayload "
                var updated = false
                for (i in lines.indices) {
                    if (lines[i].startsWith(fmtpPrefix)) {
                        var params = lines[i].removePrefix(fmtpPrefix)
                        if (!params.contains("useinbandfec")) params = "$params;useinbandfec=1"
                        if (!params.contains("usedtx")) params = "$params;usedtx=0"
                        if (!params.contains("maxaveragebitrate")) params = "$params;maxaveragebitrate=$AUDIO_MAX_BITRATE_BPS"
                        lines[i] = "$fmtpPrefix$params"
                        updated = true
                        break
                    }
                }
                if (!updated) {
                    val rtpmapIndex = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPayload ") }
                    if (rtpmapIndex >= 0) {
                        lines.add(
                            rtpmapIndex + 1,
                            "a=fmtp:$opusPayload minptime=10;useinbandfec=1;usedtx=0;maxaveragebitrate=$AUDIO_MAX_BITRATE_BPS"
                        )
                    }
                }
            }
            lines.joinToString("\r\n")
        } catch (_: Exception) {
            sdp
        }
    }

    private fun setupPeerConnection(
        onIceCandidate: (IceCandidate) -> Unit,
        onIceConnected: () -> Unit,
        onConnectionClosed: () -> Unit
    ) {
        ensureFactoryInitialized(appContext)
        val adm = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
        audioDeviceModule = adm

        val factoryBuilder = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
        val egl = eglBase
        if (isVideo && egl != null) {
            factoryBuilder
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
        }
        val factory = factoryBuilder.createPeerConnectionFactory()
        peerConnectionFactory = factory

        val rtcConfig = PeerConnection.RTCConfiguration(iceConfig.iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceTransportsType = if (iceConfig.forceRelay) {
                PeerConnection.IceTransportsType.RELAY
            } else {
                PeerConnection.IceTransportsType.ALL
            }
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            candidateNetworkPolicy = PeerConnection.CandidateNetworkPolicy.ALL
            iceCandidatePoolSize = 10
        }
        lastRtcConfig = rtcConfig

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE state -> $newState (hasTurn=${iceConfig.hasTurnRelay})")
                currentIceState = newState
                when (newState) {
                    PeerConnection.IceConnectionState.NEW,
                    PeerConnection.IceConnectionState.CHECKING -> {
                        scheduleCheckingRestart(6_500L)
                    }
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        cancelCheckingTimer()
                        cancelDisconnectRestartTimer()
                        iceRestartAttempts = 0
                        onIceStateMessage(null)
                        onIceConnected()
                        startStatsPolling()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        cancelCheckingTimer()
                        val degraded = lastReportedQuality?.copy(level = NetworkQualityLevel.POOR)
                            ?: CallNetworkQuality(NetworkQualityLevel.POOR, null, null, false)
                        lastReportedQuality = degraded
                        onNetworkQuality(degraded)
                        onIceStateMessage("Network unstable, reconnecting...")
                        scheduleDisconnectRestart(3_200L)
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        cancelCheckingTimer()
                        cancelDisconnectRestartTimer()
                        val degraded = lastReportedQuality?.copy(level = NetworkQualityLevel.POOR)
                            ?: CallNetworkQuality(NetworkQualityLevel.POOR, null, null, false)
                        lastReportedQuality = degraded
                        onNetworkQuality(degraded)
                        if (iceRestartAttempts < 5) {
                            iceRestartAttempts++
                            if (iceRestartAttempts >= 2 && iceConfig.hasTurnRelay) {
                                try {
                                    lastRtcConfig?.let { cfg ->
                                        cfg.iceTransportsType = PeerConnection.IceTransportsType.RELAY
                                        peerConnection?.setConfiguration(cfg)
                                    }
                                } catch (_: Exception) {}
                            }
                            onIceStateMessage(
                                if (iceConfig.hasTurnRelay) "Switching to relay network..."
                                else "Retrying cross-network route..."
                            )
                            onIceRestartNeeded()
                        } else {
                            onIceStateMessage(
                                if (iceConfig.hasTurnRelay) {
                                    "Network unreachable. Check internet connection."
                                } else {
                                    "Blocked by carrier NAT. Configure TURN relay in Admin Dashboard."
                                }
                            )
                        }
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        cancelCheckingTimer()
                        cancelDisconnectRestartTimer()
                        stopStatsPolling()
                        onConnectionClosed()
                    }
                    else -> {}
                }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                Log.d(TAG, "PeerConnection state -> $newState")
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        cancelCheckingTimer()
                        cancelDisconnectRestartTimer()
                        iceRestartAttempts = 0
                        onIceStateMessage(null)
                        onIceConnected()
                        startStatsPolling()
                    }
                    PeerConnection.PeerConnectionState.FAILED -> {
                        cancelCheckingTimer()
                        if (iceRestartAttempts < 5) {
                            iceRestartAttempts++
                            onIceRestartNeeded()
                        }
                    }
                    PeerConnection.PeerConnectionState.CLOSED -> {
                        cancelCheckingTimer()
                        cancelDisconnectRestartTimer()
                        onConnectionClosed()
                    }
                    else -> {}
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null && !closed) {
                    onIceCandidate(candidate)
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

            override fun onAddStream(stream: MediaStream?) {
                if (isVideo && !closed && stream != null && stream.videoTracks.isNotEmpty()) {
                    handleRemoteVideoTrack(stream.videoTracks.first())
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}

            override fun onTrack(transceiver: RtpTransceiver?) {
                if (!isVideo || closed) return
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    handleRemoteVideoTrack(track)
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                if (!isVideo || closed) return
                val track = receiver?.track()
                if (track is VideoTrack) {
                    handleRemoteVideoTrack(track)
                }
            }
        }) ?: throw IllegalStateException("Unable to initialize WebRTC PeerConnection")

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googTypingNoiseDetection", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAudioMirroring", "false"))
        }
        val source = factory.createAudioSource(constraints)
        val track = factory.createAudioTrack("connectro_audio_track", source).apply {
            setEnabled(true)
        }
        audioSource = source
        localAudioTrack = track
        val streamId = if (isVideo) "connectro_av_stream" else "connectro_audio_stream"
        val audioSender = pc.addTrack(track, listOf(streamId))
        try {
            val audioParams = audioSender.parameters
            for (enc in audioParams.encodings) {
                enc.maxBitrateBps = AUDIO_MAX_BITRATE_BPS
            }
            audioSender.parameters = audioParams
        } catch (_: Exception) {}

        if (isVideo && egl != null) {
            setupLocalVideoTrack(factory, pc, egl, streamId)
        }

        peerConnection = pc
    }

    private fun chooseBestCaptureProfile(
        enumerator: CameraEnumerator,
        deviceName: String
    ): Triple<Int, Int, Int> {
        val targetW = if (isLowDataNetwork) MOBILE_TARGET_WIDTH else WIFI_TARGET_WIDTH
        val targetH = if (isLowDataNetwork) MOBILE_TARGET_HEIGHT else WIFI_TARGET_HEIGHT
        val targetFps = if (isLowDataNetwork) MOBILE_TARGET_FPS else WIFI_TARGET_FPS
        return try {
            val formats = enumerator.getSupportedFormats(deviceName).orEmpty()
            if (formats.isEmpty()) return Triple(1280, 720, targetFps)

            val best = formats.minByOrNull { fmt ->
                val pixels = fmt.width * fmt.height
                val targetPixels = targetW * targetH
                if (fmt.width <= targetW && fmt.height <= targetH) {
                    abs(targetPixels - pixels)
                } else {
                    abs(pixels - targetPixels) + 4_000_000
                }
            } ?: return Triple(1280, 720, targetFps)

            val maxFps = (best.framerate.max / 1000).coerceIn(15, targetFps)
            Triple(best.width, best.height, maxFps)
        } catch (_: Exception) {
            Triple(1280, 720, targetFps)
        }
    }

    private fun setupLocalVideoTrack(
        factory: PeerConnectionFactory,
        pc: PeerConnection,
        egl: EglBase,
        streamId: String
    ) {
        val hasCameraPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasCameraPerm) {
            Log.w(TAG, "Camera permission missing, continuing video call in receive-only mode")
            ensureVideoRecvOnlyTransceiver(pc)
            onLocalVideoTrack(null)
            return
        }

        try {
            val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(appContext)) {
                Camera2Enumerator(appContext)
            } else {
                Camera1Enumerator(true)
            }
            val devices = enumerator.deviceNames
            var selectedName: String? = devices.firstOrNull { enumerator.isFrontFacing(it) }
            var isFront = true
            if (selectedName == null) {
                selectedName = devices.firstOrNull()
                isFront = selectedName?.let { enumerator.isFrontFacing(it) } ?: true
            }
            if (selectedName == null) {
                ensureVideoRecvOnlyTransceiver(pc)
                onLocalVideoTrack(null)
                return
            }

            val capturer = enumerator.createCapturer(selectedName, null)
            if (capturer == null) {
                ensureVideoRecvOnlyTransceiver(pc)
                onLocalVideoTrack(null)
                return
            }

            val (capW, capH, capFps) = chooseBestCaptureProfile(enumerator, selectedName)
            val textureHelper = SurfaceTextureHelper.create("ConnectroCaptureThread", egl.eglBaseContext)
            val vSource = factory.createVideoSource(capturer.isScreencast)
            vSource.adaptOutputFormat(capW, capH, capFps)
            capturer.initialize(textureHelper, appContext, vSource.capturerObserver)
            try {
                capturer.startCapture(capW, capH, capFps)
            } catch (firstErr: Exception) {
                Log.w(TAG, "Preferred capture ${capW}x${capH}@${capFps} failed, retrying 1280x720", firstErr)
                try {
                    capturer.startCapture(1280, 720, 24)
                } catch (_: Exception) {
                    capturer.startCapture(640, 480, 24)
                }
            }

            val vTrack = factory.createVideoTrack("connectro_video_track", vSource).apply {
                setEnabled(true)
            }

            videoCapturer = capturer
            surfaceTextureHelper = textureHelper
            videoSource = vSource
            localVideoTrack = vTrack

            val sender = pc.addTrack(vTrack, listOf(streamId))
            try {
                val params = sender.parameters
                params.degradationPreference = if (isLowDataNetwork) {
                    RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
                } else {
                    RtpParameters.DegradationPreference.BALANCED
                }
                val maxBps = if (isLowDataNetwork) MOBILE_MAX_VIDEO_BITRATE_BPS else WIFI_MAX_VIDEO_BITRATE_BPS
                val maxFps = if (isLowDataNetwork) MOBILE_TARGET_FPS else WIFI_TARGET_FPS
                for (enc in params.encodings) {
                    enc.maxBitrateBps = maxBps
                    enc.minBitrateBps = MIN_VIDEO_BITRATE_BPS
                    enc.maxFramerate = maxFps
                }
                sender.parameters = params
            } catch (e: Exception) {
                Log.w(TAG, "Video bitrate config skipped", e)
            }

            onCameraFacingChanged(isFront)
            onLocalVideoTrack(vTrack)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start local camera capture; continuing audio+remote video", e)
            ensureVideoRecvOnlyTransceiver(pc)
            onLocalVideoTrack(null)
        }
    }

    private fun ensureVideoRecvOnlyTransceiver(pc: PeerConnection) {
        try {
            val hasVideoTransceiver = pc.transceivers.any {
                it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO
            }
            if (!hasVideoTransceiver) {
                pc.addTransceiver(
                    MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                    RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
                )
            }
        } catch (_: Exception) {}
    }

    fun createOffer(
        onIceCandidate: (IceCandidate) -> Unit,
        onOfferCreated: (String) -> Unit,
        onIceConnected: () -> Unit,
        onConnectionClosed: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            initializeAudioMode(speakerOn = isVideo)
            setupPeerConnection(onIceCandidate, onIceConnected, onConnectionClosed)
            val sdpConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(
                    MediaConstraints.KeyValuePair(
                        "OfferToReceiveVideo",
                        if (isVideo) "true" else "false"
                    )
                )
            }
            val pc = peerConnection ?: return
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc == null || closed) return
                    val tuned = SessionDescription(desc.type, tuneAudioSdp(desc.description))
                    pc.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            onOfferCreated(tuned.description)
                        }

                        override fun onCreateFailure(err: String?) {}
                        override fun onSetFailure(err: String?) {
                            onError(err ?: "Failed to set local offer SDP")
                        }
                    }, tuned)
                }

                override fun onSetSuccess() {}
                override fun onCreateFailure(err: String?) {
                    onError(err ?: "Failed to create call offer")
                }

                override fun onSetFailure(err: String?) {}
            }, sdpConstraints)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Failed to initialize call")
        }
    }

    fun createIceRestartOffer(
        onOfferCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pc = peerConnection ?: return
        if (closed) return
        try {
            val sdpConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(
                    MediaConstraints.KeyValuePair(
                        "OfferToReceiveVideo",
                        if (isVideo) "true" else "false"
                    )
                )
            }
            pc.createOffer(object : SdpObserver {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    if (desc == null || closed) return
                    val tuned = SessionDescription(desc.type, tuneAudioSdp(desc.description))
                    pc.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            onOfferCreated(tuned.description)
                        }

                        override fun onCreateFailure(err: String?) {}
                        override fun onSetFailure(err: String?) {
                            onError(err ?: "Failed to apply ICE restart offer")
                        }
                    }, tuned)
                }

                override fun onSetSuccess() {}
                override fun onCreateFailure(err: String?) {
                    onError(err ?: "Failed to restart ICE")
                }

                override fun onSetFailure(err: String?) {}
            }, sdpConstraints)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "ICE restart failed")
        }
    }

    fun acceptOffer(
        offerSdp: String,
        onIceCandidate: (IceCandidate) -> Unit,
        onAnswerCreated: (String) -> Unit,
        onIceConnected: () -> Unit,
        onConnectionClosed: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            initializeAudioMode(speakerOn = isVideo)
            setupPeerConnection(onIceCandidate, onIceConnected, onConnectionClosed)
            applyRemoteOfferAndAnswer(offerSdp, onAnswerCreated, onError)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Failed to answer call")
        }
    }

    fun handleRemoteIceRestartOffer(
        offerSdp: String,
        onAnswerCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (closed || peerConnection == null || offerSdp.isBlank()) return
        applyRemoteOfferAndAnswer(offerSdp, onAnswerCreated, onError)
    }

    private fun applyRemoteOfferAndAnswer(
        offerSdp: String,
        onAnswerCreated: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val pc = peerConnection ?: return
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingCandidates()
                val sdpConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(
                        MediaConstraints.KeyValuePair(
                            "OfferToReceiveVideo",
                            if (isVideo) "true" else "false"
                        )
                    )
                }
                pc.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answerDesc: SessionDescription?) {
                        if (answerDesc == null || closed) return
                        val tuned = SessionDescription(answerDesc.type, tuneAudioSdp(answerDesc.description))
                        pc.setLocalDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onSetSuccess() {
                                onAnswerCreated(tuned.description)
                            }

                            override fun onCreateFailure(err: String?) {}
                            override fun onSetFailure(err: String?) {
                                onError(err ?: "Failed to apply local answer SDP")
                            }
                        }, tuned)
                    }

                    override fun onSetSuccess() {}
                    override fun onCreateFailure(err: String?) {
                        onError(err ?: "Failed to create answer SDP")
                    }

                    override fun onSetFailure(err: String?) {}
                }, sdpConstraints)
            }

            override fun onCreateFailure(err: String?) {}
            override fun onSetFailure(err: String?) {
                onError(err ?: "Failed to set remote offer SDP")
            }
        }, remoteDesc)
    }

    fun setRemoteAnswer(answerSdp: String, onError: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (closed || answerSdp.isBlank() || answerSdp == lastAppliedAnswerSdp) return
        lastAppliedAnswerSdp = answerSdp
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingCandidates()
            }

            override fun onCreateFailure(err: String?) {}
            override fun onSetFailure(err: String?) {
                lastAppliedAnswerSdp = null
                onError(err ?: "Failed to set remote answer")
            }
        }, remoteDesc)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidate: String) {
        if (closed) return
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidate)
        synchronized(pendingRemoteCandidates) {
            if (!remoteDescriptionSet) {
                pendingRemoteCandidates.add(ice)
                return
            }
        }
        try {
            peerConnection?.addIceCandidate(ice)
        } catch (_: Exception) {}
    }

    private fun flushPendingCandidates() {
        val buffered = synchronized(pendingRemoteCandidates) {
            val copy = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
            copy
        }
        for (c in buffered) {
            try {
                peerConnection?.addIceCandidate(c)
            } catch (_: Exception) {}
        }
    }

    private fun startStatsPolling() {
        if (closed || statsRunnable != null) return
        val runnable = object : Runnable {
            override fun run() {
                if (closed) return
                samplePeerConnectionStats()
                mainHandler.postDelayed(this, 2_000L)
            }
        }
        statsRunnable = runnable
        mainHandler.postDelayed(runnable, 600L)
    }

    private fun stopStatsPolling() {
        statsRunnable?.let { mainHandler.removeCallbacks(it) }
        statsRunnable = null
        prevInboundLost = 0L
        prevInboundReceived = 0L
        lastReportedQuality = null
    }

    private fun samplePeerConnectionStats() {
        val pc = peerConnection ?: return
        if (closed) return
        try {
            pc.getStats(RTCStatsCollectorCallback { report: RTCStatsReport? ->
                if (closed || report == null) return@RTCStatsCollectorCallback
                val statsMap = report.statsMap ?: return@RTCStatsCollectorCallback
                val localCandidates = mutableMapOf<String, String>()
                var nominatedRttSec: Double? = null
                var nominatedLocalId: String? = null
                var fallbackRttSec: Double? = null
                var fallbackLocalId: String? = null
                val remoteInboundRtts = mutableListOf<Double>()
                val remoteInboundLossPcts = mutableListOf<Double>()
                var totalInboundLost = 0L
                var totalInboundReceived = 0L
                var sawInbound = false

                for (stat in statsMap.values) {
                    val type = stat.type ?: continue
                    val members = stat.members ?: continue
                    when (type) {
                        "local-candidate" -> {
                            val id = stat.id
                            val candType = members["candidateType"] as? String
                            if (!id.isNullOrBlank() && !candType.isNullOrBlank()) {
                                localCandidates[id] = candType
                            }
                        }
                        "candidate-pair" -> {
                            val nominated = (members["nominated"] as? Boolean) == true
                            val state = members["state"] as? String
                            val rttSec = (members["currentRoundTripTime"] as? Number)?.toDouble()
                            val localId = members["localCandidateId"] as? String
                            if (nominated && (state == "succeeded" || state == "in-progress" || rttSec != null)) {
                                nominatedRttSec = rttSec
                                nominatedLocalId = localId
                            } else if (state == "succeeded" && fallbackRttSec == null) {
                                fallbackRttSec = rttSec
                                fallbackLocalId = localId
                            }
                        }
                        "inbound-rtp" -> {
                            val kind = (members["kind"] ?: members["mediaType"]) as? String
                            if (kind == "audio" || kind == "video") {
                                sawInbound = true
                                val lost = ((members["packetsLost"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                                val rec = ((members["packetsReceived"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                                totalInboundLost += lost
                                totalInboundReceived += rec
                            }
                        }
                        "remote-inbound-rtp" -> {
                            val rttSec = (members["roundTripTime"] as? Number)?.toDouble()
                            if (rttSec != null && rttSec.isFinite()) {
                                remoteInboundRtts.add(rttSec)
                            }
                            val fracLost = (members["fractionLost"] as? Number)?.toDouble()
                            if (fracLost != null && fracLost.isFinite()) {
                                remoteInboundLossPcts.add(fracLost * 100.0)
                            }
                        }
                    }
                }

                val activeRttSec = nominatedRttSec ?: fallbackRttSec
                val activeLocalId = nominatedLocalId ?: fallbackLocalId
                val rttMs: Int? = when {
                    activeRttSec != null && activeRttSec.isFinite() -> (activeRttSec * 1000.0).roundToInt().coerceAtLeast(1)
                    remoteInboundRtts.isNotEmpty() -> (remoteInboundRtts.average() * 1000.0).roundToInt().coerceAtLeast(1)
                    else -> null
                }
                val usingRelay = activeLocalId != null && localCandidates[activeLocalId] == "relay"

                val packetLossPct: Double? = if (sawInbound) {
                    val deltaLost = (totalInboundLost - prevInboundLost).coerceAtLeast(0L)
                    val deltaReceived = (totalInboundReceived - prevInboundReceived).coerceAtLeast(0L)
                    prevInboundLost = totalInboundLost
                    prevInboundReceived = totalInboundReceived
                    val totalDelta = deltaLost + deltaReceived
                    if (totalDelta > 0L) {
                        (((deltaLost.toDouble() / totalDelta.toDouble()) * 100.0) * 10.0).roundToInt() / 10.0
                    } else {
                        lastReportedQuality?.packetLossPct
                    }
                } else if (remoteInboundLossPcts.isNotEmpty()) {
                    ((remoteInboundLossPcts.average().coerceIn(0.0, 100.0)) * 10.0).roundToInt() / 10.0
                } else {
                    null
                }

                val iceState = currentIceState
                if (rttMs == null && packetLossPct == null &&
                    iceState != PeerConnection.IceConnectionState.DISCONNECTED &&
                    iceState != PeerConnection.IceConnectionState.FAILED
                ) {
                    return@RTCStatsCollectorCallback
                }

                val level = when {
                    iceState == PeerConnection.IceConnectionState.DISCONNECTED ||
                        iceState == PeerConnection.IceConnectionState.FAILED ||
                        (rttMs != null && rttMs >= 350) ||
                        (packetLossPct != null && packetLossPct >= 5.0) -> NetworkQualityLevel.POOR
                    (rttMs != null && rttMs >= 180) ||
                        (packetLossPct != null && packetLossPct >= 2.0) -> NetworkQualityLevel.FAIR
                    (rttMs != null && rttMs >= 90) ||
                        (packetLossPct != null && packetLossPct >= 0.5) -> NetworkQualityLevel.GOOD
                    else -> NetworkQualityLevel.EXCELLENT
                }

                val quality = CallNetworkQuality(
                    level = level,
                    rttMs = rttMs,
                    packetLossPct = packetLossPct,
                    usingRelay = usingRelay
                )
                if (quality != lastReportedQuality) {
                    lastReportedQuality = quality
                    onNetworkQuality(quality)
                }
            })
        } catch (_: Exception) {}
    }

    fun close() {
        if (closed) return
        closed = true
        cancelCheckingTimer()
        cancelDisconnectRestartTimer()
        stopStatsPolling()
        onNetworkQuality(null)
        onLocalVideoTrack(null)
        onRemoteVideoTrack(null)
        try {
            try { videoCapturer?.stopCapture() } catch (_: Exception) {}
            try { peerConnection?.close() } catch (_: Exception) {}
            try { videoCapturer?.dispose() } catch (_: Exception) {}
            try { surfaceTextureHelper?.dispose() } catch (_: Exception) {}
            try { localVideoTrack?.dispose() } catch (_: Exception) {}
            try { videoSource?.dispose() } catch (_: Exception) {}
            try { localAudioTrack?.dispose() } catch (_: Exception) {}
            try { audioSource?.dispose() } catch (_: Exception) {}
            try { peerConnection?.dispose() } catch (_: Exception) {}
            try { peerConnectionFactory?.dispose() } catch (_: Exception) {}
            try { audioDeviceModule?.release() } catch (_: Exception) {}
            try { eglBase?.release() } catch (_: Exception) {}
        } catch (e: Exception) {
            Log.w(TAG, "Error closing WebRTC resources", e)
        } finally {
            videoCapturer = null
            surfaceTextureHelper = null
            localVideoTrack = null
            videoSource = null
            localAudioTrack = null
            audioSource = null
            peerConnection = null
            peerConnectionFactory = null
            audioDeviceModule = null
            eglBase = null
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                }
                audioManager.mode = previousAudioMode
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = previousSpeakerOn
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                }
            } catch (_: Exception) {}
            audioFocusRequest = null
        }
    }
}
