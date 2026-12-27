package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ConnectroSoundEffects
import com.example.data.MediaUtils
import com.example.data.SavedMessagesRepository
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.model.AppNotification
import com.example.model.FeedPost
import com.example.model.FollowRequest
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.formatLastSeenMillis
import com.example.ui.components.formatTimestamp
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.VerifiedBlue
import com.example.viewmodel.ChatListViewModel
import com.example.viewmodel.FeedViewModel
import com.example.viewmodel.SavedMessagesViewModel
import com.example.viewmodel.SessionViewModel
import com.example.viewmodel.SocialViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    targetUid: String,
    currentUser: UserProfile,
    socialViewModel: SocialViewModel,
    chatListViewModel: ChatListViewModel,
    onBack: (() -> Unit)? = null,
    onEditProfile: () -> Unit,
    onOpenFollowers: (String, Boolean) -> Unit,
    onOpenVerification: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenSavedMessages: (() -> Unit)? = null,
    isAdmin: Boolean = false,
    feedViewModel: FeedViewModel? = null,
    savedMessagesViewModel: SavedMessagesViewModel? = null,
    storiesState: UiState<List<Story>> = UiState.Loading,
    onOpenStoryViewer: (List<Story>, Int) -> Unit = { _, _ -> },
    onOpenPostDetail: (String, Boolean) -> Unit = { _, _ -> },
    onUpdateCoverPhoto: ((String, (Result<Unit>) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val isSelf = targetUid == currentUser.uid
    val selectedState by socialViewModel.selectedProfile.collectAsStateWithLifecycle()
    val relStatus by socialViewModel.relationshipStatus.collectAsStateWithLifecycle()
    val feedback by socialViewModel.feedbackMessage.collectAsStateWithLifecycle()
    var showReportDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var isUpdatingCover by remember { mutableStateOf(false) }
    var messageError by remember { mutableStateOf<String?>(null) }
    var isGridView by remember(targetUid) { mutableStateOf(false) }
    var reactorsPostId by remember { mutableStateOf<String?>(null) }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val updater = onUpdateCoverPhoto ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        isUpdatingCover = true
        messageError = null
        scope.launch {
            val encodedResult = MediaUtils.compressCoverPhotoToBase64(
                context = context,
                uri = uri,
                targetWidth = 1000,
                targetHeight = 340,
                maxBytes = 310_000
            )
            encodedResult.onSuccess { encoded ->
                updater(encoded.dataUriOrBase64) { saveResult ->
                    isUpdatingCover = false
                    saveResult.onSuccess {
                        Toast.makeText(context, "Cover photo updated", Toast.LENGTH_SHORT).show()
                    }.onFailure { err ->
                        messageError = err.message ?: "Failed to update cover photo."
                    }
                }
            }.onFailure { err ->
                isUpdatingCover = false
                messageError = err.message ?: "Could not process selected cover image."
            }
        }
    }

    LaunchedEffect(targetUid) {
        socialViewModel.clearFeedback()
        if (!isSelf) socialViewModel.loadUserProfile(targetUid)
    }

    val displayedUser: UserProfile? = if (isSelf) currentUser else (selectedState as? UiState.Success)?.data
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(displayedUser?.uid, displayedUser?.lastHeartbeatAt, displayedUser?.lastSeenAt, displayedUser?.online) {
        nowMs = System.currentTimeMillis()
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val myReactionsState = feedViewModel?.myReactions?.collectAsStateWithLifecycle()
    val myReactions = myReactionsState?.value ?: emptyMap()
    val savedIdsState = savedMessagesViewModel?.savedIds?.collectAsStateWithLifecycle()
    val savedIds = savedIdsState?.value ?: emptySet()
    val activeReactorsState = feedViewModel?.activeReactors?.collectAsStateWithLifecycle()
    val isLoadingReactorsState = feedViewModel?.isLoadingReactors?.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onBack != null) {
                        LiquidGlassIconButton(onClick = onBack, size = 40.dp) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isSelf) "My Profile" else displayedUser?.username?.let { "@$it" } ?: "Profile",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (onBack == null) 6.dp else 0.dp)
                    )
                    if (isSelf) {
                        LiquidGlassIconButton(
                            onClick = onEditProfile,
                            size = 40.dp,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edit profile",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    if (displayedUser != null) {
                        Box {
                            LiquidGlassIconButton(
                                onClick = { showProfileMenu = true },
                                size = 40.dp,
                                modifier = Modifier.testTag("profile_more_menu_button")
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "More options",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showProfileMenu,
                                onDismissRequest = { showProfileMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("About this profile") },
                                    leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                                    onClick = {
                                        showProfileMenu = false
                                        showAboutDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Copy @username") },
                                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        showProfileMenu = false
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Connectro Username", "@${displayedUser.username}"))
                                        Toast.makeText(context, "Username copied", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Share profile") },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                                    onClick = {
                                        showProfileMenu = false
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "Check out ${displayedUser.displayName} (@${displayedUser.username}) on Connectro")
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Share Profile"))
                                    }
                                )
                                if (isSelf && onUpdateCoverPhoto != null) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = {
                                            Text(if (displayedUser.coverData.isNotBlank()) "Change cover photo" else "Add cover photo")
                                        },
                                        leadingIcon = { Icon(Icons.Filled.CameraAlt, contentDescription = null) },
                                        onClick = {
                                            showProfileMenu = false
                                            coverPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                    )
                                    if (displayedUser.coverData.isNotBlank()) {
                                        DropdownMenuItem(
                                            text = { Text("Remove cover photo", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Filled.Delete,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                showProfileMenu = false
                                                isUpdatingCover = true
                                                onUpdateCoverPhoto("") { res ->
                                                    isUpdatingCover = false
                                                    res.onSuccess {
                                                        Toast.makeText(context, "Cover photo removed", Toast.LENGTH_SHORT).show()
                                                    }.onFailure { err ->
                                                        messageError = err.message ?: "Failed to remove cover photo."
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                                if (isSelf && onOpenSavedMessages != null) {
                                    DropdownMenuItem(
                                        text = { Text("Saved items") },
                                        leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                                        onClick = {
                                            showProfileMenu = false
                                            onOpenSavedMessages()
                                        }
                                    )
                                }
                                if (!isSelf) {
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Report user") },
                                        leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                        onClick = {
                                            showProfileMenu = false
                                            showReportDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Block user", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.Block,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showProfileMenu = false
                                            socialViewModel.blockUser(displayedUser)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (!isSelf && selectedState is UiState.Loading) {
            LoadingView("Loading profile...", modifier = Modifier.padding(innerPadding))
            return@Scaffold
        }
        val profile = displayedUser
        if (profile == null) {
            ErrorBanner(
                message = (selectedState as? UiState.Error)?.message ?: "User profile unavailable",
                modifier = Modifier
                    .padding(innerPadding)
                    .padding(16.dp)
            )
            return@Scaffold
        }

        val canViewFullProfile = !profile.isPrivateAccount() || isSelf || isAdmin || relStatus == "FOLLOWING"
        val isOnlineNow = canViewFullProfile && profile.isActuallyOnline(nowMs)
        val lastSeenMs = profile.resolvedLastSeenMs()

        val authorPostsFlow = remember(profile.uid, canViewFullProfile, feedViewModel) {
            if (canViewFullProfile && feedViewModel != null) {
                feedViewModel.observePostsByAuthor(profile.uid)
            } else {
                flowOf(emptyList())
            }
        }
        val authorPosts by authorPostsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

        val allStories = (storiesState as? UiState.Success)?.data.orEmpty()
        val userStories = remember(allStories, profile.uid, canViewFullProfile) {
            if (canViewFullProfile) allStories.filter { it.userId == profile.uid } else emptyList()
        }
        val hasActiveStory = userStories.isNotEmpty()

        val coverBrush = remember(isDark, profile.uid) {
            if (isDark) {
                Brush.linearGradient(
                    colors = listOf(Color(0xFF0E2A5C), Color(0xFF1D4ED8), Color(0xFF0F766E))
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1D4ED8), Color(0xFF2563EB), Color(0xFF0EA5E9))
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .testTag("user_profile_lazy_list"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Modern Liquid Glass Cover + Overlapping Avatar Card
                item(key = "profile_header_card") {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = if (isDark) Color(0xDE10192C) else Color(0xF6FFFFFF),
                        border = BorderStroke(
                            1.dp,
                            if (isDark) Color(0x26FFFFFF) else Color(0x160F172A)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Cover Banner (auto-adjusted 1000:340) + Avatar overlap
                            Box(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 38.dp)
                                        .aspectRatio(1000f / 340f)
                                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 20.dp, bottomEnd = 20.dp))
                                        .background(coverBrush)
                                ) {
                                    if (profile.coverData.isNotBlank()) {
                                        FeedPostImage(
                                            mediaData = profile.coverData,
                                            contentDescription = "Cover photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color.Black.copy(alpha = 0.28f),
                                                            Color.Transparent,
                                                            Color.Black.copy(alpha = 0.16f)
                                                        )
                                                    )
                                                )
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(110.dp)
                                                .align(Alignment.TopEnd)
                                                .offset(x = 24.dp, y = (-26).dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.14f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .align(Alignment.BottomStart)
                                                .offset(x = 18.dp, y = 20.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF38BDF8).copy(alpha = 0.24f))
                                        )
                                    }

                                    // Privacy badge floating top-start
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.36f),
                                        border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.28f)),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                if (profile.isPrivateAccount()) Icons.Filled.Lock else Icons.Filled.Public,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                if (profile.isPrivateAccount()) "Private" else "Public",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    // Self Cover Photo Edit button (bottom-end)
                                    if (isSelf && onUpdateCoverPhoto != null) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.Black.copy(alpha = 0.50f),
                                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.36f)),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable(enabled = !isUpdatingCover) {
                                                    coverPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                }
                                                .testTag("profile_cover_edit_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                if (isUpdatingCover) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(12.dp),
                                                        strokeWidth = 1.6.dp,
                                                        color = Color.White
                                                    )
                                                } else {
                                                    Icon(
                                                        Icons.Filled.CameraAlt,
                                                        contentDescription = "Edit cover photo",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (isUpdatingCover) "Saving…" else if (profile.coverData.isNotBlank()) "Edit Cover" else "Add Cover",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }

                                // Overlapping Avatar with Story Ring
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .size(86.dp)
                                        .clip(CircleShape)
                                        .background(if (isDark) Color(0xFF10192C) else Color.White)
                                        .padding(3.5.dp)
                                        .then(
                                            if (hasActiveStory) {
                                                Modifier
                                                    .clip(CircleShape)
                                                    .background(StoryGradientRingBrush)
                                                    .padding(2.5.dp)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clip(CircleShape)
                                        .clickable(enabled = hasActiveStory) {
                                            val startIdx = allStories.indexOfFirst { it.userId == profile.uid }.coerceAtLeast(0)
                                            onOpenStoryViewer(allStories, startIdx)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AvatarView(
                                        avatarData = profile.avatarData,
                                        displayName = profile.displayName,
                                        size = if (hasActiveStory) 74.dp else 79.dp,
                                        isOnline = isOnlineNow
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                NameWithBadge(
                                    name = profile.displayName,
                                    verified = profile.verified,
                                    textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = buildString {
                                        append("@${profile.username}")
                                        if (canViewFullProfile) {
                                            append(" • ")
                                            append(
                                                when {
                                                    isOnlineNow -> "Online now"
                                                    lastSeenMs > 0L -> "Last seen ${formatLastSeenMillis(lastSeenMs, nowMs)}"
                                                    else -> "Offline"
                                                }
                                            )
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isOnlineNow) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (canViewFullProfile && profile.bio.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = profile.bio,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (canViewFullProfile) {
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.Cake,
                                                contentDescription = "Birth Date",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Born ${profile.formattedBirthDate()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                // Compact inline 3-stat strip with vertical dividers
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isDark) Color(0x55182236) else Color(0xFFF4F6FA),
                                    border = BorderStroke(
                                        0.6.dp,
                                        if (isDark) Color(0x18FFFFFF) else Color(0x100F172A)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ProfileInlineStat(
                                            value = if (canViewFullProfile) authorPosts.size.toString() else "—",
                                            label = "Posts",
                                            modifier = Modifier.weight(1f),
                                            onClick = {}
                                        )
                                        VerticalDivider(
                                            modifier = Modifier.height(22.dp),
                                            color = if (isDark) Color(0x22FFFFFF) else Color(0x1A0F172A)
                                        )
                                        ProfileInlineStat(
                                            value = profile.followersCount.toString(),
                                            label = "Followers",
                                            modifier = Modifier.weight(1f),
                                            onClick = { if (canViewFullProfile) onOpenFollowers(profile.uid, !profile.isPrivateAccount()) }
                                        )
                                        VerticalDivider(
                                            modifier = Modifier.height(22.dp),
                                            color = if (isDark) Color(0x22FFFFFF) else Color(0x1A0F172A)
                                        )
                                        ProfileInlineStat(
                                            value = profile.followingCount.toString(),
                                            label = "Following",
                                            modifier = Modifier.weight(1f),
                                            onClick = { if (canViewFullProfile) onOpenFollowers(profile.uid, !profile.isPrivateAccount()) }
                                        )
                                    }
                                }

                                // Sleek Action Buttons (Call & Video removed; Block & Report moved to ⋮ menu)
                                Spacer(Modifier.height(10.dp))
                                if (isSelf) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = onEditProfile,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp)
                                                .testTag("profile_edit_primary_btn"),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp)
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Edit Profile", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                                        }
                                        if (onOpenSavedMessages != null) {
                                            OutlinedButton(
                                                onClick = onOpenSavedMessages,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(44.dp)
                                                    .testTag("profile_saved_messages_button"),
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp)
                                            ) {
                                                Icon(
                                                    Icons.Filled.Bookmark,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text("Saved", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    OutlinedButton(
                                        onClick = onOpenVerification,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(42.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Filled.Verified, contentDescription = null, tint = VerifiedBlue, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (profile.verified) "Verified Badge Active" else "Request Blue Tick Verification",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { socialViewModel.toggleFollow(currentUser, profile) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(
                                                when (relStatus) {
                                                    "FOLLOWING" -> "Following"
                                                    "REQUESTED" -> "Requested"
                                                    else -> if (profile.isPrivateAccount()) "Request" else "Follow"
                                                },
                                                maxLines = 1
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                messageError = null
                                                chatListViewModel.startDirectChat(profile.uid) { res ->
                                                    res.onSuccess(onOpenChat)
                                                        .onFailure { messageError = it.message ?: "Unable to start conversation." }
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(44.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (canViewFullProfile) "Message" else "Msg Req", maxLines = 1)
                                        }
                                    }
                                }

                                if (messageError != null) {
                                    Spacer(Modifier.height(10.dp))
                                    ErrorBanner(message = messageError!!)
                                }

                                if (feedback != null) {
                                    Spacer(Modifier.height(10.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            feedback!!,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Privacy Gate OR Posts Section
                if (!canViewFullProfile) {
                    item(key = "private_account_lock_card") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (isDark) Color(0xDE10192C) else Color(0xF6FFFFFF),
                            border = BorderStroke(
                                1.dp,
                                if (isDark) Color(0x26FFFFFF) else Color(0x160F172A)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("private_profile_lock_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = "Private Account",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Text(
                                    text = "This Account is Private",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Follow @${profile.username} to view their posts, bio, details, and stories.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    // Posts Header + Grid/List Toggle
                    item(key = "profile_posts_header") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isDark) Color(0xDC10192C) else Color(0xF4FFFFFF),
                            border = BorderStroke(
                                0.8.dp,
                                if (isDark) Color(0x20FFFFFF) else Color(0x120F172A)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Posts",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = authorPosts.size.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (!isGridView) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { isGridView = false }
                                        .testTag("profile_posts_list_toggle")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ViewList,
                                            contentDescription = "List view",
                                            tint = if (!isGridView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isGridView) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { isGridView = true }
                                        .testTag("profile_posts_grid_toggle")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.GridView,
                                            contentDescription = "Grid view",
                                            tint = if (isGridView) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (authorPosts.isEmpty()) {
                        item(key = "profile_posts_empty") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = if (isDark) Color(0xC810192C) else Color(0xECFFFFFF),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                EmptyStateView(
                                    title = "No posts yet",
                                    subtitle = if (isSelf) "Share your first photo, vibe, or thought from Home."
                                    else "@${profile.username} hasn't shared any posts yet."
                                )
                            }
                        }
                    } else if (isGridView) {
                        val rows = authorPosts.chunked(3)
                        items(
                            items = rows,
                            key = { row -> "grid_${row.joinToString("_") { it.id }}" }
                        ) { rowPosts ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowPosts.forEach { post ->
                                    ProfilePostGridTile(
                                        post = post,
                                        onClick = { onOpenPostDetail(post.id, false) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowPosts.size) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(
                            items = authorPosts,
                            key = { it.id }
                        ) { post ->
                            LaunchedEffect(post.id, post.reactionsCount) {
                                feedViewModel?.ensureMyReactionLoaded(post.id, post.reactionsCount)
                            }
                            FeedPostCard(
                                post = post,
                                currentUid = currentUser.uid,
                                isAdmin = isAdmin,
                                myReaction = myReactions[post.id],
                                isSaved = savedIds.contains(SavedMessagesRepository.postBookmarkIdFor(post.id)),
                                hasActiveStory = hasActiveStory,
                                onOpenAuthorStory = if (hasActiveStory) {
                                    {
                                        val startIdx = allStories.indexOfFirst { it.userId == profile.uid }.coerceAtLeast(0)
                                        onOpenStoryViewer(allStories, startIdx)
                                    }
                                } else null,
                                onReact = { type, forceSet ->
                                    feedViewModel?.toggleOrSetReaction(
                                        post = post,
                                        reactor = currentUser,
                                        type = type,
                                        forceSetWithoutToggleOff = forceSet,
                                        onError = { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                },
                                onOpenComments = { onOpenPostDetail(post.id, true) },
                                onOpenPostDetail = { onOpenPostDetail(post.id, false) },
                                onOpenReactors = {
                                    reactorsPostId = post.id
                                    feedViewModel?.openReactors(post.id)
                                },
                                onShare = {
                                    feedViewModel?.recordShare(post.id)
                                    val shareText = buildString {
                                        append("${post.authorName} (@${post.authorUsername}) on Connectro")
                                        if (post.text.isNotBlank()) {
                                            append(":\n\n")
                                            append(post.text)
                                        }
                                    }
                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(Intent.createChooser(sendIntent, "Share Post"))
                                },
                                onToggleSave = savedMessagesViewModel?.let { svm ->
                                    {
                                        svm.togglePostBookmark(post) { res ->
                                            res.onSuccess { saved ->
                                                Toast.makeText(
                                                    context,
                                                    if (saved) "Saved to Bookmarks" else "Removed from Saved",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "Could not update bookmark",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                },
                                onOpenAuthorProfile = {},
                                onDeletePost = {
                                    feedViewModel?.deletePost(post.id) { res ->
                                        res.onSuccess {
                                            Toast.makeText(context, "Post deleted", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "Could not delete post",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (reactorsPostId != null && feedViewModel != null) {
            DisposableEffect(reactorsPostId) {
                onDispose { feedViewModel.closeReactors() }
            }
            ReactorsBottomSheet(
                reactors = activeReactorsState?.value ?: emptyList(),
                isLoading = isLoadingReactorsState?.value ?: false,
                onDismiss = {
                    reactorsPostId = null
                    feedViewModel.closeReactors()
                },
                onOpenUserProfile = { uid ->
                    reactorsPostId = null
                    feedViewModel.closeReactors()
                    if (uid != targetUid) {
                        onOpenFollowers(uid, true)
                    }
                }
            )
        }

        if (showAboutDialog) {
            val joinedText = remember(profile.createdAt) {
                profile.createdAt?.toDate()?.let { date ->
                    SimpleDateFormat("MMMM d, yyyy", Locale.getDefault()).format(date)
                } ?: "Unknown"
            }
            AlertDialog(
                onDismissRequest = { showAboutDialog = false },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("About this profile")
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Filled.CalendarToday,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text("Date joined", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(joinedText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                if (profile.isPrivateAccount()) Icons.Filled.Lock else Icons.Filled.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text("Account privacy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (profile.isPrivateAccount()) "Private account" else "Public account",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        if (profile.verified) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Verified,
                                    contentDescription = null,
                                    tint = VerifiedBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("Verified Connectro account", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                        if (canViewFullProfile) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Cake,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text("Birthday", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(profile.formattedBirthDate(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        HorizontalDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Connectro UID", profile.uid))
                                    Toast.makeText(context, "UID copied", Toast.LENGTH_SHORT).show()
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Account ID", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(profile.uid, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(
                                Icons.Filled.ContentCopy,
                                contentDescription = "Copy UID",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAboutDialog = false }) {
                        Text("Close")
                    }
                }
            )
        }

        if (showReportDialog) {
            var reason by remember { mutableStateOf("Fake account or impersonation") }
            var details by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showReportDialog = false },
                title = { Text("Report @${profile.username}") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it.take(100) },
                            label = { Text("Reason") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = details,
                            onValueChange = { details = it.take(400) },
                            label = { Text("Details") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        socialViewModel.reportUser(profile, reason, details)
                        showReportDialog = false
                    }) { Text("Submit") }
                },
                dismissButton = {
                    TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
                }
            )
        }
    }
}

@Composable
private fun ProfilePostGridTile(
    post: FeedPost,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val themeBrush = remember(post.cardTheme, post.mediaData) {
        if (post.mediaData.isBlank()) cardThemeGradient(post.cardTheme) else null
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xD8152136) else Color(0xFFF1F5F9),
        border = BorderStroke(0.6.dp, if (isDark) Color(0x20FFFFFF) else Color(0x140F172A)),
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("profile_post_tile_${post.id}")
    ) {
        if (post.mediaData.isNotBlank()) {
            FeedPostImage(
                mediaData = post.mediaData,
                contentDescription = post.text.ifBlank { "Post photo" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (themeBrush != null) Modifier.background(themeBrush)
                        else Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                                )
                            )
                        )
                    )
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = post.text.ifBlank { "Post" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (themeBrush != null) Color.White else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProfileInlineStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FollowersFollowingScreen(
    targetUid: String,
    isPublic: Boolean,
    currentUser: UserProfile,
    socialViewModel: SocialViewModel,
    incomingRequests: List<FollowRequest>,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val isSelf = targetUid == currentUser.uid
    var tab by remember { mutableIntStateOf(0) }
    val followersState by socialViewModel.followersList.collectAsStateWithLifecycle()
    val followingState by socialViewModel.followingList.collectAsStateWithLifecycle()
    val feedback by socialViewModel.feedbackMessage.collectAsStateWithLifecycle()

    LaunchedEffect(targetUid) {
        socialViewModel.clearFeedback()
        socialViewModel.loadConnections(targetUid, isPublic)
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(onClick = onBack, size = 40.dp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                    Text("Connections", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.80f)
            ) {
                TabRow(
                    selectedTabIndex = tab,
                    containerColor = Color.Transparent,
                    divider = {}
                ) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Followers") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Following") })
                    if (isSelf) {
                        Tab(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            text = { Text("Requests (${incomingRequests.size})") }
                        )
                    }
                }
            }

            if (feedback != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = feedback!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            when (tab) {
                0 -> ConnectionsListBody(followersState, onOpenUserProfile)
                1 -> ConnectionsListBody(followingState, onOpenUserProfile)
                2 -> {
                    if (incomingRequests.isEmpty()) {
                        EmptyStateView(
                            title = "No pending requests",
                            subtitle = "Follow requests for private accounts appear here."
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(incomingRequests, key = { it.id }) { req ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onOpenUserProfile(req.fromUid) }
                                        ) {
                                            AvatarView(req.fromAvatar, req.fromName, size = 44.dp)
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(req.fromName, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "@${req.fromUsername}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            socialViewModel.respondFollowRequest(req, accept = false, currentUser = currentUser)
                                        }) { Text("Reject") }
                                        Spacer(Modifier.width(6.dp))
                                        Button(onClick = {
                                            socialViewModel.respondFollowRequest(req, accept = true, currentUser = currentUser)
                                            socialViewModel.loadConnections(targetUid, isPublic)
                                        }) { Text("Accept") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionsListBody(
    state: UiState<List<UserProfile>>,
    onOpenUserProfile: (String) -> Unit
) {
    when (state) {
        is UiState.Loading -> LoadingView("Loading list...")
        is UiState.Error -> ErrorBanner(state.message, modifier = Modifier.padding(16.dp))
        is UiState.Success -> {
            if (state.data.isEmpty()) {
                EmptyStateView(title = "Empty list", subtitle = "No connections to display yet.")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.data, key = { it.uid }, contentType = { "connection_row" }) { user ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
                                .clickable { onOpenUserProfile(user.uid) }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                AvatarView(user.avatarData, user.displayName, size = 44.dp, isOnline = user.isActuallyOnline())
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    NameWithBadge(user.displayName, user.verified)
                                    Text("@${user.username}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationRequestScreen(
    currentUser: UserProfile,
    socialViewModel: SocialViewModel,
    onBack: () -> Unit
) {
    val request by socialViewModel.myVerificationRequest.collectAsStateWithLifecycle()
    val feedback by socialViewModel.feedbackMessage.collectAsStateWithLifecycle()

    var category by remember { mutableStateOf("Creator / Public Figure") }
    var reason by remember { mutableStateOf("") }
    var refLink by remember { mutableStateOf("") }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(onClick = onBack, size = 40.dp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                    Text("Blue Tick Verification", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(20.dp), elevationAlpha = 0.86f)
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = VerifiedBlue, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (currentUser.verified) "Your account is Verified" else "Verification Status: ${request?.status ?: "NOT_REQUESTED"}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (request?.adminNote?.isNotBlank() == true) {
                            Text("Admin note: ${request!!.adminNote}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (!currentUser.verified && request?.status != "PENDING") {
                Spacer(Modifier.height(20.dp))
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(60) },
                    label = { Text("Category (e.g. Creator, Brand, Journalist)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(500) },
                    label = { Text("Why should your account be verified?") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = refLink,
                    onValueChange = { refLink = it.take(300) },
                    label = { Text("Official Website or Reference Link (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { socialViewModel.submitVerification(currentUser, category, reason, refLink) },
                    enabled = reason.trim().length >= 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_verification_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Submit Verification Request")
                }
            }

            if (feedback != null) {
                Spacer(Modifier.height(12.dp))
                Text(feedback!!, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    sessionViewModel: SessionViewModel,
    onOpenUserProfile: (String) -> Unit,
    onOpenFollowRequests: () -> Unit
) {
    val state by sessionViewModel.notificationsState.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text("Notifications", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
    ) { innerPadding ->
        when (val s = state) {
            is UiState.Loading -> LoadingView("Loading notifications...", modifier = Modifier.padding(innerPadding))
            is UiState.Error -> ErrorBanner(s.message, modifier = Modifier.padding(innerPadding).padding(16.dp))
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    EmptyStateView(
                        title = "All caught up",
                        subtitle = "Follow requests, verification updates, and alerts appear here.",
                        modifier = Modifier.padding(innerPadding)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(s.data, key = { it.id }, contentType = { "notification_row" }) { notif ->
                            NotificationCard(
                                notif = notif,
                                onClick = {
                                    sessionViewModel.markNotificationRead(notif.id)
                                    when (notif.type) {
                                        "FOLLOW_REQUEST" -> onOpenFollowRequests()
                                        else -> {
                                            val uidToOpen = notif.targetId.ifBlank { notif.actorUid }
                                            if (uidToOpen.isNotBlank()) onOpenUserProfile(uidToOpen)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationCard(notif: AppNotification, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = if (notif.read) 0.78f else 0.94f)
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarView(notif.actorAvatar, notif.actorName, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(notif.title, style = MaterialTheme.typography.titleSmall)
                Text(notif.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(formatTimestamp(notif.createdAt), style = MaterialTheme.typography.labelSmall)
        }
    }
}
