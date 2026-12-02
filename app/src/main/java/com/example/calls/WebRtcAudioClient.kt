package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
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

class WebRtcAudioClient(
    context: Context,
    private val isVideo: Boolean = false,
    private val onLocalVideoTrack: (VideoTrack?) -> Unit = {},
    private val onRemoteVideoTrack: (VideoTrack?) -> Unit = {},
    private val onCameraFacingChanged: (Boolean) -> Unit = {},
    private val onIceStateMessage: (String?) -> Unit = {}
) {
    companion object {
        private const val TAG = "WebRtcAudioClient"
        private const val TARGET_WIDTH = 1920
        private const val TARGET_HEIGHT = 1080
        private const val TARGET_FPS = 30
        private const val MAX_VIDEO_BITRATE_BPS = 2_500_000
        private const val MIN_VIDEO_BITRATE_BPS = 300_000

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

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        return listOf(
            // Global STUN servers
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:openrelay.metered.ca:80").createIceServer(),
            // Free TURN relay servers (UDP, TCP, and TLS on 80/443) for Mobile Data / CGNAT / Firewalls
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:80")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:80?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer(),
            PeerConnection.IceServer.builder("turns:openrelay.metered.ca:443?transport=tcp")
                .setUsername("openrelayproject")
                .setPassword("openrelayproject")
                .createIceServer()
        )
    }

    private fun handleRemoteVideoTrack(track: VideoTrack?) {
        if (!isVideo || closed || track == null) return
        val id = try { track.id() } catch (_: Exception) { "" }
        if (id.isNotBlank() && id == lastRemoteVideoTrackId) return
        lastRemoteVideoTrackId = id
        try {
            track.setEnabled(true)
        } catch (_: Exception) {}
        onRemoteVideoTrack(track)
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
                // Keep VP8 + standard Baseline H264 for rock-solid Android <-> Web interoperability
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, false))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
        }
        val factory = factoryBuilder.createPeerConnectionFactory()
        peerConnectionFactory = factory

        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            candidateNetworkPolicy = PeerConnection.CandidateNetworkPolicy.ALL
            iceCandidatePoolSize = 8
        }

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE state -> $newState")
                when (newState) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        onIceStateMessage(null)
                        onIceConnected()
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        onIceStateMessage("Network unstable, reconnecting...")
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        onIceStateMessage("Poor network connection, retrying relay...")
                    }
                    PeerConnection.IceConnectionState.CLOSED -> onConnectionClosed()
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
        pc.addTrack(track, listOf(streamId))

        if (isVideo && egl != null) {
            setupLocalVideoTrack(factory, pc, egl, streamId)
        }

        peerConnection = pc
    }

    private fun chooseBestCaptureProfile(
        enumerator: CameraEnumerator,
        deviceName: String
    ): Triple<Int, Int, Int> {
        return try {
            val formats = enumerator.getSupportedFormats(deviceName).orEmpty()
            if (formats.isEmpty()) return Triple(1280, 720, 30)

            // Prefer 1080p (Full HD), fallback to 720p HD, then closest landscape 16:9/4:3 resolution
            val best = formats.minByOrNull { fmt ->
                val pixels = fmt.width * fmt.height
                val targetPixels = TARGET_WIDTH * TARGET_HEIGHT
                val penalty = if (fmt.width <= TARGET_WIDTH && fmt.height <= TARGET_HEIGHT) {
                    abs(targetPixels - pixels)
                } else {
                    abs(pixels - targetPixels) + 4_000_000
                }
                penalty
            } ?: return Triple(1280, 720, 30)

            val maxFps = (best.framerate.max / 1000).coerceIn(15, TARGET_FPS)
            Triple(best.width, best.height, maxFps)
        } catch (_: Exception) {
            Triple(1280, 720, 30)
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
                Log.w(TAG, "No camera device found on this device")
                ensureVideoRecvOnlyTransceiver(pc)
                onLocalVideoTrack(null)
                return
            }

            val capturer = enumerator.createCapturer(selectedName, null)
            if (capturer == null) {
                Log.w(TAG, "Could not create camera capturer for $selectedName")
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
                    capturer.startCapture(1280, 720, 30)
                } catch (_: Exception) {
                    capturer.startCapture(640, 480, 30)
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
                params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
                for (enc in params.encodings) {
                    enc.maxBitrateBps = MAX_VIDEO_BITRATE_BPS
                    enc.minBitrateBps = MIN_VIDEO_BITRATE_BPS
                    enc.maxFramerate = TARGET_FPS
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
                    pc.setLocalDescription(object : SdpObserver {
                        override fun onCreateSuccess(p0: SessionDescription?) {}
                        override fun onSetSuccess() {
                            onOfferCreated(desc.description)
                        }

                        override fun onCreateFailure(err: String?) {}
                        override fun onSetFailure(err: String?) {
                            onError(err ?: "Failed to set local offer SDP")
                        }
                    }, desc)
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
                            pc.setLocalDescription(object : SdpObserver {
                                override fun onCreateSuccess(p0: SessionDescription?) {}
                                override fun onSetSuccess() {
                                    onAnswerCreated(answerDesc.description)
                                }

                                override fun onCreateFailure(err: String?) {}
                                override fun onSetFailure(err: String?) {
                                    onError(err ?: "Failed to apply local answer SDP")
                                }
                            }, answerDesc)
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
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Failed to answer call")
        }
    }

    fun setRemoteAnswer(answerSdp: String, onError: (String) -> Unit) {
        val pc = peerConnection ?: return
        if (remoteDescriptionSet || closed || answerSdp.isBlank()) return
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) {}
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushPendingCandidates()
            }

            override fun onCreateFailure(err: String?) {}
            override fun onSetFailure(err: String?) {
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

    fun close() {
        if (closed) return
        closed = true
        onLocalVideoTrack(null)
        onRemoteVideoTrack(null)
        try {
            try {
                videoCapturer?.stopCapture()
            } catch (_: Exception) {}
            try {
                peerConnection?.close()
            } catch (_: Exception) {}
            try {
                videoCapturer?.dispose()
            } catch (_: Exception) {}
            try {
                surfaceTextureHelper?.dispose()
            } catch (_: Exception) {}
            try {
                localVideoTrack?.dispose()
            } catch (_: Exception) {}
            try {
                videoSource?.dispose()
            } catch (_: Exception) {}
            try {
                localAudioTrack?.dispose()
            } catch (_: Exception) {}
            try {
                audioSource?.dispose()
            } catch (_: Exception) {}
            try {
                peerConnection?.dispose()
            } catch (_: Exception) {}
            try {
                peerConnectionFactory?.dispose()
            } catch (_: Exception) {}
            try {
                audioDeviceModule?.release()
            } catch (_: Exception) {}
            try {
                eglBase?.release()
            } catch (_: Exception) {}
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
