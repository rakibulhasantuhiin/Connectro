package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.calls.ConnectroCallManager
import com.example.model.AppNotification
import com.example.model.FollowRequest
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
    onOpenChat: (String) -> Unit
) {
    val context = LocalContext.current
    val isSelf = targetUid == currentUser.uid
    val selectedState by socialViewModel.selectedProfile.collectAsStateWithLifecycle()
    val relStatus by socialViewModel.relationshipStatus.collectAsStateWithLifecycle()
    val feedback by socialViewModel.feedbackMessage.collectAsStateWithLifecycle()
    var showReportDialog by remember { mutableStateOf(false) }
    var messageError by remember { mutableStateOf<String?>(null) }
    var pendingCallTarget by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val target = pendingCallTarget
        pendingCallTarget = null
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted && target != null) {
            ConnectroCallManager.startOutgoingCall(
                context = context,
                currentUser = currentUser,
                targetUser = target.first,
                isVideo = target.second
            )
        } else if (!micGranted) {
            messageError = "Microphone permission is required for calls."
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
                        text = if (isSelf) "My Profile" else "Profile",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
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

        val canViewFullProfile = !profile.isPrivateAccount() || isSelf || relStatus == "FOLLOWING"

        val isOnlineNow = canViewFullProfile && profile.isActuallyOnline(nowMs)
        val lastSeenMs = profile.resolvedLastSeenMs()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AvatarView(
                avatarData = profile.avatarData,
                displayName = profile.displayName,
                size = 96.dp,
                isOnline = isOnlineNow
            )
            Spacer(Modifier.height(14.dp))
            NameWithBadge(
                name = profile.displayName,
                verified = profile.verified,
                textStyle = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "@${profile.username}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier.liquidGlass(RoundedCornerShape(12.dp), elevationAlpha = 0.80f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (profile.isPrivateAccount()) Icons.Filled.Lock else Icons.Filled.Public,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (profile.isPrivateAccount()) "Private" else "Public",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                if (canViewFullProfile) {
                    Text(
                        text = when {
                            isOnlineNow -> "Online now"
                            lastSeenMs > 0L -> "Last seen ${formatLastSeenMillis(lastSeenMs, nowMs)}"
                            else -> "Offline"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isOnlineNow) OnlineGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (canViewFullProfile) {
                if (profile.bio.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.78f)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier.liquidGlass(RoundedCornerShape(14.dp), elevationAlpha = 0.80f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Cake,
                                contentDescription = "Birth Date",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Born ${profile.formattedBirthDate()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .liquidGlass(RoundedCornerShape(14.dp), elevationAlpha = 0.80f)
                            .clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Connectro UID", profile.uid))
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "UID: ${profile.uid.take(12)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy UID", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.82f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Private Account",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "This Account is Private",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Follow to view bio, details, stories & calls, or send a Message Request.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProfileStatBox(
                    value = profile.followersCount.toString(),
                    label = "Followers",
                    modifier = Modifier.weight(1f),
                    onClick = { if (canViewFullProfile) onOpenFollowers(profile.uid, !profile.isPrivateAccount()) }
                )
                ProfileStatBox(
                    value = profile.followingCount.toString(),
                    label = "Following",
                    modifier = Modifier.weight(1f),
                    onClick = { if (canViewFullProfile) onOpenFollowers(profile.uid, !profile.isPrivateAccount()) }
                )
            }

            Spacer(Modifier.height(20.dp))

            if (isSelf) {
                Button(
                    onClick = onEditProfile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Edit Profile")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenVerification,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = VerifiedBlue)
                    Spacer(Modifier.width(8.dp))
                    Text(if (profile.verified) "Verified Badge Active" else "Request Blue Tick Verification")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { socialViewModel.toggleFollow(currentUser, profile) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            when (relStatus) {
                                "FOLLOWING" -> "Following"
                                "REQUESTED" -> "Requested"
                                else -> if (profile.isPrivateAccount()) "Follow Request" else "Follow"
                            }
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
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(if (canViewFullProfile) "Message" else "Msg Request", maxLines = 1)
                    }
                    if (canViewFullProfile) {
                        LiquidGlassIconButton(
                            onClick = {
                                messageError = null
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    ConnectroCallManager.startOutgoingCall(context, currentUser, profile, isVideo = false)
                                } else {
                                    pendingCallTarget = profile to false
                                    callPermissionsLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                                }
                            },
                            size = 46.dp,
                            accentTint = OnlineGreen,
                            modifier = Modifier.testTag("profile_call_button")
                        ) {
                            Icon(
                                Icons.Filled.Call,
                                contentDescription = "Voice Call",
                                tint = OnlineGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = {
                                messageError = null
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic && hasCam) {
                                    ConnectroCallManager.startOutgoingCall(context, currentUser, profile, isVideo = true)
                                } else {
                                    pendingCallTarget = profile to true
                                    callPermissionsLauncher.launch(
                                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                    )
                                }
                            },
                            size = 46.dp,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("profile_video_call_button")
                        ) {
                            Icon(
                                Icons.Filled.Videocam,
                                contentDescription = "Video Call",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { socialViewModel.blockUser(profile) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Block")
                    }
                    OutlinedButton(
                        onClick = { showReportDialog = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Report")
                    }
                }
            }

            if (messageError != null) {
                Spacer(Modifier.height(14.dp))
                ErrorBanner(message = messageError!!)
            }

            if (feedback != null) {
                Spacer(Modifier.height(14.dp))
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
private fun ProfileStatBox(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.80f)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
