package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.MediaUtils
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.GlassBorderDark
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassSurfaceDark
import com.example.ui.theme.GlassSurfaceLight
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.VerifiedBlue
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.abs

@Composable
fun AvatarView(
    avatarData: String,
    displayName: String,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    hasStoryRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val decodedBitmap by produceState<ImageBitmap?>(
        initialValue = MediaUtils.peekBase64ImageBitmap(avatarData, maxDimension = 192),
        key1 = avatarData
    ) {
        if (value == null && avatarData.isNotBlank() &&
            !avatarData.startsWith("http://") && !avatarData.startsWith("https://")
        ) {
            value = withContext(Dispatchers.Default) {
                MediaUtils.decodeBase64ToImageBitmap(avatarData, maxDimension = 192)
            }
        }
    }
    val initials = remember(displayName) {
        displayName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "C" }
    }
    val ringModifier = if (hasStoryRing) {
        Modifier
            .border(
                width = 2.5.dp,
                brush = Brush.linearGradient(listOf(CobaltPrimary, CyanPulse)),
                shape = CircleShape
            )
            .padding(3.dp)
    } else {
        Modifier
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(ringModifier)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.tertiary
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            val resolvedBitmap = decodedBitmap
            when {
                resolvedBitmap != null -> {
                    Image(
                        bitmap = resolvedBitmap,
                        contentDescription = "$displayName avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                avatarData.startsWith("http://") || avatarData.startsWith("https://") -> {
                    AsyncImage(
                        model = avatarData,
                        contentDescription = "$displayName avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (isOnline) {
            val dotSize = (size * 0.26f).coerceIn(10.dp, 16.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(OnlineGreen)
            )
        }
    }
}

@Composable
fun VerifiedBadge(size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = "Verified account",
        tint = VerifiedBlue,
        modifier = modifier.size(size)
    )
}

@Composable
fun NameWithBadge(
    name: String,
    verified: Boolean,
    modifier: Modifier = Modifier,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = MaterialTheme.colorScheme.onSurface,
    maxLines: Int = Int.MAX_VALUE,
    enableMarquee: Boolean = false
) {
    val safeName = name.ifBlank { "Connectro User" }
    val fontSizeSp = if (textStyle.fontSize != androidx.compose.ui.unit.TextUnit.Unspecified) {
        textStyle.fontSize.value
    } else {
        16f
    }
    val badgeDp = (fontSizeSp * 1.05f).coerceIn(14f, 22f).dp
    val badgeSizeSp = (fontSizeSp * 1.05f).coerceIn(14f, 24f).sp

    if (maxLines == 1) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier
        ) {
            Text(
                text = safeName,
                style = textStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .then(if (enableMarquee) Modifier.basicMarquee() else Modifier)
            )
            if (verified) {
                Spacer(Modifier.width(4.dp))
                VerifiedBadge(size = badgeDp)
            }
        }
        return
    }

    val annotated = remember(safeName, verified) {
        buildAnnotatedString {
            append(safeName)
            if (verified) {
                append(" ")
                appendInlineContent("verified", "[verified]")
            }
        }
    }
    val inlineContent = remember(badgeSizeSp) {
        mapOf(
            "verified" to InlineTextContent(
                Placeholder(
                    width = badgeSizeSp,
                    height = badgeSizeSp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = "Verified account",
                        tint = VerifiedBlue,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        )
    }

    Text(
        text = annotated,
        inlineContent = inlineContent,
        style = textStyle,
        color = color,
        maxLines = maxLines,
        overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis,
        softWrap = true,
        modifier = modifier
    )
}

@Composable
fun LoadingView(message: String = "Loading...", modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    imageRes: Int? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (imageRes != null) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(180.dp, 135.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(Modifier.height(16.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction, modifier = Modifier.minimumInteractiveComponentSize()) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Retry",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable { onRetry() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun AudioWaveformBubble(
    isPlaying: Boolean,
    progressFlow: StateFlow<Float>?,
    durationMs: Long,
    waveform: List<Long>,
    tintColor: Color,
    trackBgColor: Color,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val liveProgress = if (progressFlow != null) {
        progressFlow.collectAsStateWithLifecycle().value
    } else {
        0f
    }
    AudioWaveformBubble(
        isPlaying = isPlaying,
        progress = liveProgress,
        durationMs = durationMs,
        waveform = waveform,
        tintColor = tintColor,
        trackBgColor = trackBgColor,
        onTogglePlay = onTogglePlay,
        modifier = modifier
    )
}

@Composable
fun AudioWaveformBubble(
    isPlaying: Boolean,
    progress: Float,
    durationMs: Long,
    waveform: List<Long>,
    tintColor: Color,
    trackBgColor: Color,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bars = remember(waveform) {
        if (waveform.isNotEmpty()) waveform.take(28)
        else listOf(22L, 48L, 35L, 70L, 50L, 85L, 40L, 65L, 30L, 55L, 75L, 42L, 60L, 38L)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause voice message" else "Play voice message",
                tint = tintColor
            )
        }
        Spacer(Modifier.width(4.dp))
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
        ) {
            val count = bars.size.coerceAtLeast(1)
            val barWidth = (size.width / (count * 1.6f)).coerceAtLeast(3f)
            val gap = (size.width - barWidth * count) / (count - 1).coerceAtLeast(1)
            bars.forEachIndexed { index, rawAmp ->
                val ratio = (rawAmp.coerceIn(10L, 100L) / 100f)
                val barHeight = (size.height * ratio).coerceAtLeast(6f)
                val x = index * (barWidth + gap)
                val y = (size.height - barHeight) / 2f
                val active = (index.toFloat() / count) <= progress
                drawRoundRect(
                    color = if (active) tintColor else trackBgColor,
                    topLeft = Offset(x, y),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatDuration(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = tintColor
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

fun formatTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    val diffMs = abs(System.currentTimeMillis() - date.time)
    return when {
        diffMs < 60_000L -> "Just now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m"
        diffMs < 86_400_000L -> SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}

fun formatLastSeenMillis(ms: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (ms <= 0L) return "recently"
    val date = java.util.Date(ms)
    val diffMs = (nowMs - ms).coerceAtLeast(0L)
    if (diffMs < 60_000L) return "just now"
    if (diffMs < 3_600_000L) return "${diffMs / 60_000L}m ago"
    val calNow = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
    val calDate = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val sameYear = calNow.get(java.util.Calendar.YEAR) == calDate.get(java.util.Calendar.YEAR)
    val dayDiff = calNow.get(java.util.Calendar.DAY_OF_YEAR) - calDate.get(java.util.Calendar.DAY_OF_YEAR)
    val clock = SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    return when {
        sameYear && dayDiff == 0 -> clock
        sameYear && dayDiff == 1 -> "Yesterday $clock"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}

fun formatStoryTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    val clock = SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    val diffMs = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
    val rel = when {
        diffMs < 60_000L -> "Just now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m ago"
        else -> "${diffMs / 3_600_000L}h ago"
    }
    return "$rel • $clock"
}

fun formatCallDurationSeconds(sec: Long): String {
    val safe = sec.coerceAtLeast(0L)
    val hrs = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val rem = safe % 60L
    return if (hrs > 0L) {
        String.format(Locale.US, "%dh %02dm %02ds", hrs, mins, rem)
    } else {
        String.format(Locale.US, "%d:%02d", mins, rem)
    }
}

fun formatCallTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    val clock = SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
    val calNow = java.util.Calendar.getInstance()
    val calDate = java.util.Calendar.getInstance().apply { time = date }
    val sameYear = calNow.get(java.util.Calendar.YEAR) == calDate.get(java.util.Calendar.YEAR)
    val dayDiff = calNow.get(java.util.Calendar.DAY_OF_YEAR) - calDate.get(java.util.Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today, $clock"
        sameYear && dayDiff == 1 -> "Yesterday, $clock"
        else -> "${SimpleDateFormat("MMM d", Locale.getDefault()).format(date)}, $clock"
    }
}

@Composable
fun Modifier.liquidBackdrop(): Modifier {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val bgBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(
                Color(0xFF070C17),
                Color(0xFF0B1427),
                Color(0xFF09101E)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color(0xFFEAF2FF),
                Color(0xFFF3F7FE),
                Color(0xFFECF4FC)
            )
        )
    }
    return this.background(bgBrush)
}

@Composable
fun Modifier.liquidGlass(
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp),
    elevationAlpha: Float = 0.78f
): Modifier {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val topAlpha = (if (isDark) 0.58f else 0.68f) * elevationAlpha
    val bottomAlpha = (if (isDark) 0.44f else 0.52f) * elevationAlpha
    val glassBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(
                GlassSurfaceDark.copy(alpha = topAlpha.coerceIn(0.36f, 0.84f)),
                GlassSurfaceDark.copy(alpha = bottomAlpha.coerceIn(0.28f, 0.76f))
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                GlassSurfaceLight.copy(alpha = topAlpha.coerceIn(0.42f, 0.86f)),
                GlassSurfaceLight.copy(alpha = bottomAlpha.coerceIn(0.34f, 0.78f))
            )
        )
    }
    val border = if (isDark) GlassBorderDark else GlassBorderLight
    return this
        .clip(shape)
        .background(glassBrush)
        .border(width = 1.dp, color = border, shape = shape)
}

@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    accentTint: Color? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val fillBrush = when {
        accentTint != null -> Brush.linearGradient(
            listOf(
                accentTint.copy(alpha = if (isDark) 0.24f else 0.16f),
                accentTint.copy(alpha = if (isDark) 0.14f else 0.08f)
            )
        )
        isDark -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.06f)
            )
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.76f),
                Color.White.copy(alpha = 0.48f)
            )
        )
    }
    val borderColor = when {
        accentTint != null -> accentTint.copy(alpha = if (isDark) 0.36f else 0.28f)
        isDark -> Color.White.copy(alpha = 0.18f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clip(CircleShape)
            .background(fillBrush)
            .border(width = 1.dp, color = borderColor, shape = CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides (accentTint ?: MaterialTheme.colorScheme.onSurface)
        ) {
            content()
        }
    }
}
