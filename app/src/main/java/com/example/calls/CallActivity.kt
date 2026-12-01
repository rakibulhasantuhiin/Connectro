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
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.util.Rational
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
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.CallStatus
import com.example.ui.components.AvatarView
import com.example.ui.components.NameWithBadge
import com.example.ui.theme.CobaltDark
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.ConnectroTheme
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.OnlineGreen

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

            val micLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted && autoAcceptPending) {
                    autoAcceptPending = false
                    ConnectroCallManager.acceptIncomingCall(applicationContext)
                } else if (!granted && autoAcceptPending) {
                    autoAcceptPending = false
                    ConnectroCallManager.declineIncomingCall(applicationContext)
                }
            }

            LaunchedEffect(autoAcceptPending) {
                if (autoAcceptPending) {
                    val hasMic = ContextCompat.checkSelfPermission(
                        this@CallActivity,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic) {
                        autoAcceptPending = false
                        ConnectroCallManager.acceptIncomingCall(applicationContext)
                    } else {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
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
                if (inPipMode) {
                    PiPCallCard(state = active, durationSec = durationSec)
                } else {
                    FullScreenCallView(
                        state = active,
                        durationSec = durationSec,
                        onAccept = {
                            val hasMic = ContextCompat.checkSelfPermission(
                                this@CallActivity,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                dismissKeyguardIfNeeded()
                                ConnectroCallManager.acceptIncomingCall(applicationContext)
                            } else {
                                autoAcceptPending = true
                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onDecline = { ConnectroCallManager.declineIncomingCall(applicationContext) },
                        onEnd = { ConnectroCallManager.endCall(applicationContext) },
                        onToggleMute = { ConnectroCallManager.toggleMute(applicationContext) },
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
                "End voice call",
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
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
private fun PiPCallCard(state: ActiveCallUiState, durationSec: Long) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF061026), CobaltDark, Color(0xFF0A1B3D)))
            )
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                    state.isIncoming -> "Incoming call"
                    else -> "Calling..."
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

@Composable
private fun FullScreenCallView(
    state: ActiveCallUiState,
    durationSec: Long,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF040B1A), CobaltDark, Color(0xFF0B1C40), Color(0xFF050A14))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.1f),
                shape = RoundedCornerShape(20.dp)
            ) {
                Text(
                    text = "Connectro HD Voice",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanPulse,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
            IconButton(
                onClick = onEnterPip,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .testTag("call_pip_button")
            ) {
                Icon(
                    Icons.Filled.PictureInPictureAlt,
                    contentDescription = "Minimize to Picture in Picture",
                    tint = Color.White
                )
            }
        }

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
                    state.status == CallStatus.ACCEPTED -> "Connecting voice..."
                    state.isIncoming -> "Incoming Connectro Voice Call"
                    else -> "Calling..."
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (state.connectedAtMs != null) OnlineGreen else CyanPulse,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp),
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
                            Icon(Icons.Filled.Call, contentDescription = "Accept call", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Accept", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleControl(
                        icon = if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        label = if (state.isMuted) "Unmute" else "Mute",
                        active = state.isMuted,
                        onClick = onToggleMute,
                        tag = "call_mute_button"
                    )
                    CallCircleControl(
                        icon = Icons.Filled.VolumeUp,
                        label = "Speaker",
                        active = state.isSpeakerOn,
                        onClick = onToggleSpeaker,
                        tag = "call_speaker_button"
                    )
                    CallCircleControl(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        label = "Message",
                        active = false,
                        onClick = onOpenMessage,
                        tag = "call_message_button"
                    )
                }
                Spacer(Modifier.height(26.dp))
                IconButton(
                    onClick = onEnd,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                        .testTag("call_end_button")
                ) {
                    Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(30.dp))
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
    tag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(if (active) Color.White else Color.White.copy(alpha = 0.16f))
                .testTag(tag)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) Color(0xFF0A152C) else Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
    }
}

fun formatCallTimer(totalSec: Long): String {
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%02d:%02d".format(mins, secs)
}
