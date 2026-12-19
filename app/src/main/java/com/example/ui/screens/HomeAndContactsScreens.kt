package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import com.example.ui.theme.MotionSpecs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.calls.ConnectroCallManager
import com.example.data.NetworkStatus
import com.example.model.Chat
import com.example.model.ChatType
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.CallHistoryFilter
import com.example.ui.components.CallHistorySection
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.ChatListViewModel
import com.example.viewmodel.SocialViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeChatListScreen(
    currentUser: UserProfile,
    isAdmin: Boolean,
    unreadNotificationsCount: Int,
    chatListViewModel: ChatListViewModel,
    onOpenChat: (String) -> Unit,
    onOpenContacts: () -> Unit,
    onOpenStoryViewer: (List<Story>, Int) -> Unit,
    onOpenCreateStory: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    networkStatus: NetworkStatus = NetworkStatus(),
    lowDataMode: Boolean = false
) {
    val chatsState by chatListViewModel.chatsState.collectAsStateWithLifecycle()
    val storiesState by chatListViewModel.storiesState.collectAsStateWithLifecycle()
    val peerProfiles by chatListViewModel.peerProfiles.collectAsStateWithLifecycle()
    val chatMembers by chatListViewModel.chatMembersMap.collectAsStateWithLifecycle()
    val searchQuery by chatListViewModel.searchQuery.collectAsStateWithLifecycle()

    var showSearch by remember { mutableStateOf(false) }
    var chatFilterTab by remember { mutableStateOf("ALL") }
    var pinErrorMessage by remember { mutableStateOf<String?>(null) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f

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
                    if (showSearch) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { chatListViewModel.updateSearch(it) },
                            placeholder = { Text("Search conversations...") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = Color.Transparent,
                                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Text(
                            text = "Connectro",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                        )
                    }

                    LiquidGlassIconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) chatListViewModel.updateSearch("")
                        },
                        size = 40.dp
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search chats",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (isAdmin) {
                        LiquidGlassIconButton(
                            onClick = onOpenAdminPanel,
                            size = 40.dp,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("home_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = "Admin Panel",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    LiquidGlassIconButton(
                        onClick = onOpenNotifications,
                        size = 40.dp,
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationsCount > 0) {
                                    Badge { Text(unreadNotificationsCount.coerceAtMost(99).toString()) }
                                }
                            }
                        ) {
                            Icon(
                                Icons.Filled.Notifications,
                                contentDescription = "Notifications",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    LiquidGlassIconButton(
                        onClick = onOpenSettings,
                        size = 40.dp,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Settings",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenContacts,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                contentColor = Color.White,
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.75f),
                        shape = CircleShape
                    )
                    .testTag("new_chat_fab")
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "New message")
            }
        }
    ) { innerPadding ->
        val successChats = (chatsState as? UiState.Success)?.data
        val incomingRequests = remember(successChats, currentUser.uid) {
            successChats?.filter { it.isIncomingRequestFor(currentUser.uid) }.orEmpty()
        }
        val inboxChats = remember(successChats, currentUser.uid, chatMembers) {
            successChats?.filter { !it.isIncomingRequestFor(currentUser.uid) }
                ?.sortedWith(
                    compareByDescending<Chat> { chatMembers[it.id]?.pinned == true }
                        .thenByDescending { chat ->
                            if (chatMembers[chat.id]?.pinned == true) {
                                (chatMembers[chat.id]?.pinnedAt ?: chat.lastMessageAt ?: chat.updatedAt ?: chat.createdAt)?.toDate()?.time ?: 0L
                            } else {
                                0L
                            }
                        }
                        .thenByDescending { chat ->
                            (chat.lastMessageAt ?: chat.updatedAt ?: chat.createdAt)?.toDate()?.time ?: 0L
                        }
                )
                .orEmpty()
        }
        val activeTab = if (incomingRequests.isEmpty() && chatFilterTab == "REQUESTS") {
            "ALL"
        } else {
            chatFilterTab
        }
        val sourceList = if (activeTab == "REQUESTS") incomingRequests else inboxChats
        val filteredChats = remember(sourceList, searchQuery, currentUser.uid, peerProfiles) {
            val trimmed = searchQuery.trim()
            if (trimmed.isBlank()) sourceList
            else sourceList.filter { chat ->
                val title = resolveChatTitle(chat, currentUser.uid, peerProfiles)
                title.contains(trimmed, ignoreCase = true) ||
                    chat.lastMessageText.contains(trimmed, ignoreCase = true)
            }
        }
        val pinnedFilteredChats = remember(filteredChats, chatMembers, activeTab) {
            if (activeTab == "REQUESTS") emptyList()
            else filteredChats.filter { chatMembers[it.id]?.pinned == true }
        }
        val unpinnedFilteredChats = remember(filteredChats, chatMembers, activeTab) {
            if (activeTab == "REQUESTS") filteredChats
            else filteredChats.filter { chatMembers[it.id]?.pinned != true }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp)
        ) {
            if (!networkStatus.isConnected || lowDataMode) {
                item {
                    Surface(
                        color = if (!networkStatus.isConnected) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("home_connectivity_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (!networkStatus.isConnected) {
                                    "Offline — messages queue locally & send when data connects"
                                } else {
                                    "Ultra-Lite Mode — reduced SIM data & instant sync"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (!networkStatus.isConnected) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }
                }
            }

            if (pinErrorMessage != null) {
                item(key = "pin_error_banner", contentType = "error_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("pin_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = pinErrorMessage ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { pinErrorMessage = null },
                                modifier = Modifier.testTag("dismiss_pin_error_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .liquidGlass(RoundedCornerShape(22.dp), elevationAlpha = 0.74f)
                ) {
                    StoriesStrip(
                        currentUser = currentUser,
                        storiesState = storiesState,
                        onAddStory = onOpenCreateStory,
                        onViewStories = onOpenStoryViewer
                    )
                }
            }

            when (val state = chatsState) {
                is UiState.Loading -> {
                    item {
                        LoadingView("Loading conversations...", modifier = Modifier.height(280.dp))
                    }
                }
                is UiState.Error -> {
                    item {
                        ErrorBanner(
                            message = state.message,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    if (incomingRequests.isNotEmpty()) {
                        item(key = "requests_filter_bar", contentType = "filter_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = activeTab == "ALL",
                                    onClick = { chatFilterTab = "ALL" },
                                    label = { Text("Chats (${inboxChats.size})") },
                                    modifier = Modifier.testTag("chats_filter_all")
                                )
                                FilterChip(
                                    selected = activeTab == "REQUESTS",
                                    onClick = { chatFilterTab = "REQUESTS" },
                                    label = { Text("Requests (${incomingRequests.size})") },
                                    modifier = Modifier.testTag("chats_filter_requests")
                                )
                            }
                        }
                    }

                    val filtered = filteredChats
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateView(
                                title = if (activeTab == "REQUESTS") "No message requests" else "No conversations yet",
                                subtitle = if (activeTab == "REQUESTS") {
                                    "Requests from accounts you don't follow will appear here."
                                } else {
                                    "Search for people by @username or start a group chat to begin messaging."
                                },
                                imageRes = R.drawable.img_empty_chats,
                                actionLabel = if (activeTab == "REQUESTS") null else "Find People",
                                onAction = if (activeTab == "REQUESTS") null else onOpenContacts
                            )
                        }
                    } else if (activeTab == "ALL" && pinnedFilteredChats.isNotEmpty()) {
                        item(key = "pinned_section_header", contentType = "section_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp)
                                    .testTag("pinned_chats_header"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(13.dp)
                                        .graphicsLayer { rotationZ = 45f }
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Pinned (${pinnedFilteredChats.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        items(pinnedFilteredChats, key = { it.id }, contentType = { "chat_row" }) { chat ->
                            val otherUid = chat.memberUids.firstOrNull { it != currentUser.uid }
                            val otherUser = otherUid?.let { peerProfiles[it] }
                            val member = chatMembers[chat.id]
                            val unread = member?.unreadCount ?: 0L
                            val isMuted = member?.muted == true
                            ChatListRow(
                                chat = chat,
                                currentUid = currentUser.uid,
                                otherUser = otherUser,
                                nowMs = nowMs,
                                title = resolveChatTitle(chat, currentUser.uid, peerProfiles),
                                unreadCount = unread,
                                isPinned = true,
                                isMuted = isMuted,
                                isIncomingRequest = chat.isIncomingRequestFor(currentUser.uid),
                                isOutgoingRequest = chat.isOutgoingRequestFrom(currentUser.uid),
                                onAcceptRequest = { chatListViewModel.acceptMessageRequest(chat) },
                                onDeclineRequest = { chatListViewModel.declineMessageRequest(chat.id) },
                                onTogglePin = {
                                    chatListViewModel.toggleChatPin(chat, pinned = false) { res ->
                                        res.onFailure { err ->
                                            pinErrorMessage = err.message ?: "Failed to unpin chat"
                                        }
                                    }
                                },
                                onToggleMute = {
                                    chatListViewModel.toggleChatMute(chat, muted = !isMuted) { res ->
                                        res.onFailure { err ->
                                            pinErrorMessage = err.message ?: "Failed to update mute"
                                        }
                                    }
                                },
                                onClick = { onOpenChat(chat.id) },
                                onOpenProfile = {
                                    if (otherUid != null) onOpenUserProfile(otherUid)
                                }
                            )
                        }
                        if (unpinnedFilteredChats.isNotEmpty()) {
                            item(key = "recent_section_header", contentType = "section_header") {
                                Text(
                                    text = "Recent",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 6.dp)
                                )
                            }
                            items(unpinnedFilteredChats, key = { it.id }, contentType = { "chat_row" }) { chat ->
                                val otherUid = chat.memberUids.firstOrNull { it != currentUser.uid }
                                val otherUser = otherUid?.let { peerProfiles[it] }
                                val member = chatMembers[chat.id]
                                val unread = member?.unreadCount ?: 0L
                                val isMuted = member?.muted == true
                                ChatListRow(
                                    chat = chat,
                                    currentUid = currentUser.uid,
                                    otherUser = otherUser,
                                    nowMs = nowMs,
                                    title = resolveChatTitle(chat, currentUser.uid, peerProfiles),
                                    unreadCount = unread,
                                    isPinned = false,
                                    isMuted = isMuted,
                                    isIncomingRequest = chat.isIncomingRequestFor(currentUser.uid),
                                    isOutgoingRequest = chat.isOutgoingRequestFrom(currentUser.uid),
                                    onAcceptRequest = { chatListViewModel.acceptMessageRequest(chat) },
                                    onDeclineRequest = { chatListViewModel.declineMessageRequest(chat.id) },
                                    onTogglePin = {
                                        chatListViewModel.toggleChatPin(chat, pinned = true) { res ->
                                            res.onFailure { err ->
                                                pinErrorMessage = err.message ?: "Failed to pin chat"
                                            }
                                        }
                                    },
                                    onToggleMute = {
                                        chatListViewModel.toggleChatMute(chat, muted = !isMuted) { res ->
                                            res.onFailure { err ->
                                                pinErrorMessage = err.message ?: "Failed to update mute"
                                            }
                                        }
                                    },
                                    onClick = { onOpenChat(chat.id) },
                                    onOpenProfile = {
                                        if (otherUid != null) onOpenUserProfile(otherUid)
                                    }
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.id }, contentType = { "chat_row" }) { chat ->
                            val otherUid = chat.memberUids.firstOrNull { it != currentUser.uid }
                            val otherUser = otherUid?.let { peerProfiles[it] }
                            val member = chatMembers[chat.id]
                            val unread = member?.unreadCount ?: 0L
                            val isPinned = member?.pinned == true
                            val isMuted = member?.muted == true
                            ChatListRow(
                                chat = chat,
                                currentUid = currentUser.uid,
                                otherUser = otherUser,
                                nowMs = nowMs,
                                title = resolveChatTitle(chat, currentUser.uid, peerProfiles),
                                unreadCount = unread,
                                isPinned = isPinned,
                                isMuted = isMuted,
                                isIncomingRequest = chat.isIncomingRequestFor(currentUser.uid),
                                isOutgoingRequest = chat.isOutgoingRequestFrom(currentUser.uid),
                                onAcceptRequest = { chatListViewModel.acceptMessageRequest(chat) },
                                onDeclineRequest = { chatListViewModel.declineMessageRequest(chat.id) },
                                onTogglePin = {
                                    chatListViewModel.toggleChatPin(chat, pinned = !isPinned) { res ->
                                        res.onFailure { err ->
                                            pinErrorMessage = err.message ?: "Failed to update pin"
                                        }
                                    }
                                },
                                onToggleMute = {
                                    chatListViewModel.toggleChatMute(chat, muted = !isMuted) { res ->
                                        res.onFailure { err ->
                                            pinErrorMessage = err.message ?: "Failed to update mute"
                                        }
                                    }
                                },
                                onClick = { onOpenChat(chat.id) },
                                onOpenProfile = {
                                    if (otherUid != null) onOpenUserProfile(otherUid)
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
private fun StoriesStrip(
    currentUser: UserProfile,
    storiesState: UiState<List<Story>>,
    onAddStory: () -> Unit,
    onViewStories: (List<Story>, Int) -> Unit
) {
    val stories = (storiesState as? UiState.Success)?.data ?: emptyList()
    val grouped = remember(stories) { stories.groupBy { it.userId }.values.toList() }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "add_story", contentType = "add_story") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable(onClick = onAddStory)
                    .testTag("add_story_button")
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    AvatarView(
                        avatarData = currentUser.avatarData,
                        displayName = currentUser.displayName,
                        size = 60.dp
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "Add story",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your story",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(grouped, key = { it.first().userId }, contentType = { "story_item" }) { userStories ->
            val first = userStories.first()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(68.dp)
                    .clickable { onViewStories(userStories, 0) }
            ) {
                AvatarView(
                    avatarData = first.authorAvatar,
                    displayName = first.authorName,
                    size = 60.dp,
                    hasStoryRing = true
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (first.userId == currentUser.uid) "Me" else first.authorName.substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private val CachedChatRowShape = RoundedCornerShape(18.dp)
private val CachedSkeletonLineShape = RoundedCornerShape(6.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatListRow(
    chat: Chat,
    currentUid: String,
    otherUser: UserProfile?,
    nowMs: Long = System.currentTimeMillis(),
    title: String,
    unreadCount: Long,
    isPinned: Boolean = false,
    isMuted: Boolean = false,
    isIncomingRequest: Boolean = false,
    isOutgoingRequest: Boolean = false,
    onAcceptRequest: () -> Unit = {},
    onDeclineRequest: () -> Unit = {},
    onTogglePin: () -> Unit = {},
    onToggleMute: () -> Unit = {},
    onClick: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val isGroup = ChatType.safeValueOf(chat.type) == ChatType.GROUP
    val isTyping = chat.typingUids.any { it != currentUid }
    val haptic = LocalHapticFeedback.current
    var showRowMenu by remember { mutableStateOf(false) }
    val pinnedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .liquidGlass(CachedChatRowShape, elevationAlpha = 0.85f)
            .then(
                if (isPinned) Modifier.border(1.dp, pinnedBorderColor, CachedChatRowShape)
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    if (!isIncomingRequest) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showRowMenu = true
                    }
                }
            )
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("chat_item_${chat.id}")
    ) {
        if (!isIncomingRequest) {
            DropdownMenu(
                expanded = showRowMenu,
                onDismissRequest = { showRowMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text(if (isPinned) "Unpin chat" else "Pin chat") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = null,
                            tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = if (isPinned) Modifier.graphicsLayer { rotationZ = 45f } else Modifier
                        )
                    },
                    modifier = Modifier.testTag("chat_row_pin_action_${chat.id}"),
                    onClick = {
                        showRowMenu = false
                        onTogglePin()
                    }
                )
                DropdownMenuItem(
                    text = { Text(if (isMuted) "Unmute notifications" else "Mute notifications") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isMuted) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = if (isMuted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.testTag("chat_row_mute_action_${chat.id}"),
                    onClick = {
                        showRowMenu = false
                        onToggleMute()
                    }
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarView(
                    avatarData = if (isGroup) "" else (otherUser?.avatarData ?: ""),
                    displayName = title.ifBlank { "U" },
                    size = 54.dp,
                    isOnline = !isGroup && !isIncomingRequest && (otherUser?.isActuallyOnline(nowMs) == true),
                    modifier = if (!isGroup) Modifier.clickable(onClick = onOpenProfile) else Modifier
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Top) {
                        if (title.isNotBlank()) {
                            NameWithBadge(
                                name = title,
                                verified = !isGroup && (otherUser?.verified == true),
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 24.dp, top = 4.dp)
                                    .height(14.dp)
                                    .clip(CachedSkeletonLineShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatTimestamp(chat.lastMessageAt ?: chat.updatedAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isTyping && !isIncomingRequest && !isOutgoingRequest && chat.lastMessageType == "CALL") {
                            Icon(
                                imageVector = if (chat.lastMessageText.contains("video", ignoreCase = true)) {
                                    Icons.Filled.Videocam
                                } else {
                                    Icons.Filled.Call
                                },
                                contentDescription = null,
                                tint = if (chat.lastMessageText.contains("Missed", ignoreCase = true) ||
                                    chat.lastMessageText.contains("Declined", ignoreCase = true)
                                ) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(
                            text = when {
                                isTyping -> "typing..."
                                isIncomingRequest -> "Message request • ${chat.lastMessageText.ifBlank { "Tap to review" }}"
                                isOutgoingRequest -> "Request pending • ${chat.lastMessageText.ifBlank { "Waiting for acceptance" }}"
                                chat.lastMessageText.isNotBlank() -> chat.lastMessageText
                                else -> "Tap to start chatting"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                isTyping -> MaterialTheme.colorScheme.primary
                                isIncomingRequest -> MaterialTheme.colorScheme.primary
                                chat.lastMessageType == "CALL" &&
                                    (chat.lastMessageText.contains("Missed", ignoreCase = true) ||
                                        chat.lastMessageText.contains("Declined", ignoreCase = true)) ->
                                    MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (unreadCount > 0L || isIncomingRequest) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (isMuted) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.NotificationsOff,
                                contentDescription = "Muted chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier
                                    .size(14.dp)
                                    .testTag("chat_mute_badge_${chat.id}")
                            )
                        }
                        if (isPinned) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = "Pinned chat",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(15.dp)
                                    .graphicsLayer { rotationZ = 45f }
                                    .testTag("chat_pin_badge_${chat.id}")
                            )
                        }
                        if (unreadCount > 0L) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primary,
                                shape = CircleShape
                            ) {
                                Text(
                                    text = unreadCount.coerceAtMost(99L).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (isIncomingRequest) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDeclineRequest,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("decline_msg_request_${chat.id}")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Decline")
                    }
                    Button(
                        onClick = onAcceptRequest,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("accept_msg_request_${chat.id}")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Accept")
                    }
                }
            }
        }
    }
}

private fun resolveChatTitle(
    chat: Chat,
    currentUid: String,
    profiles: Map<String, UserProfile>
): String {
    if (ChatType.safeValueOf(chat.type) == ChatType.GROUP) {
        return chat.title.ifBlank { "Group Chat" }
    }
    val otherUid = chat.memberUids.firstOrNull { it != currentUid } ?: currentUid
    val peer = profiles[otherUid]
    val fallback = peer?.displayName?.ifBlank {
        peer.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: ""
    }.orEmpty()
    return chat.displayNameFor(otherUid, fallback)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsSearchScreen(
    currentUser: UserProfile,
    socialViewModel: SocialViewModel,
    chatListViewModel: ChatListViewModel,
    onOpenUserProfile: (String) -> Unit,
    onOpenChat: (String) -> Unit
) {
    val context = LocalContext.current
    val searchResults by socialViewModel.searchResults.collectAsStateWithLifecycle()
    val callHistory by chatListViewModel.callHistory.collectAsStateWithLifecycle()
    val peerProfiles by chatListViewModel.peerProfiles.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Contacts & People, 1 = Call History
    var callHistoryFilter by rememberSaveable { mutableStateOf(CallHistoryFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var showGroupDialog by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var pendingCallRequest by remember { mutableStateOf<Triple<UserProfile, String, Boolean>?>(null) }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val pending = pendingCallRequest
        pendingCallRequest = null
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted && pending != null) {
            ConnectroCallManager.startOutgoingCall(
                context = context,
                currentUser = currentUser,
                targetUser = pending.first,
                chatId = pending.second,
                isVideo = pending.third
            )
        } else if (!micGranted && pending != null) {
            actionError = "Microphone permission is required to place calls."
        }
    }

    val launchCallWithPermissions: (UserProfile, String, Boolean) -> Unit = { target, chatIdArg, isVideo ->
        actionError = null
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
                chatId = chatIdArg,
                isVideo = isVideo
            )
        } else {
            pendingCallRequest = Triple(target, chatIdArg, isVideo)
            val perms = if (isVideo) {
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            } else {
                arrayOf(Manifest.permission.RECORD_AUDIO)
            }
            callPermissionsLauncher.launch(perms)
        }
    }

    val phoneContacts by socialViewModel.phoneContacts.collectAsStateWithLifecycle()
    val phoneContactsSyncing by socialViewModel.phoneContactsSyncing.collectAsStateWithLifecycle()
    val phoneContactsError by socialViewModel.phoneContactsError.collectAsStateWithLifecycle()
    val phoneContactsSyncedOnce by socialViewModel.phoneContactsSyncedOnce.collectAsStateWithLifecycle()
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted) {
            socialViewModel.syncPhoneContacts(context)
        } else {
            actionError = "Contacts permission was denied. Enable Contacts access in system settings to find friends by phone number."
        }
    }

    LaunchedEffect(Unit) {
        socialViewModel.refreshDiscoverableUsers(force = false)
    }

    LaunchedEffect(hasContactsPermission) {
        if (hasContactsPermission) {
            socialViewModel.syncPhoneContacts(context)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "People",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            val peopleCount = (searchResults as? UiState.Success)?.data?.size
                            Text(
                                text = if (selectedTab == 0) {
                                    if (peopleCount != null) "$peopleCount users on Connectro" else "Discover all people"
                                } else {
                                    "${callHistory.size} recorded call${if (callHistory.size == 1) "" else "s"}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selectedTab == 0) {
                            LiquidGlassIconButton(
                                onClick = { showGroupDialog = true },
                                size = 42.dp,
                                accentTint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("create_group_button")
                            ) {
                                Icon(
                                    Icons.Filled.GroupAdd,
                                    contentDescription = "Create group chat",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 2-Tab Liquid Glass Segmented Switcher: Contacts & People | Call History
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(20.dp), elevationAlpha = 0.88f)
                        .padding(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val tabs = listOf(
                            Triple(0, "Contacts & People", Icons.Filled.People),
                            Triple(1, "Call History", Icons.Filled.History)
                        )
                        tabs.forEach { (idx, label, icon) ->
                            val selected = selectedTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .then(
                                        if (selected) {
                                            Modifier.background(
                                                Brush.linearGradient(listOf(CobaltPrimary, CyanPulse))
                                            )
                                        } else {
                                            Modifier.background(Color.Transparent)
                                        }
                                    )
                                    .clickable { selectedTab = idx }
                                    .padding(vertical = 10.dp, horizontal = 8.dp)
                                    .testTag(if (idx == 0) "people_tab_contacts" else "people_tab_call_history"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            if (actionError != null) {
                ErrorBanner(message = actionError!!)
                Spacer(Modifier.height(8.dp))
            }

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.16f).toInt() } +
                        fadeIn(MotionSpecs.OverlayFadeSpring)) togetherWith
                        (slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.16f).toInt() } +
                            fadeOut(tween(120)))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "people_tab_swap"
            ) { activeTab ->
            if (activeTab == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(20.dp), elevationAlpha = 0.85f)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            socialViewModel.searchUsers(it)
                        },
                        placeholder = { Text("Search name, @username, or UID") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("contacts_search_input")
                    )
                }

                Spacer(Modifier.height(10.dp))

                val filteredPhoneContacts = remember(phoneContacts, query) {
                    val trimmed = query.trim().lowercase().removePrefix("@")
                    if (trimmed.isBlank()) {
                        phoneContacts
                    } else {
                        phoneContacts.filter {
                            it.displayNameLower.contains(trimmed) ||
                                it.username.contains(trimmed) ||
                                it.uid.lowercase() == trimmed
                        }
                    }
                }
                val phoneContactIds = remember(phoneContacts) {
                    phoneContacts.map { it.uid }.toSet()
                }

                when (val state = searchResults) {
                    is UiState.Loading -> LoadingView("Loading contacts...")
                    is UiState.Error -> ErrorBanner(state.message, onRetry = { socialViewModel.refreshDiscoverableUsers(force = true) })
                    is UiState.Success -> {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 84.dp)
                        ) {
                            if (!hasContactsPermission) {
                                item(key = "phone_contacts_sync_card") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.86f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Contacts,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Phone Contacts on Connectro",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = "Allow Contacts access once to automatically discover friends when they join.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Button(
                                                onClick = {
                                                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.testTag("sync_phone_contacts_button")
                                            ) {
                                                Text("Allow", style = MaterialTheme.typography.labelLarge)
                                            }
                                        }
                                    }
                                }
                            } else if (phoneContactsError != null) {
                                item(key = "phone_contacts_error") {
                                    ErrorBanner(phoneContactsError!!)
                                }
                            }

                            if (filteredPhoneContacts.isNotEmpty()) {
                                item(key = "header_phone_contacts") {
                                    Text(
                                        text = "From Your Phone Contacts (${filteredPhoneContacts.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                                    )
                                }
                                items(filteredPhoneContacts, key = { "phone_${it.uid}" }, contentType = { "person_row" }) { person ->
                                    PersonDirectoryRow(
                                        person = person,
                                        inPhoneContacts = true,
                                        onOpenUserProfile = onOpenUserProfile,
                                        onVoiceCall = { launchCallWithPermissions(person, "", false) },
                                        onVideoCall = { launchCallWithPermissions(person, "", true) },
                                        onMessage = {
                                            chatListViewModel.startDirectChat(person.uid) { res ->
                                                res.onSuccess(onOpenChat)
                                                    .onFailure { actionError = it.message }
                                            }
                                        },
                                        tagPrefix = "phone_contact"
                                    )
                                }
                                item(key = "header_all_people") {
                                    Text(
                                        text = "All Connectro Users (${state.data.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                                    )
                                }
                            }

                            if (state.data.isEmpty() && filteredPhoneContacts.isEmpty()) {
                                item(key = "empty_people") {
                                    EmptyStateView(
                                        title = "No matching users",
                                        subtitle = "Try another display name, @username, or user ID."
                                    )
                                }
                            } else {
                                items(state.data, key = { it.uid }, contentType = { "person_row" }) { person ->
                                    PersonDirectoryRow(
                                        person = person,
                                        inPhoneContacts = phoneContactIds.contains(person.uid),
                                        onOpenUserProfile = onOpenUserProfile,
                                        onVoiceCall = { launchCallWithPermissions(person, "", false) },
                                        onVideoCall = { launchCallWithPermissions(person, "", true) },
                                        onMessage = {
                                            chatListViewModel.startDirectChat(person.uid) { res ->
                                                res.onSuccess(onOpenChat)
                                                    .onFailure { actionError = it.message }
                                            }
                                        },
                                        tagPrefix = "contact"
                                    )
                                }
                            }
                        }
                    }
                }
                }
            } else {
                val mergedProfiles = remember(peerProfiles, searchResults) {
                    val discoveredMap = ((searchResults as? UiState.Success)?.data ?: emptyList()).associateBy { it.uid }
                    discoveredMap + peerProfiles
                }
                CallHistorySection(
                    calls = callHistory,
                    currentUid = currentUser.uid,
                    profiles = mergedProfiles,
                    selectedFilter = callHistoryFilter,
                    onSelectFilter = { callHistoryFilter = it },
                    onStartCall = { target, cid, isVideo ->
                        launchCallWithPermissions(target, cid, isVideo)
                    },
                    onOpenChat = { peerUid, existingChatId ->
                        if (existingChatId.isNotBlank()) {
                            onOpenChat(existingChatId)
                        } else {
                            chatListViewModel.startDirectChat(peerUid) { res ->
                                res.onSuccess(onOpenChat)
                                    .onFailure { actionError = it.message }
                            }
                        }
                    },
                    emptyTitle = "No call history yet",
                    emptySubtitle = "Your outgoing, incoming, and missed audio & video calls will show up here.",
                    modifier = Modifier.fillMaxSize()
                )
            }
            }
        }
    }

    if (showGroupDialog) {
        val users = (searchResults as? UiState.Success)?.data ?: emptyList()
        var groupTitle by remember { mutableStateOf("") }
        val selectedIds = remember { mutableStateListOf<String>() }

        AlertDialog(
            onDismissRequest = { showGroupDialog = false },
            title = { Text("New Group Chat") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(80) },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Select members", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(users, key = { it.uid }) { user ->
                            val checked = selectedIds.contains(user.uid)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) selectedIds.remove(user.uid) else selectedIds.add(user.uid)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        if (it) selectedIds.add(user.uid) else selectedIds.remove(user.uid)
                                    }
                                )
                                NameWithBadge(
                                    name = "${user.displayName} (@${user.username})",
                                    verified = user.verified,
                                    textStyle = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        chatListViewModel.createGroupChat(groupTitle, selectedIds.toList()) { res ->
                            res.onSuccess { id ->
                                showGroupDialog = false
                                onOpenChat(id)
                            }.onFailure { actionError = it.message }
                        }
                    },
                    enabled = groupTitle.isNotBlank() && selectedIds.isNotEmpty()
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGroupDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PersonDirectoryRow(
    person: UserProfile,
    inPhoneContacts: Boolean,
    onOpenUserProfile: (String) -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onMessage: () -> Unit,
    tagPrefix: String = "contact"
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
            .clickable { onOpenUserProfile(person.uid) }
            .testTag("${tagPrefix}_row_${person.uid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                avatarData = person.avatarData,
                displayName = person.displayName,
                size = 46.dp,
                isOnline = !person.isPrivateAccount() && person.isActuallyOnline()
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                NameWithBadge(
                    name = person.displayName,
                    verified = person.verified,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "@${person.username}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (person.isPrivateAccount()) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Private account",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (inPhoneContacts) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "In Contacts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    onClick = onVoiceCall,
                    size = 38.dp,
                    accentTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("${tagPrefix}_voice_call_${person.uid}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = "Voice call ${person.displayName}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                LiquidGlassIconButton(
                    onClick = onVideoCall,
                    size = 38.dp,
                    accentTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("${tagPrefix}_video_call_${person.uid}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = "Video call ${person.displayName}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                LiquidGlassIconButton(
                    onClick = onMessage,
                    size = 38.dp,
                    accentTint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("${tagPrefix}_message_${person.uid}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = if (person.isPrivateAccount()) {
                            "Send message request to ${person.displayName}"
                        } else {
                            "Message ${person.displayName}"
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
