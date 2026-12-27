package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MediaUtils
import com.example.model.FeedPost
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.NameWithBadge
import kotlinx.coroutines.launch

internal val StoryGradientRingBrush = Brush.sweepGradient(
    colors = listOf(
        Color(0xFF1E6FFF),
        Color(0xFF00D4FF),
        Color(0xFFEC4899),
        Color(0xFFF59E0B),
        Color(0xFF1E6FFF)
    )
)

internal fun cardThemeGradient(themeKey: String): Brush? = when (themeKey.uppercase()) {
    "OCEAN" -> Brush.linearGradient(listOf(Color(0xFF0F4C81), Color(0xFF1E6FFF), Color(0xFF06B6D4)))
    "SUNSET" -> Brush.linearGradient(listOf(Color(0xFFEA580C), Color(0xFFEC4899), Color(0xFF8B5CF6)))
    "AURORA" -> Brush.linearGradient(listOf(Color(0xFF0D9488), Color(0xFF2563EB), Color(0xFF7C3AED)))
    "MIDNIGHT" -> Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF312E81)))
    "BERRY" -> Brush.linearGradient(listOf(Color(0xFF831843), Color(0xFFBE185D), Color(0xFFFB7185)))
    "EMERALD" -> Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF059669), Color(0xFF34D399)))
    else -> null
}

enum class ComposerInitialTab { NONE, PHOTO, FEELING, LOCATION, STYLE, TOPIC }

