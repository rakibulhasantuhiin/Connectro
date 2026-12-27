package com.example.ui.navigation

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.ui.platform.testTag
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.MotionSpecs
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.BuildConfig
import com.example.DeepLinkAction
import com.example.calls.ActiveCallUiState
import com.example.calls.NetworkQualityIndicator
import com.example.calls.ConnectroCallManager
import com.example.calls.formatCallTimer
import com.example.data.AuthService
import com.example.data.ChatRepository
import com.example.data.FeedRepository
import com.example.data.FirestoreProvider
import com.example.data.NetworkStatus
import com.example.data.SavedMessagesRepository
import com.example.data.StoryRepository
import com.example.data.ThemePreferences
import com.example.data.UserRepository
import com.example.data.VerificationAndAdminRepository
import com.example.data.authStateFlow
import com.example.model.AppNotification
import com.example.model.AppReleaseInfo
import com.example.model.CallStatus
import com.example.model.Story
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.notifications.ConnectroLiveSyncManager
import com.example.notifications.ConnectroNotificationManager
import com.example.notifications.ConnectroSyncService
import com.example.ui.components.AvatarView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.CobaltDark
import com.example.ui.theme.CyanPulse
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AdminReportsScreen
import com.example.ui.screens.AdminUsersScreen
import com.example.ui.screens.AdminVerificationsScreen
import com.example.ui.screens.CallHistoryScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ComposerInitialTab
import com.example.ui.screens.ContactsSearchScreen
import com.example.ui.screens.CreatePostScreen
import com.example.ui.screens.CreateStoryScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.FollowersFollowingScreen
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.HomeChatListScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PostDetailScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SavedMessagesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoriesViewerScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.screens.VerificationRequestScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.ChatDetailViewModel
import com.example.viewmodel.ChatListViewModel
import com.example.viewmodel.FeedViewModel
import com.example.viewmodel.SavedMessagesViewModel
import com.example.viewmodel.SessionViewModel
import com.example.viewmodel.SocialViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object ConnectroRoutes {
    const val CHATS = "chats"
    const val FEED = "feed"
    const val CONTACTS = "contacts"
    const val NOTIFICATIONS = "notifications"
    const val MY_PROFILE = "my_profile"
    const val CHAT_DETAIL = "chat/{chatId}"
    const val USER_PROFILE = "user/{uid}"
    const val EDIT_PROFILE = "edit_profile"
    const val FOLLOWERS = "followers/{uid}/{isPublic}"
    const val CREATE_STORY = "create_story"
    const val CREATE_POST = "create_post?tab={tab}"
    const val POST_DETAIL = "post/{postId}?focusComment={focusComment}"
    const val STORY_VIEWER = "story_viewer"
    const val VERIFICATION = "verification"
    const val SETTINGS = "settings"
    const val SAVED_MESSAGES = "saved_messages"
    const val CALL_HISTORY = "call_history"
    const val PRIVACY = "privacy"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val ADMIN_USERS = "admin_users"
    const val ADMIN_VERIFICATIONS = "admin_verifications"
    const val ADMIN_REPORTS = "admin_reports"

    fun chatDetail(chatId: String) = "chat/${Uri.encode(chatId)}"
    fun userProfile(uid: String) = "user/${Uri.encode(uid)}"
    fun followers(uid: String, isPublic: Boolean) = "followers/${Uri.encode(uid)}/$isPublic"
    fun createPost(tab: ComposerInitialTab = ComposerInitialTab.NONE) = "create_post?tab=${tab.name}"
    fun postDetail(postId: String, focusComment: Boolean = false) = "post/${Uri.encode(postId)}?focusComment=$focusComment"
}

@Composable
fun ConnectroApp(
    themeMode: ThemeMode,
    onChangeTheme: (ThemeMode) -> Unit,
    lowDataMode: Boolean = false,
    onToggleLowDataMode: (Boolean) -> Unit = {},
    backgroundNotificationsEnabled: Boolean = true,
    onToggleBackgroundNotifications: (Boolean) -> Unit = {},
    networkStatus: NetworkStatus = NetworkStatus(),
    deepLinkAction: DeepLinkAction? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    val authUser by Firebase.auth.authStateFlow().collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (authUser == null) {
        var showSignIn by rememberSaveable { mutableStateOf(false) }
        AnimatedContent(
            targetState = showSignIn,
            transitionSpec = {
                if (targetState) {
                    (slideInHorizontally(MotionSpecs.NavSlideSpring) { (it * 0.28f).toInt() } +
                        fadeIn(MotionSpecs.OverlayFadeSpring) +
                        scaleIn(initialScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)) togetherWith
                        (slideOutHorizontally(MotionSpecs.NavSlideSpring) { -(it * 0.14f).toInt() } +
                            fadeOut(tween(150)) +
                            scaleOut(targetScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring))
                } else {
                    (slideInHorizontally(MotionSpecs.NavSlideSpring) { -(it * 0.14f).toInt() } +
                        fadeIn(MotionSpecs.OverlayFadeSpring) +
                        scaleIn(initialScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring)) togetherWith
                        (slideOutHorizontally(MotionSpecs.NavSlideSpring) { (it * 0.28f).toInt() } +
                            fadeOut(tween(150)) +
                            scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring))
                }
            },
            label = "welcome_signin_transition"
        ) { onSignIn ->
            if (!onSignIn) {
                WelcomeScreen(onGetStarted = { showSignIn = true })
            } else {
                BackHandler { showSignIn = false }
                GoogleSignInScreen(
                    onAuthSuccess = { },
                    onBackToWelcome = { showSignIn = false }
                )
            }
        }
        return
    }

    val currentAuthUser = authUser!!
    key(currentAuthUser.uid) {
        AuthenticatedAppTree(
            uid = currentAuthUser.uid,
            authEmail = currentAuthUser.email.orEmpty(),
            themeMode = themeMode,
            onChangeTheme = onChangeTheme,
            lowDataMode = lowDataMode,
            onToggleLowDataMode = onToggleLowDataMode,
            backgroundNotificationsEnabled = backgroundNotificationsEnabled,
            onToggleBackgroundNotifications = onToggleBackgroundNotifications,
            networkStatus = networkStatus,
            deepLinkAction = deepLinkAction,
            onConsumeDeepLink = onConsumeDeepLink
        )
    }
}

