package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import com.example.ui.theme.MotionSpecs
import com.example.ui.theme.SpringModalEntrance
import com.example.ui.theme.SpringSheetContentEntrance
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.animation.core.Animatable
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.calls.ConnectroCallManager
import com.example.data.ChatRepository
import com.example.data.MediaUtils
import com.example.data.NetworkStatus
import com.example.data.SavedMessagesRepository
import com.example.data.VoicePlayer
import com.example.data.VoiceRecorder
import com.example.model.CallStatus
import com.example.model.ChatType
import com.example.model.Message
import com.example.model.MessageType
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.notifications.ActiveChatTracker
import com.example.notifications.ConnectroNotificationManager
import com.example.ui.components.AudioWaveformBubble
import com.example.ui.components.AvatarView
import com.example.ui.components.CallHistoryFilter
import com.example.ui.components.CallHistorySection
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.formatDuration
import com.example.ui.components.formatLastSeenMillis
import com.example.ui.components.formatTimestamp
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import coil.request.ImageRequest
import com.example.ui.theme.ChatThemeSpec
import com.example.ui.theme.ChatThemes
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.IncomingBubbleDark
import com.example.ui.theme.IncomingBubbleLight
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutgoingBubbleEnd
import com.example.ui.theme.OutgoingBubbleStart
import com.example.viewmodel.ChatDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    currentUser: UserProfile,
    viewModel: ChatDetailViewModel,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    networkStatus: NetworkStatus = NetworkStatus(),
    lowDataMode: Boolean = false,
    allStories: List<Story> = emptyList(),
    onOpenStoryViewer: ((List<Story>, Int) -> Unit)? = null,
    savedIds: Set<String> = emptySet(),
    onToggleBookmark: ((Message, String, ChatType) -> Unit)? = null,
    onOpenSavedMessages: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val chat by viewModel.chatState.collectAsStateWithLifecycle()
    val userChats by viewModel.userChats.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val memberProfiles by viewModel.memberProfiles.collectAsStateWithLifecycle()
    val replyTo by viewModel.replyTo.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val hasMoreOlder by viewModel.hasMoreOlder.collectAsStateWithLifecycle()
    val loadingOlder by viewModel.loadingOlder.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val chatCallHistory by viewModel.chatCallHistory.collectAsStateWithLifecycle()
    val isChatPinned by viewModel.isChatPinned.collectAsStateWithLifecycle()
    val isChatMuted by viewModel.isChatMuted.collectAsStateWithLifecycle()

    val voiceRecorder = remember { VoiceRecorder(context) }
    val voicePlayer = remember { VoicePlayer(context) }
    val isRecording by voiceRecorder.isRecording.collectAsStateWithLifecycle()
    val recordingDuration by voiceRecorder.durationMs.collectAsStateWithLifecycle()
    val liveAmplitudes by voiceRecorder.liveAmplitudes.collectAsStateWithLifecycle()
    val currentLevel by voiceRecorder.currentLevel.collectAsStateWithLifecycle()
    val playingId by voicePlayer.playingMessageId.collectAsStateWithLifecycle()
    val isPlaying by voicePlayer.isPlaying.collectAsStateWithLifecycle()
    val playbackSpeed by voicePlayer.playbackSpeed.collectAsStateWithLifecycle()
    val playbackError by voicePlayer.playbackError.collectAsStateWithLifecycle()

    DisposableEffect(viewModel.chatId) {
        ActiveChatTracker.setActiveChat(viewModel.chatId)
        ConnectroNotificationManager.clearChatNotification(context, viewModel.chatId)
        onDispose {
            if (ActiveChatTracker.activeChatId.value == viewModel.chatId) {
                ActiveChatTracker.setActiveChat(null)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.cancel()
            voicePlayer.stop()
            viewModel.onTypingChanged("")
        }
    }

    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var inputText by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    var editingMessageTarget by remember { mutableStateOf<Message?>(null) }
    var editingMessageText by remember { mutableStateOf("") }
    var showGroupMembers by remember { mutableStateOf(false) }
    var showCallHistoryDialog by remember { mutableStateOf(false) }
    var callHistoryFilter by remember { mutableStateOf(CallHistoryFilter.ALL) }
    var showReportDialog by remember { mutableStateOf<Message?>(null) }
    var showBlockConfirm by remember { mutableStateOf(false) }
    var selectedMessageActions by remember { mutableStateOf<Message?>(null) }
    var reactionPickerMsgId by remember { mutableStateOf<String?>(null) }
    var fullScreenImageMsg by remember { mutableStateOf<Message?>(null) }
    var lastFullScreenImageMsg by remember { mutableStateOf<Message?>(null) }
    if (fullScreenImageMsg != null) lastFullScreenImageMsg = fullScreenImageMsg
    var forwardMessageTarget by remember { mutableStateOf<Message?>(null) }
    var lastForwardMessageTarget by remember { mutableStateOf<Message?>(null) }
    if (forwardMessageTarget != null) lastForwardMessageTarget = forwardMessageTarget
    var pendingSaveFile by remember { mutableStateOf<Message?>(null) }
    var isSavingPhoto by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var isHoldRecording by remember { mutableStateOf(false) }
    var isTapRecording by remember { mutableStateOf(false) }
    var holdDragX by remember { mutableFloatStateOf(0f) }
    var pendingCallTarget by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }
    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                mediaError = null
                val maxDim = if (lowDataMode) 960 else 1440
                val maxBytes = if (lowDataMode) 120_000 else 500_000
                MediaUtils.compressImageToBase64(context, uri, maxDimension = maxDim, maxBytes = maxBytes)
                    .onSuccess { encoded ->
                        viewModel.sendImage(currentUser, encoded.dataUriOrBase64, encoded.sizeBytes)
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                    .onFailure { mediaError = it.message ?: "Failed to compress photo" }
            }
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            scope.launch {
                mediaError = null
                val maxDim = if (lowDataMode) 960 else 1440
                val maxBytes = if (lowDataMode) 120_000 else 500_000
                MediaUtils.compressImageToBase64(context, uri, maxDimension = maxDim, maxBytes = maxBytes)
                    .onSuccess { encoded ->
                        viewModel.sendImage(currentUser, encoded.dataUriOrBase64, encoded.sizeBytes)
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                    .onFailure { mediaError = it.message ?: "Failed to send camera photo" }
            }
        }
    }

    fun launchCameraCapture() {
        try {
            val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingCameraUri = uri
            cameraCaptureLauncher.launch(uri)
        } catch (e: Exception) {
            pendingCameraUri = null
            mediaError = e.message ?: "Unable to open camera"
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            mediaError = "Camera permission is required to take a photo."
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val msg = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && msg != null) {
            scope.launch {
                val resolved = MediaUtils.resolveMediaBytes(
                    msg.mediaData,
                    fallbackMimeType = msg.mediaMimeType.ifBlank { "application/octet-stream" }
                )
                resolved.onSuccess { (bytes, _) ->
                    try {
                        withContext(Dispatchers.IO) {
                            context.contentResolver.openOutputStream(destUri)?.use { it.write(bytes) }
                                ?: throw IllegalStateException("Could not open output file.")
                        }
                        Toast.makeText(context, "Saved successfully", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        mediaError = e.message ?: "Could not save file"
                    }
                }.onFailure { err ->
                    mediaError = err.message ?: "Could not save file"
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isHoldRecording = false
            isTapRecording = true
            voiceRecorder.start(scope).onFailure {
                isTapRecording = false
                mediaError = it.message
            }
        } else {
            mediaError = "Microphone permission is required to record voice messages."
        }
    }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val pendingTarget = pendingCallTarget
        pendingCallTarget = null
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted && pendingTarget != null) {
            ConnectroCallManager.startOutgoingCall(
                context = context,
                currentUser = currentUser,
                targetUser = pendingTarget.first,
                chatId = viewModel.chatId,
                isVideo = pendingTarget.second
            )
        } else if (!micGranted && pendingTarget != null) {
            mediaError = "Microphone permission is required to start calls."
        }
    }

    val isGroup = chat?.let { ChatType.safeValueOf(it.type) == ChatType.GROUP } ?: false
    val peerUid = chat?.memberUids?.firstOrNull { it != currentUser.uid }
    val peerUser = peerUid?.let { memberProfiles[it] }
    val isPendingRequest = chat?.isPendingDirectRequest() == true
    val isIncomingRequest = chat?.isIncomingRequestFor(currentUser.uid) == true
    val isOutgoingRequest = chat?.isOutgoingRequestFrom(currentUser.uid) == true
    val peerStories = remember(allStories, peerUid, isPendingRequest) {
        if (peerUid.isNullOrBlank() || isPendingRequest) emptyList()
        else allStories.filter { it.userId == peerUid && !it.isExpired() }
    }
    val hasActiveStory = !isGroup && peerStories.isNotEmpty()
    val activeTheme = remember(chat?.themeId) { ChatThemes.byId(chat?.themeId) }
    val isDarkScreen = MaterialTheme.colorScheme.background.red < 0.2f
    val headerTitle = if (isGroup) {
        chat?.title?.ifBlank { "Group Chat" } ?: ""
    } else {
        val fallback = peerUser?.displayName?.ifBlank {
            peerUser.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: ""
        } ?: ""
        chat?.displayNameFor(peerUid.orEmpty(), fallback) ?: fallback
    }
    val typingOthers = chat?.typingUids?.filter { it != currentUser.uid }.orEmpty()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(peerUser?.uid, peerUser?.lastHeartbeatAt, peerUser?.lastSeenAt, peerUser?.online) {
        nowMs = System.currentTimeMillis()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val peerIsOnline = !isGroup && !isPendingRequest && (peerUser?.isActuallyOnline(nowMs) == true)
    val peerLastMessageMs = if (!isGroup && chat?.lastMessageSenderId == peerUid) {
        chat?.lastMessageAt?.toDate()?.time ?: 0L
    } else 0L
    val peerLastSeenMs = peerUser?.resolvedLastSeenMs(peerLastMessageMs) ?: 0L
    val headerStatusText = when {
        isIncomingRequest -> "Message Request"
        isOutgoingRequest -> "Request Pending"
        typingOthers.isNotEmpty() -> "typing..."
        isGroup -> "${chat?.memberUids?.size ?: 0} members"
        peerIsOnline -> "Online"
        peerLastSeenMs > 0L -> "Last seen ${formatLastSeenMillis(peerLastSeenMs, nowMs)}"
        peerUser != null -> "Offline"
        else -> ""
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isDarkScreen) activeTheme.backdropDarkBrush else activeTheme.backdropLightBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
        // 1. Top Liquid Glass Header & Banners (Messages scroll strictly below this!)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(22.dp), elevationAlpha = 0.92f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = onBack,
                        size = 34.dp,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Spacer(Modifier.width(5.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (chat != null) showCustomizeSheet = true
                                else if (isGroup) showGroupMembers = true
                                else peerUid?.let(onOpenUserProfile)
                            }
                            .padding(vertical = 2.dp, horizontal = 2.dp)
                            .testTag("chat_header_info_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .clip(CircleShape)
                                .testTag("chat_header_avatar_story")
                        ) {
                            AvatarView(
                                avatarData = if (isGroup) "" else (peerUser?.avatarData ?: ""),
                                displayName = headerTitle.ifBlank { "C" },
                                size = 36.dp,
                                isOnline = peerIsOnline,
                                hasStoryRing = hasActiveStory
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            if (headerTitle.isNotBlank()) {
                                NameWithBadge(
                                    name = headerTitle,
                                    verified = !isGroup && (peerUser?.verified == true),
                                    maxLines = 2,
                                    enableMarquee = false,
                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (headerTitle.length > 20) 12.5.sp else 13.5.sp,
                                        lineHeight = 15.sp
                                    )
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .width(108.dp)
                                        .height(13.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                )
                            }
                            if (headerStatusText.isNotBlank() || (hasActiveStory && onOpenStoryViewer != null)) {
                                Spacer(Modifier.height(1.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (hasActiveStory && onOpenStoryViewer != null) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = CobaltPrimary.copy(alpha = 0.14f),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onOpenStoryViewer(peerStories, 0) }
                                                .testTag("chat_header_story_pill")
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = null,
                                                    tint = CobaltPrimary,
                                                    modifier = Modifier.size(9.dp)
                                                )
                                                Spacer(Modifier.width(1.dp))
                                                Text(
                                                    text = "Story",
                                                    fontSize = 9.sp,
                                                    lineHeight = 11.sp,
                                                    color = CobaltPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = headerStatusText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp
                                        ),
                                        maxLines = 2,
                                        softWrap = true,
                                        color = if (typingOthers.isNotEmpty() || peerIsOnline) {
                                            OnlineGreen
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isGroup && peerUser != null && !isPendingRequest) {
                            LiquidGlassIconButton(
                                onClick = {
                                    mediaError = null
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        ConnectroCallManager.startOutgoingCall(context, currentUser, peerUser, viewModel.chatId, isVideo = false)
                                    } else {
                                        pendingCallTarget = peerUser to false
                                        callPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                    }
                                },
                                size = 32.dp,
                                accentTint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("chat_voice_call_button")
                            ) {
                                Icon(
                                    Icons.Filled.Call,
                                    contentDescription = "Voice call",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            LiquidGlassIconButton(
                                onClick = {
                                    mediaError = null
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    val hasCam = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic && hasCam) {
                                        ConnectroCallManager.startOutgoingCall(context, currentUser, peerUser, viewModel.chatId, isVideo = true)
                                    } else {
                                        pendingCallTarget = peerUser to true
                                        callPermissionsLauncher.launch(
                                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                        )
                                    }
                                },
                                size = 32.dp,
                                accentTint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("chat_video_call_button")
                            ) {
                                Icon(
                                    Icons.Filled.Videocam,
                                    contentDescription = "Video call",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Box {
                            LiquidGlassIconButton(
                                onClick = { showMenu = true },
                                size = 32.dp
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Chat options",
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Chat Info & Customize") },
                                    leadingIcon = { Icon(Icons.Filled.Palette, null, tint = activeTheme.accent) },
                                    modifier = Modifier.testTag("chat_menu_customize"),
                                    onClick = {
                                        showMenu = false
                                        showCustomizeSheet = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (showSearchBar) "Hide Search" else "Search Messages") },
                                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                                    onClick = {
                                        showMenu = false
                                        showSearchBar = !showSearchBar
                                        if (!showSearchBar) viewModel.setSearchQuery("")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isChatMuted) "Unmute notifications" else "Mute notifications") },
                                    leadingIcon = {
                                        Icon(
                                            if (isChatMuted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                                            contentDescription = null,
                                            tint = if (isChatMuted) activeTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    modifier = Modifier.testTag("chat_menu_mute"),
                                    onClick = {
                                        showMenu = false
                                        viewModel.toggleMute()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isChatPinned) "Unpin chat" else "Pin chat") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.PushPin,
                                            contentDescription = null,
                                            tint = if (isChatPinned) activeTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = if (isChatPinned) Modifier.graphicsLayer { rotationZ = 45f } else Modifier
                                        )
                                    },
                                    modifier = Modifier.testTag("chat_menu_pin"),
                                    onClick = {
                                        showMenu = false
                                        viewModel.togglePin()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Call History") },
                                    leadingIcon = { Icon(Icons.Filled.History, null) },
                                    modifier = Modifier.testTag("chat_menu_call_history"),
                                    onClick = {
                                        showMenu = false
                                        showCallHistoryDialog = true
                                    }
                                )
                                if (onOpenSavedMessages != null) {
                                    DropdownMenuItem(
                                        text = { Text("Saved Messages") },
                                        leadingIcon = { Icon(Icons.Filled.Bookmark, null, tint = activeTheme.accent) },
                                        modifier = Modifier.testTag("chat_menu_saved_messages"),
                                        onClick = {
                                            showMenu = false
                                            onOpenSavedMessages()
                                        }
                                    )
                                }
                                if (isGroup) {
                                    DropdownMenuItem(
                                        text = { Text("Group Members") },
                                        leadingIcon = { Icon(Icons.Filled.Group, null) },
                                        onClick = {
                                            showMenu = false
                                            showGroupMembers = true
                                        }
                                    )
                                } else if (peerUid != null) {
                                    DropdownMenuItem(
                                        text = { Text("View Profile") },
                                        leadingIcon = { Icon(Icons.Filled.Person, null) },
                                        onClick = {
                                            showMenu = false
                                            onOpenUserProfile(peerUid)
                                        }
                                    )
                                    if (hasActiveStory && onOpenStoryViewer != null) {
                                        DropdownMenuItem(
                                            text = { Text("View Story") },
                                            leadingIcon = { Icon(Icons.Filled.AutoStories, null, tint = CobaltPrimary) },
                                            onClick = {
                                                showMenu = false
                                                onOpenStoryViewer(peerStories, 0)
                                            }
                                        )
                                    }
                                    if (peerUser != null) {
                                        DropdownMenuItem(
                                            text = { Text("Block User") },
                                            leadingIcon = { Icon(Icons.Filled.Block, null) },
                                            onClick = {
                                                showMenu = false
                                                showBlockConfirm = true
                                            }
                                        )
                                    }
                                }
                                DropdownMenuItem(
                                    text = { Text("Report") },
                                    leadingIcon = { Icon(Icons.Filled.Flag, null) },
                                    onClick = {
                                        showMenu = false
                                        showReportDialog = Message()
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (isIncomingRequest && chat != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.94f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Message Request",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Accept to allow calls and keep chatting, or decline to remove this conversation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.declineMessageRequest(onDeclined = onBack) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_decline_request_button")
                            ) {
                                Text("Decline")
                            }
                            Button(
                                onClick = { viewModel.acceptMessageRequest(chat!!) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("chat_accept_request_button")
                            ) {
                                Text("Accept")
                            }
                        }
                    }
                }
            } else if (isOutgoingRequest) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(14.dp), elevationAlpha = 0.90f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Message request sent — calls unlock once accepted.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (!networkStatus.isConnected || lowDataMode || networkStatus.isLowBandwidth) {
                Surface(
                    color = if (!networkStatus.isConnected) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (!networkStatus.isConnected) Icons.Filled.CloudOff else Icons.Filled.DataSaverOn,
                            contentDescription = null,
                            tint = if (!networkStatus.isConnected) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                !networkStatus.isConnected -> "Offline — messages auto-send when SIM data connects"
                                lowDataMode -> "Ultra-Lite Mode — low SIM data active"
                                else -> "Low-bandwidth cellular connection — instant sync active"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!networkStatus.isConnected) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = showSearchBar,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 460f)
                ) + fadeIn(MotionSpecs.OverlayFadeSpring),
                exit = shrinkVertically(
                    animationSpec = spring(stiffness = 520f)
                ) + fadeOut(tween(130))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.94f)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.setSearchQuery(it) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(CobaltPrimary),
                            decorationBox = { inner ->
                                Box {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            "Search in conversation...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    inner()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassIconButton(
                            onClick = {
                                showSearchBar = false
                                viewModel.setSearchQuery("")
                            },
                            size = 30.dp
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close search", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            val err = mediaError ?: playbackError ?: actionError
            if (err != null) {
                ErrorBanner(message = err)
            }
        }

        val startDirectCall: (Boolean) -> Unit = remember(peerUser, isPendingRequest, currentUser.uid, viewModel.chatId) {
            { isVideo ->
                val target = peerUser
                if (target != null && !isPendingRequest) {
                    mediaError = null
                    val hasMic = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCam = !isVideo || ContextCompat.checkSelfPermission(
                        context, Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasMic && hasCam) {
                        ConnectroCallManager.startOutgoingCall(context, currentUser, target, viewModel.chatId, isVideo = isVideo)
                    } else {
                        pendingCallTarget = target to isVideo
                        val needed = if (isVideo) {
                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                        } else {
                            arrayOf(Manifest.permission.RECORD_AUDIO)
                        }
                        callPermissionsLauncher.launch(needed)
                    }
                }
            }
        }
        val onToggleReactionPickerCb: (Message) -> Unit = remember(viewModel) {
            { msg -> reactionPickerMsgId = if (reactionPickerMsgId == msg.id) null else msg.id }
        }
        val onSelectReactionCb: (Message, String) -> Unit = remember(viewModel) {
            { msg, emoji ->
                reactionPickerMsgId = null
                viewModel.toggleReaction(msg, emoji)
            }
        }
        val onTogglePlayVoiceCb: (Message) -> Unit = remember(voicePlayer, scope) {
            { msg -> voicePlayer.togglePlay(msg.id, msg.mediaData, scope) }
        }
        val onCycleVoiceSpeedCb: () -> Unit = remember(voicePlayer) {
            { voicePlayer.cyclePlaybackSpeed() }
        }
        val onSaveFileCb: (Message) -> Unit = remember {
            { msg ->
                pendingSaveFile = msg
                saveFileLauncher.launch(msg.fileName.ifBlank { "attachment" })
            }
        }
        val onOpenImageCb: (Message) -> Unit = remember {
            { msg ->
                reactionPickerMsgId = null
                fullScreenImageMsg = msg
            }
        }
        val onOpenActionsCb: (Message) -> Unit = remember {
            { msg ->
                reactionPickerMsgId = null
                selectedMessageActions = msg
            }
        }
        val onSwipeToReplyCb: (Message) -> Unit = remember(viewModel) {
            { msg ->
                reactionPickerMsgId = null
                viewModel.setReplyTarget(msg)
            }
        }
        val onLoadMoreOlderCb: (List<Message>) -> Unit = remember(viewModel) {
            { currentMsgs -> viewModel.loadMoreOlderMessages(currentMsgs) }
        }

        // 2. Bounded Scrollable Messages Feed (strictly between header bottom & composer top)
        MessagesFeedList(
            messagesState = messagesState,
            listState = listState,
            currentUid = currentUser.uid,
            isGroup = isGroup,
            isPendingRequest = isPendingRequest,
            peerUser = peerUser,
            memberProfiles = memberProfiles,
            typingOthers = typingOthers,
            searchQuery = searchQuery,
            hasMoreOlder = hasMoreOlder,
            loadingOlder = loadingOlder,
            playingId = playingId,
            isPlaying = isPlaying,
            voiceProgressFlow = voicePlayer.progress,
            voicePlaybackSpeed = playbackSpeed,
            reactionPickerMsgId = reactionPickerMsgId,
            onToggleReactionPicker = onToggleReactionPickerCb,
            onSelectReaction = onSelectReactionCb,
            onTogglePlayVoice = onTogglePlayVoiceCb,
            onCycleVoiceSpeed = onCycleVoiceSpeedCb,
            onSaveFile = onSaveFileCb,
            onOpenImage = onOpenImageCb,
            onOpenActions = onOpenActionsCb,
            onSwipeToReply = onSwipeToReplyCb,
            onOpenSenderProfile = onOpenUserProfile,
            onLoadMoreOlder = onLoadMoreOlderCb,
            onCallBack = if (!isGroup && peerUser != null && !isPendingRequest) startDirectCall else null,
            activeTheme = activeTheme,
            chatNicknames = chat?.nicknames.orEmpty(),
            quickEmoji = chat?.quickEmoji?.takeIf { it.isNotBlank() } ?: "👍",
            savedIds = savedIds,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )

        // 3. Bottom Compact Liquid Glass Composer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            var lastReplyPreview by remember { mutableStateOf(replyTo) }
            if (replyTo != null) lastReplyPreview = replyTo
            AnimatedVisibility(
                visible = replyTo != null,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)
                ) + fadeIn(MotionSpecs.OverlayFadeSpring),
                exit = shrinkVertically(
                    animationSpec = spring(stiffness = 520f)
                ) + fadeOut(tween(120))
            ) {
                val activeReply = replyTo ?: lastReplyPreview ?: return@AnimatedVisibility
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.90f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = activeTheme.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Replying to ${activeReply.senderName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                activeReply.text.ifBlank { activeReply.type },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = { viewModel.setReplyTarget(null) },
                            size = 30.dp
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel reply", modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            val cancelThresholdPx = with(density) { -96.dp.toPx() }
            val willCancelHold = isHoldRecording && holdDragX < cancelThresholdPx

            if (isTapRecording && isRecording) {
                TapVoiceRecorderStudio(
                    durationMs = recordingDuration,
                    amplitudes = liveAmplitudes,
                    currentLevel = currentLevel,
                    onCancel = {
                        isTapRecording = false
                        isHoldRecording = false
                        voiceRecorder.cancel()
                    },
                    onSend = {
                        isTapRecording = false
                        isHoldRecording = false
                        voiceRecorder.stopForUpload()
                            .onSuccess { (audioBytes, dur, wave) ->
                                viewModel.sendVoice(currentUser, audioBytes, dur, wave)
                                scope.launch { listState.animateScrollToItem(0) }
                            }
                            .onFailure { mediaError = it.message }
                    }
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(26.dp), elevationAlpha = 0.90f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isHoldRecording && isRecording) {
                            HoldToRecordAnimatedBar(
                                durationMs = recordingDuration,
                                amplitudes = liveAmplitudes,
                                willCancel = willCancelHold,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            // 1. Camera
                            LiquidGlassIconButton(
                                onClick = {
                                    val hasCam = ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.CAMERA
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasCam) {
                                        launchCameraCapture()
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                size = 34.dp,
                                accentTint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("chat_camera_button")
                            ) {
                                Icon(
                                    Icons.Filled.CameraAlt,
                                    contentDescription = "Take photo",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            // 2. Gallery
                            LiquidGlassIconButton(
                                onClick = {
                                    imagePicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                size = 34.dp,
                                accentTint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("chat_pick_image_button")
                            ) {
                                Icon(
                                    Icons.Filled.Image,
                                    contentDescription = "Send photo from gallery",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }

                        // 3. Voice (always in serial order right after Gallery; slides left on hold-to-cancel)
                        val orbScale by animateFloatAsState(
                            targetValue = if (isHoldRecording) 1.24f + currentLevel * 0.22f else 1f,
                            animationSpec = MotionSpecs.BouncyScaleSpring,
                            label = "hold_mic_scale"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset { IntOffset(if (isHoldRecording) holdDragX.coerceIn(cancelThresholdPx * 1.3f, 0f).roundToInt() else 0, 0) }
                                .scale(orbScale)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        willCancelHold -> MaterialTheme.colorScheme.error
                                        isHoldRecording -> OnlineGreen
                                        else -> activeTheme.accent
                                    }
                                )
                                .pointerInput(currentUser.uid, viewModel.chatId) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@awaitEachGesture
                                        }
                                        mediaError = null
                                        voicePlayer.stop()
                                        val startPos = down.position.x
                                        var holdStarted = false
                                        var dragDeltaX = 0f
                                        val holdTimer = scope.launch {
                                            delay(210L)
                                            holdStarted = true
                                            isTapRecording = false
                                            isHoldRecording = true
                                            holdDragX = 0f
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            voiceRecorder.start(scope).onFailure {
                                                isHoldRecording = false
                                                mediaError = it.message
                                            }
                                        }
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) {
                                                change.consume()
                                                break
                                            }
                                            dragDeltaX = change.position.x - startPos
                                            if (holdStarted) {
                                                holdDragX = dragDeltaX
                                            }
                                            change.consume()
                                        }
                                        holdTimer.cancel()
                                        if (holdStarted) {
                                            val canceled = dragDeltaX < cancelThresholdPx
                                            isHoldRecording = false
                                            holdDragX = 0f
                                            if (canceled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                voiceRecorder.cancel()
                                            } else {
                                                voiceRecorder.stopForUpload()
                                                    .onSuccess { (audioBytes, dur, wave) ->
                                                        viewModel.sendVoice(currentUser, audioBytes, dur, wave)
                                                        scope.launch { listState.animateScrollToItem(0) }
                                                    }
                                                    .onFailure { mediaError = it.message }
                                            }
                                        } else {
                                            isHoldRecording = false
                                            isTapRecording = true
                                            voiceRecorder.start(scope).onFailure {
                                                isTapRecording = false
                                                mediaError = it.message
                                            }
                                        }
                                    }
                                }
                                .testTag("chat_record_voice_button")
                        ) {
                            Icon(
                                imageVector = if (willCancelHold) Icons.Filled.Delete else Icons.Filled.Mic,
                                contentDescription = "Tap or hold to record voice message",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }

                        if (!isHoldRecording) {
                            // 4. Message input
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                BasicTextField(
                                    value = inputText,
                                    onValueChange = {
                                        inputText = it
                                        viewModel.onTypingChanged(it)
                                    },
                                    maxLines = 4,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp
                                    ),
                                    cursorBrush = SolidColor(CobaltPrimary),
                                    decorationBox = { inner ->
                                        Box(contentAlignment = Alignment.CenterStart) {
                                            if (inputText.isEmpty()) {
                                                Text(
                                                    text = "Message...",
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            inner()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("chat_message_input")
                                )
                            }

                            // 5. Reaction (or Send arrow while typing)
                            AnimatedContent(
                                targetState = inputText.isBlank(),
                                transitionSpec = {
                                    (scaleIn(initialScale = 0.78f, animationSpec = MotionSpecs.BouncyScaleSpring) +
                                        fadeIn(MotionSpecs.OverlayFadeSpring)) togetherWith
                                        (scaleOut(targetScale = 0.78f, animationSpec = tween(100)) +
                                            fadeOut(tween(100)))
                                },
                                label = "composer_action_swap"
                            ) { showQuickEmoji ->
                                if (showQuickEmoji) {
                                    val quickEmojiVal = chat?.quickEmoji?.takeIf { it.isNotBlank() } ?: "👍"
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(activeTheme.accent.copy(alpha = 0.14f))
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                viewModel.sendQuickEmoji(currentUser)
                                                scope.launch { listState.animateScrollToItem(0) }
                                            }
                                            .testTag("chat_quick_emoji_send_button")
                                    ) {
                                        Text(text = quickEmojiVal, fontSize = 17.sp)
                                    }
                                } else {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(activeTheme.previewBrush)
                                            .border(
                                                width = 1.dp,
                                                color = Color.White.copy(alpha = 0.38f),
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                val toSend = inputText
                                                inputText = ""
                                                viewModel.sendText(currentUser, toSend)
                                                scope.launch { listState.animateScrollToItem(0) }
                                            }
                                            .testTag("chat_send_button")
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send message",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (selectedMessageActions != null) {
        val msg = selectedMessageActions!!
        val isMine = msg.senderId == currentUser.uid
        val clipboardManager = LocalClipboardManager.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { selectedMessageActions = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(height = 3.dp, width = 34.dp) }
        ) {
            SpringSheetContentEntrance {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 12.dp)
                    .testTag("message_options_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Compact message snippet header
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isMine) "You" else msg.senderName.ifBlank { "User" },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = when {
                                    msg.deleted -> "Message deleted"
                                    MessageType.safeValueOf(msg.type) == MessageType.IMAGE -> "Photo message"
                                    MessageType.safeValueOf(msg.type) == MessageType.VOICE -> "Voice note"
                                    MessageType.safeValueOf(msg.type) == MessageType.FILE -> msg.fileName.ifBlank { "Attachment" }
                                    else -> msg.text
                                },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { selectedMessageActions = null },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Close",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Messenger 7-emoji reaction row (Love, Like, Care, Haha, Wow, Sad, Angry)
                if (!msg.deleted) {
                    val myEmoji = msg.reactions[currentUser.uid]
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_reaction_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Message.MESSENGER_REACTIONS.forEach { (emoji, label) ->
                                val active = myEmoji == emoji
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (active) MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent
                                        )
                                        .then(
                                            if (active) Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                                CircleShape
                                            ) else Modifier
                                        )
                                        .clickable {
                                            viewModel.toggleReaction(msg, emoji)
                                            selectedMessageActions = null
                                        }
                                        .testTag("sheet_react_$label")
                                ) {
                                    Text(
                                        text = emoji,
                                        fontSize = 20.sp
                                    )
                                }
                            }
                        }
                    }

                    // Compact quick action row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    viewModel.setReplyTarget(msg)
                                    selectedMessageActions = null
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("msg_action_reply")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Reply,
                                        contentDescription = "Reply",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Reply",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    forwardMessageTarget = msg
                                    selectedMessageActions = null
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("msg_action_forward")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Forward,
                                        contentDescription = "Forward",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Forward",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (onToggleBookmark != null && !msg.deleted) {
                            val isSavedMsg = savedIds.contains(
                                SavedMessagesRepository.bookmarkIdFor(msg.chatId, msg.id)
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val cType = if (isGroup) ChatType.GROUP else ChatType.DIRECT
                                        onToggleBookmark(msg, headerTitle, cType)
                                        selectedMessageActions = null
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("msg_action_bookmark")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSavedMsg) activeTheme.accent.copy(alpha = 0.22f)
                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isSavedMsg) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                            contentDescription = if (isSavedMsg) "Remove bookmark" else "Save message",
                                            tint = if (isSavedMsg) activeTheme.accent else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    if (isSavedMsg) "Saved" else "Save",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isSavedMsg) activeTheme.accent else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (MessageType.safeValueOf(msg.type) == MessageType.IMAGE) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val target = msg
                                        selectedMessageActions = null
                                        scope.launch {
                                            MediaUtils.saveImageToGallery(context, target.mediaData, target.fileName)
                                                .onSuccess {
                                                    Toast.makeText(context, "Saved to Gallery (Pictures/Connectro)", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure { err ->
                                                    mediaError = err.message ?: "Failed to save photo"
                                                }
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("msg_action_save_image")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.Download,
                                            contentDescription = "Save to Gallery",
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "Gallery",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (msg.text.isNotBlank() || msg.fileName.isNotBlank()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        clipboardManager.setText(AnnotatedString(msg.text.ifBlank { msg.fileName }))
                                        selectedMessageActions = null
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("msg_action_copy")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.ContentCopy,
                                            contentDescription = "Copy",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "Copy",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Compact bottom action rows
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isMine && !msg.deleted && MessageType.safeValueOf(msg.type) == MessageType.TEXT) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = activeTheme.accent.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    editingMessageTarget = msg
                                    editingMessageText = msg.text
                                    selectedMessageActions = null
                                }
                                .testTag("msg_action_edit")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Edit,
                                    contentDescription = null,
                                    tint = activeTheme.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Edit message",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = activeTheme.accent
                                )
                            }
                        }
                    }

                    if (isMine && !msg.deleted) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.deleteMessageForEveryone(msg.id)
                                    selectedMessageActions = null
                                }
                                .testTag("msg_action_delete_everyone")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.DeleteForever,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Delete for everyone",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.deleteMessageForMe(msg.id)
                                selectedMessageActions = null
                            }
                            .testTag("msg_action_delete_for_me")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = if (isMine) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Delete for me",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isMine) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (!isMine) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showReportDialog = msg
                                    selectedMessageActions = null
                                }
                                .testTag("msg_action_report")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Flag,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Report message",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    AnimatedVisibility(
        visible = forwardMessageTarget != null && lastForwardMessageTarget != null,
        enter = slideInVertically(animationSpec = MotionSpecs.ModalSlideSpring) { (it * 0.22f).toInt() } +
            fadeIn(MotionSpecs.OverlayFadeSpring),
        exit = slideOutVertically(animationSpec = MotionSpecs.ModalSlideSpring) { (it * 0.28f).toInt() } +
            fadeOut(tween(150)),
        modifier = Modifier.zIndex(50f)
    ) {
        val fwdMsg = forwardMessageTarget ?: lastForwardMessageTarget ?: return@AnimatedVisibility
        ForwardMessageFullScreen(
            sourceMessage = fwdMsg,
            userChats = userChats,
            memberProfiles = memberProfiles,
            currentUser = currentUser,
            onDismiss = { forwardMessageTarget = null },
            onForward = { selectedChats, customNote, onDone ->
                viewModel.forwardMessageToTargets(
                    targetChats = selectedChats,
                    sender = currentUser,
                    sourceMessage = fwdMsg,
                    customMessage = customNote
                ) { res ->
                    onDone()
                    res.onSuccess { count ->
                        val suffix = if (count == 1) "1 chat" else "$count chats"
                        Toast.makeText(context, "Forwarded to $suffix", Toast.LENGTH_SHORT).show()
                        forwardMessageTarget = null
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Failed to forward message", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onShareExternally = {
                val shareText = when {
                    fwdMsg.text.isNotBlank() -> fwdMsg.text
                    fwdMsg.fileName.isNotBlank() -> fwdMsg.fileName
                    else -> "Connectro Message"
                }
                forwardMessageTarget = null
                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(android.content.Intent.createChooser(shareIntent, "Share externally"))
            }
        )
    }

    if (showCustomizeSheet && chat != null) {
        val loadedMsgs = (messagesState as? UiState.Success)?.data.orEmpty()
        ChatCustomizeSheet(
            chat = chat!!,
            currentUser = currentUser,
            peerUser = peerUser,
            memberProfiles = memberProfiles,
            messages = loadedMsgs,
            isGroup = isGroup,
            isPinned = isChatPinned,
            isMuted = isChatMuted,
            activeTheme = activeTheme,
            onDismiss = { showCustomizeSheet = false },
            onTogglePin = { viewModel.togglePin() },
            onToggleMute = { viewModel.toggleMute() },
            onOpenSearch = { showSearchBar = true },
            onSelectTheme = { viewModel.setChatTheme(it) },
            onSelectQuickEmoji = { viewModel.setQuickEmoji(it) },
            onSaveNickname = { uid, nick -> viewModel.setNickname(uid, nick) },
            onOpenImage = { fullScreenImageMsg = it },
            onSaveFile = { msg ->
                pendingSaveFile = msg
                saveFileLauncher.launch(msg.fileName.ifBlank { "attachment" })
            },
            statusText = headerStatusText,
            onOpenProfile = if (!isGroup && peerUid != null) ({ onOpenUserProfile(peerUid) }) else null,
            onOpenGroupMembers = if (isGroup) ({ showGroupMembers = true }) else null
        )
    }

    if (editingMessageTarget != null) {
        val targetMsg = editingMessageTarget!!
        val latestMsgId = (messagesState as? UiState.Success)?.data?.firstOrNull()?.id
        AlertDialog(
            onDismissRequest = { editingMessageTarget = null },
            title = { Text("Edit Message") },
            text = {
                OutlinedTextField(
                    value = editingMessageText,
                    onValueChange = { if (it.length <= 4000) editingMessageText = it },
                    maxLines = 5,
                    label = { Text("Message") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_message_input")
                )
            },
            dismissButton = {
                TextButton(onClick = { editingMessageTarget = null }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                Button(
                    enabled = editingMessageText.trim().isNotEmpty(),
                    onClick = {
                        viewModel.editMessage(
                            message = targetMsg,
                            newText = editingMessageText,
                            isLatest = targetMsg.id == latestMsgId
                        )
                        editingMessageTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accent),
                    modifier = Modifier.testTag("save_edit_message_button")
                ) {
                    Text("Save")
                }
            }
        )
    }

    if (showGroupMembers && chat != null) {
        AlertDialog(
            onDismissRequest = { showGroupMembers = false },
            title = { Text("${chat!!.title} (${chat!!.memberUids.size})") },
            text = {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(chat!!.memberUids) { uid ->
                        val member = memberProfiles[uid]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showGroupMembers = false
                                    onOpenUserProfile(uid)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                avatarData = member?.avatarData ?: "",
                                displayName = member?.displayName ?: uid,
                                size = 38.dp,
                                isOnline = member?.isActuallyOnline() == true
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                NameWithBadge(
                                    name = member?.displayName ?: "User",
                                    verified = member?.verified == true,
                                    textStyle = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    "@${member?.username ?: uid.take(8)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGroupMembers = false }) { Text("Done") }
            }
        )
    }

    if (showCallHistoryDialog) {
        Dialog(
            onDismissRequest = { showCallHistoryDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            SpringModalEntrance {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 500.dp)
                    .heightIn(max = 560.dp)
                    .liquidGlass(RoundedCornerShape(26.dp), elevationAlpha = 0.96f)
                    .padding(18.dp)
                    .testTag("chat_call_history_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = if (headerTitle.isNotBlank()) "Calls with $headerTitle" else "Call History",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = { showCallHistoryDialog = false },
                            size = 36.dp,
                            modifier = Modifier.testTag("close_chat_call_history_dialog")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    CallHistorySection(
                        calls = chatCallHistory,
                        currentUid = currentUser.uid,
                        profiles = memberProfiles,
                        selectedFilter = callHistoryFilter,
                        onSelectFilter = { callHistoryFilter = it },
                        onStartCall = if (!isPendingRequest) {
                            { target, _, isVideo ->
                                showCallHistoryDialog = false
                                mediaError = null
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val hasCam = !isVideo || ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic && hasCam) {
                                    ConnectroCallManager.startOutgoingCall(
                                        context = context,
                                        currentUser = currentUser,
                                        targetUser = target,
                                        chatId = viewModel.chatId,
                                        isVideo = isVideo
                                    )
                                } else {
                                    pendingCallTarget = target to isVideo
                                    val needed = if (isVideo) {
                                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                    } else {
                                        arrayOf(Manifest.permission.RECORD_AUDIO)
                                    }
                                    callPermissionsLauncher.launch(needed)
                                }
                            }
                        } else null,
                        emptySubtitle = "No audio or video calls recorded in this conversation yet.",
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            }
        }
    }

    if (showBlockConfirm && peerUser != null) {
        AlertDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = { Text("Block ${peerUser.displayName}?") },
            text = { Text("They will no longer be able to start chats with you. You can unblock them in Privacy Settings.") },
            confirmButton = {
                Button(onClick = {
                    showBlockConfirm = false
                    viewModel.blockUser(peerUser, onBlocked = onBack)
                }) { Text("Block") }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showReportDialog != null) {
        val reportedMsg = showReportDialog!!
        val target = if (reportedMsg.senderId.isNotBlank()) memberProfiles[reportedMsg.senderId] else peerUser
        var reason by remember { mutableStateOf("Spam or Harassment") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = null },
            title = { Text("Report Account / Message") },
            text = {
                Column {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it.take(100) },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it.take(400) },
                        label = { Text("Details") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (target != null) {
                            viewModel.reportUser(target, reason, details, reportedMsg.id) {
                                showReportDialog = null
                            }
                        } else {
                            showReportDialog = null
                        }
                    },
                    enabled = reason.trim().length >= 2
                ) { Text("Submit Report") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = null }) { Text("Cancel") }
            }
        )
    }

    AnimatedVisibility(
        visible = fullScreenImageMsg != null && lastFullScreenImageMsg != null,
        enter = fadeIn(MotionSpecs.OverlayFadeSpring) +
            scaleIn(initialScale = 0.92f, animationSpec = MotionSpecs.ModalScaleSpring),
        exit = fadeOut(tween(150)) +
            scaleOut(targetScale = 0.92f, animationSpec = MotionSpecs.ModalScaleSpring),
        modifier = Modifier.zIndex(40f)
    ) {
        val viewerMsg = fullScreenImageMsg ?: lastFullScreenImageMsg ?: return@AnimatedVisibility
        val isMineViewer = viewerMsg.senderId == currentUser.uid
        FullScreenPhotoViewerOverlay(
            message = viewerMsg,
            senderLabel = if (isMineViewer) "You" else viewerMsg.senderName.ifBlank { headerTitle.ifBlank { "Photo" } },
            isMine = isMineViewer,
            isSaving = isSavingPhoto,
            onDismiss = { fullScreenImageMsg = null },
            onSaveToGallery = {
                if (!isSavingPhoto) {
                    isSavingPhoto = true
                    scope.launch {
                        MediaUtils.saveImageToGallery(context, viewerMsg.mediaData, viewerMsg.fileName)
                            .onSuccess { savedName ->
                                Toast.makeText(context, "Saved to Gallery ($savedName)", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { err ->
                                Toast.makeText(context, err.message ?: "Could not save photo", Toast.LENGTH_SHORT).show()
                            }
                        isSavingPhoto = false
                    }
                }
            },
            onSaveAsFile = {
                pendingSaveFile = viewerMsg
                val ext = when {
                    viewerMsg.mediaData.contains("image/png", ignoreCase = true) -> ".png"
                    viewerMsg.mediaData.contains("image/webp", ignoreCase = true) -> ".webp"
                    else -> ".jpg"
                }
                val baseName = viewerMsg.fileName.ifBlank { "Connectro_${System.currentTimeMillis()}$ext" }
                saveFileLauncher.launch(baseName)
            },
            onReply = {
                fullScreenImageMsg = null
                viewModel.setReplyTarget(viewerMsg)
            },
            onForward = {
                fullScreenImageMsg = null
                forwardMessageTarget = viewerMsg
            },
            onDeleteForEveryone = if (isMineViewer && !viewerMsg.deleted) {
                {
                    viewModel.deleteMessageForEveryone(viewerMsg.id)
                    fullScreenImageMsg = null
                }
            } else null,
            onDeleteForMe = {
                viewModel.deleteMessageForMe(viewerMsg.id)
                fullScreenImageMsg = null
            }
        )
    }
    }
}

@Composable
private fun MessagesFeedList(
    messagesState: UiState<List<Message>>,
    listState: LazyListState,
    currentUid: String,
    isGroup: Boolean,
    isPendingRequest: Boolean,
    peerUser: UserProfile?,
    memberProfiles: Map<String, UserProfile>,
    typingOthers: List<String>,
    searchQuery: String,
    hasMoreOlder: Boolean,
    loadingOlder: Boolean,
    playingId: String?,
    isPlaying: Boolean,
    voiceProgressFlow: StateFlow<Float>,
    voicePlaybackSpeed: Float = 1.0f,
    reactionPickerMsgId: String?,
    activeTheme: ChatThemeSpec = ChatThemes.Classic,
    chatNicknames: Map<String, String> = emptyMap(),
    quickEmoji: String = "👍",
    savedIds: Set<String> = emptySet(),
    onToggleReactionPicker: (Message) -> Unit,
    onSelectReaction: (Message, String) -> Unit,
    onTogglePlayVoice: (Message) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onSaveFile: (Message) -> Unit,
    onOpenImage: (Message) -> Unit,
    onOpenActions: (Message) -> Unit,
    onSwipeToReply: (Message) -> Unit,
    onOpenSenderProfile: (String) -> Unit,
    onLoadMoreOlder: (List<Message>) -> Unit,
    onCallBack: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        when (val state = messagesState) {
            is UiState.Loading -> LoadingView("Loading messages...")
            is UiState.Error -> ErrorBanner(state.message, modifier = Modifier.padding(16.dp))
            is UiState.Success -> {
                val filtered = remember(state.data, searchQuery) {
                    val trimmed = searchQuery.trim()
                    if (trimmed.isBlank()) state.data
                    else state.data.filter { msg ->
                        msg.text.contains(trimmed, ignoreCase = true) ||
                            msg.fileName.contains(trimmed, ignoreCase = true)
                    }
                }
                val lastSeenOutgoingMsgId = remember(filtered, currentUid) {
                    filtered.firstOrNull { msg ->
                        msg.senderId == currentUid &&
                            !msg.deleted &&
                            !msg.isPendingSync &&
                            msg.seenBy.any { it != currentUid }
                    }?.id
                }

                // Auto-scroll down to the latest message or typing bubble immediately
                LaunchedEffect(filtered.firstOrNull()?.id, typingOthers.isNotEmpty()) {
                    if (filtered.isNotEmpty() || typingOthers.isNotEmpty()) {
                        if (listState.firstVisibleItemIndex <= 2) {
                            listState.animateScrollToItem(0)
                        }
                    }
                }

                LazyColumn(
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (typingOthers.isNotEmpty()) {
                        item(key = "typing_indicator_bubble", contentType = "typing_indicator") {
                            val firstTypingProfile = typingOthers.firstNotNullOfOrNull { memberProfiles[it] } ?: peerUser
                            val typingNames = typingOthers.mapNotNull { memberProfiles[it]?.displayName?.ifBlank { null } }
                            TypingIndicatorBubble(
                                peerProfile = firstTypingProfile,
                                typingLabel = when {
                                    typingNames.size > 1 -> "${typingNames.take(2).joinToString(", ")} typing"
                                    isGroup && typingNames.isNotEmpty() -> "${typingNames.first()} typing"
                                    else -> "Typing"
                                }
                            )
                        }
                    }
                    items(filtered, key = { it.id }, contentType = { it.type }) { msg ->
                        val isMine = msg.senderId == currentUid
                        val senderProfile = memberProfiles[msg.senderId]
                        val seenByPeerUid = msg.seenBy.firstOrNull { it != currentUid }
                        val seenPeerProfile = seenByPeerUid?.let { memberProfiles[it] } ?: peerUser
                        val isCurrentVoice = playingId == msg.id
                        MessageBubble(
                            message = msg,
                            currentUid = currentUid,
                            isMine = isMine,
                            showSenderName = isGroup && !isMine,
                            senderVerified = senderProfile?.verified ?: false,
                            showSeenAvatar = isMine && msg.id == lastSeenOutgoingMsgId,
                            seenPeerProfile = seenPeerProfile,
                            isPlayingVoice = isCurrentVoice && isPlaying,
                            voiceProgressFlow = if (isCurrentVoice) voiceProgressFlow else null,
                            voicePlaybackSpeed = voicePlaybackSpeed,
                            showReactionPicker = reactionPickerMsgId == msg.id,
                            activeTheme = activeTheme,
                            senderDisplayName = chatNicknames[msg.senderId]?.takeIf { it.isNotBlank() } ?: msg.senderName,
                            quickEmoji = quickEmoji,
                            isBookmarked = savedIds.contains(
                                SavedMessagesRepository.bookmarkIdFor(msg.chatId, msg.id)
                            ),
                            onToggleReactionPicker = onToggleReactionPicker,
                            onSelectReaction = onSelectReaction,
                            onTogglePlayVoice = onTogglePlayVoice,
                            onCycleVoiceSpeed = onCycleVoiceSpeed,
                            onSaveFile = onSaveFile,
                            onOpenImage = onOpenImage,
                            onOpenActions = onOpenActions,
                            onSwipeToReply = onSwipeToReply,
                            onOpenSenderProfile = onOpenSenderProfile,
                            onCallBack = if (!isPendingRequest) onCallBack else null
                        )
                    }
                    if (hasMoreOlder && state.data.size >= 30) {
                        item(key = "load_older_button", contentType = "load_older") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                OutlinedButton(
                                    onClick = { onLoadMoreOlder(state.data) },
                                    enabled = !loadingOlder
                                ) {
                                    Text(if (loadingOlder) "Loading..." else "Load older messages")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val BubbleShapeMine = RoundedCornerShape(
    topStart = 20.dp,
    topEnd = 20.dp,
    bottomStart = 20.dp,
    bottomEnd = 4.dp
)
private val BubbleShapeTheirs = RoundedCornerShape(
    topStart = 20.dp,
    topEnd = 20.dp,
    bottomStart = 4.dp,
    bottomEnd = 20.dp
)
private val ImageBubbleShape = RoundedCornerShape(18.dp)
private val ReplyChipShape = RoundedCornerShape(12.dp)
private val ReplyInnerShape = RoundedCornerShape(10.dp)
private val PillShape = RoundedCornerShape(999.dp)

private val BubbleBrushMine = Brush.linearGradient(
    listOf(
        Color(0xFF1E6FFF).copy(alpha = 0.85f),
        Color(0xFF00C2A8).copy(alpha = 0.76f)
    )
)
private val BubbleBrushIncomingDark = Brush.verticalGradient(
    listOf(
        Color(0xFF1E293B).copy(alpha = 0.72f),
        Color(0xFF0F172A).copy(alpha = 0.58f)
    )
)
private val BubbleBrushIncomingLight = Brush.verticalGradient(
    listOf(
        Color.White.copy(alpha = 0.88f),
        Color(0xFFF1F5F9).copy(alpha = 0.74f)
    )
)
private val BubbleBorderMine = Color.White.copy(alpha = 0.38f)
private val BubbleBorderDark = Color.White.copy(alpha = 0.20f)
private val BubbleBorderLight = Color.White.copy(alpha = 0.82f)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun MessageBubble(
    message: Message,
    currentUid: String,
    isMine: Boolean,
    showSenderName: Boolean,
    senderVerified: Boolean,
    showSeenAvatar: Boolean,
    seenPeerProfile: UserProfile?,
    isPlayingVoice: Boolean,
    voiceProgressFlow: StateFlow<Float>?,
    voicePlaybackSpeed: Float = 1.0f,
    showReactionPicker: Boolean,
    activeTheme: ChatThemeSpec = ChatThemes.Classic,
    senderDisplayName: String = message.senderName,
    quickEmoji: String = "👍",
    isBookmarked: Boolean = false,
    onToggleReactionPicker: (Message) -> Unit,
    onSelectReaction: (Message, String) -> Unit,
    onTogglePlayVoice: (Message) -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onSaveFile: (Message) -> Unit,
    onOpenImage: (Message) -> Unit,
    onOpenActions: (Message) -> Unit,
    onSwipeToReply: (Message) -> Unit,
    onOpenSenderProfile: (String) -> Unit,
    onCallBack: ((Boolean) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val swipeOffsetAnim = remember(message.id) { Animatable(0f) }
    val replyThresholdPx = remember(density) { with(density) { 55.dp.toPx() } }
    val maxSwipePx = replyThresholdPx * 1.5f

    val isFreshMessage = remember(message.id) {
        val ts = message.createdAt?.toDate()?.time ?: System.currentTimeMillis()
        kotlin.math.abs(System.currentTimeMillis() - ts) < 3_500L
    }

    val popModifier = if (isFreshMessage) {
        var entered by remember(message.id) { mutableStateOf(false) }
        LaunchedEffect(message.id) { entered = true }
        val popProgress by animateFloatAsState(
            targetValue = if (entered) 1f else 0f,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            label = "bubble_pop"
        )
        Modifier.graphicsLayer {
            val s = 0.92f + 0.08f * popProgress
            scaleX = s
            scaleY = s
            alpha = popProgress
            transformOrigin = TransformOrigin(
                pivotFractionX = if (isMine) 0.95f else 0.05f,
                pivotFractionY = 1.0f
            )
        }
    } else {
        Modifier
    }

    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val bubbleShape = if (isMine) BubbleShapeMine else BubbleShapeTheirs
    val bubbleBrush = when {
        isMine -> activeTheme.outgoingBrush
        isDark -> BubbleBrushIncomingDark
        else -> BubbleBrushIncomingLight
    }
    val bubbleBorderColor = when {
        isMine -> BubbleBorderMine
        isDark -> BubbleBorderDark
        else -> BubbleBorderLight
    }
    val textColor = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (isMine) Color.White.copy(alpha = 0.80f) else MaterialTheme.colorScheme.onSurfaceVariant
    val isCleanImageBubble = !message.deleted && MessageType.safeValueOf(message.type) == MessageType.IMAGE

    val draggableModifier = if (!message.deleted) {
        Modifier.draggable(
            orientation = Orientation.Horizontal,
            state = rememberDraggableState { delta ->
                val cur = swipeOffsetAnim.value
                if (delta > 0f || cur > 0f) {
                    val next = (cur + delta * 0.7f).coerceIn(0f, maxSwipePx)
                    if (next >= replyThresholdPx && cur < replyThresholdPx) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    scope.launch { swipeOffsetAnim.snapTo(next) }
                }
            },
            onDragStopped = {
                if (swipeOffsetAnim.value >= replyThresholdPx) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSwipeToReply(message)
                }
                scope.launch {
                    swipeOffsetAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f)
                    )
                }
            }
        )
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(draggableModifier)
    ) {
        // Read swipeOffsetAnim inside graphicsLayer so swiping skips recomposition entirely
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 12.dp)
                .size(34.dp)
                .graphicsLayer {
                    val progress = (swipeOffsetAnim.value / replyThresholdPx).coerceIn(0f, 1f)
                    alpha = if (swipeOffsetAnim.value > 8f) progress else 0f
                    val s = 0.6f + 0.45f * progress
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(activeTheme.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Reply,
                contentDescription = "Swipe to reply",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = swipeOffsetAnim.value }
                .then(popModifier),
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
        ) {
            if (showSenderName) {
                NameWithBadge(
                    name = senderDisplayName,
                    verified = senderVerified,
                    textStyle = MaterialTheme.typography.labelSmall,
                    color = activeTheme.accent,
                    modifier = Modifier
                        .clickable { onOpenSenderProfile(message.senderId) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            AnimatedVisibility(
                visible = showReactionPicker && !message.deleted,
                enter = scaleIn(
                    initialScale = 0.72f,
                    transformOrigin = TransformOrigin(if (isMine) 0.90f else 0.10f, 1f),
                    animationSpec = MotionSpecs.BouncyScaleSpring
                ) + fadeIn(MotionSpecs.OverlayFadeSpring),
                exit = scaleOut(
                    targetScale = 0.78f,
                    transformOrigin = TransformOrigin(if (isMine) 0.90f else 0.10f, 1f),
                    animationSpec = tween(110)
                ) + fadeOut(tween(110))
            ) {
                val selectedEmoji = message.reactions[currentUid]
                Surface(
                    shape = PillShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.96f else 0.98f),
                    shadowElevation = 6.dp,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .testTag("reaction_picker_${message.id}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        val pickerEmojis = remember(quickEmoji) {
                            val defaults = Message.MESSENGER_REACTIONS.map { it.first }
                            if (quickEmoji.isNotBlank() && !defaults.contains(quickEmoji)) {
                                listOf(quickEmoji to "Quick") + Message.MESSENGER_REACTIONS.take(6)
                            } else {
                                Message.MESSENGER_REACTIONS
                            }
                        }
                        pickerEmojis.forEach { (emoji, label) ->
                            val isChosen = selectedEmoji == emoji
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isChosen) activeTheme.accent.copy(alpha = 0.20f)
                                        else Color.Transparent
                                    )
                                    .clickable { onSelectReaction(message, emoji) }
                                    .testTag("react_pick_${message.id}_$label")
                            ) {
                                Text(text = emoji, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isMine && !message.deleted) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onToggleReactionPicker(message) }
                            .testTag("quick_react_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mood,
                            contentDescription = "React to message",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

            if (isCleanImageBubble) {
                Column(
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 264.dp)
                ) {
                    if (message.replyToPreview.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                            shape = ReplyChipShape,
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .fillMaxWidth()
                        ) {
                            Text(
                                text = message.replyToPreview,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ImageBubbleShape)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), ImageBubbleShape)
                            .combinedClickable(
                                onClick = { onOpenImage(message) },
                                onLongClick = { onOpenActions(message) }
                            )
                            .testTag("photo_message_${message.id}")
                    ) {
                        if (message.mediaData.startsWith("http://") || message.mediaData.startsWith("https://")) {
                            val ctx = LocalContext.current
                            val photoReq = remember(message.mediaData, ctx) {
                                ImageRequest.Builder(ctx)
                                    .data(message.mediaData)
                                    .size(640)
                                    .crossfade(false)
                                    .build()
                            }
                            coil.compose.AsyncImage(
                                model = photoReq,
                                contentDescription = "Photo message",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 160.dp, max = 260.dp)
                            )
                        } else {
                            val bmp by produceState<ImageBitmap?>(
                                initialValue = MediaUtils.peekBase64ImageBitmap(message.mediaData, maxDimension = 640),
                                key1 = message.mediaData
                            ) {
                                if (value == null && message.mediaData.isNotBlank()) {
                                    value = withContext(Dispatchers.Default) {
                                        MediaUtils.decodeBase64ToImageBitmap(message.mediaData, maxDimension = 640)
                                    }
                                }
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp!!,
                                    contentDescription = "Photo message",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp, max = 260.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Photo", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        // Translucent overlay badge for timestamp & delivery ticks
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(ReplyInnerShape)
                                .background(Color.Black.copy(alpha = 0.58f))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = formatTimestamp(message.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                            if (isMine) {
                                val isSeen = message.seenBy.any { it != message.senderId }
                                val isDelivered = message.deliveredTo.any { it != message.senderId }
                                if (message.isPendingSync) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = "Queued for sync",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else if (!isSeen) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (isDelivered) Icons.Filled.DoneAll else Icons.Filled.Done,
                                        contentDescription = if (isDelivered) "Delivered" else "Sent",
                                        tint = Color.White,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(max = 252.dp)
                        .clip(bubbleShape)
                        .background(bubbleBrush)
                        .border(width = 1.dp, color = bubbleBorderColor, shape = bubbleShape)
                        .combinedClickable(
                            onClick = { onOpenActions(message) },
                            onLongClick = { onOpenActions(message) }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Column {
                        if (message.replyToPreview.isNotBlank() && !message.deleted) {
                            Surface(
                                color = Color.Black.copy(alpha = if (isMine) 0.18f else 0.06f),
                                shape = ReplyInnerShape,
                                modifier = Modifier.padding(bottom = 5.dp)
                            ) {
                                Text(
                                    text = message.replyToPreview,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = subColor,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }

                        when {
                            message.deleted -> {
                                Text(
                                    text = "Message deleted",
                                    fontSize = 13.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = subColor
                                )
                            }
                            MessageType.safeValueOf(message.type) == MessageType.CALL -> {
                                val isVideoCall = message.isVideo ?: false
                                val callStatusEnum = CallStatus.safeValueOf(message.callStatus)
                                val isMissedOrDeclined = callStatusEnum == CallStatus.MISSED ||
                                    callStatusEnum == CallStatus.DECLINED ||
                                    (callStatusEnum == CallStatus.ENDED && message.callDurationSec <= 0L && !isMine)
                                val badgeBg = when {
                                    isMissedOrDeclined -> MaterialTheme.colorScheme.error.copy(alpha = if (isMine) 0.34f else 0.16f)
                                    else -> if (isMine) Color.White.copy(alpha = 0.22f) else CobaltPrimary.copy(alpha = 0.14f)
                                }
                                val badgeTint = when {
                                    isMissedOrDeclined && !isMine -> MaterialTheme.colorScheme.error
                                    isMine -> Color.White
                                    else -> CobaltPrimary
                                }
                                val callHeading = when {
                                    callStatusEnum == CallStatus.MISSED ->
                                        if (isVideoCall) "Missed video call" else "Missed voice call"
                                    callStatusEnum == CallStatus.DECLINED ->
                                        if (isVideoCall) "Declined video call" else "Declined voice call"
                                    callStatusEnum == CallStatus.ENDED && message.callDurationSec > 0L ->
                                        if (isVideoCall) "Video call" else "Voice call"
                                    else ->
                                        if (isVideoCall) "Canceled video call" else "Canceled voice call"
                                }
                                val callSubtext = when {
                                    message.callDurationSec > 0L ->
                                        "${if (isMine) "Outgoing" else "Incoming"} • ${ChatRepository.formatCallDurationShort(message.callDurationSec)}"
                                    message.ringDurationSec > 0L && callStatusEnum == CallStatus.ENDED ->
                                        "${if (isMine) "Outgoing" else "Incoming"} • ${ChatRepository.formatCallDurationShort(message.ringDurationSec)}"
                                    message.ringDurationSec > 0L ->
                                        "${if (isMine) "Outgoing" else "Incoming"} • ${ChatRepository.formatCallDurationShort(message.ringDurationSec)}"
                                    else -> if (isMine) "Outgoing call" else "Incoming call"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .widthIn(min = 156.dp, max = 216.dp)
                                        .testTag("call_log_bubble_${message.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(badgeBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isMissedOrDeclined -> Icons.Filled.CallMissed
                                                isVideoCall -> Icons.Filled.Videocam
                                                else -> Icons.Filled.Call
                                            },
                                            contentDescription = callHeading,
                                            tint = badgeTint,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                        Text(
                                            text = callHeading,
                                            fontSize = 12.5.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = if (isMissedOrDeclined && !isMine) MaterialTheme.colorScheme.error else textColor
                                        )
                                        Text(
                                            text = callSubtext,
                                            fontSize = 10.5.sp,
                                            lineHeight = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = subColor
                                        )
                                    }
                                    if (onCallBack != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(if (isMine) Color.White.copy(alpha = 0.22f) else CobaltPrimary.copy(alpha = 0.14f))
                                                .clickable { onCallBack(isVideoCall) }
                                                .testTag("call_back_${message.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isVideoCall) Icons.Filled.Videocam else Icons.Filled.PhoneCallback,
                                                contentDescription = "Call back",
                                                tint = if (isMine) Color.White else CobaltPrimary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            MessageType.safeValueOf(message.type) == MessageType.VOICE -> {
                                AudioWaveformBubble(
                                    isPlaying = isPlayingVoice,
                                    progressFlow = voiceProgressFlow,
                                    durationMs = message.audioDurationMs,
                                    waveform = message.waveform,
                                    tintColor = textColor,
                                    trackBgColor = textColor.copy(alpha = 0.34f),
                                    onTogglePlay = { onTogglePlayVoice(message) },
                                    playbackSpeed = voicePlaybackSpeed,
                                    onCycleSpeed = onCycleVoiceSpeed,
                                    speedButtonTestTag = "voice_speed_toggle_${message.id}",
                                    modifier = Modifier.widthIn(min = 176.dp, max = 216.dp)
                                )
                            }
                            MessageType.safeValueOf(message.type) == MessageType.FILE -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .widthIn(max = 216.dp)
                                        .clickable { onSaveFile(message) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(textColor.copy(alpha = 0.16f))
                                    ) {
                                        Icon(
                                            Icons.Filled.Description,
                                            contentDescription = "File attachment",
                                            tint = textColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(7.dp))
                                    Column {
                                        Text(
                                            text = message.fileName.ifBlank { "Attachment" },
                                            fontSize = 12.5.sp,
                                            lineHeight = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = textColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${(message.mediaSizeBytes / 1024L).coerceAtLeast(1L)} KB • Tap to save",
                                            fontSize = 10.sp,
                                            lineHeight = 12.sp,
                                            color = subColor
                                        )
                                    }
                                }
                            }
                            else -> {
                                Text(
                                    text = message.text,
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    color = textColor
                                )
                            }
                        }

                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isBookmarked && !message.deleted) {
                                Icon(
                                    imageVector = Icons.Filled.Bookmark,
                                    contentDescription = "Saved message",
                                    tint = subColor,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                            }
                            if (message.edited && !message.deleted) {
                                Text(
                                    text = "Edited • ",
                                    fontSize = 9.5.sp,
                                    fontStyle = FontStyle.Italic,
                                    color = subColor
                                )
                            }
                            Text(
                                text = formatTimestamp(message.createdAt),
                                fontSize = 9.5.sp,
                                lineHeight = 11.sp,
                                color = subColor
                            )
                            if (isMine) {
                                val isSeen = message.seenBy.any { it != message.senderId }
                                val isDelivered = message.deliveredTo.any { it != message.senderId }
                                if (message.isPendingSync) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Filled.Schedule,
                                        contentDescription = "Queued for sync",
                                        tint = subColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else if (!isSeen) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = if (isDelivered) Icons.Filled.DoneAll else Icons.Filled.Done,
                                        contentDescription = if (isDelivered) "Delivered" else "Sent",
                                        tint = subColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

                if (!isMine && !message.deleted) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable { onToggleReactionPicker(message) }
                            .testTag("quick_react_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mood,
                            contentDescription = "React to message",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (!message.deleted && message.reactions.isNotEmpty()) {
                val grouped = remember(message.reactions) {
                    message.reactions.values
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                }
                val myEmoji = message.reactions[currentUid]
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 3.dp, start = 4.dp, end = 4.dp)
                ) {
                    grouped.forEach { (emoji, count) ->
                        val isMineReaction = myEmoji == emoji
                        Surface(
                            shape = PillShape,
                            color = if (isMineReaction) {
                                activeTheme.accent.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                            },
                            border = androidx.compose.foundation.BorderStroke(
                                width = 1.dp,
                                color = if (isMineReaction) {
                                    activeTheme.accent.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                }
                            ),
                            modifier = Modifier
                                .clip(PillShape)
                                .clickable { onSelectReaction(message, emoji) }
                                .testTag("reaction_pill_${message.id}_$emoji")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(text = emoji, fontSize = 13.sp)
                                if (count > 1) {
                                    Text(
                                        text = count.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isMineReaction) activeTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isMine && showSeenAvatar) {
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.padding(end = 2.dp)
                ) {
                    AvatarView(
                        avatarData = seenPeerProfile?.avatarData ?: "",
                        displayName = seenPeerProfile?.displayName?.ifBlank { "S" } ?: "S",
                        size = 16.dp,
                        modifier = Modifier.testTag("seen_avatar_${message.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun FullScreenPhotoViewerOverlay(
    message: Message,
    senderLabel: String,
    isMine: Boolean,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSaveToGallery: () -> Unit,
    onSaveAsFile: () -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onDeleteForEveryone: (() -> Unit)?,
    onDeleteForMe: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val viewerScope = rememberCoroutineScope()
    var showOverlay by remember { mutableStateOf(true) }
    var showMoreMenu by remember { mutableStateOf(false) }
    val scaleAnim = remember(message.id) { androidx.compose.animation.core.Animatable(1f) }
    val offsetAnim = remember(message.id) { androidx.compose.animation.core.Animatable(Offset.Zero, Offset.VectorConverter) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scaleAnim.value * zoomChange).coerceIn(1f, 4f)
        viewerScope.launch {
            scaleAnim.snapTo(nextScale)
            offsetAnim.snapTo(
                if (nextScale > 1.02f) {
                    Offset(offsetAnim.value.x + panChange.x, offsetAnim.value.y + panChange.y)
                } else {
                    Offset.Zero
                }
            )
        }
    }

    val darkLiquidGlassBrush = Brush.verticalGradient(
        listOf(
            Color(0xFF131F36).copy(alpha = 0.66f),
            Color(0xFF0A1120).copy(alpha = 0.54f)
        )
    )
    val darkGlassBorder = Color.White.copy(alpha = 0.22f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(40f)
            .background(Color.Black)
            .testTag("fullscreen_photo_viewer")
    ) {
        // Interactive pinch/double-tap image stage
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(message.id) {
                    detectTapGestures(
                        onTap = { showOverlay = !showOverlay },
                        onDoubleTap = {
                            viewerScope.launch {
                                if (scaleAnim.value > 1.15f) {
                                    launch { scaleAnim.animateTo(1f, MotionSpecs.ModalScaleSpring) }
                                    launch { offsetAnim.animateTo(Offset.Zero, spring(dampingRatio = 0.85f, stiffness = 420f)) }
                                } else {
                                    scaleAnim.animateTo(2.2f, MotionSpecs.ModalScaleSpring)
                                }
                            }
                        }
                    )
                }
                .transformable(state = transformState),
            contentAlignment = Alignment.Center
        ) {
            val mediaModifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = scaleAnim.value
                    val off = offsetAnim.value
                    scaleX = s
                    scaleY = s
                    translationX = off.x
                    translationY = off.y
                }

            if (message.mediaData.startsWith("http://") || message.mediaData.startsWith("https://")) {
                coil.compose.AsyncImage(
                    model = message.mediaData,
                    contentDescription = "Full screen photo",
                    contentScale = ContentScale.Fit,
                    modifier = mediaModifier
                )
            } else {
                val bmp by produceState<ImageBitmap?>(
                    initialValue = MediaUtils.peekBase64ImageBitmap(message.mediaData),
                    key1 = message.mediaData
                ) {
                    if (value == null && message.mediaData.isNotBlank()) {
                        value = withContext(Dispatchers.Default) {
                            MediaUtils.decodeBase64ToImageBitmap(message.mediaData)
                        }
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!,
                        contentDescription = "Full screen photo",
                        contentScale = ContentScale.Fit,
                        modifier = mediaModifier
                    )
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        // Top Liquid Glass Bar (Back, Sender/Time, Download, 3-dot Menu)
        AnimatedVisibility(
            visible = showOverlay,
            enter = slideInVertically(MotionSpecs.ModalSlideSpring) { -it } + fadeIn(MotionSpecs.OverlayFadeSpring),
            exit = slideOutVertically(MotionSpecs.ModalSlideSpring) { -it } + fadeOut(tween(130)),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                val topShape = RoundedCornerShape(24.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(topShape)
                        .background(darkLiquidGlassBrush)
                        .border(1.dp, darkGlassBorder, topShape)
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .clickable(onClick = onDismiss)
                            .testTag("photo_viewer_close")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Close photo viewer",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    ) {
                        Text(
                            text = senderLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatTimestamp(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CobaltPrimary.copy(alpha = 0.30f))
                            .border(1.dp, CobaltPrimary.copy(alpha = 0.55f), CircleShape)
                            .clickable(enabled = !isSaving, onClick = onSaveToGallery)
                            .testTag("photo_viewer_download")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Download,
                                contentDescription = "Save to gallery",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    Box {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .clickable { showMoreMenu = true }
                                .testTag("photo_viewer_more")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Photo options",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Save to Gallery") },
                                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onSaveToGallery()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Save as file...") },
                                leadingIcon = { Icon(Icons.Filled.Description, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onSaveAsFile()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Forward") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onForward()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Reply") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onReply()
                                }
                            )
                            if (onDeleteForEveryone != null) {
                                DropdownMenuItem(
                                    text = { Text("Delete for everyone", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.DeleteForever,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showMoreMenu = false
                                        onDeleteForEveryone()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete for me", color = if (isMine) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = if (isMine) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMoreMenu = false
                                    onDeleteForMe()
                                }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Floating Liquid Glass Action Bar (Lifted safely above system navigation bar)
        AnimatedVisibility(
            visible = showOverlay,
            enter = slideInVertically(MotionSpecs.ModalSlideSpring) { it } + fadeIn(MotionSpecs.OverlayFadeSpring),
            exit = slideOutVertically(MotionSpecs.ModalSlideSpring) { it } + fadeOut(tween(130)),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 18.dp, top = 8.dp)
            ) {
                val barShape = RoundedCornerShape(28.dp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(barShape)
                        .background(darkLiquidGlassBrush)
                        .border(1.dp, darkGlassBorder, barShape)
                        .padding(8.dp)
                ) {
                    val primaryPillShape = RoundedCornerShape(22.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1.25f)
                            .height(48.dp)
                            .clip(primaryPillShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        CobaltPrimary.copy(alpha = 0.92f),
                                        CyanPulse.copy(alpha = 0.86f)
                                    )
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.36f), primaryPillShape)
                            .clickable(enabled = !isSaving, onClick = onSaveToGallery)
                            .testTag("photo_viewer_save_button")
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isSaving) "Saving..." else "Save",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    val glassPillShape = RoundedCornerShape(22.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(glassPillShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.24f), glassPillShape)
                            .clickable(onClick = onForward)
                            .testTag("photo_viewer_forward_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Forward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Forward",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(glassPillShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.24f), glassPillShape)
                            .clickable(onClick = onReply)
                            .testTag("photo_viewer_reply_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Reply",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ForwardMessageFullScreen(
    sourceMessage: Message,
    userChats: List<com.example.model.Chat>,
    memberProfiles: Map<String, UserProfile>,
    currentUser: UserProfile,
    onDismiss: () -> Unit,
    onForward: (selectedChats: List<com.example.model.Chat>, customNote: String, onDone: () -> Unit) -> Unit,
    onShareExternally: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    var searchText by remember { mutableStateOf("") }
    var customMessage by remember { mutableStateOf("") }
    var selectedChatIds by remember { mutableStateOf(setOf<String>()) }
    var isSending by remember { mutableStateOf(false) }

    val filteredChats = remember(userChats, memberProfiles, searchText, currentUser.uid) {
        val q = searchText.trim().lowercase()
        if (q.isEmpty()) {
            userChats
        } else {
            userChats.filter { targetChat ->
                val isGrp = ChatType.safeValueOf(targetChat.type) == ChatType.GROUP
                val otherId = targetChat.memberUids.firstOrNull { it != currentUser.uid }
                val otherProf = otherId?.let { memberProfiles[it] }
                val label = if (isGrp) {
                    targetChat.title.ifBlank { "Group Chat" }
                } else {
                    otherProf?.displayName?.ifBlank { "@${otherProf.username}" } ?: "User"
                }
                val handle = otherProf?.username.orEmpty()
                label.lowercase().contains(q) || handle.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
            .liquidBackdrop()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .testTag("forward_full_screen")
    ) {
        // Top Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            LiquidGlassIconButton(
                onClick = onDismiss,
                size = 40.dp,
                modifier = Modifier.testTag("forward_back_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Forward Message",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (selectedChatIds.isEmpty()) {
                        "Select one or more recipients"
                    } else {
                        "${selectedChatIds.size} selected"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedChatIds.isEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
            LiquidGlassIconButton(
                onClick = onShareExternally,
                size = 40.dp,
                modifier = Modifier.testTag("forward_share_external_button")
            ) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = "Share externally",
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // Forwarded Content Preview Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                val msgType = MessageType.safeValueOf(sourceMessage.type)
                if (msgType == MessageType.IMAGE) {
                    val previewShape = RoundedCornerShape(10.dp)
                    if (sourceMessage.mediaData.startsWith("http://") || sourceMessage.mediaData.startsWith("https://")) {
                        coil.compose.AsyncImage(
                            model = sourceMessage.mediaData,
                            contentDescription = "Photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(previewShape)
                        )
                    } else {
                        val bmp by produceState<ImageBitmap?>(
                            initialValue = MediaUtils.peekBase64ImageBitmap(sourceMessage.mediaData),
                            key1 = sourceMessage.mediaData
                        ) {
                            if (value == null && sourceMessage.mediaData.isNotBlank()) {
                                value = withContext(Dispatchers.Default) {
                                    MediaUtils.decodeBase64ToImageBitmap(sourceMessage.mediaData)
                                }
                            }
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp!!,
                                contentDescription = "Photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(previewShape)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when (msgType) {
                                    MessageType.VOICE -> Icons.Filled.Mic
                                    MessageType.FILE -> Icons.Filled.Description
                                    else -> Icons.AutoMirrored.Filled.Forward
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Forwarding ${
                            when (msgType) {
                                MessageType.IMAGE -> "Photo"
                                MessageType.VOICE -> "Voice note"
                                MessageType.FILE -> "File"
                                else -> "Message"
                            }
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = when (msgType) {
                            MessageType.IMAGE -> "Photo attachment"
                            MessageType.VOICE -> "Voice message (${formatDuration(sourceMessage.audioDurationMs)})"
                            MessageType.FILE -> sourceMessage.fileName.ifBlank { "Attachment" }
                            else -> sourceMessage.text
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            placeholder = { Text("Search people or groups...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (searchText.isNotEmpty()) {
                    IconButton(onClick = { searchText = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag("forward_search_input")
        )

        // Recipient list
        if (filteredChats.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                Text(
                    text = if (userChats.isEmpty()) "No conversations available." else "No matching conversations.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(filteredChats, key = { it.id }) { targetChat ->
                    val isGrp = ChatType.safeValueOf(targetChat.type) == ChatType.GROUP
                    val otherId = targetChat.memberUids.firstOrNull { it != currentUser.uid }
                    val otherProf = otherId?.let { memberProfiles[it] }
                    val label = if (isGrp) {
                        targetChat.title.ifBlank { "Group Chat" }
                    } else {
                        otherProf?.displayName?.ifBlank { "@${otherProf.username}" } ?: "User"
                    }
                    val subLabel = if (isGrp) {
                        "${targetChat.memberUids.size} members"
                    } else {
                        otherProf?.username?.let { "@$it" }.orEmpty()
                    }
                    val isSelected = selectedChatIds.contains(targetChat.id)

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable(enabled = !isSending) {
                                selectedChatIds = if (isSelected) {
                                    selectedChatIds - targetChat.id
                                } else {
                                    selectedChatIds + targetChat.id
                                }
                            }
                            .testTag("forward_recipient_${targetChat.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            AvatarView(
                                avatarData = if (isGrp) "" else (otherProf?.avatarData ?: ""),
                                displayName = label,
                                size = 44.dp,
                                isOnline = !isGrp && (otherProf?.isActuallyOnline() == true)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                NameWithBadge(
                                    name = label,
                                    verified = !isGrp && (otherProf?.verified == true),
                                    textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                if (subLabel.isNotBlank()) {
                                    Text(
                                        text = subLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = if (isSelected) "Selected" else "Not selected",
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Custom Message Input & Forward Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = customMessage,
                    onValueChange = { customMessage = it },
                    placeholder = { Text("Write a message to include (optional)...") },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forward_custom_message_input")
                )
                Button(
                    onClick = {
                        val targets = userChats.filter { selectedChatIds.contains(it.id) }
                        if (targets.isNotEmpty() && !isSending) {
                            isSending = true
                            onForward(targets, customMessage) {
                                isSending = false
                            }
                        }
                    },
                    enabled = selectedChatIds.isNotEmpty() && !isSending,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("forward_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Forwarding...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (selectedChatIds.isEmpty()) {
                                "Select recipients to forward"
                            } else {
                                "Forward to ${selectedChatIds.size}"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingIndicatorBubble(
    peerProfile: UserProfile?,
    typingLabel: String
) {
    val infiniteTransition = rememberInfiniteTransition(label = "liquid_typing_dots")
    val dot0 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, delayMillis = 0, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_dot_0"
    )
    val dot1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, delayMillis = 140, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_dot_1"
    )
    val dot2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -6f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, delayMillis = 280, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "typing_dot_2"
    )

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag("liquid_glass_typing_indicator")
    ) {
        if (peerProfile != null) {
            AvatarView(
                avatarData = peerProfile.avatarData,
                displayName = peerProfile.displayName,
                size = 28.dp,
                isOnline = peerProfile.isActuallyOnline()
            )
        }
        Box(
            modifier = Modifier
                .liquidGlass(
                    shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = 6.dp,
                        bottomEnd = 20.dp
                    ),
                    elevationAlpha = 0.88f
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf(dot0, dot1, dot2).forEach { yOff ->
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .graphicsLayer { translationY = yOff }
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(CobaltPrimary, CyanPulse)
                                )
                            )
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = typingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun HoldToRecordAnimatedBar(
    durationMs: Long,
    amplitudes: List<Long>,
    willCancel: Boolean,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "hold_rec_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hold_dot_alpha"
    )
    val slideOffset by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hold_slide_hint"
    )
    val bars = remember(amplitudes) {
        if (amplitudes.isEmpty()) List(20) { 20L } else amplitudes.takeLast(20)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (willCancel) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        },
        modifier = modifier
            .height(48.dp)
            .padding(end = 6.dp)
            .testTag("hold_voice_recorder_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(if (willCancel) MaterialTheme.colorScheme.error else OnlineGreen)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatDuration(durationMs),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (willCancel) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
            )
            Spacer(Modifier.width(10.dp))
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                bars.forEach { amp ->
                    val targetHeight by animateDpAsState(
                        targetValue = (6 + (amp.coerceIn(8L, 100L) / 100f) * 20).dp,
                        animationSpec = tween(90),
                        label = "hold_bar_h"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(targetHeight)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (willCancel) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                }
                            )
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (willCancel) "Release to cancel" else "< Slide to cancel",
                style = MaterialTheme.typography.labelSmall,
                color = if (willCancel) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                modifier = Modifier.offset { IntOffset(slideOffset.roundToInt(), 0) }
            )
        }
    }
}

@Composable
private fun TapVoiceRecorderStudio(
    durationMs: Long,
    amplitudes: List<Long>,
    currentLevel: Float,
    onCancel: () -> Unit,
    onSend: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "tap_studio_pulse")
    val ringScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tap_ring_scale"
    )
    val ringAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tap_ring_alpha"
    )
    val bars = remember(amplitudes) {
        if (amplitudes.isEmpty()) List(28) { 18L } else amplitudes
    }

    Surface(
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
        tonalElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tap_voice_recorder_studio")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Recording Voice",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = formatDuration(durationMs),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                bars.forEach { amp ->
                    val animatedHeight by animateDpAsState(
                        targetValue = (8 + (amp.coerceIn(8L, 100L) / 100f) * 34).dp,
                        animationSpec = tween(85),
                        label = "studio_bar_h"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(animatedHeight)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(CyanPulse, CobaltPrimary)
                                )
                            )
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .testTag("tap_voice_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Cancel voice recording",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }

                Box(contentAlignment = Alignment.Center) {
                    val dynamicHalo = ringScale + currentLevel * 0.25f
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .scale(dynamicHalo)
                            .alpha(ringAlpha)
                            .clip(CircleShape)
                            .background(CobaltPrimary)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(CobaltPrimary, CyanPulse)))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Button(
                    onClick = onSend,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tap_voice_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Send Voice", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

