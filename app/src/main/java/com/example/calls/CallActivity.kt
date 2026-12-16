package com.example.calls

import android.Manifest
import android.app.KeyguardManager
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Outline
import android.graphics.SurfaceTexture
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.CallStatus
import com.example.ui.components.AvatarView
import com.example.ui.components.NameWithBadge
import com.example.ui.theme.CobaltDark
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.ConnectroTheme
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.OnlineGreen
import org.webrtc.EglBase
import org.webrtc.EglRenderer
import org.webrtc.GlRectDrawer
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import org.webrtc.VideoTrack
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CallActivity : ComponentActivity() {
    companion object {
        const val EXTRA_AUTO_ACCEPT = "extra_auto_accept"
    }

    private var inPipMode by mutableStateOf(false)
    private var autoAcceptPending by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenWake()
        autoAcceptPending = intent?.getBooleanExtra(EXTRA_AUTO_ACCEPT, false) == true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            inPipMode = isInPictureInPictureMode
        }

        setContent {
            val callState by ConnectroCallManager.activeCall.collectAsStateWithLifecycle()
            val durationSec by ConnectroCallManager.callDurationSeconds.collectAsStateWithLifecycle()
            val localVideoTrack by ConnectroCallManager.localVideoTrack.collectAsStateWithLifecycle()
            val remoteVideoTrack by ConnectroCallManager.remoteVideoTrack.collectAsStateWithLifecycle()

            val permissionsLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions()
            ) { permissions ->
                val micGranted = permissions[Manifest.permission.RECORD_AUDIO] == true ||
                    ContextCompat.checkSelfPermission(
                        this@CallActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                if (micGranted && autoAcceptPending) {
                    autoAcceptPending = false
                    dismissKeyguardIfNeeded()
                    ConnectroCallManager.acceptIncomingCall(applicationContext)
                } else if (!micGranted && autoAcceptPending) {
                    autoAcceptPending = false
                    ConnectroCallManager.declineIncomingCall(applicationContext)
                }
            }

            fun requestAndAccept(isVideo: Boolean) {
                val hasMic = ContextCompat.checkSelfPermission(
                    this@CallActivity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val hasCam = !isVideo || ContextCompat.checkSelfPermission(
                    this@CallActivity,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasMic && hasCam) {
                    autoAcceptPending = false
                    dismissKeyguardIfNeeded()
                    ConnectroCallManager.acceptIncomingCall(applicationContext)
                } else {
                    autoAcceptPending = true
                    val needed = if (isVideo) {
                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                    } else {
                        arrayOf(Manifest.permission.RECORD_AUDIO)
                    }
                    permissionsLauncher.launch(needed)
                }
            }

            LaunchedEffect(autoAcceptPending, callState?.isVideo) {
                if (autoAcceptPending && callState != null) {
                    requestAndAccept(callState?.isVideo == true)
                }
            }

            LaunchedEffect(callState) {
                if (callState == null) {
                    finishAndRemoveTaskSafely()
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        setPictureInPictureParams(buildPipParams(callState!!))
                    } catch (_: Exception) {}
                }
            }

            ConnectroTheme {
                val active = callState ?: return@ConnectroTheme
                val eglContext by ConnectroCallManager.eglContextFlow.collectAsStateWithLifecycle()
                if (inPipMode) {
                    PiPCallCard(
                        state = active,
                        durationSec = durationSec,
                        remoteVideoTrack = remoteVideoTrack,
                        eglContext = eglContext
                    )
                } else {
                    FullScreenCallView(
                        state = active,
                        durationSec = durationSec,
                        localVideoTrack = localVideoTrack,
                        remoteVideoTrack = remoteVideoTrack,
                        eglContext = eglContext,
                        onAccept = { requestAndAccept(active.isVideo) },
                        onDecline = {
                            ConnectroCallManager.declineIncomingCall(applicationContext)
                            finishAndRemoveTaskSafely()
                        },
                        onEnd = {
                            ConnectroCallManager.endCall(applicationContext)
                            finishAndRemoveTaskSafely()
                        },
                        onToggleMute = { ConnectroCallManager.toggleMute(applicationContext) },
                        onToggleCamera = { ConnectroCallManager.toggleCamera() },
                        onSwitchCamera = { ConnectroCallManager.switchCamera() },
                        onToggleSpeaker = { ConnectroCallManager.toggleSpeaker(applicationContext) },
                        onEnterPip = { enterPipOrMinimize() },
                        onOpenMessage = {
                            ConnectroCallManager.openChatForActiveCall(applicationContext)
                            finish()
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTO_ACCEPT, false)) {
            autoAcceptPending = true
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = ConnectroCallManager.activeCall.value
        if (state != null && state.status in listOf(CallStatus.RINGING, CallStatus.ACCEPTED)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    enterPictureInPictureMode(buildPipParams(state))
                } catch (_: Exception) {}
            }
        }
    }

    private fun enterPipOrMinimize() {
        val state = ConnectroCallManager.activeCall.value ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            try {
                enterPictureInPictureMode(buildPipParams(state))
                return
            } catch (_: Exception) {}
        }
        ConnectroCallManager.setMinimizedInApp(true)
        finish()
    }

    private fun buildPipParams(state: ActiveCallUiState): PictureInPictureParams {
        val actions = ArrayList<RemoteAction>()
        val muteIntent = PendingIntent.getBroadcast(
            this,
            4101,
            Intent(this, CallNotificationReceiver::class.java).apply {
                action = CallNotificationReceiver.ACTION_TOGGLE_MUTE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_btn_speak_now),
                if (state.isMuted) "Unmute" else "Mute",
                if (state.isMuted) "Unmute microphone" else "Mute microphone",
                muteIntent
            )
        )
        val hangupIntent = PendingIntent.getBroadcast(
            this,
            4102,
            Intent(this, CallNotificationReceiver::class.java).apply {
                action = CallNotificationReceiver.ACTION_HANGUP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        actions.add(
            RemoteAction(
                Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                "End",
                if (state.isVideo) "End video call" else "End voice call",
                hangupIntent
            )
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(4, 5))
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(state.status == CallStatus.ACCEPTED || !state.isIncoming)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun configureLockScreenWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun dismissKeyguardIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            km?.requestDismissKeyguard(this, null)
        }
    }

    private fun finishAndRemoveTaskSafely() {
        if (isFinishing) return
        try {
            if (isTaskRoot && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                finishAndRemoveTask()
            } else {
                finish()
            }
        } catch (_: Exception) {
            finish()
        }
    }
}

