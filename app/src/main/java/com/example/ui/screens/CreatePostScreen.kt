package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ConnectroSoundEffects
import com.example.data.MediaUtils
import com.example.data.PostDraft
import com.example.data.PostDraftStorage
import com.example.model.FeedPost
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.NameWithBadge
import com.example.viewmodel.FeedViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePostScreen(
    currentUser: UserProfile,
    feedViewModel: FeedViewModel,
    initialTab: ComposerInitialTab = ComposerInitialTab.NONE,
    onClose: () -> Unit,
    onPublished: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val isPosting by feedViewModel.isCreatingPost.collectAsStateWithLifecycle()

    val savedDraft = remember(currentUser.uid) { PostDraftStorage.loadDraft(context, currentUser.uid) }

    var text by remember { mutableStateOf(savedDraft?.text.orEmpty()) }
    var selectedMood by remember { mutableStateOf(savedDraft?.moodTag.orEmpty()) }
    var selectedFeeling by remember { mutableStateOf(savedDraft?.feeling.orEmpty()) }
    var locationText by remember { mutableStateOf(savedDraft?.location.orEmpty()) }
    var selectedTheme by remember { mutableStateOf(savedDraft?.cardTheme.orEmpty()) }
    var encodedMedia by remember { mutableStateOf(savedDraft?.mediaData.orEmpty()) }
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
    var autoLaunchConsumed by remember { mutableStateOf(false) }
    var justPublished by remember { mutableStateOf(false) }

    val currentDraft = PostDraft(
        text = text,
        mediaData = encodedMedia,
        moodTag = selectedMood,
        feeling = selectedFeeling,
        location = locationText,
        cardTheme = selectedTheme
    )
    val hasDraftContent = currentDraft.hasContent()

    // Silently auto-save draft as user edits (so progress is never lost)
    LaunchedEffect(text, encodedMedia, selectedMood, selectedFeeling, locationText, selectedTheme, justPublished) {
        if (justPublished) return@LaunchedEffect
        delay(300L)
        PostDraftStorage.saveDraft(context, currentUser.uid, currentDraft)
    }

    val saveAndExit: () -> Unit = {
        keyboardController?.hide()
        focusManager.clearFocus()
        if (!justPublished && hasDraftContent) {
            PostDraftStorage.saveDraft(context, currentUser.uid, currentDraft)
            Toast.makeText(context, "Saved to drafts", Toast.LENGTH_SHORT).show()
        } else if (!hasDraftContent) {
            PostDraftStorage.clearDraft(context, currentUser.uid)
        }
        onClose()
    }

    val discardDraft: () -> Unit = {
        text = ""
        encodedMedia = ""
        selectedMood = ""
        selectedFeeling = ""
        locationText = ""
        selectedTheme = ""
        errorMsg = null
        PostDraftStorage.clearDraft(context, currentUser.uid)
        Toast.makeText(context, "Draft cleared", Toast.LENGTH_SHORT).show()
    }

    // Back press closes keyboard FIRST if open; otherwise saves draft & leaves full-screen composer
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    BackHandler {
        if (isImeVisible) {
            keyboardController?.hide()
            focusManager.clearFocus()
        } else {
            saveAndExit()
        }
    }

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
        if (initialTab == ComposerInitialTab.PHOTO && !autoLaunchConsumed) {
            autoLaunchConsumed = true
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }

    val liveGradient = remember(selectedTheme, encodedMedia) {
        if (encodedMedia.isBlank()) cardThemeGradient(selectedTheme) else null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = saveAndExit,
                        modifier = Modifier.testTag("create_post_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close and save draft")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Create Post",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasDraftContent) {
                            Text(
                                text = "Draft auto-saved",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (hasDraftContent && !isPosting) {
                        TextButton(
                            onClick = discardDraft,
                            modifier = Modifier.testTag("create_post_discard_btn")
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = "Discard draft",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Button(
                        onClick = {
                            keyboardController?.hide()
                            focusManager.clearFocus()
                            feedViewModel.createPost(
                                author = currentUser,
                                text = text.trim(),
                                mediaData = encodedMedia,
                                moodTag = selectedMood,
                                feeling = selectedFeeling,
                                location = locationText.trim(),
                                cardTheme = if (encodedMedia.isBlank()) selectedTheme else ""
                            ) { res ->
                                res.onSuccess {
                                    justPublished = true
                                    PostDraftStorage.clearDraft(context, currentUser.uid)
                                    ConnectroSoundEffects.playMessageSend(context)
                                    Toast.makeText(context, "Posted to Home!", Toast.LENGTH_SHORT).show()
                                    onPublished()
                                }.onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.localizedMessage ?: "Could not publish post.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        enabled = !isPosting && !isCompressing && (text.isNotBlank() || encodedMedia.isNotBlank()),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("feed_publish_button")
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
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Vibe / Tag row inside Create Post only
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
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
                            FullComposerToolIcon(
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
                            FullComposerToolIcon(
                                icon = Icons.Filled.Mood,
                                label = "Feeling",
                                tint = Color(0xFFF59E0B),
                                active = activePanel == "FEELING" || selectedFeeling.isNotBlank(),
                                testTag = "feed_feeling_button"
                            ) {
                                activePanel = if (activePanel == "FEELING") "" else "FEELING"
                            }
                            FullComposerToolIcon(
                                icon = Icons.Filled.LocationOn,
                                label = "Location",
                                tint = Color(0xFFEF4444),
                                active = activePanel == "LOCATION" || locationText.isNotBlank(),
                                testTag = "feed_location_button"
                            ) {
                                activePanel = if (activePanel == "LOCATION") "" else "LOCATION"
                            }
                            if (encodedMedia.isBlank()) {
                                FullComposerToolIcon(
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Author + audience + live metadata
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                AvatarView(
                    avatarData = currentUser.avatarData,
                    displayName = currentUser.displayName,
                    size = 46.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NameWithBadge(
                            name = currentUser.displayName,
                            verified = currentUser.verified,
                            textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1
                        )
                        if (selectedFeeling.isNotBlank()) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "· $selectedFeeling",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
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

            // Full-height writing canvas OR full gradient status card editor
            if (liveGradient != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 260.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(liveGradient)
                        .padding(horizontal = 24.dp, vertical = 32.dp),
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
                            fontSize = 24.sp,
                            lineHeight = 32.sp,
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
                        .heightIn(min = if (encodedMedia.isBlank()) 180.dp else 90.dp)
                        .padding(horizontal = 2.dp, vertical = 4.dp)
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = if (encodedMedia.isBlank()) {
                                "What's on your mind, ${currentUser.displayName.substringBefore(" ")}?"
                            } else {
                                "Write a caption for your photo..."
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { if (it.length <= 1000) text = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 19.sp,
                            lineHeight = 26.sp,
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
                        FullRemovableChip(label = selectedFeeling, tint = Color(0xFFF59E0B)) {
                            selectedFeeling = ""
                        }
                    }
                    if (locationText.isNotBlank()) {
                        FullRemovableChip(label = "📍 ${locationText.trim()}", tint = Color(0xFFEF4444)) {
                            locationText = ""
                        }
                    }
                    if (selectedMood.isNotBlank()) {
                        FullRemovableChip(label = selectedMood, tint = MaterialTheme.colorScheme.primary) {
                            selectedMood = ""
                        }
                    }
                }
            }

            // Full-width generous photo preview
            if (encodedMedia.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    FeedPostImage(
                        mediaData = encodedMedia,
                        contentDescription = "Selected post photo",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 220.dp, max = 520.dp)
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .minimumInteractiveComponentSize()
                            .clickable { encodedMedia = "" }
                    ) {
                        Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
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

            // Inline expandable Feeling / Location / Style panels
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

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun FullComposerToolIcon(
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
private fun FullRemovableChip(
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
