package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.MediaUtils
import com.example.data.StoryStickerOverlay
import com.example.data.StoryTextOverlay
import com.example.data.StoryTextStyle
import com.example.model.Story
import com.example.model.StoryMediaType
import com.example.model.StoryReactionType
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.NameWithBadge
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.components.formatStoryTimestamp
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.viewmodel.ChatListViewModel
import com.example.viewmodel.SocialViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val STORY_TEXT_COLORS = listOf(
    Color.White,
    Color(0xFF0F172A),
    Color(0xFF38BDF8),
    Color(0xFF2563EB),
    Color(0xFFF43F5E),
    Color(0xFFF59E0B),
    Color(0xFF10B981),
    Color(0xFFA855F7)
)

private val STORY_BADGE_STICKERS = listOf(
    "VIBES ✨" to android.graphics.Color.parseColor("#FF2563EB"),
    "LOVE ❤️" to android.graphics.Color.parseColor("#FFE11D48"),
    "MOOD 🔥" to android.graphics.Color.parseColor("#FFEA580C"),
    "TODAY 📍" to android.graphics.Color.parseColor("#FF0D9488"),
    "NEW 🌟" to android.graphics.Color.parseColor("#FF7C3AED"),
    "CHILL ☕" to android.graphics.Color.parseColor("#FF475569"),
    "HELLO 👋" to android.graphics.Color.parseColor("#FF0284C7"),
    "CELEBRATE 🎉" to android.graphics.Color.parseColor("#FFD97706")
)

