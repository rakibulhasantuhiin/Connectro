package com.example.calls

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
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
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

class WebRtcAudioClient(
    context: Context,
    private val isVideo: Boolean = false,
    private val onLocalVideoTrack: (VideoTrack?) -> Unit = {},
    private val onRemoteVideoTrack: (VideoTrack?) -> Unit = {},
    private val onCameraFacingChanged: (Boolean) -> Unit = {}
) {
    companion object {
        private const val TAG = "WebRtcAudioClient"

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
            audioManager.isSpeakerphoneOn = speakerOn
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
            audioManager.isSpeakerphoneOn = speakerOn
        } catch (_: Exception) {}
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

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.services.mozilla.com:3478").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            tcpCandidatePolicy = PeerConnection.TcpCandidatePolicy.ENABLED
            iceCandidatePoolSize = 5
        }

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                when (newState) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> onIceConnected()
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
                    onRemoteVideoTrack(stream.videoTracks.first())
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                if (!isVideo || closed) return
                val track = receiver?.track()
                if (track is VideoTrack) {
                    track.setEnabled(true)
                    onRemoteVideoTrack(track)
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
            Log.w(TAG, "Camera permission missing, continuing video call in receive-only camera mode")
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
                onLocalVideoTrack(null)
                return
            }

            val capturer = enumerator.createCapturer(selectedName, null)
            if (capturer == null) {
                Log.w(TAG, "Could not create camera capturer for $selectedName")
                onLocalVideoTrack(null)
                return
            }

            val textureHelper = SurfaceTextureHelper.create("ConnectroCaptureThread", egl.eglBaseContext)
            val vSource = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(textureHelper, appContext, vSource.capturerObserver)
            capturer.startCapture(640, 480, 30)

            val vTrack = factory.createVideoTrack("connectro_video_track", vSource).apply {
                setEnabled(true)
            }

            videoCapturer = capturer
            surfaceTextureHelper = textureHelper
            videoSource = vSource
            localVideoTrack = vTrack

            pc.addTrack(vTrack, listOf(streamId))
            onCameraFacingChanged(isFront)
            onLocalVideoTrack(vTrack)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start local camera capture; continuing audio+remote video", e)
            onLocalVideoTrack(null)
        }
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
            peerConnection?.close()
            peerConnection?.dispose()
            videoCapturer?.dispose()
            surfaceTextureHelper?.dispose()
            localVideoTrack?.dispose()
            videoSource?.dispose()
            localAudioTrack?.dispose()
            audioSource?.dispose()
            peerConnectionFactory?.dispose()
            audioDeviceModule?.release()
            eglBase?.release()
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
                audioManager.mode = previousAudioMode
                audioManager.isSpeakerphoneOn = previousSpeakerOn
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                }
            } catch (_: Exception) {}
            audioFocusRequest = null
        }
    }
}
