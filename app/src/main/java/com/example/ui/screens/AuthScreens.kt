package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.notifications.ConnectroLiveSyncManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.util.Patterns
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AuthService
import com.example.data.FirestoreProvider
import com.example.data.MediaUtils
import com.example.data.ThemePreferences
import com.example.data.UsernameGenerator
import com.example.model.AccountPrivacy
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.CobaltDark
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.SessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF040914), Color(0xFF0A1D42), Color(0xFF050C1B))
                )
            )
    ) {
        // Ambient luminous orbs behind Liquid Glass layers
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(CobaltPrimary.copy(alpha = 0.42f), Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.28f),
                    radius = size.minDimension * 0.65f
                ),
                radius = size.minDimension * 0.65f,
                center = Offset(size.width * 0.2f, size.height * 0.28f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(CyanPulse.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.84f, size.height * 0.62f),
                    radius = size.minDimension * 0.58f
                ),
                radius = size.minDimension * 0.58f,
                center = Offset(size.width * 0.84f, size.height * 0.62f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(Modifier.height(12.dp))

            // Centered Liquid Glass showcase card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(34.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.14f),
                                Color.White.copy(alpha = 0.06f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.36f),
                                CyanPulse.copy(alpha = 0.22f),
                                Color.White.copy(alpha = 0.10f)
                            )
                        ),
                        shape = RoundedCornerShape(34.dp)
                    )
                    .padding(horizontal = 28.dp, vertical = 42.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(104.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.18f),
                                        CyanPulse.copy(alpha = 0.10f)
                                    )
                                )
                            )
                            .border(
                                width = 1.2.dp,
                                color = Color.White.copy(alpha = 0.34f),
                                shape = RoundedCornerShape(28.dp)
                            )
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_connectro_icon_fg),
                            contentDescription = "Connectro logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                        )
                    }

                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = "Connectro",
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(10.dp))

                    Text(
                        text = "Simple, fast & private messaging.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(20.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = 0.09f))
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Chats  •  HD Calls  •  Stories",
                            style = MaterialTheme.typography.labelLarge,
                            color = CyanPulse,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Translucent Liquid Glass CTA button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                CobaltPrimary.copy(alpha = 0.78f),
                                Color(0xFF0EA5E9).copy(alpha = 0.68f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.38f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable(onClick = onGetStarted)
                    .testTag("welcome_get_started_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "Get Started",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun GoogleSignInScreen(
    onAuthSuccess: () -> Unit,
    onBackToWelcome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val prefs = remember(context) { ThemePreferences(context.applicationContext) }
    val db = remember(context) { FirestoreProvider.getInstance(context) }
    val rememberedEmail by prefs.lastSignedInEmailFlow.collectAsStateWithLifecycle(initialValue = "")

    var isLoading by remember { mutableStateOf(false) }
    var isQuickLoginLoading by remember { mutableStateOf(false) }
    var quickEmail by rememberSaveable { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var needsGoogleRegistrationMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(rememberedEmail) {
        if (quickEmail.isBlank() && rememberedEmail.isNotBlank()) {
            quickEmail = rememberedEmail
        }
    }

    LaunchedEffect(Unit) {
        AuthService.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .liquidBackdrop()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                LiquidGlassIconButton(onClick = onBackToWelcome, size = 44.dp) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(Modifier.height(24.dp))

                Image(
                    painter = painterResource(id = R.drawable.img_connectro_icon_fg),
                    contentDescription = "Connectro icon",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "Sign in to Connectro",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Register once with Google, then log back in anytime with just your Gmail — no password required.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(20.dp))

                Button(
                    onClick = {
                        isLoading = true
                        errorMessage = null
                        needsGoogleRegistrationMsg = null
                        AuthService.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                                errorMessage = "Sign-in was cancelled. Tap Continue with Google to try again."
                            }
                        )
                    },
                    enabled = !isLoading && !isQuickLoginLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("google_signin_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text("Continue with Google", style = MaterialTheme.typography.titleMedium)
                    }
                }

                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    )
                    Text(
                        text = "  OR QUICK GMAIL LOGIN  ",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    )
                }
                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(22.dp), elevationAlpha = 0.88f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Already registered? Enter your Gmail",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "No password needed — loads all your chats, profile, and database immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = quickEmail,
                            onValueChange = {
                                quickEmail = it
                                needsGoogleRegistrationMsg = null
                                errorMessage = null
                            },
                            label = { Text("Gmail address") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_gmail_input")
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = {
                                val normalized = quickEmail.trim().lowercase()
                                errorMessage = null
                                needsGoogleRegistrationMsg = null
                                if (normalized.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(normalized).matches()) {
                                    errorMessage = "Please enter a valid Gmail address."
                                    return@OutlinedButton
                                }
                                isQuickLoginLoading = true
                                scope.launch {
                                    val isRegistered = AuthService.isEmailRegistered(db, prefs, normalized)
                                    if (!isRegistered) {
                                        isQuickLoginLoading = false
                                        needsGoogleRegistrationMsg =
                                            "\"$normalized\" is not registered yet. Please register first using \"Continue with Google\" above — after that, you can log in directly with this Gmail."
                                        return@launch
                                    }
                                    AuthService.loginWithRegisteredGmail(
                                        context = context,
                                        credentialManager = credentialManager,
                                        expectedEmail = normalized,
                                        scope = scope,
                                        onAuthSuccess = {
                                            isQuickLoginLoading = false
                                            onAuthSuccess()
                                        },
                                        onEmailMismatch = { actual ->
                                            isQuickLoginLoading = false
                                            errorMessage = "You selected \"$actual\" instead of \"$normalized\". Please pick \"$normalized\" or register via Continue with Google."
                                        },
                                        onAuthError = { msg ->
                                            isQuickLoginLoading = false
                                            errorMessage = msg
                                        },
                                        onAuthCancelled = {
                                            isQuickLoginLoading = false
                                            errorMessage = "Quick Gmail verification was cancelled."
                                        }
                                    )
                                }
                            },
                            enabled = !isLoading && !isQuickLoginLoading,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("quick_gmail_login_button")
                        ) {
                            if (isQuickLoginLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Log in with Gmail")
                            }
                        }
                    }
                }

                if (needsGoogleRegistrationMsg != null) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("register_first_banner")
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Registration Required First",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = needsGoogleRegistrationMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    Spacer(Modifier.height(14.dp))
                    ErrorBanner(message = errorMessage!!)
                }
            }

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.80f)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Secured by Firebase Authentication & Google Identity Services. Your email stays private.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    sessionViewModel: SessionViewModel,
    existingProfile: UserProfile?,
    isEditing: Boolean = false,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseUser = Firebase.auth.currentUser

    var displayName by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(
            existingProfile?.displayName?.ifBlank { firebaseUser?.displayName ?: "" }
                ?: firebaseUser?.displayName.orEmpty()
        )
    }
    var username by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(existingProfile?.username.orEmpty())
    }
    var birthDayText by rememberSaveable(existingProfile?.uid) {
        mutableStateOf((existingProfile?.birthDay ?: 1L).coerceIn(1L, 31L).toString())
    }
    var selectedBirthMonth by rememberSaveable(existingProfile?.uid) {
        mutableIntStateOf((existingProfile?.birthMonth ?: 1L).toInt().coerceIn(1, 12))
    }
    var monthDropdownExpanded by remember { mutableStateOf(false) }
    var birthYearText by rememberSaveable(existingProfile?.uid) {
        mutableStateOf((existingProfile?.birthYear ?: 2000L).toString())
    }
    var bio by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(existingProfile?.bio.orEmpty())
    }
    var phoneNumber by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(existingProfile?.phoneNumber.orEmpty())
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val targetUid = existingProfile?.uid ?: firebaseUser?.uid.orEmpty()
            if (targetUid.isNotBlank()) {
                ConnectroLiveSyncManager.refreshContactWatchers(context, targetUid)
            }
        }
    }
    var avatarData by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(
            existingProfile?.avatarData?.ifBlank { firebaseUser?.photoUrl?.toString() ?: "" }
                ?: firebaseUser?.photoUrl?.toString().orEmpty()
        )
    }
    var privacy by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(AccountPrivacy.safeValueOf(existingProfile?.accountPrivacy))
    }
    var localMediaError by remember { mutableStateOf<String?>(null) }

    val cooldownDaysLeft = remember(existingProfile?.usernameChangedAt, existingProfile?.createdAt, isEditing) {
        if (isEditing) existingProfile?.daysUntilUsernameChange() ?: 0 else 0
    }
    val isUsernameLocked = isEditing && cooldownDaysLeft > 0

    val usernameAvailable by sessionViewModel.usernameAvailable.collectAsStateWithLifecycle()
    val usernameMsg by sessionViewModel.usernameCheckMessage.collectAsStateWithLifecycle()
    val suggestions by sessionViewModel.suggestions.collectAsStateWithLifecycle()
    val saving by sessionViewModel.savingProfile.collectAsStateWithLifecycle()
    val profileError by sessionViewModel.profileError.collectAsStateWithLifecycle()

    LaunchedEffect(displayName, isEditing) {
        if (!isEditing) {
            sessionViewModel.refreshSuggestions(displayName.ifBlank { firebaseUser?.displayName })
        }
    }

    LaunchedEffect(existingProfile?.username) {
        val initial = existingProfile?.username.orEmpty()
        if (initial.isNotBlank()) {
            if (username.isBlank()) username = initial
            sessionViewModel.checkUsername(username)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                localMediaError = null
                MediaUtils.compressImageToBase64(context, uri, maxDimension = 280, maxBytes = 100_000)
                    .onSuccess { avatarData = it.dataUriOrBase64 }
                    .onFailure { localMediaError = it.message ?: "Failed to process image" }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .liquidBackdrop()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = if (isEditing) "Edit Profile" else "Complete Your Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isEditing) "Update your public identity, handle, and privacy." else "Choose your unique @username and set your Connectro presence.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clickable {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("profile_avatar_picker")
                ) {
                    AvatarView(
                        avatarData = avatarData,
                        displayName = displayName.ifBlank { "C" },
                        size = 96.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = "Change profile photo",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(80) },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_display_name_input")
            )

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { raw ->
                    if (!isUsernameLocked) {
                        val normalized = UsernameGenerator.normalize(raw)
                        username = normalized
                        sessionViewModel.checkUsername(normalized)
                    }
                },
                enabled = !isUsernameLocked,
                readOnly = isUsernameLocked,
                label = { Text("Unique Username") },
                prefix = { Text("@") },
                singleLine = true,
                supportingText = {
                    if (isUsernameLocked) {
                        Text(
                            text = "Username can be changed once every 60 days ($cooldownDaysLeft day(s) remaining).",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val msg = usernameMsg ?: if (isEditing) {
                            "Available handles apply a 60-day change cooldown"
                        } else {
                            "Lowercase letters, numbers, and underscores only"
                        }
                        val color = when (usernameAvailable) {
                            true -> OnlineGreen
                            false -> MaterialTheme.colorScheme.error
                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(msg, color = color)
                    }
                },
                trailingIcon = {
                    if (isUsernameLocked) {
                        Icon(Icons.Filled.Schedule, contentDescription = "60-day cooldown active", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (usernameAvailable == true) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = "Available", tint = OnlineGreen)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_username_input")
            )

            if (!isEditing && suggestions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Suggested usernames",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        AssistChip(
                            onClick = {
                                username = suggestion
                                sessionViewModel.checkUsername(suggestion)
                            },
                            label = { Text("@$suggestion") }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Date of Birth", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = birthDayText,
                    onValueChange = { birthDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Day") },
                    placeholder = { Text("DD") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("profile_birth_day_input")
                )

                ExposedDropdownMenuBox(
                    expanded = monthDropdownExpanded,
                    onExpandedChange = { monthDropdownExpanded = it },
                    modifier = Modifier.weight(1.45f)
                ) {
                    OutlinedTextField(
                        value = UsernameGenerator.MONTH_NAMES[(selectedBirthMonth - 1).coerceIn(0, 11)],
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Month") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthDropdownExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("profile_birth_month_input")
                    )
                    ExposedDropdownMenu(
                        expanded = monthDropdownExpanded,
                        onDismissRequest = { monthDropdownExpanded = false }
                    ) {
                        UsernameGenerator.MONTH_NAMES.forEachIndexed { idx, monthName ->
                            DropdownMenuItem(
                                text = { Text(monthName) },
                                onClick = {
                                    selectedBirthMonth = idx + 1
                                    monthDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = birthYearText,
                    onValueChange = { birthYearText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Year") },
                    placeholder = { Text("YYYY") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_birth_year_input")
                )
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(300) },
                label = { Text("Bio") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_bio_input")
            )

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it.filter { ch -> ch.isDigit() || ch == '+' }.take(30) },
                label = { Text("Mobile Number (Optional)") },
                placeholder = { Text("+8801XXXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                supportingText = { Text("Add your mobile number to discover friends on Connectro") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_phone_number_input")
            )

            Spacer(Modifier.height(18.dp))

            Text("Account Privacy", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrivacyChoiceCard(
                    title = "Public",
                    subtitle = "Anyone can follow & view stories",
                    icon = Icons.Filled.Public,
                    selected = privacy == AccountPrivacy.PUBLIC,
                    onClick = { privacy = AccountPrivacy.PUBLIC },
                    modifier = Modifier.weight(1f)
                )
                PrivacyChoiceCard(
                    title = "Private",
                    subtitle = "Approve followers & story viewers",
                    icon = Icons.Filled.Lock,
                    selected = privacy == AccountPrivacy.PRIVATE,
                    onClick = { privacy = AccountPrivacy.PRIVATE },
                    modifier = Modifier.weight(1f)
                )
            }

            val err = localMediaError ?: profileError
            if (err != null) {
                Spacer(Modifier.height(14.dp))
                ErrorBanner(message = err)
            }

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = {
                    localMediaError = null
                    val day = birthDayText.toIntOrNull() ?: 0
                    val year = birthYearText.toIntOrNull() ?: 0
                    val dobValidation = UsernameGenerator.validateBirthDate(day, selectedBirthMonth, year)
                    if (dobValidation != null) {
                        localMediaError = dobValidation
                        return@Button
                    }
                    if (phoneNumber.isNotBlank()) {
                        val hasContactsPerm = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasContactsPerm) {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        } else {
                            val targetUid = existingProfile?.uid ?: firebaseUser?.uid.orEmpty()
                            if (targetUid.isNotBlank()) {
                                ConnectroLiveSyncManager.refreshContactWatchers(context, targetUid)
                            }
                        }
                    }
                    sessionViewModel.saveProfile(
                        displayName = displayName,
                        username = username,
                        oldUsername = existingProfile?.username.orEmpty(),
                        birthDay = day,
                        birthMonth = selectedBirthMonth,
                        birthYear = year,
                        bio = bio,
                        avatarData = avatarData,
                        privacy = privacy,
                        isBanned = existingProfile?.banned ?: false,
                        phoneNumber = phoneNumber,
                        onSuccess = onDone
                    )
                },
                enabled = !saving && username.length >= 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_profile_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (isEditing) "Save Changes" else "Finish Setup")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrivacyChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