private val STORY_EMOJI_STICKERS = listOf(
    "❤️", "🔥", "😂", "😍", "✨", "🎉", "💯", "🥰",
    "😎", "🙌", "👏", "🌟", "⚡", "🌈", "💫", "🎵",
    "☕", "🌸", "🦋", "🚀", "🏆", "💬", "📸", "🫶",
    "😭", "🤯", "🥳", "🤩", "💎", "🌙", "☀️", "🌊"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateStoryScreen(
    currentUser: UserProfile,
    chatListViewModel: ChatListViewModel,
    onBack: () -> Unit,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var selectedType by remember { mutableStateOf(StoryMediaType.IMAGE) }
    var fullHdBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var videoData by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var isPublishing by remember { mutableStateOf(false) }
    var isDecoding by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var cropFill by remember { mutableStateOf(false) }
    var hasAutoLaunchedPicker by rememberSaveable { mutableStateOf(false) }

    val textOverlays = remember { mutableStateListOf<StoryTextOverlay>() }
    val stickerOverlays = remember { mutableStateListOf<StoryStickerOverlay>() }
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }

    var showTextEditor by remember { mutableStateOf(false) }
    var editingTextId by remember { mutableStateOf<String?>(null) }
    var editorTextValue by remember { mutableStateOf("") }
    var editorTextColor by remember { mutableStateOf(Color.White) }
    var editorTextStyle by remember { mutableStateOf(StoryTextStyle.PILL) }
    var editorTextScale by remember { mutableFloatStateOf(1f) }
    var showStickerSheet by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            fullHdBitmap?.recycle()
            fullHdBitmap = null
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                errorMsg = null
                isDecoding = true
                val mime = context.contentResolver.getType(uri).orEmpty()
                if (mime.startsWith("video/")) {
                    selectedType = StoryMediaType.VIDEO
                    fullHdBitmap?.recycle()
                    fullHdBitmap = null
                    textOverlays.clear()
                    stickerOverlays.clear()
                    MediaUtils.encodeAttachment(context, uri, maxRawBytes = 560_000)
                        .onSuccess { videoData = it.dataUriOrBase64 }
                        .onFailure { errorMsg = "Short video must be under 560 KB to publish." }
                } else {
                    selectedType = StoryMediaType.IMAGE
                    videoData = ""
                    MediaUtils.decodeFullHdBitmap(context, uri, maxDimension = 1920)
                        .onSuccess { bmp ->
                            val previous = fullHdBitmap
                            fullHdBitmap = bmp
                            if (previous != null && previous != bmp) previous.recycle()
                        }
                        .onFailure { errorMsg = it.message ?: "Failed to load Full HD image" }
                }
                isDecoding = false
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasAutoLaunchedPicker && fullHdBitmap == null && videoData.isBlank()) {
            hasAutoLaunchedPicker = true
            mediaPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        }
    }

    fun openNewTextEditor() {
        editingTextId = null
        editorTextValue = ""
        editorTextColor = Color.White
        editorTextStyle = StoryTextStyle.PILL
        editorTextScale = 1f
        showTextEditor = true
    }

    fun openEditTextEditor(overlay: StoryTextOverlay) {
        editingTextId = overlay.id
        editorTextValue = overlay.text
        editorTextColor = Color(overlay.colorArgb)
        editorTextStyle = overlay.style
        editorTextScale = overlay.scale
        showTextEditor = true
    }

    val hasMedia = (selectedType == StoryMediaType.IMAGE && fullHdBitmap != null) ||
        (selectedType == StoryMediaType.VIDEO && videoData.isNotBlank())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B14))
    ) {
        if (!hasMedia) {
            // Sleek Full-Screen Story Studio Empty Landing
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0B162C), Color(0xFF070B14), Color(0xFF0F172A))
                        )
                    )
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (currentUser.isPrivateAccount()) Icons.Filled.Lock else Icons.Filled.Public,
                                contentDescription = null,
                                tint = CyanPulse,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (currentUser.isPrivateAccount()) "Followers Only • 24h" else "Public • 24h",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 360.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(CobaltPrimary, CyanPulse)))
                            .clickable {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                            .testTag("story_media_picker"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isDecoding) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                        } else {
                            Icon(
                                Icons.Filled.AddPhotoAlternate,
                                contentDescription = "Select story media",
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = "Create a Full HD Story",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Select a photo to customize full-screen with draggable text, expressive stickers, and crisp Full HD quality.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.74f),
                        textAlign = TextAlign.Center
                    )
                    if (errorMsg != null) {
                        Spacer(Modifier.height(14.dp))
                        ErrorBanner(errorMsg!!)
                    }
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            mediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        enabled = !isDecoding,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose Photo or Video", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        } else {
            // Full-Screen Interactive Story Editor Canvas
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) {
                        selectedTextId = null
                        selectedStickerId = null
                    }
            ) {
                val canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                if (selectedType == StoryMediaType.IMAGE && fullHdBitmap != null) {
                    val previewBitmap = remember(fullHdBitmap) { fullHdBitmap!!.asImageBitmap() }
                    Image(
                        bitmap = previewBitmap,
                        contentDescription = "Full HD Story Canvas",
                        contentScale = if (cropFill) ContentScale.Crop else ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Sticker Overlays Layer
                    stickerOverlays.forEach { sticker ->
                        val isSelected = selectedStickerId == sticker.id
                        val centerX = sticker.xFraction * canvasWidthPx
                        val centerY = sticker.yFraction * canvasHeightPx
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (centerX - with(density) { 48.dp.toPx() }).roundToInt(),
                                        (centerY - with(density) { 36.dp.toPx() }).roundToInt()
                                    )
                                }
                                .pointerInput(sticker.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            selectedStickerId = sticker.id
                                            selectedTextId = null
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val idx = stickerOverlays.indexOfFirst { it.id == sticker.id }
                                            if (idx >= 0) {
                                                val cur = stickerOverlays[idx]
                                                stickerOverlays[idx] = cur.copy(
                                                    xFraction = (cur.xFraction + dragAmount.x / canvasWidthPx).coerceIn(0.08f, 0.92f),
                                                    yFraction = (cur.yFraction + dragAmount.y / canvasHeightPx).coerceIn(0.12f, 0.86f)
                                                )
                                            }
                                        }
                                    )
                                }
                                .clickable {
                                    selectedStickerId = sticker.id
                                    selectedTextId = null
                                }
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .border(1.5.dp, CyanPulse, RoundedCornerShape(14.dp))
                                            .padding(6.dp)
                                    } else {
                                        Modifier.padding(6.dp)
                                    }
                                )
                        ) {
                            if (sticker.isBadge) {
                                Surface(
                                    color = Color(sticker.badgeColorArgb),
                                    shape = RoundedCornerShape(50),
                                    shadowElevation = 6.dp
                                ) {
                                    Text(
                                        text = sticker.content,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = (18f * sticker.scale).sp,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = sticker.content,
                                    fontSize = (42f * sticker.scale).sp
                                )
                            }
                        }
                    }

                    // Text Overlays Layer
                    textOverlays.forEach { overlay ->
                        val isSelected = selectedTextId == overlay.id
                        val centerX = overlay.xFraction * canvasWidthPx
                        val centerY = overlay.yFraction * canvasHeightPx
                        val textColor = Color(overlay.colorArgb)
                        val isLightText = (0.299f * textColor.red + 0.587f * textColor.green + 0.114f * textColor.blue) > 0.55f

                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (centerX - with(density) { 120.dp.toPx() }).roundToInt(),
                                        (centerY - with(density) { 28.dp.toPx() }).roundToInt()
                                    )
                                }
                                .widthIn(min = 120.dp, max = 260.dp)
                                .pointerInput(overlay.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            selectedTextId = overlay.id
                                            selectedStickerId = null
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val idx = textOverlays.indexOfFirst { it.id == overlay.id }
                                            if (idx >= 0) {
                                                val cur = textOverlays[idx]
                                                textOverlays[idx] = cur.copy(
                                                    xFraction = (cur.xFraction + dragAmount.x / canvasWidthPx).coerceIn(0.08f, 0.92f),
                                                    yFraction = (cur.yFraction + dragAmount.y / canvasHeightPx).coerceIn(0.12f, 0.86f)
                                                )
                                            }
                                        }
                                    )
                                }
                                .clickable {
                                    if (isSelected) {
                                        openEditTextEditor(overlay)
                                    } else {
                                        selectedTextId = overlay.id
                                        selectedStickerId = null
                                    }
                                }
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .border(1.5.dp, CyanPulse, RoundedCornerShape(14.dp))
                                            .padding(4.dp)
                                    } else {
                                        Modifier.padding(4.dp)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val bgColor = when (overlay.style) {
                                StoryTextStyle.CLASSIC -> Color.Transparent
                                StoryTextStyle.PILL -> if (isLightText) Color(0xEB121622) else Color(0xF2FFFFFF)
                                StoryTextStyle.TRANSLUCENT -> Color(0x960A0E18)
                                StoryTextStyle.NEON -> Color(0x66000000)
                            }
                            Surface(
                                color = bgColor,
                                shape = RoundedCornerShape(12.dp),
                                shadowElevation = if (overlay.style == StoryTextStyle.CLASSIC) 0.dp else 4.dp
                            ) {
                                Text(
                                    text = overlay.text,
                                    color = textColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (21f * overlay.scale).sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF0F172A)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.EmojiEmotions,
                                contentDescription = null,
                                tint = CyanPulse,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Video clip ready to share",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                        }
                    }
                }

                // Top Studio Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close editor", tint = Color.White)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedType == StoryMediaType.IMAGE) {
                            IconButton(
                                onClick = { openNewTextEditor() },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                                    .testTag("story_add_text_button")
                            ) {
                                Icon(Icons.Filled.TextFields, contentDescription = "Add text", tint = Color.White)
                            }
                            IconButton(
                                onClick = { showStickerSheet = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                                    .testTag("story_add_sticker_button")
                            ) {
                                Icon(Icons.Filled.EmojiEmotions, contentDescription = "Add sticker", tint = Color.White)
                            }
                            IconButton(
                                onClick = { cropFill = !cropFill },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                            ) {
                                Icon(Icons.Filled.AspectRatio, contentDescription = "Toggle fit or fill", tint = Color.White)
                            }
                        }
                        IconButton(
                            onClick = {
                                mediaPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                                .testTag("story_media_picker")
                        ) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Change media", tint = Color.White)
                        }
                    }
                }

                // Floating Selection Controls Pill (Resize / Edit / Delete active overlay)
                val activeText = textOverlays.firstOrNull { it.id == selectedTextId }
                val activeSticker = stickerOverlays.firstOrNull { it.id == selectedStickerId }
                if (!showTextEditor && (activeText != null || activeSticker != null)) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 64.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            IconButton(onClick = {
                                if (activeText != null) {
                                    val i = textOverlays.indexOfFirst { it.id == activeText.id }
                                    if (i >= 0) textOverlays[i] = activeText.copy(scale = (activeText.scale - 0.15f).coerceAtLeast(0.6f))
                                } else if (activeSticker != null) {
                                    val i = stickerOverlays.indexOfFirst { it.id == activeSticker.id }
                                    if (i >= 0) stickerOverlays[i] = activeSticker.copy(scale = (activeSticker.scale - 0.15f).coerceAtLeast(0.6f))
                                }
                            }) {
                                Icon(Icons.Filled.Remove, contentDescription = "Smaller", tint = Color.White)
                            }
                            IconButton(onClick = {
                                if (activeText != null) {
                                    val i = textOverlays.indexOfFirst { it.id == activeText.id }
                                    if (i >= 0) textOverlays[i] = activeText.copy(scale = (activeText.scale + 0.15f).coerceAtMost(2.0f))
                                } else if (activeSticker != null) {
                                    val i = stickerOverlays.indexOfFirst { it.id == activeSticker.id }
                                    if (i >= 0) stickerOverlays[i] = activeSticker.copy(scale = (activeSticker.scale + 0.15f).coerceAtMost(2.2f))
                                }
                            }) {
                                Icon(Icons.Filled.Add, contentDescription = "Larger", tint = Color.White)
                            }
                            if (activeText != null) {
                                IconButton(onClick = { openEditTextEditor(activeText) }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit text", tint = CyanPulse)
                                }
                            }
                            IconButton(onClick = {
                                if (activeText != null) {
                                    textOverlays.removeAll { it.id == activeText.id }
                                    selectedTextId = null
                                } else if (activeSticker != null) {
                                    stickerOverlays.removeAll { it.id == activeSticker.id }
                                    selectedStickerId = null
                                }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove overlay", tint = Color(0xFFF87171))
                            }
                        }
                    }
                }

                // Bottom Caption & Share Bar
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f)))
                        )
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (errorMsg != null) {
                        ErrorBanner(errorMsg!!, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it.take(300) },
                            placeholder = { Text("Add a caption...", color = Color.White.copy(alpha = 0.65f)) },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = CyanPulse,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                                focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                isPublishing = true
                                errorMsg = null
                                selectedTextId = null
                                selectedStickerId = null
                                if (selectedType == StoryMediaType.IMAGE && fullHdBitmap != null) {
                                    chatListViewModel.publishFullHdStoryImage(
                                        author = currentUser,
                                        sourceBitmap = fullHdBitmap!!,
                                        textOverlays = textOverlays.toList(),
                                        stickerOverlays = stickerOverlays.toList(),
                                        caption = caption
                                    ) { res ->
                                        isPublishing = false
                                        res.onSuccess { onPublished() }
                                            .onFailure { errorMsg = it.message ?: "Failed to publish story" }
                                    }
                                } else {
                                    chatListViewModel.createStory(currentUser, selectedType, videoData, caption) { res ->
                                        isPublishing = false
                                        res.onSuccess { onPublished() }
                                            .onFailure { errorMsg = it.message ?: "Failed to publish story" }
                                    }
                                }
                            },
                            enabled = !isPublishing && !isDecoding,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CobaltPrimary),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("publish_story_button")
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(6.dp))
                                Text("Share", color = Color.White, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Full HD quality • Tap Aa for text or 😊 for stickers • Drag to move",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }

        // Full-Screen Text Overlay Composer
        if (showTextEditor) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.82f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showTextEditor = false }) {
                        Text("Cancel", color = Color.White)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StoryTextStyle.entries.forEach { st ->
                            FilterChip(
                                selected = editorTextStyle == st,
                                onClick = { editorTextStyle = st },
                                label = { Text(st.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val clean = editorTextValue.trim()
                            if (clean.isNotEmpty()) {
                                val targetId = editingTextId
                                if (targetId != null) {
                                    val idx = textOverlays.indexOfFirst { it.id == targetId }
                                    if (idx >= 0) {
                                        textOverlays[idx] = textOverlays[idx].copy(
                                            text = clean,
                                            colorArgb = editorTextColor.toArgb(),
                                            style = editorTextStyle,
                                            scale = editorTextScale
                                        )
                                    }
                                } else {
                                    val newId = "txt_${UUID.randomUUID().toString().take(8)}"
                                    textOverlays.add(
                                        StoryTextOverlay(
                                            id = newId,
                                            text = clean,
                                            colorArgb = editorTextColor.toArgb(),
                                            style = editorTextStyle,
                                            scale = editorTextScale,
                                            xFraction = 0.5f,
                                            yFraction = 0.42f
                                        )
                                    )
                                    selectedTextId = newId
                                }
                            }
                            showTextEditor = false
                        }
                    ) {
                        Text("Done")
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    BasicTextField(
                        value = editorTextValue,
                        onValueChange = { editorTextValue = it.take(140) },
                        textStyle = TextStyle(
                            color = editorTextColor,
                            fontSize = (24f * editorTextScale).sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        cursorBrush = SolidColor(CyanPulse),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        when (editorTextStyle) {
                                            StoryTextStyle.CLASSIC -> Color.Transparent
                                            StoryTextStyle.PILL -> Color(0xEB121622)
                                            StoryTextStyle.TRANSLUCENT -> Color(0x960A0E18)
                                            StoryTextStyle.NEON -> Color(0x55000000)
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (editorTextValue.isEmpty()) {
                                    Text(
                                        text = "Type story text...",
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                inner()
                            }
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                    ) {
                        STORY_TEXT_COLORS.forEach { c ->
                            val active = c == editorTextColor
                            Box(
                                modifier = Modifier
                                    .size(if (active) 36.dp else 30.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (active) 3.dp else 1.5.dp,
                                        color = if (active) CyanPulse else Color.White,
                                        shape = CircleShape
                                    )
                                    .clickable { editorTextColor = c }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Text("Size", color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.width(10.dp))
                        Slider(
                            value = editorTextScale,
                            onValueChange = { editorTextScale = it },
                            valueRange = 0.7f..1.8f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    if (showStickerSheet) {
        ModalBottomSheet(onDismissRequest = { showStickerSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp)
            ) {
                Text("Stickers & Mood Badges", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STORY_BADGE_STICKERS.forEach { (label, argb) ->
                        Surface(
                            color = Color(argb),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    val newId = "stk_${UUID.randomUUID().toString().take(8)}"
                                    stickerOverlays.add(
                                        StoryStickerOverlay(
                                            id = newId,
                                            content = label,
                                            isBadge = true,
                                            badgeColorArgb = argb,
                                            xFraction = 0.5f,
                                            yFraction = 0.52f
                                        )
                                    )
                                    selectedStickerId = newId
                                    showStickerSheet = false
                                }
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("Emojis", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(250.dp)
                ) {
                    items(STORY_EMOJI_STICKERS) { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    val newId = "stk_${UUID.randomUUID().toString().take(8)}"
                                    stickerOverlays.add(
                                        StoryStickerOverlay(
                                            id = newId,
                                            content = emoji,
                                            isBadge = false,
                                            xFraction = 0.5f,
                                            yFraction = 0.52f
                                        )
                                    )
                                    selectedStickerId = newId
                                    showStickerSheet = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 28.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesViewerScreen(
    stories: List<Story>,
    initialIndex: Int,
    currentUser: UserProfile,
    socialViewModel: SocialViewModel,
    onClose: () -> Unit,
    onOpenUserProfile: (String) -> Unit,
    onOpenChat: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    if (stories.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    var index by remember { mutableIntStateOf(initialIndex.coerceIn(0, stories.lastIndex)) }
    val currentStory = stories[index]
    val isOwner = currentStory.userId == currentUser.uid

    var progress by remember(index) { mutableFloatStateOf(0f) }
    var showViewersSheet by remember { mutableStateOf(false) }
    var activityTab by remember { mutableIntStateOf(0) }
    val viewers by socialViewModel.storyViewers.collectAsStateWithLifecycle()
    val reactions by socialViewModel.storyReactions.collectAsStateWithLifecycle()
    val myReaction by socialViewModel.myStoryReaction.collectAsStateWithLifecycle()

    var replyText by remember(currentStory.id) { mutableStateOf("") }
    var isReplyFocused by remember { mutableStateOf(false) }
    var isSendingReply by remember { mutableStateOf(false) }
    var replyError by remember(currentStory.id) { mutableStateOf<String?>(null) }
    var sentReplyChatId by remember(currentStory.id) { mutableStateOf<String?>(null) }
    val floatingReactions = remember(currentStory.id) { mutableStateListOf<FloatingStoryReaction>() }

    fun spawnFloatingEmojiBurst(emoji: String, slotIdx: Int) {
        val totalSlots = StoryReactionType.entries.size.coerceAtLeast(1)
        val slotFrac = (slotIdx + 0.5f) / totalSlots.toFloat()
        val batch = (0 until 4).map { idx ->
            FloatingStoryReaction(
                id = "${System.nanoTime()}_${UUID.randomUUID().toString().take(6)}_$idx",
                emoji = emoji,
                slotFraction = (slotFrac + Random.nextFloat() * 0.08f - 0.04f).coerceIn(0.10f, 0.90f),
                driftDp = Random.nextFloat() * 34f - 17f,
                riseDp = 250f + Random.nextFloat() * 170f,
                sizeSp = if (idx == 0) 30f else 21f + Random.nextFloat() * 9f,
                tiltDeg = Random.nextFloat() * 24f - 12f,
                durationMs = 1150 + Random.nextInt(450),
                delayMs = idx * 75
            )
        }
        if (floatingReactions.size > 28) {
            floatingReactions.removeRange(0, floatingReactions.size - 24)
        }
        floatingReactions.addAll(batch)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var isHoldingPause by remember { mutableStateOf(false) }
    var isManuallyPaused by remember(currentStory.id) { mutableStateOf(false) }

    LaunchedEffect(currentStory.id) {
        socialViewModel.recordStoryView(currentStory, currentUser)
        if (isOwner) {
            socialViewModel.loadStoryViewers(currentStory.id)
        } else {
            socialViewModel.loadMyStoryReaction(currentStory.id)
        }
        progress = 0f
        var elapsedNs = 0L
        val totalDurationNs = 15_000_000_000L
        var lastFrameNs = 0L
        while (elapsedNs < totalDurationNs) {
            withFrameNanos { frameNs ->
                val paused = !isResumed ||
                    showViewersSheet ||
                    isHoldingPause ||
                    isManuallyPaused ||
                    isReplyFocused ||
                    replyText.isNotBlank() ||
                    isSendingReply ||
                    sentReplyChatId != null
                if (lastFrameNs != 0L && !paused) {
                    elapsedNs += (frameNs - lastFrameNs).coerceIn(0L, 100_000_000L)
                }
                lastFrameNs = frameNs
                progress = (elapsedNs.toFloat() / totalDurationNs.toFloat()).coerceIn(0f, 1f)
            }
        }
        if (index < stories.lastIndex) {
            index++
        } else {
            onClose()
        }
    }

    fun submitStoryReply() {
        val clean = replyText.trim()
        if (clean.isEmpty() || isSendingReply) return
        isSendingReply = true
        replyError = null
        focusManager.clearFocus()
        socialViewModel.replyToStory(
            story = currentStory,
            sender = currentUser,
            replyText = clean,
            onSuccess = { chatId ->
                isSendingReply = false
                replyText = ""
                sentReplyChatId = chatId
            },
            onError = { err ->
                isSendingReply = false
                replyError = err
            }
        )
    }

    val cardShape = RoundedCornerShape(20.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(top = 6.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Facebook Stories-style full-bleed rounded media card with overlaid header & caption
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 6.dp)
                .clip(cardShape)
                .background(Color(0xFF0E131D))
        ) {
            // Tap left/right to navigate, hold to pause
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentStory.id) {
                        detectTapGestures(
                            onPress = { offset ->
                                isHoldingPause = true
                                val released = tryAwaitRelease()
                                isHoldingPause = false
                                if (released) {
                                    if (isReplyFocused) {
                                        focusManager.clearFocus()
                                    } else if (offset.x < size.width * 0.35f) {
                                        if (index > 0) index--
                                    } else {
                                        if (index < stories.lastIndex) index++ else onClose()
                                    }
                                }
                            }
                        )
                    }
            ) {
                if (StoryMediaType.safeValueOf(currentStory.mediaType) == StoryMediaType.VIDEO) {
                    val videoFile = remember(currentStory.id) {
                        MediaUtils.writeBase64ToTempFile(context, currentStory.mediaData, "story_${currentStory.id}.mp4")
                    }
                    if (videoFile != null) {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    setVideoURI(Uri.fromFile(videoFile))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else if (currentStory.mediaData.startsWith("http://") || currentStory.mediaData.startsWith("https://")) {
                    AsyncImage(
                        model = currentStory.mediaData,
                        contentDescription = "Story photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val bmp = remember(currentStory.mediaData) {
                        MediaUtils.decodeBase64ToImageBitmap(currentStory.mediaData)
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Story photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Overlaid Top Progress Bars + Author Profile (Avatar, Name, Timestamp) + Controls
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.62f), Color.Black.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    stories.forEachIndexed { idx, _ ->
                        LinearProgressIndicator(
                            progress = {
                                when {
                                    idx < index -> 1f
                                    idx == index -> progress
                                    else -> 0f
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.34f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onOpenUserProfile(currentStory.userId) }
                            .padding(end = 6.dp)
                            .testTag("story_author_profile_button")
                    ) {
                        AvatarView(
                            avatarData = currentStory.authorAvatar,
                            displayName = currentStory.authorName,
                            size = 36.dp
                        )
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = currentStory.authorName.ifBlank { "Story" },
                                color = Color.White,
                                fontSize = 13.5.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatStoryTimestamp(currentStory.createdAt),
                                color = Color.White.copy(alpha = 0.80f),
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.34f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .clickable { isManuallyPaused = !isManuallyPaused }
                                .testTag("story_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isManuallyPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = if (isManuallyPaused) "Resume story" else "Pause story",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (isOwner) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.34f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                    .clickable {
                                        socialViewModel.deleteStory(currentStory.id, onDeleted = onClose)
                                    }
                                    .testTag("story_delete_button")
                            ) {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = "Delete story",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.34f))
                                .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .clickable(onClick = onClose)
                                .testTag("story_close_button")
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Close story",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Facebook-style Floating Upward Emoji Animations Overlay inside story frame
            if (floatingReactions.isNotEmpty()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 24.dp)
                ) {
                    val containerWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                    floatingReactions.forEach { particle ->
                        key(particle.id) {
                            FloatingReactionParticle(
                                particle = particle,
                                containerWidthPx = containerWidthPx,
                                onFinished = {
                                    floatingReactions.removeAll { it.id == particle.id }
                                }
                            )
                        }
                    }
                }
            }

            // Subtle bottom caption + transient feedback pill inside story card
            if (currentStory.caption.isNotBlank() || replyError != null || sentReplyChatId != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (currentStory.caption.isNotBlank()) {
                        Text(
                            text = currentStory.caption,
                            color = Color.White,
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (replyError != null) {
                        Surface(
                            color = Color(0xFFEF4444).copy(alpha = 0.34f),
                            border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = replyError!!,
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (sentReplyChatId != null) {
                        Surface(
                            color = Color(0xFF0EA5E9).copy(alpha = 0.38f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Reply sent to ${currentStory.authorName.split(" ").firstOrNull() ?: "chat"}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        val cid = sentReplyChatId
                                        sentReplyChatId = null
                                        if (cid != null) onOpenChat(cid)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Chat,
                                        contentDescription = null,
                                        tint = CyanPulse,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Open Chat", color = CyanPulse, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Slim Facebook Stories-style Bottom Interaction Bar (BELOW media card — zero photo overlap!)
        if (isOwner) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    onClick = {
                        socialViewModel.loadStoryViewers(currentStory.id)
                        activityTab = if (reactions.isNotEmpty()) 0 else 1
                        showViewersSheet = true
                    },
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("story_activity_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Text(
                            text = "${viewers.size} viewers • ${reactions.size} reactions",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (reactions.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                        reactions.mapNotNull { StoryReactionType.safeValueOf(it.reactionType) }
                            .distinct()
                            .take(4)
                            .forEach { rt ->
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF1E293B))
                                        .border(1.dp, Color.Black, CircleShape)
                                ) {
                                    Text(text = rt.emoji, fontSize = 14.sp)
                                }
                            }
                    }
                }
            }
        } else {
            // Single sleek horizontal row: Reply pill + horizontally scrollable reaction emojis
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Rounded Reply Input Pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(
                            width = 1.dp,
                            color = if (isReplyFocused) CyanPulse else Color.White.copy(alpha = 0.30f),
                            shape = RoundedCornerShape(21.dp)
                        )
                        .padding(start = 14.dp, end = if (replyText.isNotBlank()) 4.dp else 12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (replyText.isEmpty()) {
                            Text(
                                text = "Send message...",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                        }
                        BasicTextField(
                            value = replyText,
                            onValueChange = {
                                replyText = it.take(500)
                                replyError = null
                            },
                            singleLine = true,
                            cursorBrush = SolidColor(CyanPulse),
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitStoryReply() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { isReplyFocused = it.isFocused }
                                .testTag("story_reply_input")
                        )
                    }
                    if (replyText.isNotBlank() || isSendingReply) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(CobaltPrimary, CyanPulse)))
                                .clickable(enabled = !isSendingReply) { submitStoryReply() }
                                .testTag("story_reply_send_button")
                        ) {
                            if (isSendingReply) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send story reply",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                // Scrollable Facebook-style reaction circles right beside the reply bar
                if (!isReplyFocused && replyText.isEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StoryReactionType.entries.forEachIndexed { slotIdx, reactionType ->
                            val selected = myReaction == reactionType
                            val animatedScale by animateFloatAsState(
                                targetValue = if (selected) 1.15f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "reaction_scale_${reactionType.name}"
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .scale(animatedScale)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            Brush.linearGradient(
                                                listOf(CobaltPrimary.copy(alpha = 0.85f), CyanPulse.copy(alpha = 0.72f))
                                            )
                                        } else {
                                            Brush.linearGradient(
                                                listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.09f))
                                            )
                                        }
                                    )
                                    .border(
                                        width = if (selected) 1.4.dp else 0.8.dp,
                                        color = if (selected) CyanPulse else Color.White.copy(alpha = 0.24f),
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        spawnFloatingEmojiBurst(reactionType.emoji, slotIdx)
                                        socialViewModel.reactToStory(currentStory, currentUser, reactionType)
                                    }
                                    .testTag("story_reaction_${reactionType.name.lowercase()}")
                            ) {
                                Text(text = reactionType.emoji, fontSize = 18.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        ModalBottomSheet(onDismissRequest = { showViewersSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Story Activity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activityTab == 0,
                        onClick = { activityTab = 0 },
                        label = { Text("Reactions (${reactions.size})") }
                    )
                    FilterChip(
                        selected = activityTab == 1,
                        onClick = { activityTab = 1 },
                        label = { Text("Viewers (${viewers.size})") }
                    )
                }
                Spacer(Modifier.height(10.dp))

                if (activityTab == 0) {
                    if (reactions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StoryReactionType.entries.forEach { rt ->
                                val count = reactions.count { it.reactionType == rt.name }
                                if (count > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = "${rt.emoji} $count",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (reactions.isEmpty()) {
                        Text(
                            "No reactions yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 28.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            items(reactions, key = { it.id }) { r ->
                                val rType = StoryReactionType.safeValueOf(r.reactionType) ?: StoryReactionType.LOVE
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showViewersSheet = false
                                            onOpenUserProfile(r.reactorUid)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarView(
                                        avatarData = r.reactorAvatar,
                                        displayName = r.reactorName,
                                        size = 40.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(r.reactorName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${r.reactorUsername}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = rType.emoji,
                                            fontSize = 20.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (viewers.isEmpty()) {
                        Text(
                            "No viewers yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 28.dp)
                        )
                    } else {
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            items(viewers, key = { it.id }) { viewer ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showViewersSheet = false
                                            onOpenUserProfile(viewer.viewerId)
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarView(
                                        avatarData = viewer.viewerAvatar,
                                        displayName = viewer.viewerName,
                                        size = 40.dp
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(viewer.viewerName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${viewer.viewerUsername}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(formatTimestamp(viewer.viewedAt), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class FloatingStoryReaction(
    val id: String,
    val emoji: String,
    val slotFraction: Float,
    val driftDp: Float,
    val riseDp: Float,
    val sizeSp: Float,
    val tiltDeg: Float,
    val durationMs: Int,
    val delayMs: Int
)

@Composable
private fun FloatingReactionParticle(
    particle: FloatingStoryReaction,
    containerWidthPx: Float,
    onFinished: () -> Unit
) {
    val density = LocalDensity.current
    val progress = remember(particle.id) { Animatable(0f) }
    val latestOnFinished by rememberUpdatedState(onFinished)

    LaunchedEffect(particle.id) {
        if (particle.delayMs > 0) {
            delay(particle.delayMs.toLong())
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = particle.durationMs,
                easing = FastOutSlowInEasing
            )
        )
        latestOnFinished()
    }

    val p = progress.value
    val risePx = with(density) { particle.riseDp.dp.toPx() }
    val driftPx = with(density) { particle.driftDp.dp.toPx() }
    val halfEmojiPx = with(density) { (particle.sizeSp * 0.6f).sp.toPx() }
    val baseX = (containerWidthPx * particle.slotFraction - halfEmojiPx).coerceAtLeast(0f)
    val swayX = sin(p * PI.toFloat() * 2f) * driftPx

    val particleScale = when {
        p < 0.16f -> 0.4f + (p / 0.16f) * 0.85f
        p < 0.35f -> 1.25f - ((p - 0.16f) / 0.19f) * 0.25f
        else -> 1f - ((p - 0.35f) / 0.65f) * 0.22f
    }
    val particleAlpha = when {
        p < 0.12f -> p / 0.12f
        p > 0.65f -> ((1f - p) / 0.35f).coerceIn(0f, 1f)
        else -> 1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.BottomStart
    ) {
        Text(
            text = particle.emoji,
            fontSize = particle.sizeSp.sp,
            modifier = Modifier
                .graphicsLayer {
                    translationX = baseX + swayX
                    translationY = -risePx * p
                    scaleX = particleScale
                    scaleY = particleScale
                    alpha = particleAlpha
                    rotationZ = sin(p * PI.toFloat()) * particle.tiltDeg
                }
        )
    }
}
