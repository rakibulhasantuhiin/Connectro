package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.MediaUtils
import com.example.model.FeedPost
import com.example.model.PostReactionType
import com.example.ui.components.AvatarView
import com.example.ui.components.NameWithBadge
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PostCardShape = RoundedCornerShape(22.dp)
private val PostMediaShape = RoundedCornerShape(16.dp)
private val QuoteCardShape = RoundedCornerShape(18.dp)

internal fun formatFeedTimestamp(millis: Long): String {
    if (millis <= 0L) return "Just now"
    val diff = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
    val min = diff / 60_000L
    val hr = min / 60L
    val day = hr / 24L
    return when {
        min < 1L -> "Just now"
        min < 60L -> "${min}m"
        hr < 24L -> "${hr}h"
        day < 7L -> "${day}d"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(millis))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeedPostCard(
    post: FeedPost,
    currentUid: String,
    isAdmin: Boolean,
    myReaction: PostReactionType?,
    isSaved: Boolean = false,
    hasActiveStory: Boolean = false,
    showFullMedia: Boolean = false,
    onOpenAuthorStory: (() -> Unit)? = null,
    onReact: (PostReactionType, Boolean) -> Unit,
    onOpenComments: () -> Unit,
    onOpenPostDetail: () -> Unit = onOpenComments,
    onOpenReactors: () -> Unit,
    onShare: () -> Unit,
    onToggleSave: (() -> Unit)? = null,
    onOpenAuthorProfile: () -> Unit,
    onDeletePost: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var showReactionPopup by remember(post.id) { mutableStateOf(false) }
    var showMenu by remember(post.id) { mutableStateOf(false) }

    val heartBurstScale = remember(post.id) { Animatable(0f) }
    val heartBurstAlpha = remember(post.id) { Animatable(0f) }
    val reactPopScale = remember(post.id) { Animatable(1f) }
    val bookmarkScale = remember(post.id) { Animatable(1f) }

    val triggerReactPop: () -> Unit = {
        scope.launch {
            reactPopScale.snapTo(0.82f)
            reactPopScale.animateTo(1.28f, spring(dampingRatio = 0.45f, stiffness = 700f))
            reactPopScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 620f))
        }
    }

    val triggerBookmarkPop: () -> Unit = {
        scope.launch {
            bookmarkScale.snapTo(0.8f)
            bookmarkScale.animateTo(1.26f, spring(dampingRatio = 0.48f, stiffness = 700f))
            bookmarkScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 620f))
        }
    }

    val triggerDoubleTapLove: () -> Unit = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onReact(PostReactionType.LOVE, true)
        triggerReactPop()
        scope.launch {
            heartBurstScale.snapTo(0.32f)
            heartBurstAlpha.snapTo(1f)
            heartBurstScale.animateTo(1.28f, spring(dampingRatio = 0.48f, stiffness = 460f))
            heartBurstAlpha.animateTo(0f, tween(320))
        }
    }

    val customThemeBrush = remember(post.cardTheme, post.mediaData) {
        if (post.mediaData.isBlank()) cardThemeGradient(post.cardTheme) else null
    }
    val isQuotePost = customThemeBrush == null && post.mediaData.isBlank() && post.text.length in 1..140
    val topReactions = remember(post.reactionCounts) { post.topReactionTypes(3) }
    val totalReactions = post.resolvedReactionsTotal()
    val timestampLabel = remember(post.createdAt) {
        formatFeedTimestamp(post.createdAt?.toDate()?.time ?: 0L)
    }

    Surface(
        shape = PostCardShape,
        color = if (isDark) Color(0xE011192B) else Color(0xF8FFFFFF),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDark) Color(0x1EFFFFFF) else Color(0x140F172A)
        ),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("feed_post_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 2.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .then(
                            if (hasActiveStory) Modifier.background(StoryGradientRingBrush).padding(2.dp)
                            else Modifier
                        )
                        .clip(CircleShape)
                        .clickable {
                            if (hasActiveStory && onOpenAuthorStory != null) onOpenAuthorStory()
                            else onOpenAuthorProfile()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AvatarView(
                        avatarData = post.authorAvatar,
                        displayName = post.authorName,
                        size = if (hasActiveStory) 40.dp else 44.dp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenAuthorProfile)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NameWithBadge(
                            name = post.authorName,
                            verified = post.authorVerified,
                            textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (post.feeling.isNotBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "is ${post.feeling}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val handleText = if (post.authorUsername.isNotBlank()) "@${post.authorUsername}" else "connectro"
                        Text(
                            text = "$handleText · $timestampLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = "Public",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(11.dp)
                        )
                        if (post.location.isNotBlank()) {
                            Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = "Location",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = post.location,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                    }
                }
                if (post.moodTag.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.22f else 0.10f)
                    ) {
                        Text(
                            text = post.moodTag,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                if (onToggleSave != null) {
                    IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            triggerBookmarkPop()
                            onToggleSave()
                        },
                        modifier = Modifier.testTag("feed_bookmark_btn_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isSaved) "Remove bookmark" else "Bookmark post",
                            tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = bookmarkScale.value
                                    scaleY = bookmarkScale.value
                                }
                        )
                    }
                }
                if (post.authorUid == currentUid || isAdmin) {
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("feed_post_menu_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreHoriz,
                                contentDescription = "Post options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Delete post", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showMenu = false
                                    onDeletePost()
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Post Body: single-tap opens full-screen Post Detail, double-tap triggers Love burst
            when {
                customThemeBrush != null && post.text.isNotBlank() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .heightIn(min = 190.dp)
                            .clip(QuoteCardShape)
                            .background(customThemeBrush)
                            .pointerInput(post.id) {
                                detectTapGestures(
                                    onTap = { onOpenPostDetail() },
                                    onDoubleTap = { triggerDoubleTapLove() }
                                )
                            }
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = post.text,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        if (heartBurstAlpha.value > 0.01f) {
                            Text(
                                text = "❤️",
                                fontSize = 62.sp,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = heartBurstScale.value
                                    scaleY = heartBurstScale.value
                                    alpha = heartBurstAlpha.value
                                }
                            )
                        }
                    }
                }
                isQuotePost -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .clip(QuoteCardShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        CobaltPrimary.copy(alpha = if (isDark) 0.28f else 0.11f),
                                        CyanPulse.copy(alpha = if (isDark) 0.18f else 0.09f)
                                    )
                                )
                            )
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                QuoteCardShape
                            )
                            .pointerInput(post.id) {
                                detectTapGestures(
                                    onTap = { onOpenPostDetail() },
                                    onDoubleTap = { triggerDoubleTapLove() }
                                )
                            }
                            .padding(horizontal = 18.dp, vertical = 22.dp)
                    ) {
                        Text(
                            text = post.text,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 17.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (heartBurstAlpha.value > 0.01f) {
                            Text(
                                text = "❤️",
                                fontSize = 56.sp,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .graphicsLayer {
                                        scaleX = heartBurstScale.value
                                        scaleY = heartBurstScale.value
                                        alpha = heartBurstAlpha.value
                                    }
                            )
                        }
                    }
                }
                post.text.isNotBlank() -> {
                    Text(
                        text = post.text,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPostDetail)
                            .padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }
            }

            // Photo Media: single-tap opens full-screen Post Detail, double-tap triggers Love burst
            if (post.mediaData.isNotBlank()) {
                if (post.text.isNotBlank()) Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .clip(PostMediaShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                        .pointerInput(post.id) {
                            detectTapGestures(
                                onTap = { onOpenPostDetail() },
                                onDoubleTap = { triggerDoubleTapLove() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    FeedPostImage(
                        mediaData = post.mediaData,
                        contentDescription = "Post photo by ${post.authorName}",
                        contentScale = if (showFullMedia) ContentScale.FillWidth else ContentScale.Crop,
                        modifier = if (showFullMedia) {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 560.dp)
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 190.dp, max = 420.dp)
                        }
                    )
                    if (heartBurstAlpha.value > 0.01f) {
                        Text(
                            text = "❤️",
                            fontSize = 68.sp,
                            modifier = Modifier.graphicsLayer {
                                scaleX = heartBurstScale.value
                                scaleY = heartBurstScale.value
                                alpha = heartBurstAlpha.value
                            }
                        )
                    }
                }
            }

            // Reactions & Stats Strip
            if (totalReactions > 0L || post.commentsCount > 0L || post.sharesCount > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (totalReactions > 0L) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onOpenReactors)
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("feed_reactors_btn_${post.id}")
                        ) {
                            val badges = topReactions.ifEmpty { listOf(PostReactionType.LIKE) }
                            Box(
                                modifier = Modifier
                                    .width((16 + (badges.size - 1) * 14).dp)
                                    .height(22.dp)
                            ) {
                                badges.forEachIndexed { idx, r ->
                                    Box(
                                        modifier = Modifier
                                            .offset(x = (idx * 13).dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface)
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(r.emoji, fontSize = 12.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$totalReactions",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    val rightStats = buildList {
                        if (post.commentsCount > 0L) {
                            add(if (post.commentsCount == 1L) "1 comment" else "${post.commentsCount} comments")
                        }
                        if (post.sharesCount > 0L) {
                            add(if (post.sharesCount == 1L) "1 share" else "${post.sharesCount} shares")
                        }
                    }.joinToString(" · ")
                    if (rightStats.isNotEmpty()) {
                        Text(
                            text = rightStats,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenComments)
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            )

            // Balanced 3-Button Centered Action Bar + Overlay Popup Reaction Picker (ZERO layout shift!)
            Box(modifier = Modifier.fillMaxWidth()) {
                if (showReactionPopup) {
                    val yOffsetPx = with(density) { -62.dp.roundToPx() }
                    Popup(
                        alignment = Alignment.TopCenter,
                        offset = IntOffset(0, yOffsetPx),
                        onDismissRequest = { showReactionPopup = false },
                        properties = PopupProperties(focusable = true)
                    ) {
                        FloatingReactionPickerDock(
                            isDark = isDark,
                            postId = post.id,
                            myReaction = myReaction,
                            onSelect = { reaction ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showReactionPopup = false
                                onReact(reaction, false)
                                triggerReactPop()
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    val targetActiveColor = myReaction?.let { Color(it.colorHex) }
                        ?: MaterialTheme.colorScheme.onSurfaceVariant
                    val activeColor by animateColorAsState(
                        targetValue = targetActiveColor,
                        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                        label = "react_color_${post.id}"
                    )

                    // 1. Like / React (tap to toggle, LONG-PRESS for all 7 reactions)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onReact(myReaction ?: PostReactionType.LIKE, false)
                                    triggerReactPop()
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showReactionPopup = true
                                }
                            )
                            .padding(horizontal = 6.dp)
                            .testTag("feed_like_btn_${post.id}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AnimatedContent(
                            targetState = myReaction,
                            transitionSpec = {
                                (scaleIn(initialScale = 0.4f, animationSpec = spring(dampingRatio = 0.5f, stiffness = 700f)) +
                                    fadeIn(tween(110))) togetherWith
                                    (scaleOut(targetScale = 0.5f, animationSpec = tween(80)) + fadeOut(tween(80)))
                            },
                            label = "react_icon_anim_${post.id}",
                            modifier = Modifier.graphicsLayer {
                                scaleX = reactPopScale.value
                                scaleY = reactPopScale.value
                            }
                        ) { current ->
                            if (current != null) {
                                Text(current.emoji, fontSize = 19.sp)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Like (hold for reactions)",
                                    tint = activeColor,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = myReaction?.label ?: "Like",
                            style = MaterialTheme.typography.labelMedium,
                            color = activeColor,
                            fontWeight = if (myReaction != null) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }

                    // 2. Comment (opens full-screen Post Detail & Comments)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenComments)
                            .padding(horizontal = 6.dp)
                            .testTag("feed_comment_btn_${post.id}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Comment",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Comment",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }

                    // 3. Share
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onShare)
                            .padding(horizontal = 6.dp)
                            .testTag("feed_share_btn_${post.id}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Share",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingReactionPickerDock(
    isDark: Boolean,
    postId: String,
    myReaction: PostReactionType?,
    onSelect: (PostReactionType) -> Unit
) {
    val dockScale = remember { Animatable(0.82f) }
    val dockAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { dockAlpha.animateTo(1f, tween(110)) }
        launch { dockScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 620f)) }
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isDark) Color(0xF516223A) else Color(0xFCFFFFFF),
        border = BorderStroke(1.dp, if (isDark) Color(0x36FFFFFF) else Color(0x1E0F172A)),
        shadowElevation = 14.dp,
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .graphicsLayer {
                scaleX = dockScale.value
                scaleY = dockScale.value
                alpha = dockAlpha.value
                translationY = (1f - dockScale.value) * 28f
            }
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PostReactionType.entries.forEachIndexed { index, reaction ->
                val isSelected = myReaction == reaction
                val itemScale = remember { Animatable(0.4f) }
                LaunchedEffect(Unit) {
                    delay(index * 22L)
                    itemScale.animateTo(
                        targetValue = if (isSelected) 1.18f else 1f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = 640f)
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Color(reaction.colorHex).copy(alpha = 0.18f)
                            else Color.Transparent
                        )
                        .clickable { onSelect(reaction) }
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                        .graphicsLayer {
                            scaleX = itemScale.value
                            scaleY = itemScale.value
                        }
                        .testTag("feed_react_${postId}_${reaction.name}")
                ) {
                    Text(text = reaction.emoji, fontSize = 23.sp)
                    Text(
                        text = reaction.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = if (isSelected) Color(reaction.colorHex) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun FeedPostImage(
    mediaData: String,
    contentDescription: String,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRemote = mediaData.startsWith("http://") || mediaData.startsWith("https://")
    val decoded by produceState<ImageBitmap?>(
        initialValue = if (isRemote) null else MediaUtils.peekBase64ImageBitmap(mediaData, maxDimension = 1080),
        key1 = mediaData
    ) {
        if (!isRemote && value == null && mediaData.isNotBlank()) {
            value = withContext(Dispatchers.Default) {
                MediaUtils.decodeBase64ToImageBitmap(mediaData, maxDimension = 1080)
            }
        }
    }

    when {
        decoded != null -> {
            Image(
                bitmap = decoded!!,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        }
        isRemote -> {
            val req = remember(mediaData, context) {
                ImageRequest.Builder(context)
                    .data(mediaData)
                    .size(1080)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = req,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = modifier
            )
        }
        else -> {
            Box(
                modifier = modifier.height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp)
            }
        }
    }
}
