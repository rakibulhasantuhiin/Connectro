package com.example.ui.screens

import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.MediaUtils
import com.example.model.ChatType
import com.example.model.MessageType
import com.example.model.SavedMessage
import com.example.model.UiState
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SavedMessagesScreen(
    savedMessagesViewModel: com.example.viewmodel.SavedMessagesViewModel,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenPost: (String) -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by savedMessagesViewModel.savedMessagesState.collectAsStateWithLifecycle()
    val searchQuery by savedMessagesViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by savedMessagesViewModel.selectedFilter.collectAsStateWithLifecycle()

    var showSearch by remember { mutableStateOf(false) }
    var previewImageData by remember { mutableStateOf<String?>(null) }

    val allSaved = (state as? UiState.Success)?.data.orEmpty()
    val filters = remember {
        listOf(
            "ALL" to "All",
            "POST" to "Posts",
            "TEXT" to "Messages",
            "IMAGE" to "Photos & Media",
            "VOICE" to "Voice",
            "FILE" to "Files"
        )
    }

    val filtered = remember(allSaved, searchQuery, selectedFilter) {
        val q = searchQuery.trim().lowercase()
        allSaved.filter { item ->
            val isPost = item.type == "POST" || item.chatType == "FEED"
            val msgType = MessageType.safeValueOf(item.type)
            val matchesFilter = when (selectedFilter) {
                "POST" -> isPost
                "TEXT" -> !isPost && (msgType == MessageType.TEXT || msgType == MessageType.CALL)
                "IMAGE" -> msgType == MessageType.IMAGE || item.type == "VIDEO" || (isPost && item.mediaData.isNotBlank())
                "VOICE" -> !isPost && msgType == MessageType.VOICE
                "FILE" -> !isPost && msgType == MessageType.FILE
                else -> true
            }
            val matchesQuery = q.isBlank() ||
                item.text.lowercase().contains(q) ||
                item.chatTitle.lowercase().contains(q) ||
                item.senderName.lowercase().contains(q) ||
                item.fileName.lowercase().contains(q)
            matchesFilter && matchesQuery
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
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassIconButton(
                            onClick = onBack,
                            size = 40.dp,
                            modifier = Modifier.testTag("saved_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saved",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    allSaved.isEmpty() -> "Posts, messages, media & files"
                                    allSaved.size == 1 -> "1 bookmarked item"
                                    else -> "${allSaved.size} bookmarked items"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) savedMessagesViewModel.setSearchQuery("")
                            },
                            size = 40.dp,
                            modifier = Modifier.testTag("saved_search_button")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = "Search saved messages",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = showSearch,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = savedMessagesViewModel::setSearchQuery,
                        placeholder = { Text("Search text, sender, or chat...") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { savedMessagesViewModel.setSearchQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .testTag("saved_search_input")
                    )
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
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filters, key = { it.first }) { (code, label) ->
                    FilterChip(
                        selected = selectedFilter == code,
                        onClick = { savedMessagesViewModel.setFilter(code) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("saved_filter_${code.lowercase()}")
                    )
                }
            }

            when (val s = state) {
                is UiState.Loading -> LoadingView("Loading saved messages...")
                is UiState.Error -> ErrorBanner(s.message, modifier = Modifier.padding(16.dp))
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.widthIn(max = 360.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.size(72.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.BookmarkBorder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (allSaved.isEmpty()) "Nothing Saved Yet" else "No Matches Found",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (allSaved.isEmpty()) {
                                        "Tap the Bookmark icon on any post or long-press any chat message to save it here."
                                    } else {
                                        "Try clearing your search or choosing a different filter."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (allSaved.isNotEmpty() && (selectedFilter != "ALL" || searchQuery.isNotBlank())) {
                                    TextButton(
                                        onClick = {
                                            savedMessagesViewModel.setFilter("ALL")
                                            savedMessagesViewModel.setSearchQuery("")
                                        }
                                    ) {
                                        Text("Reset filters")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("saved_messages_list")
                        ) {
                            items(filtered, key = { it.id }, contentType = { it.type }) { item ->
                                val isPost = item.type == "POST" || item.chatType == "FEED"
                                SavedMessageCard(
                                    item = item,
                                    onOpen = {
                                        if (isPost) onOpenPost(item.messageId)
                                        else onOpenChat(item.chatId)
                                    },
                                    onCopy = {
                                        val copyText = item.text.ifBlank { item.fileName }
                                        if (copyText.isNotBlank()) {
                                            clipboard.setText(AnnotatedString(copyText))
                                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onRemove = {
                                        savedMessagesViewModel.removeSaved(item.id) { res ->
                                            res.onSuccess {
                                                Toast.makeText(context, "Removed from Saved Messages", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "Could not remove bookmark",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    onPreviewImage = { data -> previewImageData = data }
                                )
                            }
                            item(key = "bottom_spacer") {
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (previewImageData != null) {
        SavedImagePreviewDialog(
            mediaData = previewImageData!!,
            onDismiss = { previewImageData = null }
        )
    }
}

@Composable
private fun SavedMessageCard(
    item: SavedMessage,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
    onPreviewImage: (String) -> Unit
) {
    val isPost = item.type == "POST" || item.chatType == "FEED"
    val msgType = MessageType.safeValueOf(item.type)
    val isGroup = ChatType.safeValueOf(item.chatType) == ChatType.GROUP
    val timeLabel = remember(item.savedAt, item.messageCreatedAt) {
        val ms = (item.savedAt ?: item.messageCreatedAt)?.toDate()?.time
        if (ms == null || ms <= 0L) "Just now"
        else DateUtils.getRelativeTimeSpanString(
            ms,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(20.dp), elevationAlpha = 0.88f)
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("saved_item_${item.messageId}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isPost -> Icons.Filled.DynamicFeed
                                isGroup -> Icons.Filled.Group
                                else -> Icons.AutoMirrored.Filled.Chat
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = when {
                                isPost -> "Saved Post"
                                else -> item.chatTitle.ifBlank { "Chat" }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = if (item.senderName.isNotBlank()) "by ${item.senderName}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            when {
                isPost -> {
                    if (item.mediaData.isNotBlank()) {
                        val bitmap by produceState<ImageBitmap?>(initialValue = null, item.mediaData) {
                            value = withContext(Dispatchers.Default) {
                                MediaUtils.decodeBase64ToImageBitmap(item.mediaData, maxDimension = 720)
                            }
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap!!,
                                contentDescription = "Saved post photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onPreviewImage(item.mediaData) }
                            )
                        }
                    }
                    if (item.text.isNotBlank()) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                msgType == MessageType.IMAGE -> {
                    val bitmap by produceState<ImageBitmap?>(initialValue = null, item.mediaData) {
                        value = if (item.mediaData.isNotBlank()) {
                            withContext(Dispatchers.Default) {
                                MediaUtils.decodeBase64ToImageBitmap(item.mediaData, maxDimension = 720)
                            }
                        } else null
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap!!,
                            contentDescription = "Saved photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onPreviewImage(item.mediaData) }
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.text.ifBlank { "Photo message" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (item.text.isNotBlank() && bitmap != null) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                msgType == MessageType.VOICE -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Voice message",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Voice message • ${formatSavedDuration(item.audioDurationMs)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                msgType == MessageType.FILE -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = "File attachment",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = item.fileName.ifBlank { item.text.ifBlank { "Attachment" } },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.text.isNotBlank() || item.fileName.isNotBlank()) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.testTag("saved_copy_${item.messageId}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy message",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier.testTag("saved_open_chat_${item.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = if (isPost) "Open post" else "Open in chat",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("saved_remove_${item.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = "Remove bookmark",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedImagePreviewDialog(
    mediaData: String,
    onDismiss: () -> Unit
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, mediaData) {
        value = withContext(Dispatchers.Default) {
            MediaUtils.decodeBase64ToImageBitmap(mediaData, maxDimension = 1440)
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = "Saved image preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(12.dp)
                    .testTag("saved_image_close")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close preview",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

private fun formatSavedDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}
