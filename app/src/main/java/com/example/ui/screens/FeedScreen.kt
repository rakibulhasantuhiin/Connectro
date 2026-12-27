package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ConnectroSoundEffects
import com.example.data.PostDraftStorage
import com.example.data.SavedMessagesRepository
import com.example.model.FeedPost
import com.example.model.PostComment
import com.example.model.PostReaction
import com.example.model.PostReactionType
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.liquidGlass
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.viewmodel.FeedViewModel
import com.example.viewmodel.SavedMessagesViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    currentUser: UserProfile,
    isAdmin: Boolean,
    feedViewModel: FeedViewModel,
    savedMessagesViewModel: SavedMessagesViewModel? = null,
    storiesState: UiState<List<Story>> = UiState.Loading,
    onOpenStoryViewer: (List<Story>, Int) -> Unit = { _, _ -> },
    onOpenCreateStory: () -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onOpenCreatePost: (ComposerInitialTab) -> Unit = {},
    onOpenPostDetail: (String, Boolean) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit = {},
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val postsState by feedViewModel.postsState.collectAsStateWithLifecycle()
    val myReactions by feedViewModel.myReactions.collectAsStateWithLifecycle()
    val savedIds by (savedMessagesViewModel?.savedIds?.collectAsStateWithLifecycle()
        ?: remember { mutableStateOf(emptySet<String>()) })
    val activeReactors by feedViewModel.activeReactors.collectAsStateWithLifecycle()
    val isLoadingReactors by feedViewModel.isLoadingReactors.collectAsStateWithLifecycle()

    var reactorsPost by remember { mutableStateOf<FeedPost?>(null) }
    val hasDraft = remember(currentUser.uid, postsState) {
        PostDraftStorage.hasDraft(context, currentUser.uid)
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val allStories = (storiesState as? UiState.Success)?.data.orEmpty()
    val storiesByUser = remember(allStories) { allStories.groupBy { it.userId } }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = if (isDark) 0.85f else 0.92f)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Connectro",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            brush = Brush.linearGradient(listOf(CobaltPrimary, CyanPulse))
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        LiquidGlassIconButton(
                            onClick = { onOpenCreatePost(ComposerInitialTab.NONE) },
                            size = 40.dp,
                            modifier = Modifier.testTag("feed_new_post_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AddCircleOutline,
                                contentDescription = "Create post",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = onOpenSearch,
                            size = 40.dp,
                            modifier = Modifier.testTag("feed_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search people",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = onOpenSettings,
                            size = 40.dp,
                            modifier = Modifier.testTag("feed_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val state = postsState) {
                is UiState.Loading -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        HomeStoriesStrip(
                            currentUser = currentUser,
                            storiesState = storiesState,
                            onAddStory = onOpenCreateStory,
                            onViewStories = onOpenStoryViewer
                        )
                        LoadingView(message = "Loading your Home feed...")
                    }
                }
                is UiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ErrorBanner(state.message)
                    }
                }
                is UiState.Success -> {
                    val allPosts = state.data

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 640.dp)
                            .testTag("feed_lazy_list"),
                        contentPadding = PaddingValues(
                            start = 10.dp,
                            end = 10.dp,
                            top = 2.dp,
                            bottom = 28.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Instagram-style Stories Strip
                        item(key = "home_stories_strip", contentType = "stories") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = if (isDark) Color(0xDC11192B) else Color(0xF6FFFFFF),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDark) Color(0x1EFFFFFF) else Color(0x140F172A)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                HomeStoriesStrip(
                                    currentUser = currentUser,
                                    storiesState = storiesState,
                                    onAddStory = onOpenCreateStory,
                                    onViewStories = onOpenStoryViewer
                                )
                            }
                        }

                        // 2. Modern FB-inspired Quick Post Composer Card
                        item(key = "quick_composer", contentType = "composer") {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = if (isDark) Color(0xDC11192B) else Color(0xF6FFFFFF),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDark) Color(0x1EFFFFFF) else Color(0x140F172A)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("feed_quick_composer")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp, bottom = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AvatarView(
                                            avatarData = currentUser.avatarData,
                                            displayName = currentUser.displayName,
                                            size = 42.dp,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onOpenUserProfile(currentUser.uid) }
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                                                alpha = if (isDark) 0.72f else 0.85f
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { onOpenCreatePost(ComposerInitialTab.NONE) }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (hasDraft) {
                                                    Icon(
                                                        imageVector = Icons.Filled.EditNote,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Text(
                                                    text = if (hasDraft) "Continue your saved draft..." else "What's on your mind?",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (hasDraft) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (hasDraft) FontWeight.SemiBold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        QuickComposerAction(
                                            icon = Icons.Filled.Image,
                                            label = "Photo",
                                            tint = Color(0xFF10B981),
                                            testTag = "feed_quick_photo_btn",
                                            modifier = Modifier.weight(1f)
                                        ) { onOpenCreatePost(ComposerInitialTab.PHOTO) }
                                        QuickComposerAction(
                                            icon = Icons.Filled.Mood,
                                            label = "Feeling",
                                            tint = Color(0xFFF59E0B),
                                            testTag = "feed_quick_feeling_btn",
                                            modifier = Modifier.weight(1f)
                                        ) { onOpenCreatePost(ComposerInitialTab.FEELING) }
                                        QuickComposerAction(
                                            icon = Icons.Filled.LocationOn,
                                            label = "Location",
                                            tint = Color(0xFFEF4444),
                                            testTag = "feed_quick_location_btn",
                                            modifier = Modifier.weight(1f)
                                        ) { onOpenCreatePost(ComposerInitialTab.LOCATION) }
                                    }
                                }
                            }
                        }

                        // 3. Feed Posts (topic/mood tags live inside Create Post composer)
                        if (allPosts.isEmpty()) {
                            item(key = "empty_feed", contentType = "empty") {
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = if (isDark) Color(0xDC11192B) else Color(0xF6FFFFFF),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isDark) Color(0x1EFFFFFF) else Color(0x140F172A)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DynamicFeed,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = "Your feed is quiet",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Share a photo, feeling, location, or thought to kick off Connectro Home.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Button(
                                            onClick = { onOpenCreatePost(ComposerInitialTab.NONE) },
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text("Create first post")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(
                                items = allPosts,
                                key = { it.id },
                                contentType = {
                                    when {
                                        it.mediaData.isNotBlank() -> "photo_post"
                                        it.cardTheme.isNotBlank() -> "themed_post"
                                        else -> "text_post"
                                    }
                                }
                            ) { post ->
                                val authorStories = storiesByUser[post.authorUid]
                                val isPostSaved = savedIds.contains(SavedMessagesRepository.postBookmarkIdFor(post.id))
                                LaunchedEffect(post.id, post.reactionsCount) {
                                    feedViewModel.ensureMyReactionLoaded(post.id, post.reactionsCount)
                                }
                                FeedPostCard(
                                    post = post,
                                    currentUid = currentUser.uid,
                                    isAdmin = isAdmin,
                                    myReaction = myReactions[post.id],
                                    isSaved = isPostSaved,
                                    hasActiveStory = !authorStories.isNullOrEmpty(),
                                    onOpenAuthorStory = authorStories?.let { list ->
                                        { onOpenStoryViewer(list, 0) }
                                    },
                                    onReact = { type, forceNoToggleOff ->
                                        feedViewModel.toggleOrSetReaction(
                                            post = post,
                                            reactor = currentUser,
                                            type = type,
                                            forceSetWithoutToggleOff = forceNoToggleOff,
                                            onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    },
                                    onOpenComments = {
                                        onOpenPostDetail(post.id, true)
                                    },
                                    onOpenPostDetail = {
                                        onOpenPostDetail(post.id, false)
                                    },
                                    onOpenReactors = {
                                        reactorsPost = post
                                        feedViewModel.openReactors(post.id)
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
                                                        err.message ?: "Could not save post.",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    onShare = {
                                        val handle = if (post.authorUsername.isNotBlank()) " (@${post.authorUsername})" else ""
                                        val shareBody = buildString {
                                            append("${post.authorName}$handle on Connectro:")
                                            if (post.location.isNotBlank()) append(" 📍 ${post.location}")
                                            append("\n\n")
                                            if (post.text.isNotBlank()) append(post.text)
                                            else append("Check out this photo post on Connectro!")
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareBody)
                                        }
                                        try {
                                            context.startActivity(Intent.createChooser(intent, "Share post"))
                                            feedViewModel.recordShare(post.id)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Unable to open share menu.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onOpenAuthorProfile = { onOpenUserProfile(post.authorUid) },
                                    onDeletePost = {
                                        feedViewModel.deletePost(post.id) { res ->
                                            res.onSuccess {
                                                Toast.makeText(context, "Post deleted", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.localizedMessage ?: "Failed to delete post.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                )
                            }

                            if (allPosts.size >= 25 && allPosts.size < 100) {
                                item(key = "load_more", contentType = "load_more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        OutlinedButton(
                                            onClick = { feedViewModel.loadMorePosts() },
                                            shape = RoundedCornerShape(999.dp)
                                        ) {
                                            Text("Load older posts")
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

    val activeReactorPost = reactorsPost
    if (activeReactorPost != null) {
        ReactorsBottomSheet(
            reactors = activeReactors,
            isLoading = isLoadingReactors,
            onDismiss = {
                reactorsPost = null
                feedViewModel.closeReactors()
            },
            onOpenUserProfile = { uid ->
                reactorsPost = null
                feedViewModel.closeReactors()
                onOpenUserProfile(uid)
            }
        )
    }
}

@Composable
private fun QuickComposerAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsBottomSheet(
    post: FeedPost,
    currentUser: UserProfile,
    isAdmin: Boolean,
    comments: List<PostComment>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, onDone: () -> Unit) -> Unit,
    onDelete: (String) -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val myExisting = remember(comments, currentUser.uid) {
        comments.firstOrNull { it.userId == currentUser.uid }
    }
    var draft by remember(myExisting?.text) { mutableStateOf(myExisting?.text.orEmpty()) }
    var isSaving by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp)
        ) {
            Text(
                text = "Comments (${comments.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = if (myExisting != null) {
                    "One comment per person — edit or delete your comment anytime."
                } else {
                    "Share your thought (1 comment per person per post)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (comments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No comments yet. Be the first!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = comments, key = { it.id }) { comment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            AvatarView(
                                avatarData = comment.userAvatar,
                                displayName = comment.userName,
                                size = 36.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onOpenUserProfile(comment.userId) }
                            )
                            Spacer(Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        NameWithBadge(
                                            name = comment.userName,
                                            verified = comment.userVerified,
                                            textStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .clickable { onOpenUserProfile(comment.userId) }
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = buildString {
                                                append(formatFeedTimestamp(comment.createdAt?.toDate()?.time ?: 0L))
                                                if (comment.edited) append(" · edited")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (comment.userUsername.isNotBlank()) {
                                        Text(
                                            text = "@${comment.userUsername}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            if (comment.userId == currentUser.uid || post.authorUid == currentUser.uid || isAdmin) {
                                IconButton(
                                    onClick = { onDelete(comment.userId) },
                                    modifier = Modifier.testTag("feed_delete_comment_${comment.userId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete comment",
                                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 500) draft = it },
                    placeholder = {
                        Text(if (myExisting != null) "Edit your comment..." else "Write a comment...")
                    },
                    shape = RoundedCornerShape(999.dp),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("feed_comment_input")
                )
                IconButton(
                    onClick = {
                        if (draft.isBlank() || isSaving) return@IconButton
                        isSaving = true
                        onSubmit(draft.trim()) {
                            isSaving = false
                        }
                    },
                    enabled = draft.isNotBlank() && !isSaving,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (draft.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .testTag("feed_comment_send_btn")
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (myExisting != null) "Update comment" else "Send comment",
                            tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReactorsBottomSheet(
    reactors: List<PostReaction>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filterType by remember { mutableStateOf<PostReactionType?>(null) }

    val countsByType = remember(reactors) {
        reactors.mapNotNull { PostReactionType.safeValueOf(it.type) }.groupingBy { it }.eachCount()
    }
    val visibleList = remember(reactors, filterType) {
        if (filterType == null) reactors
        else reactors.filter { it.type == filterType?.name }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text(
                text = "Reactions (${reactors.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text("All ${reactors.size}") }
                )
                PostReactionType.entries.forEach { type ->
                    val count = countsByType[type] ?: 0
                    if (count > 0) {
                        FilterChip(
                            selected = filterType == type,
                            onClick = { filterType = if (filterType == type) null else type },
                            label = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ReactionBadgeIcon(type = type, size = 16.dp)
                                    Text("$count")
                                }
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                }
            } else if (visibleList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No reactions yet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = visibleList, key = { it.id }) { reactor ->
                        val type = PostReactionType.safeValueOf(reactor.type) ?: PostReactionType.LIKE
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenUserProfile(reactor.userId) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                AvatarView(
                                    avatarData = reactor.userAvatar,
                                    displayName = reactor.userName,
                                    size = 42.dp
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(20.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        ReactionBadgeIcon(type = type, size = 18.dp)
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reactor.userName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                if (reactor.userUsername.isNotBlank()) {
                                    Text(
                                        text = "@${reactor.userUsername}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = type.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(type.colorHex),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