@Composable
private fun WebRtcVideoSurface(
    videoTrack: VideoTrack?,
    eglContext: EglBase.Context?,
    mirror: Boolean,
    isOverlay: Boolean,
    cornerRadiusDp: Dp = 0.dp,
    onFirstFrameRendered: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val rendererState = remember(eglContext) { mutableStateOf<SurfaceViewRenderer?>(null) }
    val cornerRadiusPx = with(LocalDensity.current) { cornerRadiusDp.toPx() }

    DisposableEffect(eglContext, videoTrack, rendererState.value) {
        val renderer = rendererState.value
        if (renderer != null && videoTrack != null) {
            try {
                videoTrack.addSink(renderer)
            } catch (_: Exception) {}
        }
        onDispose {
            if (renderer != null && videoTrack != null) {
                try {
                    videoTrack.removeSink(renderer)
                } catch (_: Exception) {}
            }
        }
    }

    DisposableEffect(eglContext) {
        onDispose {
            rendererState.value?.let { renderer ->
                try {
                    renderer.clearImage()
                    renderer.release()
                } catch (_: Exception) {}
                rendererState.value = null
            }
        }
    }

    if (eglContext != null) {
        AndroidView(
            factory = { ctx ->
                SurfaceViewRenderer(ctx).apply {
                    init(
                        eglContext,
                        object : RendererCommon.RendererEvents {
                            override fun onFirstFrameRendered() {
                                post { onFirstFrameRendered() }
                            }

                            override fun onFrameResolutionChanged(
                                videoWidth: Int,
                                videoHeight: Int,
                                rotation: Int
                            ) {}
                        }
                    )
                    setEnableHardwareScaler(true)
                    setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                    setMirror(mirror)
                    setZOrderMediaOverlay(isOverlay)
                    if (cornerRadiusPx > 0f) {
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                if (view.width > 0 && view.height > 0) {
                                    outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                                }
                            }
                        }
                        clipToOutline = true
                    }
                    rendererState.value = this
                }
            },
            update = { view ->
                view.setMirror(mirror)
                if (cornerRadiusPx > 0f) {
                    view.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            if (v.width > 0 && v.height > 0) {
                                outline.setRoundRect(0, 0, v.width, v.height, cornerRadiusPx)
                            }
                        }
                    }
                    view.clipToOutline = true
                    view.invalidateOutline()
                }
            },
            modifier = modifier
        )
    }
}

