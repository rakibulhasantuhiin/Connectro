package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.MediaUtils
import com.example.model.Chat
import com.example.model.Message
import com.example.model.MessageType
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.NameWithBadge
import com.example.ui.theme.ChatThemeSpec
import com.example.ui.theme.ChatThemes
import com.example.ui.theme.MotionSpecs
import com.example.ui.theme.SpringSheetContentEntrance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CustomizeCardShape = RoundedCornerShape(18.dp)
private val CustomizeThumbShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatCustomizeSheet(
    chat: Chat,
    currentUser: UserProfile,
    peerUser: UserProfile?,
    memberProfiles: Map<String, UserProfile>,
    messages: List<Message>,
    isGroup: Boolean,
    isPinned: Boolean,
    isMuted: Boolean,
    activeTheme: ChatThemeSpec,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectTheme: (String) -> Unit,
    onSelectQuickEmoji: (String) -> Unit,
    onSaveNickname: (String, String) -> Unit,
    onOpenImage: (Message) -> Unit,
    onSaveFile: (Message) -> Unit,
    statusText: String = "",
    onOpenProfile: (() -> Unit)? = null,
    onOpenGroupMembers: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val headerTitle = if (isGroup) {
        chat.title.ifBlank { "Group Chat" }
    } else {
        val peerUid = peerUser?.uid.orEmpty()
        val fallback = peerUser?.displayName?.ifBlank {
            peerUser.username.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "User"
        } ?: "User"
        chat.displayNameFor(peerUid, fallback)
    }

    val mediaMessages = remember(messages) {
        messages.filter { !it.deleted && MessageType.safeValueOf(it.type) == MessageType.IMAGE }
    }
    val fileMessages = remember(messages) {
        messages.filter { !it.deleted && MessageType.safeValueOf(it.type) == MessageType.FILE }
    }

    var editingNicknameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var nicknameInput by remember { mutableStateOf("") }
    var showCustomEmojiDialog by remember { mutableStateOf(false) }
    var customEmojiInput by remember { mutableStateOf(chat.quickEmoji) }
    var sharedTab by remember { mutableIntStateOf(0) } // 0 = Media, 1 = Files
    var copiedId by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isDark) Color(0xFF0E1729).copy(alpha = 0.96f) else Color(0xFFF6F9FF).copy(alpha = 0.98f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        SpringSheetContentEntrance {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Centered Hero Profile Header (Name -> Avatar -> Username & User ID -> Status)
            Box(modifier = Modifier.fillMaxWidth()) {
                LiquidGlassIconButton(
                    onClick = onDismiss,
                    size = 34.dp,
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", modifier = Modifier.size(17.dp))
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, start = 20.dp, end = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NameWithBadge(
                        name = headerTitle,
                        verified = !isGroup && (peerUser?.verified == true),
                        maxLines = 2,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp,
                            textAlign = TextAlign.Center
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    AvatarView(
                        avatarData = if (isGroup) "" else peerUser?.avatarData.orEmpty(),
                        displayName = headerTitle,
                        size = 76.dp,
                        isOnline = !isGroup && statusText.equals("Online", ignoreCase = true)
                    )
                    Spacer(Modifier.height(10.dp))
                    if (!isGroup && peerUser != null) {
                        if (peerUser.username.isNotBlank()) {
                            Text(
                                text = "@${peerUser.username}",
                                style = MaterialTheme.typography.bodySmall,
                                color = activeTheme.accent,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        if (statusText.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (peerUser.uid.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.45f else 0.72f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        clipboard.setText(AnnotatedString(peerUser.uid))
                                        copiedId = true
                                    }
                                    .testTag("customize_copy_uid")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = if (copiedId) "ID Copied!" else "ID: ${peerUser.uid}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center
                                    )
                                    Icon(
                                        imageVector = if (copiedId) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                        contentDescription = "Copy user ID",
                                        tint = activeTheme.accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    } else if (isGroup) {
                        Text(
                            text = "${chat.memberUids.size} members",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Serial Quick Actions Row: Profile -> Mute -> Pin -> Search
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                if (isGroup && onOpenGroupMembers != null) {
                    CustomizeQuickAction(
                        icon = Icons.Filled.Group,
                        label = "Members",
                        active = false,
                        accent = activeTheme.accent,
                        tag = "customize_members_button",
                        onClick = {
                            onDismiss()
                            onOpenGroupMembers()
                        }
                    )
                } else if (!isGroup && onOpenProfile != null) {
                    CustomizeQuickAction(
                        icon = Icons.Filled.Person,
                        label = "Profile",
                        active = false,
                        accent = activeTheme.accent,
                        tag = "customize_profile_button",
                        onClick = {
                            onDismiss()
                            onOpenProfile()
                        }
                    )
                }
                CustomizeQuickAction(
                    icon = if (isMuted) Icons.Filled.NotificationsOff else Icons.Filled.Notifications,
                    label = if (isMuted) "Unmute" else "Mute",
                    active = isMuted,
                    accent = activeTheme.accent,
                    tag = "customize_mute_button",
                    onClick = onToggleMute
                )
                CustomizeQuickAction(
                    icon = Icons.Filled.PushPin,
                    label = if (isPinned) "Unpin" else "Pin",
                    active = isPinned,
                    accent = activeTheme.accent,
                    iconRotation = if (isPinned) 45f else 0f,
                    tag = "customize_pin_button",
                    onClick = onTogglePin
                )
                CustomizeQuickAction(
                    icon = Icons.Filled.Search,
                    label = "Search",
                    active = false,
                    accent = activeTheme.accent,
                    tag = "customize_search_button",
                    onClick = {
                        onDismiss()
                        onOpenSearch()
                    }
                )
            }

            // Theme Picker
            Surface(
                shape = CustomizeCardShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Palette,
                            contentDescription = null,
                            tint = activeTheme.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Chat Theme",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(ChatThemes.ALL, key = { it.id }) { spec ->
                            val selected = spec.id == activeTheme.id
                            val orbScale by animateFloatAsState(
                                targetValue = if (selected) 1.09f else 0.96f,
                                animationSpec = MotionSpecs.BouncyScaleSpring,
                                label = "theme_orb_scale"
                            )
                            val labelColor by animateColorAsState(
                                targetValue = if (selected) activeTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                animationSpec = spring(stiffness = 500f),
                                label = "theme_label_color"
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { onSelectTheme(spec.id) }
                                    .testTag("theme_option_${spec.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .graphicsLayer {
                                            scaleX = orbScale
                                            scaleY = orbScale
                                        }
                                        .clip(CircleShape)
                                        .background(spec.previewBrush)
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, Color.White, CircleShape)
                                            else Modifier
                                        )
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected theme",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = spec.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = labelColor,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // Quick Reaction Emoji Picker
            Surface(
                shape = CustomizeCardShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick Reaction",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                customEmojiInput = chat.quickEmoji
                                showCustomEmojiDialog = true
                            },
                            modifier = Modifier.testTag("customize_custom_emoji_button")
                        ) {
                            Text("Custom (${chat.quickEmoji.ifBlank { "👍" }})", color = activeTheme.accent)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChatThemes.QUICK_EMOJIS.forEach { emoji ->
                            val selected = chat.quickEmoji == emoji
                            val emojiScale by animateFloatAsState(
                                targetValue = if (selected) 1.12f else 1.0f,
                                animationSpec = MotionSpecs.BouncyScaleSpring,
                                label = "quick_emoji_scale"
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .graphicsLayer {
                                        scaleX = emojiScale
                                        scaleY = emojiScale
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) activeTheme.accent.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
                                    )
                                    .then(
                                        if (selected) Modifier.border(1.5.dp, activeTheme.accent, CircleShape)
                                        else Modifier
                                    )
                                    .clickable { onSelectQuickEmoji(emoji) }
                                    .testTag("quick_emoji_opt_$emoji")
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
            }

            // Nicknames Section
            Surface(
                shape = CustomizeCardShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Nicknames",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    val orderedMembers = remember(chat.memberUids, currentUser.uid) {
                        chat.memberUids.sortedBy { if (it == currentUser.uid) 1 else 0 }
                    }
                    orderedMembers.forEachIndexed { idx, uid ->
                        val profile = if (uid == currentUser.uid) currentUser else memberProfiles[uid]
                        val realName = profile?.displayName?.ifBlank { "Member" } ?: "Member"
                        val currentNick = chat.nicknames[uid].orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    editingNicknameTarget = uid to realName
                                    nicknameInput = currentNick
                                }
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                                .testTag("nickname_row_$uid"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                avatarData = profile?.avatarData.orEmpty(),
                                displayName = realName,
                                size = 36.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentNick.ifBlank { realName },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (currentNick.isNotBlank()) realName else "Set nickname",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edit nickname",
                                tint = activeTheme.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (idx < orderedMembers.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }

            // Shared Media & Files Section
            Surface(
                shape = CustomizeCardShape,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.35f else 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Shared Media & Files",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = sharedTab == 0,
                            onClick = { sharedTab = 0 },
                            label = { Text("Photos (${mediaMessages.size})") },
                            modifier = Modifier.testTag("shared_tab_photos")
                        )
                        FilterChip(
                            selected = sharedTab == 1,
                            onClick = { sharedTab = 1 },
                            label = { Text("Files (${fileMessages.size})") },
                            modifier = Modifier.testTag("shared_tab_files")
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    AnimatedContent(
                        targetState = sharedTab,
                        transitionSpec = {
                            val dir = if (targetState > initialState) 1 else -1
                            (slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.14f).toInt() } +
                                fadeIn(MotionSpecs.OverlayFadeSpring)) togetherWith
                                (slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.14f).toInt() } +
                                    fadeOut(tween(110)))
                        },
                        label = "shared_media_tab_swap"
                    ) { activeTab ->
                    if (activeTab == 0) {
                        if (mediaMessages.isEmpty()) {
                            Text(
                                "No shared photos yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val chunks = remember(mediaMessages) { mediaMessages.take(18).chunked(3) }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                chunks.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rowItems.forEach { msg ->
                                            SharedPhotoTile(
                                                mediaData = msg.mediaData,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(CustomizeThumbShape)
                                                    .clickable {
                                                        onDismiss()
                                                        onOpenImage(msg)
                                                    }
                                            )
                                        }
                                        repeat(3 - rowItems.size) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (fileMessages.isEmpty()) {
                            Text(
                                "No shared files yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                fileMessages.take(20).forEach { msg ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                                            .clickable {
                                                onDismiss()
                                                onSaveFile(msg)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Filled.Description,
                                            contentDescription = null,
                                            tint = activeTheme.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = msg.fileName.ifBlank { "Attachment" },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${(msg.mediaSizeBytes / 1024L).coerceAtLeast(1L)} KB",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
        }
        }
    }

    if (editingNicknameTarget != null) {
        val (uid, realName) = editingNicknameTarget!!
        AlertDialog(
            onDismissRequest = { editingNicknameTarget = null },
            title = { Text("Nickname for $realName") },
            text = {
                OutlinedTextField(
                    value = nicknameInput,
                    onValueChange = { if (it.length <= 40) nicknameInput = it },
                    label = { Text("Nickname") },
                    singleLine = true,
                    placeholder = { Text(realName) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nickname_input_field")
                )
            },
            dismissButton = {
                Row {
                    if (!chat.nicknames[uid].isNullOrBlank()) {
                        TextButton(onClick = {
                            onSaveNickname(uid, "")
                            editingNicknameTarget = null
                        }) {
                            Text("Remove")
                        }
                    }
                    TextButton(onClick = { editingNicknameTarget = null }) {
                        Text("Cancel")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveNickname(uid, nicknameInput)
                        editingNicknameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accent),
                    modifier = Modifier.testTag("save_nickname_button")
                ) {
                    Text("Save")
                }
            }
        )
    }

    if (showCustomEmojiDialog) {
        AlertDialog(
            onDismissRequest = { showCustomEmojiDialog = false },
            title = { Text("Custom Quick Emoji") },
            text = {
                OutlinedTextField(
                    value = customEmojiInput,
                    onValueChange = { if (it.length <= 8) customEmojiInput = it },
                    label = { Text("Enter emoji") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            dismissButton = {
                TextButton(onClick = { showCustomEmojiDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val safe = customEmojiInput.trim()
                        if (safe.isNotEmpty()) onSelectQuickEmoji(safe)
                        showCustomEmojiDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = activeTheme.accent)
                ) {
                    Text("Save")
                }
            }
        )
    }
}

@Composable
private fun CustomizeQuickAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    iconRotation: Float = 0f,
    tag: String,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.22f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        animationSpec = spring(stiffness = 480f),
        label = "quick_action_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (active) accent else MaterialTheme.colorScheme.onSurface,
        animationSpec = spring(stiffness = 480f),
        label = "quick_action_tint"
    )
    val animatedRotation by animateFloatAsState(
        targetValue = iconRotation,
        animationSpec = MotionSpecs.BouncyScaleSpring,
        label = "quick_action_rotation"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(tag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(bgColor)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier
                    .size(21.dp)
                    .graphicsLayer { rotationZ = animatedRotation }
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun SharedPhotoTile(
    mediaData: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isUrl = mediaData.startsWith("http://") || mediaData.startsWith("https://")
    if (isUrl) {
        val req = remember(mediaData, context) {
            ImageRequest.Builder(context)
                .data(mediaData)
                .size(240)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = req,
            contentDescription = "Shared photo",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        val bmp by produceState<ImageBitmap?>(
            initialValue = MediaUtils.peekBase64ImageBitmap(mediaData, maxDimension = 240),
            key1 = mediaData
        ) {
            if (value == null && mediaData.isNotBlank()) {
                value = withContext(Dispatchers.Default) {
                    MediaUtils.decodeBase64ToImageBitmap(mediaData, maxDimension = 240)
                }
            }
        }
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = "Shared photo",
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        } else {
            Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        }
    }
}
