package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ConnectroSoundEffects
import com.example.data.SavedMessagesRepository
import com.example.model.FeedPost
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.liquidGlass
import com.example.viewmodel.FeedViewModel
import com.example.viewmodel.SavedMessagesViewModel

@Composable
fun PostDetailScreen(
    postId: String,
    currentUser: UserProfile,
    isAdmin: Boolean,
    feedViewModel: FeedViewModel,
    savedMessagesViewModel: SavedMessagesViewModel,
    storiesState: UiState<List<Story>> = UiState.Loading,
    focusCommentOnOpen: Boolean = false,
    onBack: () -> Unit,
    onOpenStoryViewer: (List<Story>, Int) -> Unit = { _, _ -> },
    onOpenUserProfile: (String) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val inputFocusRequester = remember { FocusRequester() }

    val postFlow = remember(postId) { feedViewModel.observePost(postId) }
    val post by postFlow.collectAsStateWithLifecycle(initialValue = null)
    var hasLoadedOnce by remember(postId) { mutableStateOf(false) }

    val myReactions by feedViewModel.myReactions.collectAsStateWithLifecycle()
    val savedIds by savedMessagesViewModel.savedIds.collectAsStateWithLifecycle()
    val comments by feedViewModel.activeComments.collectAsStateWithLifecycle()
    val isLoadingComments by feedViewModel.isLoadingComments.collectAsStateWithLifecycle()
    val activeReactors by feedViewModel.activeReactors.collectAsStateWithLifecycle()
    val isLoadingReactors by feedViewModel.isLoadingReactors.collectAsStateWithLifecycle()

    var showReactorsSheet by remember { mutableStateOf(false) }
    var isSavingComment by remember { mutableStateOf(false) }

    val myExisting = remember(comments, currentUser.uid) {
        comments.firstOrNull { it.userId == currentUser.uid }
    }
    var draftComment by remember(myExisting?.text) { mutableStateOf(myExisting?.text.orEmpty()) }

    LaunchedEffect(postId) {
        feedViewModel.openComments(postId)
        feedViewModel.ensureMyReactionLoaded(postId)
    }

    LaunchedEffect(post) {
        if (post != null) hasLoadedOnce = true
    }

    DisposableEffect(postId) {
        onDispose {
            feedViewModel.closeComments()
            feedViewModel.closeReactors()
        }
    }

    LaunchedEffect(focusCommentOnOpen, hasLoadedOnce) {
        if (focusCommentOnOpen && hasLoadedOnce) {
            try {
                inputFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    BackHandler {
        if (isImeVisible) {
            keyboardController?.hide()
            focusManager.clearFocus()
        } else {
            onBack()
        }
    }

    val allStories = (storiesState as? UiState.Success)?.data.orEmpty()
    val isSaved = savedIds.contains(SavedMessagesRepository.postBookmarkIdFor(postId))
    val currentPost = post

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
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.92f)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = {
                            keyboardController?.hide()
                            onBack()
                        },
                        size = 40.dp,
                        modifier = Modifier.testTag("post_detail_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = currentPost?.authorName?.let { "${it.substringBefore(" ")}'s Post" } ?: "Post",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    if (currentPost != null) {
                        LiquidGlassIconButton(
                            onClick = {
                                savedMessagesViewModel.togglePostBookmark(currentPost) { res ->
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
                            },
                            size = 40.dp,
                            modifier = Modifier.testTag("post_detail_bookmark_btn")
                        ) {
                            Icon(
                                imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (isSaved) "Remove bookmark" else "Save post",
                                tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (currentPost != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                ) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AvatarView(
                                avatarData = currentUser.avatarData,
                                displayName = currentUser.displayName,
                                size = 36.dp
                            )
                            OutlinedTextField(
                                value = draftComment,
                                onValueChange = { if (it.length <= 500) draftComment = it },
                                placeholder = {
                                    Text(if (myExisting != null) "Edit your comment..." else "Write a comment...")
                                },
                                shape = RoundedCornerShape(999.dp),
                                maxLines = 3,
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(inputFocusRequester)
                                    .testTag("feed_comment_input")
                            )
                            IconButton(
                                onClick = {
                                    val clean = draftComment.trim()
                                    if (clean.isEmpty() || isSavingComment) return@IconButton
                                    isSavingComment = true
                                    feedViewModel.submitComment(currentPost, currentUser, clean) { res ->
                                        isSavingComment = false
                                        res.onSuccess { isNew ->
                                            ConnectroSoundEffects.playMessageSend(context)
                                            keyboardController?.hide()
                                            focusManager.clearFocus()
                                            Toast.makeText(
                                                context,
                                                if (isNew) "Comment posted" else "Comment updated",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.localizedMessage ?: "Could not save comment.",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                enabled = draftComment.isNotBlank() && !isSavingComment,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (draftComment.isNotBlank()) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .testTag("feed_comment_send_btn")
                            ) {
                                if (isSavingComment) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = if (myExisting != null) "Update comment" else "Send comment",
                                        tint = if (draftComment.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (currentPost == null) {
            LoadingView(
                message = "Loading post...",
                modifier = Modifier.padding(innerPadding)
            )
            return@Scaffold
        }

        val authorStories = remember(allStories, currentPost.authorUid) {
            allStories.filter { it.userId == currentPost.authorUid }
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
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "detail_post_card") {
                    FeedPostCard(
                        post = currentPost,
                        currentUid = currentUser.uid,
                        isAdmin = isAdmin,
                        myReaction = myReactions[currentPost.id],
                        isSaved = isSaved,
                        hasActiveStory = authorStories.isNotEmpty(),
                        showFullMedia = true,
                        onOpenAuthorStory = if (authorStories.isNotEmpty()) {
                            { onOpenStoryViewer(authorStories, 0) }
                        } else null,
                        onReact = { type, forceNoToggleOff ->
                            feedViewModel.toggleOrSetReaction(
                                post = currentPost,
                                reactor = currentUser,
                                type = type,
                                forceSetWithoutToggleOff = forceNoToggleOff,
                                onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                            )
                        },
                        onOpenComments = {
                            try { inputFocusRequester.requestFocus() } catch (_: Exception) {}
                        },
                        onOpenPostDetail = {},
                        onOpenReactors = {
                            showReactorsSheet = true
                            feedViewModel.openReactors(currentPost.id)
                        },
                        onShare = {
                            val handle = if (currentPost.authorUsername.isNotBlank()) " (@${currentPost.authorUsername})" else ""
                            val shareBody = buildString {
                                append("${currentPost.authorName}$handle on Connectro:")
                                if (currentPost.location.isNotBlank()) append(" 📍 ${currentPost.location}")
                                append("\n\n")
                                if (currentPost.text.isNotBlank()) append(currentPost.text)
                                else append("Check out this photo post on Connectro!")
                            }
                            try {
                                context.startActivity(
                                    Intent.createChooser(
                                        Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareBody)
                                        },
                                        "Share post"
                                    )
                                )
                                feedViewModel.recordShare(currentPost.id)
                            } catch (_: Exception) {
                                Toast.makeText(context, "Unable to open share menu.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onToggleSave = {
                            savedMessagesViewModel.togglePostBookmark(currentPost) { res ->
                                res.onSuccess { saved ->
                                    Toast.makeText(
                                        context,
                                        if (saved) "Saved to Bookmarks" else "Removed from Saved",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onOpenAuthorProfile = { onOpenUserProfile(currentPost.authorUid) },
                        onDeletePost = {
                            feedViewModel.deletePost(currentPost.id) { res ->
                                res.onSuccess {
                                    Toast.makeText(context, "Post deleted", Toast.LENGTH_SHORT).show()
                                    onBack()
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

                item(key = "comments_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Comments (${comments.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (myExisting != null) "Tap send to update yours" else "1 comment per person",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (isLoadingComments) {
                    item(key = "comments_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp))
                        }
                    }
                } else if (comments.isEmpty()) {
                    item(key = "comments_empty") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No comments yet. Be the first to share your thoughts!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    items(items = comments, key = { it.id }) { comment ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            AvatarView(
                                avatarData = comment.userAvatar,
                                displayName = comment.userName,
                                size = 38.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onOpenUserProfile(comment.userId) }
                            )
                            Spacer(Modifier.width(10.dp))
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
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
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            if (comment.userId == currentUser.uid || currentPost.authorUid == currentUser.uid || isAdmin) {
                                IconButton(
                                    onClick = {
                                        feedViewModel.deleteComment(currentPost.id, comment.userId) { res ->
                                            res.onSuccess {
                                                Toast.makeText(context, "Comment deleted", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.localizedMessage ?: "Could not delete comment.",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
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

                item(key = "comments_bottom_pad") {
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }

    if (showReactorsSheet) {
        ReactorsBottomSheet(
            reactors = activeReactors,
            isLoading = isLoadingReactors,
            onDismiss = {
                showReactorsSheet = false
                feedViewModel.closeReactors()
            },
            onOpenUserProfile = { uid ->
                showReactorsSheet = false
                feedViewModel.closeReactors()
                onOpenUserProfile(uid)
            }
        )
    }
}