private class WebRtcTextureView(
    context: Context,
    private val eglContext: EglBase.Context?,
    private var isMirrored: Boolean,
    private var onFirstFrameRendered: (() -> Unit)? = null
) : TextureView(context), TextureView.SurfaceTextureListener, VideoSink {

    private val eglRenderer = EglRenderer("WebRtcTextureView")
    private var isInitialized = false
    @Volatile
    private var hasEglSurface = false
    @Volatile
    private var hasReportedFirstFrame = false

    init {
        surfaceTextureListener = this
        isOpaque = false
        if (eglContext != null) {
            try {
                eglRenderer.init(eglContext, EglBase.CONFIG_PLAIN, GlRectDrawer())
                eglRenderer.setMirror(isMirrored)
                isInitialized = true
            } catch (_: Exception) {}
        }
    }

    fun updateOnFirstFrame(cb: (() -> Unit)?) {
        onFirstFrameRendered = cb
    }

    fun resetFirstFrameFlag() {
        hasReportedFirstFrame = false
    }

    fun setMirror(mirror: Boolean) {
        if (isMirrored != mirror) {
            isMirrored = mirror
            if (isInitialized) {
                try {
                    eglRenderer.setMirror(mirror)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        if (isInitialized) {
            try {
                eglRenderer.createEglSurface(surface)
                hasEglSurface = true
                if (width > 0 && height > 0) {
                    eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat())
                }
            } catch (_: Exception) {}
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        if (isInitialized && width > 0 && height > 0) {
            try {
                eglRenderer.setLayoutAspectRatio(width.toFloat() / height.toFloat())
            } catch (_: Exception) {}
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        hasEglSurface = false
        if (isInitialized) {
            val latch = CountDownLatch(1)
            try {
                eglRenderer.releaseEglSurface { latch.countDown() }
                latch.await(200, TimeUnit.MILLISECONDS)
            } catch (_: Exception) {}
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}

    override fun onFrame(frame: VideoFrame) {
        if (isInitialized) {
            try {
                eglRenderer.onFrame(frame)
                if (hasEglSurface && !hasReportedFirstFrame) {
                    hasReportedFirstFrame = true
                    post { onFirstFrameRendered?.invoke() }
                }
            } catch (_: Exception) {}
        }
    }

    fun release() {
        if (isInitialized) {
            isInitialized = false
            try {
                eglRenderer.release()
            } catch (_: Exception) {}
        }
    }
}

@Composable
private fun WebRtcTextureSurface(
    videoTrack: VideoTrack?,
    eglContext: EglBase.Context?,
    mirror: Boolean,
    cornerRadiusDp: Dp = 0.dp,
    onFirstFrameRendered: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cornerRadiusPx = with(LocalDensity.current) { cornerRadiusDp.toPx() }
    val viewRef = remember(eglContext) { mutableStateOf<WebRtcTextureView?>(null) }
    val latestOnFirstFrame by androidx.compose.runtime.rememberUpdatedState(onFirstFrameRendered)

    DisposableEffect(videoTrack, viewRef.value) {
        val view = viewRef.value
        if (view != null && videoTrack != null) {
            view.resetFirstFrameFlag()
            try {
                videoTrack.addSink(view)
            } catch (_: Exception) {}
        }
        onDispose {
            if (view != null && videoTrack != null) {
                try {
                    videoTrack.removeSink(view)
                } catch (_: Exception) {}
            }
        }
    }

    DisposableEffect(eglContext) {
        onDispose {
            viewRef.value?.release()
            viewRef.value = null
        }
    }

    if (eglContext != null) {
        AndroidView(
            factory = { ctx ->
                WebRtcTextureView(ctx, eglContext, mirror) {
                    latestOnFirstFrame?.invoke()
                }.apply {
                    if (cornerRadiusPx > 0f) {
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                if (view.width > 0 && view.height > 0) {
                                    outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
                                }
                            }
                        }
                        clipToOutline = true
                    }
                    viewRef.value = this
                }
            },
            update = { view ->
                view.updateOnFirstFrame { latestOnFirstFrame?.invoke() }
                view.setMirror(mirror)
                if (cornerRadiusPx > 0f) {
                    view.outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(v: View, outline: Outline) {
                            if (v.width > 0 && v.height > 0) {
                                outline.setRoundRect(0, 0, v.width, v.height, cornerRadiusPx)
                            }
                        }
                    }
                    view.clipToOutline = true
                    view.invalidateOutline()
                }
            },
            modifier = modifier
        )
    }
}

@Composable
private fun PiPCallCard(
    state: ActiveCallUiState,
    durationSec: Long,
    remoteVideoTrack: VideoTrack?,
    eglContext: EglBase.Context?
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF061026), CobaltDark, Color(0xFF0A1B3D)))
            ),
        contentAlignment = Alignment.Center
    ) {
        if (state.isVideo && remoteVideoTrack != null && eglContext != null) {
            WebRtcTextureSurface(
                videoTrack = remoteVideoTrack,
                eglContext = eglContext,
                mirror = false,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    NameWithBadge(
                        name = state.peerName,
                        verified = state.peerVerified,
                        textStyle = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (state.connectedAtMs != null) formatCallTimer(durationSec) else "Video",
                        style = MaterialTheme.typography.labelSmall,
                        color = OnlineGreen,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(10.dp)
            ) {
                AvatarView(
                    avatarData = state.peerAvatar,
                    displayName = state.peerName,
                    size = 56.dp,
                    isOnline = true
                )
                Spacer(Modifier.height(8.dp))
                NameWithBadge(
                    name = state.peerName,
                    verified = state.peerVerified,
                    textStyle = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        state.connectedAtMs != null -> formatCallTimer(durationSec)
                        state.isIncoming -> if (state.isVideo) "Incoming video" else "Incoming call"
                        else -> if (state.isVideo) "Video calling..." else "Calling..."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = OnlineGreen,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FullScreenCallView(
    state: ActiveCallUiState,
    durationSec: Long,
    localVideoTrack: VideoTrack?,
    remoteVideoTrack: VideoTrack?,
    eglContext: EglBase.Context?,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEnterPip: () -> Unit,
    onOpenMessage: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "call_pulse")
    val pulse1 by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.48f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse1"
    )
    val pulseAlpha1 by infinite.animateFloat(
        initialValue = 0.45f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseAlpha1"
    )
    val pulse2 by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, delayMillis = 500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse2"
    )

    var hasFirstRemoteFrame by remember(state.callId) { mutableStateOf(false) }
    LaunchedEffect(remoteVideoTrack) {
        if (remoteVideoTrack == null) {
            hasFirstRemoteFrame = false
        }
    }
    val hasRemoteVideo = state.isVideo && remoteVideoTrack != null && eglContext != null && hasFirstRemoteFrame

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF040B1A))
    ) {
        if (state.isVideo && eglContext != null) {
            WebRtcTextureSurface(
                videoTrack = remoteVideoTrack,
                eglContext = eglContext,
                mirror = false,
                onFirstFrameRendered = { hasFirstRemoteFrame = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (!hasRemoteVideo) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF040B1A), CobaltDark, Color(0xFF0B1C40), Color(0xFF050A14))
                        )
                    )
            )
        }
        if (hasRemoteVideo) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent))
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))
                    )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    horizontalAlignment = Alignment.Start
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            if (state.isVideo) {
                                Icon(
                                    Icons.Filled.Videocam,
                                    contentDescription = null,
                                    tint = CyanPulse,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                text = if (state.isVideo) {
                                    if (hasRemoteVideo && state.connectedAtMs != null) {
                                        "${state.peerName} • ${formatCallTimer(durationSec)}"
                                    } else {
                                        "Connectro Full HD Video"
                                    }
                                } else {
                                    "Connectro HD Voice"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (state.networkQuality != null) {
                        Spacer(Modifier.height(6.dp))
                        NetworkQualityIndicator(quality = state.networkQuality)
                    }
                }
                Spacer(Modifier.width(12.dp))
                IconButton(
                    onClick = onEnterPip,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                        .testTag("call_pip_button")
                ) {
                    Icon(
                        Icons.Filled.PictureInPictureAlt,
                        contentDescription = "Minimize to Picture in Picture",
                        tint = Color.White
                    )
                }
            }

            // Liquid Glass Squircle Self-View PiP (TextureView clipping guarantees video never bleeds outside the rounded glass frame)
            if (state.isVideo && eglContext != null && (!state.isIncoming || state.status == CallStatus.ACCEPTED)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 66.dp, end = 12.dp)
                        .width(114.dp)
                        .height(160.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.26f),
                                    Color.White.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.65f),
                                    Color.White.copy(alpha = 0.20f)
                                )
                            ),
                            shape = RoundedCornerShape(30.dp)
                        )
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(26.dp))
                            .background(Color(0xFF0C1527)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (localVideoTrack != null && state.isCameraOn) {
                            WebRtcTextureSurface(
                                videoTrack = localVideoTrack,
                                eglContext = eglContext,
                                mirror = state.isFrontCamera,
                                cornerRadiusDp = 26.dp,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(26.dp))
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Filled.VideocamOff,
                                    contentDescription = "Camera off",
                                    tint = Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Cam Off",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }
                }
            }

            if (!hasRemoteVideo) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(180.dp)) {
                        if (state.status == CallStatus.RINGING || state.connectedAtMs != null) {
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .scale(pulse1)
                                    .alpha(pulseAlpha1)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.connectedAtMs != null) OnlineGreen.copy(alpha = 0.35f)
                                        else CobaltPrimary.copy(alpha = 0.45f)
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .size(124.dp)
                                    .scale(pulse2)
                                    .alpha(pulseAlpha1 * 0.8f)
                                    .clip(CircleShape)
                                    .background(CyanPulse.copy(alpha = 0.3f))
                            )
                        }
                        AvatarView(
                            avatarData = state.peerAvatar,
                            displayName = state.peerName,
                            size = 116.dp,
                            isOnline = state.connectedAtMs != null
                        )
                    }

                    Spacer(Modifier.height(20.dp))
                    NameWithBadge(
                        name = state.peerName,
                        verified = state.peerVerified,
                        textStyle = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    if (state.peerUsername.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "@${state.peerUsername}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = when {
                            state.errorMessage != null -> state.errorMessage
                            state.connectedAtMs != null -> formatCallTimer(durationSec)
                            state.status == CallStatus.ACCEPTED -> if (state.isVideo) "Connecting video..." else "Connecting voice..."
                            state.isIncoming -> if (state.isVideo) "Incoming Connectro Video Call" else "Incoming Connectro Voice Call"
                            else -> if (state.isVideo) "Video calling..." else "Calling..."
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.connectedAtMs != null) OnlineGreen else CyanPulse,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.isIncoming && state.status == CallStatus.RINGING) {
                    Surface(
                        onClick = onOpenMessage,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.testTag("call_message_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Chat,
                                contentDescription = "Message caller",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Message", color = Color.White, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Spacer(Modifier.height(26.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onDecline,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .testTag("call_decline_button")
                            ) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", tint = Color.White, modifier = Modifier.size(30.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Decline", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onAccept,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(OnlineGreen)
                                    .testTag("call_accept_button")
                            ) {
                                Icon(
                                    if (state.isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                                    contentDescription = if (state.isVideo) "Accept video call" else "Accept call",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Accept", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else {
                    val btnSize = if (state.isVideo) 50.dp else 58.dp
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(30.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.16f),
                                        Color.White.copy(alpha = 0.06f)
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(30.dp))
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallCircleControl(
                            icon = if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            label = if (state.isMuted) "Unmute" else "Mute",
                            active = state.isMuted,
                            onClick = onToggleMute,
                            tag = "call_mute_button",
                            buttonSize = btnSize
                        )
                        if (state.isVideo) {
                            CallCircleControl(
                                icon = if (state.isCameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                label = if (state.isCameraOn) "Camera" else "Cam Off",
                                active = !state.isCameraOn,
                                onClick = onToggleCamera,
                                tag = "call_camera_button",
                                buttonSize = btnSize
                            )
                            CallCircleControl(
                                icon = Icons.Filled.Cameraswitch,
                                label = "Flip",
                                active = false,
                                onClick = onSwitchCamera,
                                tag = "call_switch_camera_button",
                                buttonSize = btnSize
                            )
                        }
                        CallCircleControl(
                            icon = Icons.Filled.VolumeUp,
                            label = "Speaker",
                            active = state.isSpeakerOn,
                            onClick = onToggleSpeaker,
                            tag = "call_speaker_button",
                            buttonSize = btnSize
                        )
                        CallCircleControl(
                            icon = Icons.AutoMirrored.Filled.Chat,
                            label = "Message",
                            active = false,
                            onClick = onOpenMessage,
                            tag = "call_message_button",
                            buttonSize = btnSize
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    IconButton(
                        onClick = onEnd,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                            .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                            .testTag("call_end_button")
                    ) {
                        Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CallCircleControl(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String,
    buttonSize: Dp = 58.dp
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(buttonSize)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.14f))
                .border(1.dp, Color.White.copy(alpha = if (active) 0.9f else 0.28f), CircleShape)
                .testTag(tag)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) Color(0xFF0A152C) else Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun NetworkQualityIndicator(
    quality: CallNetworkQuality?,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (quality == null) return

    val (activeBars, label, accentColor) = when (quality.level) {
        NetworkQualityLevel.EXCELLENT -> Triple(4, "Excellent", Color(0xFF22C55E))
        NetworkQualityLevel.GOOD -> Triple(3, "Good", Color(0xFF66E8D6))
        NetworkQualityLevel.FAIR -> Triple(2, "Fair", Color(0xFFF59E0B))
        NetworkQualityLevel.POOR -> Triple(1, "Poor", Color(0xFFEF4444))
    }

    val rttText = quality.rttMs?.let { "${it}ms" }
    val lossText = quality.packetLossPct?.let {
        if (it < 0.1) "0% loss" else "%.1f%% loss".format(it)
    }
    val summary = buildString {
        append("Connection: ")
        append(label)
        if (rttText != null) {
            append(", Latency: ")
            append(rttText)
        }
        if (lossText != null) {
            append(", Packet loss: ")
            append(lossText)
        }
    }

    val barHeights = if (compact) {
        listOf(5.dp, 7.dp, 9.dp, 11.dp)
    } else {
        listOf(6.dp, 9.dp, 12.dp, 15.dp)
    }
    val barWidth = if (compact) 2.5.dp else 3.dp
    val barSpacing = if (compact) 2.dp else 2.5.dp

    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.26f)),
        modifier = modifier
            .testTag("call_network_quality_indicator")
            .semantics(mergeDescendants = true) { contentDescription = summary }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            )
        ) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(barSpacing)
            ) {
                barHeights.forEachIndexed { idx, h ->
                    val lit = idx < activeBars
                    Box(
                        modifier = Modifier
                            .width(barWidth)
                            .height(h)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (lit) accentColor else Color.White.copy(alpha = 0.26f))
                    )
                }
            }
            Spacer(Modifier.width(if (compact) 5.dp else 7.dp))
            Text(
                text = if (compact) {
                    rttText ?: label
                } else {
                    buildString {
                        append(label)
                        if (rttText != null) append(" • $rttText")
                        if (quality.packetLossPct != null && (quality.packetLossPct >= 0.1 || rttText == null)) {
                            append(" • $lossText")
                        }
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatCallTimer(totalSec: Long): String {
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
