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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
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

private val CachedStoryRingBrush = Brush.linearGradient(listOf(CobaltPrimary, CyanPulse))
private val CachedFallbackAvatarBrush = Brush.linearGradient(listOf(CobaltPrimary, CyanPulse))

@Composable
fun AvatarView(
    avatarData: String,
    displayName: String,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    hasStoryRing: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRemoteUrl = avatarData.startsWith("http://") || avatarData.startsWith("https://")
    val decodedBitmap by produceState<ImageBitmap?>(
        initialValue = if (isRemoteUrl) null else MediaUtils.peekBase64ImageBitmap(avatarData, maxDimension = 192),
        key1 = avatarData
    ) {
        if (!isRemoteUrl && value == null && avatarData.isNotBlank()) {
            value = withContext(Dispatchers.Default) {
                MediaUtils.decodeBase64ToImageBitmap(avatarData, maxDimension = 192)
            }
        }
    }
    val hasVisualImage = decodedBitmap != null || isRemoteUrl
    val initials = remember(displayName, hasVisualImage) {
        if (hasVisualImage) ""
        else displayName.trim()
            .split(' ')
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "C" }
    }
    val remoteRequest = remember(avatarData, isRemoteUrl, context) {
        if (!isRemoteUrl) null
        else ImageRequest.Builder(context)
            .data(avatarData)
            .size(192)
            .crossfade(false)
            .build()
    }
    val ringModifier = if (hasStoryRing) {
        Modifier
            .border(width = 2.5.dp, brush = CachedStoryRingBrush, shape = CircleShape)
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
                .then(
                    if (hasVisualImage) Modifier
                    else Modifier.background(CachedFallbackAvatarBrush)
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
                remoteRequest != null -> {
                    AsyncImage(
                        model = remoteRequest,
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
    modifier: Modifier = Modifier,
    playbackSpeed: Float = 1.0f,
    onCycleSpeed: (() -> Unit)? = null,
    speedButtonTestTag: String? = null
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
        modifier = modifier,
        playbackSpeed = playbackSpeed,
        onCycleSpeed = onCycleSpeed,
        speedButtonTestTag = speedButtonTestTag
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
    modifier: Modifier = Modifier,
    playbackSpeed: Float = 1.0f,
    onCycleSpeed: (() -> Unit)? = null,
    speedButtonTestTag: String? = null
) {
    val bars = remember(waveform) {
        if (waveform.isNotEmpty()) {
            if (waveform.size <= 20) waveform
            else {
                val step = waveform.size.toFloat() / 20f
                List(20) { i -> waveform[(i * step).toInt().coerceIn(0, waveform.lastIndex)] }
            }
        } else {
            listOf(24L, 52L, 36L, 74L, 48L, 86L, 42L, 66L, 32L, 58L, 78L, 44L, 62L, 38L, 54L, 70L, 40L, 28L)
        }
    }
    val speedLabel = formatPlaybackSpeed(playbackSpeed)
    val isBoostedSpeed = playbackSpeed >= 1.25f

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(tintColor.copy(alpha = 0.18f))
                .clickable(onClick = onTogglePlay)
                .semantics {
                    role = Role.Button
                    contentDescription = if (isPlaying) "Pause voice message" else "Play voice message"
                }
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(7.dp))
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(18.dp)
        ) {
            val count = bars.size.coerceAtLeast(1)
            val barWidth = (size.width / (count * 1.75f)).coerceIn(2.2f, 4.5f)
            val gap = (size.width - barWidth * count) / (count - 1).coerceAtLeast(1)
            bars.forEachIndexed { index, rawAmp ->
                val ratio = (rawAmp.coerceIn(14L, 100L) / 100f)
                val barHeight = (size.height * ratio).coerceAtLeast(4f)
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
        Spacer(Modifier.width(6.dp))
        Text(
            text = formatDuration(durationMs),
            color = tintColor.copy(alpha = 0.92f),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (onCycleSpeed != null) {
            Spacer(Modifier.width(5.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tintColor.copy(alpha = if (isBoostedSpeed) 0.28f else 0.14f))
                    .border(
                        width = 0.75.dp,
                        color = tintColor.copy(alpha = if (isBoostedSpeed) 0.54f else 0.24f),
                        shape = RoundedCornerShape(11.dp)
                    )
                    .clickable(onClick = onCycleSpeed)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Playback speed $speedLabel, tap to change"
                    }
                    .then(
                        if (speedButtonTestTag != null) Modifier.testTag(speedButtonTestTag)
                        else Modifier
                    )
                    .padding(horizontal = 6.dp)
            ) {
                Text(
                    text = speedLabel,
                    color = tintColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

fun formatPlaybackSpeed(speed: Float): String = when {
    speed >= 1.9f -> "2x"
    speed >= 1.4f -> "1.5x"
    else -> "1x"
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", min, sec)
}

private val TimeFmtClock = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("h:mm a", Locale.getDefault())
}
private val TimeFmtMonthDay = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue() = SimpleDateFormat("MMM d", Locale.getDefault())
}

fun formatTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    val diffMs = abs(System.currentTimeMillis() - date.time)
    return when {
        diffMs < 60_000L -> "Just now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m"
        diffMs < 86_400_000L -> TimeFmtClock.get()!!.format(date)
        else -> TimeFmtMonthDay.get()!!.format(date)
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
    val clock = TimeFmtClock.get()!!.format(date)
    return when {
        sameYear && dayDiff == 0 -> clock
        sameYear && dayDiff == 1 -> "Yesterday $clock"
        else -> TimeFmtMonthDay.get()!!.format(date)
    }
}

fun formatStoryTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return "Just now"
    val clock = TimeFmtClock.get()!!.format(date)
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
    val clock = TimeFmtClock.get()!!.format(date)
    val calNow = java.util.Calendar.getInstance()
    val calDate = java.util.Calendar.getInstance().apply { time = date }
    val sameYear = calNow.get(java.util.Calendar.YEAR) == calDate.get(java.util.Calendar.YEAR)
    val dayDiff = calNow.get(java.util.Calendar.DAY_OF_YEAR) - calDate.get(java.util.Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> "Today, $clock"
        sameYear && dayDiff == 1 -> "Yesterday, $clock"
        else -> "${TimeFmtMonthDay.get()!!.format(date)}, $clock"
    }
}

private val BackdropDarkBrush = Brush.verticalGradient(
    listOf(Color(0xFF070C17), Color(0xFF0B1427), Color(0xFF09101E))
)
private val BackdropLightBrush = Brush.verticalGradient(
    listOf(Color(0xFFEAF2FF), Color(0xFFF3F7FE), Color(0xFFECF4FC))
)

private val GlassDarkLow = Brush.verticalGradient(
    listOf(GlassSurfaceDark.copy(alpha = 0.44f), GlassSurfaceDark.copy(alpha = 0.34f))
)
private val GlassDarkMed = Brush.verticalGradient(
    listOf(GlassSurfaceDark.copy(alpha = 0.52f), GlassSurfaceDark.copy(alpha = 0.40f))
)
private val GlassDarkHigh = Brush.verticalGradient(
    listOf(GlassSurfaceDark.copy(alpha = 0.62f), GlassSurfaceDark.copy(alpha = 0.48f))
)
private val GlassLightLow = Brush.verticalGradient(
    listOf(GlassSurfaceLight.copy(alpha = 0.54f), GlassSurfaceLight.copy(alpha = 0.42f))
)
private val GlassLightMed = Brush.verticalGradient(
    listOf(GlassSurfaceLight.copy(alpha = 0.64f), GlassSurfaceLight.copy(alpha = 0.50f))
)
private val GlassLightHigh = Brush.verticalGradient(
    listOf(GlassSurfaceLight.copy(alpha = 0.76f), GlassSurfaceLight.copy(alpha = 0.60f))
)

private val IconGlassDark = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.06f))
)
private val IconGlassLight = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.76f), Color.White.copy(alpha = 0.48f))
)
private val IconBorderDark = Color.White.copy(alpha = 0.18f)
private val IconBorderLight = Color.White.copy(alpha = 0.85f)