@Composable
internal fun HomeStoriesStrip(
    currentUser: UserProfile,
    storiesState: UiState<List<Story>>,
    onAddStory: () -> Unit,
    onViewStories: (List<Story>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val stories = (storiesState as? UiState.Success)?.data.orEmpty()
    val grouped = remember(stories) { stories.groupBy { it.userId }.values.toList() }
    val surfaceColor = MaterialTheme.colorScheme.surface

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "home_add_story", contentType = "add_story") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(70.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onAddStory)
                    .padding(vertical = 2.dp)
                    .testTag("home_add_story_button")
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AvatarView(
                            avatarData = currentUser.avatarData,
                            displayName = currentUser.displayName,
                            size = 56.dp
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(2.dp, surfaceColor),
                        modifier = Modifier.size(22.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Add story",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "Your story",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        items(
            items = grouped,
            key = { it.first().userId },
            contentType = { "story_ring" }
        ) { userStories ->
            val first = userStories.first()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(70.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onViewStories(userStories, 0) }
                    .padding(vertical = 2.dp)
                    .testTag("home_story_${first.userId}")
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(StoryGradientRingBrush)
                        .padding(2.5.dp)
                        .clip(CircleShape)
                        .background(surfaceColor)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarView(
                        avatarData = first.authorAvatar,
                        displayName = first.authorName,
                        size = 55.dp
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = if (first.userId == currentUser.uid) "You" else first.authorName.substringBefore(" "),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreatePostBottomSheet(
    currentUser: UserProfile,
    isPosting: Boolean,
    initialTab: ComposerInitialTab = ComposerInitialTab.NONE,
    onDismiss: () -> Unit,
    onPublish: (
        text: String,
        mediaData: String,
        moodTag: String,
        feeling: String,
        location: String,
        cardTheme: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var text by remember { mutableStateOf("") }
    var selectedMood by remember { mutableStateOf("") }
    var selectedFeeling by remember { mutableStateOf("") }
    var locationText by remember { mutableStateOf("") }
    var selectedTheme by remember { mutableStateOf("") }
    var encodedMedia by remember { mutableStateOf("") }
    var activePanel by remember {
        mutableStateOf(
            when (initialTab) {
                ComposerInitialTab.FEELING -> "FEELING"
                ComposerInitialTab.LOCATION -> "LOCATION"
                ComposerInitialTab.STYLE -> "STYLE"
                else -> ""
            }
        )
    }
    var isCompressing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isCompressing = true
        errorMsg = null
        scope.launch {
            val res = MediaUtils.compressImageToBase64(
                context = context,
                uri = uri,
                maxDimension = 1080,
                maxBytes = 420_000
            )
            isCompressing = false
            res.onSuccess {
                encodedMedia = it.dataUriOrBase64
                selectedTheme = ""
                if (activePanel == "STYLE") activePanel = ""
            }.onFailure {
                errorMsg = it.localizedMessage ?: "Could not load photo."
            }
        }
    }

    LaunchedEffect(initialTab) {
        if (initialTab == ComposerInitialTab.PHOTO) {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    val liveGradient = remember(selectedTheme, encodedMedia) {
        if (encodedMedia.isBlank()) cardThemeGradient(selectedTheme) else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close composer")
                }
                Text(
                    text = "Create Post",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onPublish(
                            text.trim(),
                            encodedMedia,
                            selectedMood,
                            selectedFeeling,
                            locationText.trim(),
                            if (encodedMedia.isBlank()) selectedTheme else ""
                        )
                    },
                    enabled = !isPosting && !isCompressing && (text.isNotBlank() || encodedMedia.isNotBlank()),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("feed_publish_button")
                ) {
                    if (isPosting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (isPosting) "Posting" else "Post", fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Author + live feeling/location line + audience pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                AvatarView(
                    avatarData = currentUser.avatarData,
                    displayName = currentUser.displayName,
                    size = 44.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NameWithBadge(
                            name = currentUser.displayName,
                            verified = currentUser.verified,
                            textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        if (selectedFeeling.isNotBlank()) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "· $selectedFeeling",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Public",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        if (locationText.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFEF4444).copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = locationText.trim(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFEF4444),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Caption box OR live Gradient Card editor
            if (liveGradient != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 190.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(liveGradient)
                        .padding(horizontal = 22.dp, vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Write something bold...",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.65f)
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 280) text = it },
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 22.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("feed_post_text_input")
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "What's on your mind, ${currentUser.displayName.substringBefore(" ")}?",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 1000) text = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 25.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("feed_post_text_input")
                    )
                }
            }

            // Active removable metadata chips
            if (selectedFeeling.isNotBlank() || locationText.isNotBlank() || selectedMood.isNotBlank()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedFeeling.isNotBlank()) {
                        RemovableMetaChip(label = selectedFeeling, tint = Color(0xFFF59E0B)) {
                            selectedFeeling = ""
                        }
                    }
                    if (locationText.isNotBlank()) {
                        RemovableMetaChip(label = "📍 ${locationText.trim()}", tint = Color(0xFFEF4444)) {
                            locationText = ""
                        }
                    }
                    if (selectedMood.isNotBlank()) {
                        RemovableMetaChip(label = selectedMood, tint = MaterialTheme.colorScheme.primary) {
                            selectedMood = ""
                        }
                    }
                }
            }

            // Attached photo preview
            if (encodedMedia.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    FeedPostImage(
                        mediaData = encodedMedia,
                        contentDescription = "Selected post photo",
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .minimumInteractiveComponentSize()
                            .clickable { encodedMedia = "" }
                    ) {
                        Box(modifier = Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Remove photo",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else if (isCompressing) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Optimizing photo...", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Expandable inline pickers
            AnimatedVisibility(
                visible = activePanel == "FEELING",
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "How are you feeling?",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FeedPost.FEELING_OPTIONS.forEach { feeling ->
                                FilterChip(
                                    selected = selectedFeeling == feeling,
                                    onClick = {
                                        selectedFeeling = if (selectedFeeling == feeling) "" else feeling
                                    },
                                    label = { Text(feeling, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = activePanel == "LOCATION",
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Add location",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = locationText,
                            onValueChange = { if (it.length <= 80) locationText = it },
                            placeholder = { Text("City, cafe, or place name") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = Color(0xFFEF4444)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("feed_location_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FeedPost.LOCATION_SUGGESTIONS.forEach { place ->
                                FilterChip(
                                    selected = locationText.equals(place, ignoreCase = true),
                                    onClick = {
                                        locationText = if (locationText.equals(place, ignoreCase = true)) "" else place
                                    },
                                    label = { Text(place) }
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = activePanel == "STYLE" && encodedMedia.isBlank(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Card background",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Clear swatch
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(
                                        width = if (selectedTheme.isBlank()) 2.5.dp else 1.dp,
                                        color = if (selectedTheme.isBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { selectedTheme = "" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Aa", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            FeedPost.CARD_THEMES.forEach { key ->
                                val brush = cardThemeGradient(key) ?: return@forEach
                                val chosen = selectedTheme == key
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(brush)
                                        .border(
                                            width = if (chosen) 2.5.dp else 1.dp,
                                            color = if (chosen) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable { selectedTheme = if (chosen) "" else key }
                                        .testTag("feed_theme_$key")
                                )
                            }
                        }
                    }
                }
            }

            // Vibe / Post category tags live directly inside Create Post
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Vibe / Tag",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FeedPost.MOOD_TAGS.forEach { tag ->
                        FilterChip(
                            selected = selectedMood == tag,
                            onClick = { selectedMood = if (selectedMood == tag) "" else tag },
                            label = { Text(tag, maxLines = 1) },
                            modifier = Modifier.testTag("feed_composer_tag_${tag.substringAfter(" ").lowercase()}")
                        )
                    }
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Modern FB-style "Add to your post" icon tray
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Add to post",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ComposerToolIcon(
                            icon = Icons.Filled.Image,
                            label = "Photo",
                            tint = Color(0xFF10B981),
                            active = encodedMedia.isNotBlank(),
                            testTag = "feed_pick_photo_button"
                        ) {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        ComposerToolIcon(
                            icon = Icons.Filled.Mood,
                            label = "Feeling",
                            tint = Color(0xFFF59E0B),
                            active = activePanel == "FEELING" || selectedFeeling.isNotBlank(),
                            testTag = "feed_feeling_button"
                        ) {
                            activePanel = if (activePanel == "FEELING") "" else "FEELING"
                        }
                        ComposerToolIcon(
                            icon = Icons.Filled.LocationOn,
                            label = "Location",
                            tint = Color(0xFFEF4444),
                            active = activePanel == "LOCATION" || locationText.isNotBlank(),
                            testTag = "feed_location_button"
                        ) {
                            activePanel = if (activePanel == "LOCATION") "" else "LOCATION"
                        }
                        if (encodedMedia.isBlank()) {
                            ComposerToolIcon(
                                icon = Icons.Filled.Palette,
                                label = "Card background",
                                tint = Color(0xFF8B5CF6),
                                active = activePanel == "STYLE" || selectedTheme.isNotBlank(),
                                testTag = "feed_style_button"
                            ) {
                                activePanel = if (activePanel == "STYLE") "" else "STYLE"
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComposerToolIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (active) tint.copy(alpha = 0.18f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun RemovableMetaChip(
    label: String,
    tint: Color,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable(onClick = onRemove)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1
            )
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove $label",
                tint = tint,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}
