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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import com.example.data.FirestoreProvider
import com.example.data.NetworkStatus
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
import com.example.ui.screens.ContactsSearchScreen
import com.example.ui.screens.CreateStoryScreen
import com.example.ui.screens.FollowersFollowingScreen
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.HomeChatListScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PrivacySettingsScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoriesViewerScreen
import com.example.ui.screens.UserProfileScreen
import com.example.ui.screens.VerificationRequestScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.AdminViewModel
import com.example.viewmodel.ChatDetailViewModel
import com.example.viewmodel.ChatListViewModel
import com.example.viewmodel.SessionViewModel
import com.example.viewmodel.SocialViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object ConnectroRoutes {
    const val CHATS = "chats"
    const val CONTACTS = "contacts"
    const val NOTIFICATIONS = "notifications"
    const val MY_PROFILE = "my_profile"
    const val CHAT_DETAIL = "chat/{chatId}"
    const val USER_PROFILE = "user/{uid}"
    const val EDIT_PROFILE = "edit_profile"
    const val FOLLOWERS = "followers/{uid}/{isPublic}"
    const val CREATE_STORY = "create_story"
    const val STORY_VIEWER = "story_viewer"
    const val VERIFICATION = "verification"
    const val SETTINGS = "settings"
    const val CALL_HISTORY = "call_history"
    const val PRIVACY = "privacy"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val ADMIN_USERS = "admin_users"
    const val ADMIN_VERIFICATIONS = "admin_verifications"
    const val ADMIN_REPORTS = "admin_reports"

    fun chatDetail(chatId: String) = "chat/${Uri.encode(chatId)}"
    fun userProfile(uid: String) = "user/${Uri.encode(uid)}"
    fun followers(uid: String, isPublic: Boolean) = "followers/${Uri.encode(uid)}/$isPublic"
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
        ConnectroNotificationManager.cancelLegacySyncNotification(context)
        if (profileReady) {
            ConnectroLiveSyncManager.start(context, uid)
            if (backgroundNotificationsEnabled) {
                com.example.notifications.ConnectroSyncJobService.scheduleAll(context)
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
                    ConnectroCallManager.onAppForegroundChanged(true, context)
                    ConnectroNotificationManager.cancelLegacySyncNotification(context)
                    sessionViewModel.startPresenceHeartbeat()
                    if (profileReady) {
                        ConnectroLiveSyncManager.start(context, uid)
                        if (backgroundNotificationsEnabled) {
                            com.example.notifications.ConnectroSyncJobService.scheduleAll(context)
                        } else {
                            ConnectroSyncService.stop(context)
                        }
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    ConnectroCallManager.onAppForegroundChanged(false, context)
                    sessionViewModel.stopPresenceHeartbeat()
                    if (backgroundNotificationsEnabled && profileReady) {
                        ConnectroLiveSyncManager.start(context, uid)
                        com.example.notifications.ConnectroSyncJobService.scheduleAll(context)
                        com.example.notifications.ConnectroSyncJobService.scheduleImmediateCheck(context, delayMs = 3_000L)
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
            ConnectroRoutes.CHATS to 0,
            ConnectroRoutes.CONTACTS to 1,
            ConnectroRoutes.NOTIFICATIONS to 2,
            ConnectroRoutes.MY_PROFILE to 3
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
                        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(30.dp),
                                color = if (isDark) Color(0xDC11192D) else Color(0xEAFFFFFF),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isDark) Color(0x36FFFFFF) else Color(0xB8FFFFFF)
                                ),
                                shadowElevation = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 520.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MessengerGlassTabItem(
                                        selected = currentRoute == ConnectroRoutes.CHATS,
                                        icon = Icons.AutoMirrored.Filled.Chat,
                                        label = "Chats",
                                        onClick = { navigateToTab(navController, ConnectroRoutes.CHATS) },
                                        testTag = "nav_chats",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MessengerGlassTabItem(
                                        selected = currentRoute == ConnectroRoutes.CONTACTS,
                                        icon = Icons.Filled.Contacts,
                                        label = "People",
                                        onClick = { navigateToTab(navController, ConnectroRoutes.CONTACTS) },
                                        testTag = "nav_contacts",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MessengerGlassTabItem(
                                        selected = currentRoute == ConnectroRoutes.NOTIFICATIONS,
                                        icon = Icons.Filled.Notifications,
                                        label = "Alerts",
                                        badgeCount = totalAlertsBadge,
                                        onClick = { navigateToTab(navController, ConnectroRoutes.NOTIFICATIONS) },
                                        testTag = "nav_notifications",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MessengerGlassTabItem(
                                        selected = currentRoute == ConnectroRoutes.MY_PROFILE,
                                        icon = Icons.Filled.Person,
                                        label = "Profile",
                                        onClick = { navigateToTab(navController, ConnectroRoutes.MY_PROFILE) },
                                        testTag = "nav_profile",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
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
                        startDestination = ConnectroRoutes.CHATS,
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
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(120)) +
                                        slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
                                } else {
                                    fadeOut(tween(140)) +
                                        scaleOut(targetScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val from = initialState.destination.route
                                if (from in tabOrder) {
                                    val dir = tabDirection(from, targetState.destination.route)
                                    fadeIn(MotionSpecs.OverlayFadeSpring) +
                                        slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                                } else {
                                    fadeIn(MotionSpecs.OverlayFadeSpring) +
                                        scaleIn(initialScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(120)) +
                                    slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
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
                            route = ConnectroRoutes.CONTACTS,
                            enterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(120)) +
                                        slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
                                } else {
                                    fadeOut(tween(140)) +
                                        scaleOut(targetScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(120)) +
                                    slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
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
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(120)) +
                                        slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
                                } else {
                                    fadeOut(tween(140)) +
                                        scaleOut(targetScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(120)) +
                                    slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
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
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            exitTransition = {
                                val target = targetState.destination.route
                                if (target in tabOrder) {
                                    val dir = tabDirection(initialState.destination.route, target)
                                    fadeOut(tween(120)) +
                                        slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
                                } else {
                                    fadeOut(tween(140)) +
                                        scaleOut(targetScale = 0.95f, animationSpec = MotionSpecs.ModalScaleSpring)
                                }
                            },
                            popEnterTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeIn(MotionSpecs.OverlayFadeSpring) +
                                    slideInHorizontally(MotionSpecs.PaneSlideSpring) { dir * (it * 0.08f).toInt() }
                            },
                            popExitTransition = {
                                val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                                fadeOut(tween(120)) +
                                    slideOutHorizontally(MotionSpecs.PaneSlideSpring) { -dir * (it * 0.06f).toInt() }
                            }
                        ) {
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
                                }
                            )
                        }

                        composable(
                            route = ConnectroRoutes.USER_PROFILE,
                            arguments = listOf(navArgument("uid") { type = NavType.StringType })
                        ) { entry ->
                            val targetUid = Uri.decode(entry.arguments?.getString("uid").orEmpty())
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
                                }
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
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun MessengerGlassTabItem(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val activeBg by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 0.14f else 0f),
        animationSpec = androidx.compose.animation.core.spring(stiffness = 500f),
        label = "tab_bg"
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = androidx.compose.animation.core.spring(stiffness = 500f),
        label = "tab_tint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1.0f,
        animationSpec = MotionSpecs.BouncyScaleSpring,
        label = "tab_icon_scale"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(activeBg)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        BadgedBox(
            badge = {
                if (badgeCount > 0) {
                    Badge { Text(badgeCount.coerceAtMost(99).toString()) }
                }
            },
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1
        )
    }
}

@Composable
private fun NavRailItemsHelper(
    totalAlertsBadge: Int,
    currentRoute: String?,
    onSelect: (String) -> Unit
) {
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