@Composable
fun Modifier.liquidBackdrop(): Modifier {
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    return this.background(if (isDark) BackdropDarkBrush else BackdropLightBrush)
}

@Composable
fun Modifier.liquidGlass(
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp),
    elevationAlpha: Float = 0.78f
): Modifier {
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val glassBrush = if (isDark) {
        when {
            elevationAlpha >= 0.88f -> GlassDarkHigh
            elevationAlpha >= 0.80f -> GlassDarkMed
            else -> GlassDarkLow
        }
    } else {
        when {
            elevationAlpha >= 0.88f -> GlassLightHigh
            elevationAlpha >= 0.80f -> GlassLightMed
            else -> GlassLightLow
        }
    }
    val borderColor = if (isDark) GlassBorderDark else GlassBorderLight
    // Single cached draw pass avoids offscreen clip layers and boosts scroll fps on low-end GPUs
    return this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val stroke = Stroke(width = 1.dp.toPx())
        onDrawBehind {
            drawOutline(outline = outline, brush = glassBrush)
            drawOutline(outline = outline, color = borderColor, style = stroke)
        }
    }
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
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val fillBrush = remember(accentTint, isDark) {
        when {
            accentTint != null -> Brush.linearGradient(
                listOf(
                    accentTint.copy(alpha = if (isDark) 0.24f else 0.16f),
                    accentTint.copy(alpha = if (isDark) 0.14f else 0.08f)
                )
            )
            isDark -> IconGlassDark
            else -> IconGlassLight
        }
    }
    val borderColor = when {
        accentTint != null -> accentTint.copy(alpha = if (isDark) 0.36f else 0.28f)
        isDark -> IconBorderDark
        else -> IconBorderLight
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
