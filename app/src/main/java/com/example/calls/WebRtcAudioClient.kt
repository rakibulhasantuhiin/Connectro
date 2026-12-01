package com.example.calls

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.util.Log
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

class WebRtcAudioClient(context: Context) {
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

    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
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

        val factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .createPeerConnectionFactory()
        peerConnectionFactory = factory

        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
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
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(dataChannel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {}
        }) ?: throw IllegalStateException("Unable to initialize WebRTC PeerConnection")

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val source = factory.createAudioSource(constraints)
        val track = factory.createAudioTrack("connectro_audio_track", source).apply {
            setEnabled(true)
        }
        audioSource = source
        localAudioTrack = track
        pc.addTrack(track, listOf("connectro_audio_stream"))
        peerConnection = pc
    }

    fun createOffer(
        onIceCandidate: (IceCandidate) -> Unit,
        onOfferCreated: (String) -> Unit,
        onIceConnected: () -> Unit,
        onConnectionClosed: () -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            initializeAudioMode(speakerOn = false)
            setupPeerConnection(onIceCandidate, onIceConnected, onConnectionClosed)
            val sdpConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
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
                    onError(err ?: "Failed to create voice call offer")
                }
                override fun onSetFailure(err: String?) {}
            }, sdpConstraints)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Failed to initialize voice call")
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
            initializeAudioMode(speakerOn = false)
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
            onError(e.localizedMessage ?: "Failed to answer voice call")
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
        try {
            localAudioTrack?.dispose()
            audioSource?.dispose()
            peerConnection?.close()
            peerConnection?.dispose()
            peerConnectionFactory?.dispose()
            audioDeviceModule?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error closing WebRTC resources", e)
        } finally {
            localAudioTrack = null
            audioSource = null
            peerConnection = null
            peerConnectionFactory = null
            audioDeviceModule = null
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