@Composable
private fun AuthenticatedAppTree(
    uid: String,
    authEmail: String,
    themeMode: ThemeMode,
    onChangeTheme: (ThemeMode) -> Unit,
    lowDataMode: Boolean,
    onToggleLowDataMode: (Boolean) -> Unit,
    backgroundNotificationsEnabled: Boolean,
    onToggleBackgroundNotifications: (Boolean) -> Unit,
    networkStatus: NetworkStatus,
    deepLinkAction: DeepLinkAction?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val db = remember(context) { FirestoreProvider.getInstance(context) }
    val userRepo = remember(db) { UserRepository(db) }
    val chatRepo = remember(db) { ChatRepository(db) }
    val storyRepo = remember(db) { StoryRepository(db) }
    val feedRepo = remember(db) { FeedRepository(db) }
    val savedRepo = remember(db) { SavedMessagesRepository(db) }
    val verifRepo = remember(db) { VerificationAndAdminRepository(db) }

    LaunchedEffect(uid, authEmail) {
        if (authEmail.isNotBlank()) {
            ThemePreferences(context).rememberRegisteredEmail(authEmail)
        }
    }

    val sessionViewModel: SessionViewModel = viewModel(
        key = "session_$uid",
        factory = viewModelFactory {
            initializer { SessionViewModel(userRepo, uid) }
        }
    )
    val chatListViewModel: ChatListViewModel = viewModel(
        key = "chat_list_$uid",
        factory = viewModelFactory {
            initializer { ChatListViewModel(chatRepo, userRepo, storyRepo, uid, context.applicationContext) }
        }
    )
    val feedViewModel: FeedViewModel = viewModel(
        key = "feed_$uid",
        factory = viewModelFactory {
            initializer { FeedViewModel(feedRepo, uid) }
        }
    )
    val savedMessagesViewModel: SavedMessagesViewModel = viewModel(
        key = "saved_$uid",
        factory = viewModelFactory {
            initializer { SavedMessagesViewModel(savedRepo, uid) }
        }
    )
    val socialViewModel: SocialViewModel = viewModel(
        key = "social_$uid",
        factory = viewModelFactory {
            initializer { SocialViewModel(userRepo, chatRepo, storyRepo, verifRepo, uid, context.applicationContext) }
        }
    )
    val adminViewModel: AdminViewModel = viewModel(
        key = "admin_$uid",
        factory = viewModelFactory {
            initializer { AdminViewModel(verifRepo) }
        }
    )

    val userState by sessionViewModel.userState.collectAsStateWithLifecycle()
    val isAdmin by sessionViewModel.isAdmin.collectAsStateWithLifecycle()
    val notificationsState by sessionViewModel.notificationsState.collectAsStateWithLifecycle()
    val incomingRequests by sessionViewModel.incomingFollowRequests.collectAsStateWithLifecycle()

    val loadedProfile = (userState as? UiState.Success<UserProfile?>)?.data
    val profileReady = loadedProfile != null && !loadedProfile.banned && loadedProfile.profileCompleted

    var hasNotificationPermission by remember {
        mutableStateOf(ConnectroNotificationManager.hasNotificationPermission(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    LaunchedEffect(uid, profileReady) {
        if (profileReady && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uid, profileReady, backgroundNotificationsEnabled) {
        ConnectroLiveSyncManager.setBackgroundSyncEnabled(context, backgroundNotificationsEnabled)
        if (profileReady) {
            ConnectroLiveSyncManager.start(context, uid)
            if (backgroundNotificationsEnabled) {
                ConnectroSyncService.start(context, uid)
            } else {
                ConnectroSyncService.stop(context)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, sessionViewModel, uid, profileReady, backgroundNotificationsEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    com.example.notifications.ActiveChatTracker.setAppInForeground(true)
                    ConnectroCallManager.onAppForegroundChanged(true, context)
                    sessionViewModel.startPresenceHeartbeat()
                    if (profileReady) {
                        ConnectroLiveSyncManager.start(context, uid)
                        if (backgroundNotificationsEnabled) {
                            ConnectroSyncService.start(context, uid)
                        } else {
                            ConnectroSyncService.stop(context)
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    com.example.notifications.ActiveChatTracker.setAppInForeground(false)
                    ConnectroCallManager.onAppForegroundChanged(false, context)
                    sessionViewModel.stopPresenceHeartbeat()
                    if (backgroundNotificationsEnabled && profileReady) {
                        ConnectroSyncService.start(context, uid)
                    } else if (!backgroundNotificationsEnabled) {
                        ConnectroLiveSyncManager.stop()
                        ConnectroSyncService.stop(context)
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val performSignOut: () -> Unit = {
        AuthService.signOut(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = {
                ConnectroLiveSyncManager.stop()
                ConnectroSyncService.stop(context)
                sessionViewModel.markOfflineBeforeSignOut()
            }
        )
    }

    when (val state = userState) {
        is UiState.Loading -> {
            Scaffold { innerPadding ->
                LoadingView(
                    message = "Loading your Connectro profile...",
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }
        is UiState.Error -> {
            Scaffold { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ErrorBanner(message = state.message)
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = performSignOut) {
                        Text("Sign Out")
                    }
                }
            }
        }
        is UiState.Success -> {
            val profile = state.data
            if (profile == null) {
                Scaffold { innerPadding ->
                    LoadingView(
                        message = "Initializing your account...",
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            } else if (profile.banned) {
                BannedAccountScreen(onSignOut = performSignOut)
            } else if (!profile.profileCompleted) {
                ProfileSetupScreen(
                    sessionViewModel = sessionViewModel,
                    existingProfile = profile,
                    isEditing = false,
                    onDone = {}
                )
            } else {
                val unreadNotifs = (notificationsState as? UiState.Success<List<AppNotification>>)
                    ?.data
                    ?.count { !it.read } ?: 0
                ConnectroMainNavHost(
                    currentUser = profile,
                    isAdmin = isAdmin,
                    unreadNotificationsCount = unreadNotifs,
                    incomingFollowRequestsCount = incomingRequests.size,
                    incomingFollowRequests = incomingRequests,
                    themeMode = themeMode,
                    onChangeTheme = onChangeTheme,
                    lowDataMode = lowDataMode,
                    onToggleLowDataMode = onToggleLowDataMode,
                    backgroundNotificationsEnabled = backgroundNotificationsEnabled,
                    onToggleBackgroundNotifications = onToggleBackgroundNotifications,
                    networkStatus = networkStatus,
                    deepLinkAction = deepLinkAction,
                    onConsumeDeepLink = onConsumeDeepLink,
                    db = db,
                    userRepo = userRepo,
                    chatRepo = chatRepo,
                    sessionViewModel = sessionViewModel,
                    chatListViewModel = chatListViewModel,
                    feedViewModel = feedViewModel,
                    savedMessagesViewModel = savedMessagesViewModel,
                    socialViewModel = socialViewModel,
                    adminViewModel = adminViewModel,
                    onSignOut = performSignOut,
                    onReauthenticate = { onReauthSuccess, onReauthError ->
                        AuthService.reauthenticateWithGoogle(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onReauthenticated = onReauthSuccess,
                            onError = onReauthError
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun BannedAccountScreen(onSignOut: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 480.dp)
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Block,
                contentDescription = "Account suspended",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Account Suspended",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Your Connectro account has been suspended by an administrator for violating community guidelines.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("banned_signout_button")
            ) {
                Text("Sign Out")
            }
        }
    }
}

@Composable
private fun ConnectroMainNavHost(
    currentUser: UserProfile,
    isAdmin: Boolean,
    unreadNotificationsCount: Int,
    incomingFollowRequestsCount: Int,
    incomingFollowRequests: List<com.example.model.FollowRequest>,
    themeMode: ThemeMode,
    onChangeTheme: (ThemeMode) -> Unit,
    lowDataMode: Boolean,
    onToggleLowDataMode: (Boolean) -> Unit,
    backgroundNotificationsEnabled: Boolean,
    onToggleBackgroundNotifications: (Boolean) -> Unit,
    networkStatus: NetworkStatus,
    deepLinkAction: DeepLinkAction?,
    onConsumeDeepLink: () -> Unit,
    db: FirebaseFirestore,
    userRepo: UserRepository,
    chatRepo: ChatRepository,
    sessionViewModel: SessionViewModel,
    chatListViewModel: ChatListViewModel,
    feedViewModel: FeedViewModel,
    savedMessagesViewModel: SavedMessagesViewModel,
    socialViewModel: SocialViewModel,
    adminViewModel: AdminViewModel,
    onSignOut: () -> Unit,
    onReauthenticate: (onReauthenticated: () -> Unit, onError: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var activeStories by remember { mutableStateOf<List<Story>>(emptyList()) }
    var activeStoryIndex by remember { mutableIntStateOf(0) }

    val availableUpdate by ConnectroLiveSyncManager.availableUpdate.collectAsStateWithLifecycle()
    val savedIds by savedMessagesViewModel.savedIds.collectAsStateWithLifecycle()
    val activeCall by ConnectroCallManager.activeCall.collectAsStateWithLifecycle()
    val callDurationSec by ConnectroCallManager.callDurationSeconds.collectAsStateWithLifecycle()
    var showUpdateDialog by rememberSaveable { mutableStateOf(false) }
    var dismissedUpdateVersion by rememberSaveable { mutableLongStateOf(0L) }

    val bannerCallPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            ConnectroCallManager.acceptIncomingCall(context.applicationContext)
            ConnectroCallManager.openCallActivity(context.applicationContext)
        }
    }

    LaunchedEffect(availableUpdate?.versionCode) {
        val release = availableUpdate
        if (release != null && release.versionCode > dismissedUpdateVersion) {
            showUpdateDialog = true
        }
    }

    LaunchedEffect(deepLinkAction) {
        val action = deepLinkAction ?: return@LaunchedEffect
        when {
            !action.chatId.isNullOrBlank() -> {
                navController.navigate(ConnectroRoutes.chatDetail(action.chatId)) {
                    launchSingleTop = true
                }
            }
            action.tab == "notifications" -> {
                navigateToTab(navController, ConnectroRoutes.NOTIFICATIONS)
            }
            action.tab == "contacts" -> {
                navigateToTab(navController, ConnectroRoutes.CONTACTS)
            }
            !action.userUid.isNullOrBlank() -> {
                navController.navigate(ConnectroRoutes.userProfile(action.userUid)) {
                    launchSingleTop = true
                }
            }
            action.openUpdateSheet -> {
                showUpdateDialog = true
            }
        }
        onConsumeDeepLink()
    }

    val topLevelRoutes = remember {
        setOf(
            ConnectroRoutes.FEED,
            ConnectroRoutes.CHATS,
            ConnectroRoutes.CONTACTS,
            ConnectroRoutes.NOTIFICATIONS,
            ConnectroRoutes.MY_PROFILE
        )
    }
    val showTopLevelNav = currentRoute in topLevelRoutes
    val totalAlertsBadge = unreadNotificationsCount + incomingFollowRequestsCount

    val tabOrder = remember {
        mapOf(
            ConnectroRoutes.FEED to 0,
            ConnectroRoutes.CHATS to 1,
            ConnectroRoutes.CONTACTS to 2,
            ConnectroRoutes.NOTIFICATIONS to 3,
            ConnectroRoutes.MY_PROFILE to 4
        )
    }
    fun tabDirection(from: String?, to: String?): Int {
        val f = tabOrder[from] ?: return 0
        val t = tabOrder[to] ?: return 0
        return if (t >= f) 1 else -1
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .liquidBackdrop()
    ) {
        val useRail = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (showTopLevelNav && useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxHeight()
                ) {
                    NavRailItemsHelper(
                        totalAlertsBadge = totalAlertsBadge,
                        currentRoute = currentRoute,
                        onSelect = { route -> navigateToTab(navController, route) }
                    )
                }
            }

            Scaffold(
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showTopLevelNav && !useRail) {
                        val bottomTabs = remember(totalAlertsBadge) {
                            listOf(
                                BottomTabSpec(ConnectroRoutes.FEED, "Home", Icons.Filled.Home, "nav_feed"),
                                BottomTabSpec(ConnectroRoutes.CHATS, "Chats", Icons.AutoMirrored.Filled.Chat, "nav_chats"),
                                BottomTabSpec(ConnectroRoutes.CONTACTS, "People", Icons.Filled.Contacts, "nav_contacts"),
                                BottomTabSpec(ConnectroRoutes.NOTIFICATIONS, "Alerts", Icons.Filled.Notifications, "nav_notifications", badgeCount = totalAlertsBadge),
                                BottomTabSpec(ConnectroRoutes.MY_PROFILE, "Profile", Icons.Filled.Person, "nav_profile")
                            )
                        }
                        FloatingLiquidBottomNav(
                            tabs = bottomTabs,
                            currentRoute = currentRoute,
                            onSelectRoute = { route -> navigateToTab(navController, route) }
                        )
                    }
                },
                modifier = Modifier.weight(1f)
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ConnectroRoutes.FEED,
                        enterTransition = {
                            fadeIn(animationSpec = MotionSpecs.OverlayFadeSpring) +
                                slideInHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { (it * 0.22f).toInt() } +
                                scaleIn(initialScale = 0.97f, animationSpec = MotionSpecs.ModalScaleSpring)
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(150)) +
                                slideOutHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { -(it * 0.08f).toInt() } +
                                scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                        },
                        popEnterTransition = {
                            fadeIn(animationSpec = MotionSpecs.OverlayFadeSpring) +
                                slideInHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { -(it * 0.10f).toInt() } +
                                scaleIn(initialScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                        },
                        popExitTransition = {
                            fadeOut(animationSpec = tween(150)) +
                                slideOutHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { (it * 0.28f).toInt() } +
                                scaleOut(targetScale = 0.97f, animationSpec = MotionSpecs.ModalScaleSpring)
                        }
                    ) {
                        composable(
                            route = ConnectroRoutes.CHATS,
                            enterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                        slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                                } else {
                                    fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val from = initialState.destination.route
                                if (from in tabOrder) {
                                    val dir = tabDirection(from, targetState.destination.route)
                                    fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                        slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                                } else {
                                    fadeIn(tween(120, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                    slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                            }
                        ) {
                            HomeChatListScreen(
                                currentUser = currentUser,
                                isAdmin = isAdmin,
                                unreadNotificationsCount = totalAlertsBadge,
                                chatListViewModel = chatListViewModel,
                                onOpenChat = { chatId ->
                                    navController.navigate(ConnectroRoutes.chatDetail(chatId))
                                },
                                onOpenContacts = {
                                    navigateToTab(navController, ConnectroRoutes.CONTACTS)
                                },
                                onOpenStoryViewer = { stories, index ->
                                    activeStories = stories
                                    activeStoryIndex = index
                                    navController.navigate(ConnectroRoutes.STORY_VIEWER)
                                },
                                onOpenCreateStory = {
                                    navController.navigate(ConnectroRoutes.CREATE_STORY)
                                },
                                onOpenNotifications = {
                                    navigateToTab(navController, ConnectroRoutes.NOTIFICATIONS)
                                },
                                onOpenSettings = {
                                    navController.navigate(ConnectroRoutes.SETTINGS)
                                },
                                onOpenAdminPanel = {
                                    if (isAdmin) {
                                        navController.navigate(ConnectroRoutes.ADMIN_DASHBOARD)
                                    }
                                },
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                },
                                networkStatus = networkStatus,
                                lowDataMode = lowDataMode
                            )
                        }

                        composable(
                            route = ConnectroRoutes.FEED,
                            enterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                        slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                                } else {
                                    fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val from = initialState.destination.route
                                if (from in tabOrder) {
                                    val dir = tabDirection(from, targetState.destination.route)
                                    fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                        slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                                } else {
                                    fadeIn(tween(120, easing = FastOutSlowInEasing)) +
                                        scaleIn(initialScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                    slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                            }
                        ) {
                            val storiesState by chatListViewModel.storiesState.collectAsStateWithLifecycle()
                            FeedScreen(
                                currentUser = currentUser,
                                isAdmin = isAdmin,
                                feedViewModel = feedViewModel,
                                savedMessagesViewModel = savedMessagesViewModel,
                                storiesState = storiesState,
                                onOpenStoryViewer = { stories, index ->
                                    activeStories = stories
                                    activeStoryIndex = index
                                    navController.navigate(ConnectroRoutes.STORY_VIEWER)
                                },
                                onOpenCreateStory = {
                                    navController.navigate(ConnectroRoutes.CREATE_STORY)
                                },
                                onOpenSearch = {
                                    navigateToTab(navController, ConnectroRoutes.CONTACTS)
                                },
                                onOpenCreatePost = { tab ->
                                    navController.navigate(ConnectroRoutes.createPost(tab))
                                },
                                onOpenPostDetail = { postId, focusComment ->
                                    navController.navigate(ConnectroRoutes.postDetail(postId, focusComment))
                                },
                                onOpenSettings = {
                                    navController.navigate(ConnectroRoutes.SETTINGS)
                                },
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.CONTACTS,
                            enterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                        slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                                } else {
                                    fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                    slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                            }
                        ) {
                            ContactsSearchScreen(
                                currentUser = currentUser,
                                socialViewModel = socialViewModel,
                                chatListViewModel = chatListViewModel,
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                },
                                onOpenChat = { chatId ->
                                    navController.navigate(ConnectroRoutes.chatDetail(chatId))
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.NOTIFICATIONS,
                            enterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                        slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                                } else {
                                    fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                    slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                            }
                        ) {
                            NotificationsScreen(
                                sessionViewModel = sessionViewModel,
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                },
                                onOpenFollowRequests = {
                                    navController.navigate(
                                        ConnectroRoutes.followers(
                                            currentUser.uid,
                                            !currentUser.isPrivateAccount()
                                        )
                                    )
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.MY_PROFILE,
                            enterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                        slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                                } else {
                                    fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                                        scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(tween(110, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(MotionSpecs.TabSlideSpring) { dir * (it * 0.04f).toInt() }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(80, easing = FastOutLinearInEasing)) +
                                    slideOutHorizontally(MotionSpecs.TabSlideSpring) { -dir * (it * 0.03f).toInt() }
                            }
                        ) {
                            val storiesState by chatListViewModel.storiesState.collectAsStateWithLifecycle()
                            UserProfileScreen(
                                targetUid = currentUser.uid,
                                currentUser = currentUser,
                                socialViewModel = socialViewModel,
                                chatListViewModel = chatListViewModel,
                                onBack = null,
                                onEditProfile = {
                                    navController.navigate(ConnectroRoutes.EDIT_PROFILE)
                                },
                                onOpenFollowers = { uidArg, isPublicArg ->
                                    navController.navigate(ConnectroRoutes.followers(uidArg, isPublicArg))
                                },
                                onOpenVerification = {
                                    navController.navigate(ConnectroRoutes.VERIFICATION)
                                },
                                onOpenChat = { chatId ->
                                    navController.navigate(ConnectroRoutes.chatDetail(chatId))
                                },
                                onOpenSavedMessages = {
                                    navController.navigate(ConnectroRoutes.SAVED_MESSAGES)
                                },
                                isAdmin = isAdmin,
                                feedViewModel = feedViewModel,
                                savedMessagesViewModel = savedMessagesViewModel,
                                storiesState = storiesState,
                                onOpenStoryViewer = { stories, index ->
                                    activeStories = stories
                                    activeStoryIndex = index
                                    navController.navigate(ConnectroRoutes.STORY_VIEWER)
                                },
                                onOpenPostDetail = { postId, focusComment ->
                                    navController.navigate(ConnectroRoutes.postDetail(postId, focusComment))
                                },
                                onUpdateCoverPhoto = { coverData, cb ->
                                    sessionViewModel.updateCoverPhoto(coverData, cb)
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.CHAT_DETAIL,
                            arguments = listOf(navArgument("chatId") { type = NavType.StringType }),
                            enterTransition = {
                                slideInHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { (it * 0.35f).toInt() } +
                                    fadeIn(animationSpec = MotionSpecs.OverlayFadeSpring)
                            },
                            exitTransition = {
                                slideOutHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { -(it * 0.10f).toInt() } +
                                    scaleOut(targetScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring) +
                                    fadeOut(animationSpec = tween(140))
                            },
                            popEnterTransition = {
                                slideInHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { -(it * 0.10f).toInt() } +
                                    scaleIn(initialScale = 0.96f, animationSpec = MotionSpecs.ModalScaleSpring) +
                                    fadeIn(animationSpec = MotionSpecs.OverlayFadeSpring)
                            },
                            popExitTransition = {
                                slideOutHorizontally(animationSpec = MotionSpecs.NavSlideSpring) { (it * 0.42f).toInt() } +
                                    fadeOut(animationSpec = tween(150))
                            }
                        ) { entry ->
                            val chatId = Uri.decode(entry.arguments?.getString("chatId").orEmpty())
                            val detailVm: ChatDetailViewModel = viewModel(
                                key = "chat_detail_${currentUser.uid}_$chatId",
                                factory = viewModelFactory {
                                    initializer {
                                        ChatDetailViewModel(
                                            chatRepo = chatRepo,
                                            userRepo = userRepo,
                                            chatId = chatId,
                                            currentUserId = currentUser.uid,
                                            appContext = context.applicationContext
                                        )
                                    }
                                }
                            )
                            val allStories = (chatListViewModel.storiesState.collectAsStateWithLifecycle().value as? UiState.Success)?.data ?: emptyList()
                            ChatDetailScreen(
                                currentUser = currentUser,
                                viewModel = detailVm,
                                onBack = { navController.popBackStack() },
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                },
                                networkStatus = networkStatus,
                                lowDataMode = lowDataMode,
                                allStories = allStories,
                                onOpenStoryViewer = { stories, index ->
                                    activeStories = stories
                                    activeStoryIndex = index
                                    navController.navigate(ConnectroRoutes.STORY_VIEWER)
                                },
                                savedIds = savedIds,
                                onToggleBookmark = { message, chatTitle, chatType ->
                                    savedMessagesViewModel.toggleBookmark(message, chatTitle, chatType) { res ->
                                        res.onSuccess { savedNow ->
                                            val label = if (savedNow) "Saved to Saved Messages" else "Removed from Saved Messages"
                                            Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                err.message ?: "Could not update bookmark",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                },
                                onOpenSavedMessages = {
                                    navController.navigate(ConnectroRoutes.SAVED_MESSAGES)
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.USER_PROFILE,
                            arguments = listOf(navArgument("uid") { type = NavType.StringType })
                        ) { entry ->
                            val targetUid = Uri.decode(entry.arguments?.getString("uid").orEmpty())
                            val storiesState by chatListViewModel.storiesState.collectAsStateWithLifecycle()
                            UserProfileScreen(
                                targetUid = targetUid,
                                currentUser = currentUser,
                                socialViewModel = socialViewModel,
                                chatListViewModel = chatListViewModel,
                                onBack = { navController.popBackStack() },
                                onEditProfile = {
                                    navController.navigate(ConnectroRoutes.EDIT_PROFILE)
                                },
                                onOpenFollowers = { uidArg, isPublicArg ->
                                    navController.navigate(ConnectroRoutes.followers(uidArg, isPublicArg))
                                },
                                onOpenVerification = {
                                    navController.navigate(ConnectroRoutes.VERIFICATION)
                                },
                                onOpenChat = { chatId ->
                                    navController.navigate(ConnectroRoutes.chatDetail(chatId))
                                },
                                onOpenSavedMessages = if (targetUid == currentUser.uid) {
                                    { navController.navigate(ConnectroRoutes.SAVED_MESSAGES) }
                                } else null,
                                isAdmin = isAdmin,
                                feedViewModel = feedViewModel,
                                savedMessagesViewModel = savedMessagesViewModel,
                                storiesState = storiesState,
                                onOpenStoryViewer = { stories, index ->
                                    activeStories = stories
                                    activeStoryIndex = index
                                    navController.navigate(ConnectroRoutes.STORY_VIEWER)
                                },
                                onOpenPostDetail = { postId, focusComment ->
                                    navController.navigate(ConnectroRoutes.postDetail(postId, focusComment))
                                },
                                onUpdateCoverPhoto = if (targetUid == currentUser.uid) {
                                    { coverData, cb -> sessionViewModel.updateCoverPhoto(coverData, cb) }
                                } else null
                            )
                        }

                        composable(ConnectroRoutes.EDIT_PROFILE) {
                            BackHandler { navController.popBackStack() }
                            ProfileSetupScreen(
                                sessionViewModel = sessionViewModel,
                                existingProfile = currentUser,
                                isEditing = true,
                                onDone = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.FOLLOWERS,
                            arguments = listOf(
                                navArgument("uid") { type = NavType.StringType },
                                navArgument("isPublic") { type = NavType.BoolType }
                            )
                        ) { entry ->
                            val targetUid = Uri.decode(entry.arguments?.getString("uid").orEmpty())
                            val isPublicArg = entry.arguments?.getBoolean("isPublic") ?: true
                            FollowersFollowingScreen(
                                targetUid = targetUid,
                                isPublic = isPublicArg,
                                currentUser = currentUser,
                                socialViewModel = socialViewModel,
                                incomingRequests = incomingFollowRequests,
                                onBack = { navController.popBackStack() },
                                onOpenUserProfile = { uidArg ->
                                    navController.navigate(ConnectroRoutes.userProfile(uidArg))
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.CREATE_STORY,
                            enterTransition = {
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    scaleIn(initialScale = 0.90f, animationSpec = MotionSpecs.ModalScaleSpring) +
                                    slideInVertically(MotionSpecs.ModalSlideSpring) { (it * 0.08f).toInt() }
                            },
                            exitTransition = { fadeOut(tween(150)) },
                            popEnterTransition = { fadeIn(MotionSpecs.OverlayFadeSpring) },
                            popExitTransition = {
                                fadeOut(tween(150)) +
                                    scaleOut(targetScale = 0.90f, animationSpec = MotionSpecs.ModalScaleSpring) +
                                    slideOutVertically(MotionSpecs.ModalSlideSpring) { (it * 0.08f).toInt() }
                            }
                        ) {
                            CreateStoryScreen(
                                currentUser = currentUser,
                                chatListViewModel = chatListViewModel,
                                onBack = { navController.popBackStack() },
                                onPublished = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.CREATE_POST,
                            arguments = listOf(
                                navArgument("tab") {
                                    type = NavType.StringType
                                    defaultValue = ComposerInitialTab.NONE.name
                                }
                            ),
                            enterTransition = {
                                slideInVertically(MotionSpecs.ModalSlideSpring) { it } +
                                    fadeIn(MotionSpecs.OverlayFadeSpring)
                            },
                            exitTransition = { fadeOut(tween(140)) },
                            popEnterTransition = { fadeIn(MotionSpecs.OverlayFadeSpring) },
                            popExitTransition = {
                                slideOutVertically(MotionSpecs.ModalSlideSpring) { it } +
                                    fadeOut(tween(140))
                            }
                        ) { entry ->
                            val tabArg = entry.arguments?.getString("tab").orEmpty()
                            val initialTab = remember(tabArg) {
                                ComposerInitialTab.entries.firstOrNull { it.name == tabArg } ?: ComposerInitialTab.NONE
                            }
                            CreatePostScreen(
                                currentUser = currentUser,
                                feedViewModel = feedViewModel,
                                initialTab = initialTab,
                                onClose = { navController.popBackStack() },
                                onPublished = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.POST_DETAIL,
                            arguments = listOf(
                                navArgument("postId") { type = NavType.StringType },
                                navArgument("focusComment") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                }
                            ),
                            enterTransition = {
                                slideInHorizontally(MotionSpecs.NavSlideSpring) { (it * 0.35f).toInt() } +
                                    fadeIn(MotionSpecs.OverlayFadeSpring)
                            },
                            exitTransition = {
                                slideOutHorizontally(MotionSpecs.NavSlideSpring) { -(it * 0.10f).toInt() } +
                                    fadeOut(tween(140))
                            },
                            popEnterTransition = {
                                slideInHorizontally(MotionSpecs.NavSlideSpring) { -(it * 0.10f).toInt() } +
                                    fadeIn(MotionSpecs.OverlayFadeSpring)
                            },
                            popExitTransition = {
                                slideOutHorizontally(MotionSpecs.NavSlideSpring) { (it * 0.42f).toInt() } +
                                    fadeOut(tween(150))
                            }
                        ) { entry ->
                            val postId = Uri.decode(entry.arguments?.getString("postId").orEmpty())
                            val focusComment = entry.arguments?.getBoolean("focusComment") ?: false
                            val storiesState by chatListViewModel.storiesState.collectAsStateWithLifecycle()
                            PostDetailScreen(
                                postId = postId,
                                currentUser = currentUser,
                                isAdmin = isAdmin,
                                feedViewModel = feedViewModel,
                                savedMessagesViewModel = savedMessagesViewModel,
                                storiesState = storiesState,
                                focusCommentOnOpen = focusComment,
                                onBack = { navController.popBackStack() },
                                onOpenStoryViewer = { stories, index ->
                                    activeStories = stories
                                    activeStoryIndex = index
                                    navController.navigate(ConnectroRoutes.STORY_VIEWER)
                                },
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.STORY_VIEWER,
                            enterTransition = {
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    scaleIn(initialScale = 0.90f, animationSpec = MotionSpecs.ModalScaleSpring)
                            },
                            exitTransition = { fadeOut(tween(150)) },
                            popEnterTransition = { fadeIn(MotionSpecs.OverlayFadeSpring) },
                            popExitTransition = {
                                fadeOut(tween(150)) +
                                    scaleOut(targetScale = 0.90f, animationSpec = MotionSpecs.ModalScaleSpring)
                            }
                        ) {
                            StoriesViewerScreen(
                                stories = activeStories,
                                initialIndex = activeStoryIndex,
                                currentUser = currentUser,
                                socialViewModel = socialViewModel,
                                onClose = { navController.popBackStack() },
                                onOpenUserProfile = { targetUid ->
                                    navController.navigate(ConnectroRoutes.userProfile(targetUid))
                                },
                                onOpenChat = { chatId ->
                                    navController.popBackStack()
                                    navController.navigate(ConnectroRoutes.chatDetail(chatId))
                                }
                            )
                        }

                        composable(ConnectroRoutes.VERIFICATION) {
                            VerificationRequestScreen(
                                currentUser = currentUser,
                                socialViewModel = socialViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ConnectroRoutes.SETTINGS) {
                            SettingsScreen(
                                currentUser = currentUser,
                                isAdmin = isAdmin,
                                themeMode = themeMode,
                                onChangeTheme = onChangeTheme,
                                lowDataMode = lowDataMode,
                                onToggleLowDataMode = onToggleLowDataMode,
                                backgroundNotificationsEnabled = backgroundNotificationsEnabled,
                                onToggleBackgroundNotifications = onToggleBackgroundNotifications,
                                availableUpdate = availableUpdate,
                                onOpenUpdateSheet = { showUpdateDialog = true },
                                onBack = { navController.popBackStack() },
                                onOpenPrivacy = { navController.navigate(ConnectroRoutes.PRIVACY) },
                                onOpenVerification = { navController.navigate(ConnectroRoutes.VERIFICATION) },
                                onOpenNotifications = {
                                    navigateToTab(navController, ConnectroRoutes.NOTIFICATIONS)
                                },
                                onOpenCallHistory = { navController.navigate(ConnectroRoutes.CALL_HISTORY) },
                                savedMessagesCount = savedIds.size,
                                onOpenSavedMessages = { navController.navigate(ConnectroRoutes.SAVED_MESSAGES) },
                                onOpenAdminPanel = {
                                    if (isAdmin) {
                                        navController.navigate(ConnectroRoutes.ADMIN_DASHBOARD)
                                    }
                                },
                                onSignOut = onSignOut,
                                onDeleteAccount = { onError ->
                                    onReauthenticate(
                                        {
                                            ConnectroLiveSyncManager.stop()
                                            ConnectroSyncService.stop(context)
                                            sessionViewModel.deleteMyAccount(
                                                username = currentUser.username,
                                                onDeleted = {},
                                                onError = onError
                                            )
                                        },
                                        onError
                                    )
                                }
                            )
                        }

                        composable(ConnectroRoutes.SAVED_MESSAGES) {
                            SavedMessagesScreen(
                                savedMessagesViewModel = savedMessagesViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenChat = { cid ->
                                    navController.navigate(ConnectroRoutes.chatDetail(cid))
                                },
                                onOpenPost = { postId ->
                                    navController.navigate(ConnectroRoutes.postDetail(postId, false))
                                }
                            )
                        }

                        composable(ConnectroRoutes.CALL_HISTORY) {
                            CallHistoryScreen(
                                currentUser = currentUser,
                                chatListViewModel = chatListViewModel,
                                onBack = { navController.popBackStack() },
                                onOpenChat = { cid ->
                                    navController.navigate(ConnectroRoutes.chatDetail(cid))
                                }
                            )
                        }

                        composable(ConnectroRoutes.PRIVACY) {
                            PrivacySettingsScreen(
                                currentUser = currentUser,
                                sessionViewModel = sessionViewModel,
                                socialViewModel = socialViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ConnectroRoutes.ADMIN_DASHBOARD) {
                            if (isAdmin) {
                                AdminDashboardScreen(
                                    adminViewModel = adminViewModel,
                                    onBack = { navController.popBackStack() },
                                    onOpenUsers = { navController.navigate(ConnectroRoutes.ADMIN_USERS) },
                                    onOpenVerifications = { navController.navigate(ConnectroRoutes.ADMIN_VERIFICATIONS) },
                                    onOpenReports = { navController.navigate(ConnectroRoutes.ADMIN_REPORTS) }
                                )
                            }
                        }

                        composable(ConnectroRoutes.ADMIN_USERS) {
                            if (isAdmin) {
                                AdminUsersScreen(
                                    adminViewModel = adminViewModel,
                                    onBack = { navController.popBackStack() },
                                    onOpenUserProfile = { uidArg ->
                                        navController.navigate(ConnectroRoutes.userProfile(uidArg))
                                    }
                                )
                            }
                        }

                        composable(ConnectroRoutes.ADMIN_VERIFICATIONS) {
                            if (isAdmin) {
                                AdminVerificationsScreen(
                                    adminViewModel = adminViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }

                        composable(ConnectroRoutes.ADMIN_REPORTS) {
                            if (isAdmin) {
                                AdminReportsScreen(
                                    adminViewModel = adminViewModel,
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }

        val showFloatingBanner = activeCall != null && activeCall!!.isMinimizedInApp
        AnimatedVisibility(
            visible = showFloatingBanner,
            enter = slideInVertically(animationSpec = MotionSpecs.BannerSlideSpring) { -it - 24 } +
                fadeIn(MotionSpecs.OverlayFadeSpring),
            exit = slideOutVertically(animationSpec = MotionSpecs.ModalSlideSpring) { -it - 24 } +
                fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            activeCall?.let { call ->
                CompactFloatingCallBanner(
                    call = call,
                    durationSec = callDurationSec,
                    onExpand = { ConnectroCallManager.openCallActivity(context) },
                    onAccept = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCam = !call.isVideo || ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic && hasCam) {
                            ConnectroCallManager.acceptIncomingCall(context.applicationContext)
                            ConnectroCallManager.openCallActivity(context.applicationContext)
                        } else {
                            val needed = if (call.isVideo) {
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                            } else {
                                arrayOf(Manifest.permission.RECORD_AUDIO)
                            }
                            bannerCallPermissionsLauncher.launch(needed)
                        }
                    },
                    onDeclineOrEnd = {
                        if (call.isIncoming && call.status == CallStatus.RINGING) {
                            ConnectroCallManager.declineIncomingCall(context.applicationContext)
                        } else {
                            ConnectroCallManager.endCall(context.applicationContext)
                        }
                    },
                    onToggleMute = { ConnectroCallManager.toggleMute(context.applicationContext) }
                )
            }
        }
    }

    if (showUpdateDialog) {
        AppUpdateAlertDialog(
            release = availableUpdate,
            onUpdateNow = { release ->
                if (release.downloadUrl.startsWith("https://")) {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadUrl))
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "No browser available to open the update link.", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Invalid release URL configured.", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = {
                availableUpdate?.let { dismissedUpdateVersion = it.versionCode }
                showUpdateDialog = false
            }
        )
    }
}

@Composable
private fun CompactFloatingCallBanner(
    call: ActiveCallUiState,
    durationSec: Long,
    onExpand: () -> Unit,
    onAccept: () -> Unit,
    onDeclineOrEnd: () -> Unit,
    onToggleMute: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 10.dp,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF0A1633), CobaltDark)))
            .clickable(onClick = onExpand)
            .testTag("in_app_floating_call_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarView(
                avatarData = call.peerAvatar,
                displayName = call.peerName,
                size = 42.dp,
                isOnline = call.connectedAtMs != null
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                NameWithBadge(
                    name = call.peerName,
                    verified = call.peerVerified,
                    textStyle = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = when {
                            call.connectedAtMs != null ->
                                if (call.isVideo) "Video active • ${formatCallTimer(durationSec)}"
                                else "Voice active • ${formatCallTimer(durationSec)}"
                            call.isIncoming && call.status == CallStatus.RINGING ->
                                if (call.isVideo) "Incoming video call • Tap to expand"
                                else "Incoming voice call • Tap to expand"
                            else -> if (call.isVideo) "Video calling..." else "Calling..."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (call.connectedAtMs != null) OnlineGreen else CyanPulse
                    )
                    NetworkQualityIndicator(quality = call.networkQuality, compact = true)
                }
            }
            if (call.isIncoming && call.status == CallStatus.RINGING) {
                LiquidGlassIconButton(
                    onClick = onDeclineOrEnd,
                    size = 44.dp,
                    accentTint = Color(0xFFEF4444),
                    modifier = Modifier.testTag("banner_decline_call")
                ) {
                    Icon(Icons.Filled.CallEnd, contentDescription = "Decline call", tint = Color(0xFFFCA5A5), modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(8.dp))
                LiquidGlassIconButton(
                    onClick = onAccept,
                    size = 44.dp,
                    accentTint = OnlineGreen,
                    modifier = Modifier.testTag("banner_accept_call")
                ) {
                    Icon(
                        if (call.isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                        contentDescription = if (call.isVideo) "Accept video call" else "Accept call",
                        tint = OnlineGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                LiquidGlassIconButton(
                    onClick = onToggleMute,
                    size = 42.dp,
                    accentTint = Color.White,
                    modifier = Modifier.testTag("banner_mute_call")
                ) {
                    Icon(
                        imageVector = if (call.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                        contentDescription = if (call.isMuted) "Unmute" else "Mute",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                LiquidGlassIconButton(
                    onClick = onDeclineOrEnd,
                    size = 42.dp,
                    accentTint = Color(0xFFEF4444),
                    modifier = Modifier.testTag("banner_end_call")
                ) {
                    Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color(0xFFFCA5A5), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun AppUpdateAlertDialog(
    release: AppReleaseInfo?,
    onUpdateNow: (AppReleaseInfo) -> Unit,
    onDismiss: () -> Unit
) {
    if (release == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = OnlineGreen) },
            title = { Text("Connectro is Up to Date") },
            text = {
                Text(
                    "Installed version: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}).\n" +
                        "Whenever an administrator publishes a new release, you will receive an instant notification here."
                )
            },
            confirmButton = {
                Button(onClick = onDismiss) { Text("OK") }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = { if (!release.mandatory) onDismiss() },
            icon = { Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = OnlineGreen) },
            title = { Text("${release.title} (v${release.versionName})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "New update ready (Build ${release.versionCode})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = release.changelog.ifBlank { "Performance improvements and new messaging features." },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { onUpdateNow(release) },
                    modifier = Modifier.testTag("update_now_button")
                ) {
                    Text("Update Now")
                }
            },
            dismissButton = {
                if (!release.mandatory) {
                    TextButton(onClick = onDismiss) {
                        Text("Later")
                    }
                }
            }
        )
    }
}

private fun navigateToTab(navController: NavHostController, route: String) {
    if (navController.currentDestination?.route == route) return
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

private data class BottomTabSpec(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val badgeCount: Int = 0
)

@Composable
private fun FloatingLiquidBottomNav(
    tabs: List<BottomTabSpec>,
    currentRoute: String?,
    onSelectRoute: (String) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var optimisticRoute by remember { mutableStateOf(currentRoute ?: tabs.first().route) }
    LaunchedEffect(currentRoute) {
        if (currentRoute != null && tabs.any { it.route == currentRoute }) {
            optimisticRoute = currentRoute
        }
    }

    val activeIndex = remember(optimisticRoute, tabs) {
        tabs.indexOfFirst { it.route == optimisticRoute }.coerceAtLeast(0)
    }

    val pillPosition = remember { Animatable(activeIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticIndex by remember { mutableIntStateOf(activeIndex) }

    LaunchedEffect(activeIndex, isDragging) {
        if (!isDragging) {
            pillPosition.animateTo(
                targetValue = activeIndex.toFloat(),
                animationSpec = MotionSpecs.TabIndicatorSpring
            )
        }
    }

    val capsuleShape = RoundedCornerShape(30.dp)
    val pillShape = RoundedCornerShape(24.dp)
    val capsuleBg = if (isDark) Color(0xE8101829) else Color(0xF5FFFFFF)
    val capsuleBorder = if (isDark) Color(0x28FFFFFF) else Color(0x180F172A)
    val pillBrush = remember(isDark) {
        if (isDark) {
            Brush.verticalGradient(
                listOf(
                    Color(0x30FFFFFF),
                    Color(0x1890B8FF)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color(0x160F172A),
                    Color(0x0E1E6FFF)
                )
            )
        }
    }
    val pillBorderColor = if (isDark) Color(0x24FFFFFF) else Color(0x120F172A)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = capsuleShape,
            color = capsuleBg,
            border = BorderStroke(0.8.dp, capsuleBorder),
            shadowElevation = if (isDark) 14.dp else 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 5.dp)
                    .pointerInput(tabs) {
                        val count = tabs.size
                        if (count <= 0) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                isDragging = true
                                val slotW = size.width.toFloat() / count
                                val raw = ((startOffset.x / slotW) - 0.5f).coerceIn(0f, (count - 1).toFloat())
                                lastHapticIndex = kotlin.math.round(raw).toInt().coerceIn(0, count - 1)
                                scope.launch { pillPosition.snapTo(raw) }
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val slotW = size.width.toFloat() / count
                                val raw = ((change.position.x / slotW) - 0.5f).coerceIn(0f, (count - 1).toFloat())
                                val hovered = kotlin.math.round(raw).toInt().coerceIn(0, count - 1)
                                if (hovered != lastHapticIndex) {
                                    lastHapticIndex = hovered
                                    optimisticRoute = tabs[hovered].route
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectRoute(tabs[hovered].route)
                                }
                                scope.launch { pillPosition.snapTo(raw) }
                            },
                            onDragEnd = {
                                isDragging = false
                                val finalIndex = kotlin.math.round(pillPosition.value).toInt().coerceIn(0, count - 1)
                                val target = tabs[finalIndex].route
                                optimisticRoute = target
                                onSelectRoute(target)
                                scope.launch {
                                    pillPosition.animateTo(
                                        targetValue = finalIndex.toFloat(),
                                        animationSpec = MotionSpecs.TabIndicatorSpring
                                    )
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                scope.launch {
                                    pillPosition.animateTo(
                                        targetValue = activeIndex.toFloat(),
                                        animationSpec = MotionSpecs.TabIndicatorSpring
                                    )
                                }
                            }
                        )
                    }
            ) {
                val count = tabs.size.coerceAtLeast(1)
                val slotWidthDp = maxWidth / count
                val slotWidthPx = with(density) { slotWidthDp.toPx() }
                val indicatorHeightDp = 50.dp

                // Single GPU-accelerated sliding glass pill (zero per-tab blue border artifacts)
                Box(
                    modifier = Modifier
                        .width(slotWidthDp)
                        .height(indicatorHeightDp)
                        .graphicsLayer {
                            translationX = pillPosition.value * slotWidthPx
                        }
                        .clip(pillShape)
                        .background(pillBrush)
                        .border(0.6.dp, pillBorderColor, pillShape)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { index, spec ->
                        val isSelected = index == activeIndex
                        val contentTint by animateColorAsState(
                            targetValue = if (isSelected) {
                                if (isDark) Color.White else MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            },
                            animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing),
                            label = "tab_tint_${spec.route}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.07f else 1.0f,
                            animationSpec = MotionSpecs.TabIconScaleSpring,
                            label = "tab_scale_${spec.route}"
                        )
                        val interactionSource = remember { MutableInteractionSource() }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = indicatorHeightDp)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = {
                                        if (optimisticRoute != spec.route) {
                                            optimisticRoute = spec.route
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectRoute(spec.route)
                                        }
                                    }
                                )
                                .testTag(spec.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            BadgedBox(
                                badge = {
                                    if (spec.badgeCount > 0) {
                                        Badge { Text(spec.badgeCount.coerceAtMost(99).toString()) }
                                    }
                                },
                                modifier = Modifier.graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                            ) {
                                Icon(
                                    imageVector = spec.icon,
                                    contentDescription = spec.label,
                                    tint = contentTint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = spec.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = contentTint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavRailItemsHelper(
    totalAlertsBadge: Int,
    currentRoute: String?,
    onSelect: (String) -> Unit
) {
    NavigationRailItem(
        selected = currentRoute == ConnectroRoutes.FEED,
        onClick = { onSelect(ConnectroRoutes.FEED) },
        icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
        label = { Text("Home") },
        modifier = Modifier.testTag("nav_feed")
    )
    NavigationRailItem(
        selected = currentRoute == ConnectroRoutes.CHATS,
        onClick = { onSelect(ConnectroRoutes.CHATS) },
        icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Chats") },
        label = { Text("Chats") },
        modifier = Modifier.testTag("nav_chats")
    )
    NavigationRailItem(
        selected = currentRoute == ConnectroRoutes.CONTACTS,
        onClick = { onSelect(ConnectroRoutes.CONTACTS) },
        icon = { Icon(Icons.Filled.Contacts, contentDescription = "Contacts") },
        label = { Text("People") },
        modifier = Modifier.testTag("nav_contacts")
    )
    NavigationRailItem(
        selected = currentRoute == ConnectroRoutes.NOTIFICATIONS,
        onClick = { onSelect(ConnectroRoutes.NOTIFICATIONS) },
        icon = {
            BadgedBox(
                badge = {
                    if (totalAlertsBadge > 0) {
                        Badge { Text(totalAlertsBadge.coerceAtMost(99).toString()) }
                    }
                }
            ) {
                Icon(Icons.Filled.Notifications, contentDescription = "Alerts")
            }
        },
        label = { Text("Alerts") },
        modifier = Modifier.testTag("nav_notifications")
    )
    NavigationRailItem(
        selected = currentRoute == ConnectroRoutes.MY_PROFILE,
        onClick = { onSelect(ConnectroRoutes.MY_PROFILE) },
        icon = { Icon(Icons.Filled.Person, contentDescription = "Profile") },
        label = { Text("Profile") },
        modifier = Modifier.testTag("nav_profile")
    )
}
