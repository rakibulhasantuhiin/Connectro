package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.History
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.calls.ConnectroCallManager
import com.example.model.AccountPrivacy
import com.example.model.AppReleaseInfo
import com.example.model.ThemeMode
import com.example.model.UserProfile
import com.example.ui.components.CallHistoryFilter
import com.example.ui.components.CallHistorySection
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.VerifiedBlue
import com.example.viewmodel.ChatListViewModel
import com.example.viewmodel.SessionViewModel
import com.example.viewmodel.SocialViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUser: UserProfile,
    isAdmin: Boolean,
    themeMode: ThemeMode,
    onChangeTheme: (ThemeMode) -> Unit,
    lowDataMode: Boolean,
    onToggleLowDataMode: (Boolean) -> Unit,
    backgroundNotificationsEnabled: Boolean,
    onToggleBackgroundNotifications: (Boolean) -> Unit,
    availableUpdate: AppReleaseInfo?,
    onOpenUpdateSheet: () -> Unit,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenVerification: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenCallHistory: () -> Unit,
    savedMessagesCount: Int = 0,
    onOpenSavedMessages: () -> Unit = {},
    onOpenAdminPanel: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: (onError: (String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val needsFullScreenCallPermission = remember(context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.canUseFullScreenIntent() == false
        } else {
            false
        }
    }
    val isIgnoringBatteryOptimization = remember(context) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(onClick = onBack, size = 40.dp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                    Text("Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Appearance", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = themeMode == mode,
                        onClick = { onChangeTheme(mode) },
                        label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        leadingIcon = if (mode == ThemeMode.DARK) {
                            { Icon(Icons.Filled.DarkMode, contentDescription = null) }
                        } else null
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            SettingsTile(
                icon = Icons.Filled.Lock,
                title = "Privacy Settings",
                subtitle = "Account privacy (${currentUser.accountPrivacy}) & blocked users",
                onClick = onOpenPrivacy
            )
            SettingsTile(
                icon = Icons.Filled.Verified,
                title = "Blue Tick Verification",
                subtitle = if (currentUser.verified) "Verified account" else "Request verification badge",
                iconTint = VerifiedBlue,
                onClick = onOpenVerification
            )
            SettingsTile(
                icon = Icons.Filled.Notifications,
                title = "Notifications",
                subtitle = "Activity alerts and follow requests",
                onClick = onOpenNotifications
            )
            SettingsTile(
                icon = Icons.Filled.History,
                title = "Call History",
                subtitle = "Past audio & video calls with duration",
                iconTint = MaterialTheme.colorScheme.primary,
                onClick = onOpenCallHistory,
                modifier = Modifier.testTag("settings_call_history_tile")
            )
            SettingsTile(
                icon = Icons.Filled.Bookmark,
                title = "Saved Messages",
                subtitle = when (savedMessagesCount) {
                    0 -> "Bookmark important messages from any chat"
                    1 -> "1 bookmarked message"
                    else -> "$savedMessagesCount bookmarked messages"
                },
                iconTint = MaterialTheme.colorScheme.primary,
                onClick = onOpenSavedMessages,
                modifier = Modifier.testTag("settings_saved_messages_tile")
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassLeadingIcon(Icons.Filled.NotificationsActive, OnlineGreen)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Instant Background Calls & Messages", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Keep real-time calls and messages arriving instantly even when Connectro is closed or after phone restart",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = backgroundNotificationsEnabled,
                        onCheckedChange = onToggleBackgroundNotifications,
                        modifier = Modifier.testTag("settings_bg_notif_switch")
                    )
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && backgroundNotificationsEnabled) {
                SettingsTile(
                    icon = Icons.Filled.Notifications,
                    title = "Hide Background Status Notice",
                    subtitle = "Open Android settings to hide only the quiet \"Connected\" notice — Messages & Calls stay instant",
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                putExtra(
                                    Settings.EXTRA_CHANNEL_ID,
                                    com.example.notifications.ConnectroNotificationManager.CHANNEL_SYNC_QUIET
                                )
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.testTag("settings_hide_bg_notice_tile")
                )
            }

            if (!isIgnoringBatteryOptimization) {
                SettingsTile(
                    icon = Icons.Filled.BatteryChargingFull,
                    title = "Allow Unrestricted Battery",
                    subtitle = "Prevent your phone from pausing Connectro in the background so messages and calls arrive instantly",
                    iconTint = OnlineGreen,
                    onClick = {
                        try {
                            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.testTag("settings_battery_optimization_tile")
                )
            }

            if (needsFullScreenCallPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                SettingsTile(
                    icon = Icons.Filled.NotificationsActive,
                    title = "Enable Full-Screen Call Popups",
                    subtitle = "Allow incoming audio & video calls to appear on screen when locked",
                    iconTint = OnlineGreen,
                    onClick = {
                        try {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:${context.packageName}")
                            ).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.testTag("settings_fullscreen_call_tile")
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassLeadingIcon(Icons.Filled.DataSaverOn, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ultra-Lite / Low-Data Messaging", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Minimize SIM data usage and auto-queue messages offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = lowDataMode,
                        onCheckedChange = onToggleLowDataMode,
                        modifier = Modifier.testTag("settings_low_data_switch")
                    )
                }
            }

            SettingsTile(
                icon = Icons.Filled.SystemUpdate,
                title = if (availableUpdate != null) "Update Available (v${availableUpdate.versionName})" else "App Version & Updates",
                subtitle = if (availableUpdate != null) availableUpdate.title else "Installed v${BuildConfig.VERSION_NAME} (Up to date)",
                iconTint = if (availableUpdate != null) OnlineGreen else MaterialTheme.colorScheme.onSurface,
                onClick = onOpenUpdateSheet,
                modifier = Modifier.testTag("settings_update_tile")
            )

            if (isAdmin) {
                SettingsTile(
                    icon = Icons.Filled.AdminPanelSettings,
                    title = "Admin Panel",
                    subtitle = "Analytics, user management, verification & reports",
                    iconTint = MaterialTheme.colorScheme.primary,
                    onClick = onOpenAdminPanel,
                    modifier = Modifier.testTag("settings_admin_panel_button")
                )
            }

            if (deleteError != null) {
                ErrorBanner(deleteError!!)
            }

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("logout_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Log Out")
            }

            Button(
                onClick = { showDeleteConfirm = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("delete_account_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Delete Account")
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete your Connectro account?") },
            text = { Text("This permanently deletes your profile, @${currentUser.username} handle, and authentication account.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount { err -> deleteError = err }
                    }
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GlassLeadingIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.25f), CircleShape)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassLeadingIcon(icon, iconTint)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacySettingsScreen(
    currentUser: UserProfile,
    sessionViewModel: SessionViewModel,
    socialViewModel: SocialViewModel,
    onBack: () -> Unit
) {
    val blocked by socialViewModel.blockedUsers.collectAsStateWithLifecycle()
    val profileError by sessionViewModel.profileError.collectAsStateWithLifecycle()
    var isPrivate by remember(currentUser.accountPrivacy) {
        mutableStateOf(currentUser.isPrivateAccount())
    }
    var savingPrivacy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(onClick = onBack, size = 40.dp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                    Text("Privacy Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPrivate) "Private Account" else "Public Account",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isPrivate) {
                                "Require follow approval and restrict stories to approved followers."
                            } else {
                                "Anyone on Connectro can follow you directly and view public stories."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isPrivate,
                        enabled = !savingPrivacy,
                        onCheckedChange = { checked ->
                            isPrivate = checked
                            savingPrivacy = true
                            val targetPrivacy = if (checked) AccountPrivacy.PRIVATE else AccountPrivacy.PUBLIC
                            sessionViewModel.updateAccountPrivacy(targetPrivacy) { result ->
                                savingPrivacy = false
                                result.onFailure {
                                    isPrivate = currentUser.isPrivateAccount()
                                }
                            }
                        }
                    )
                }
            }

            if (profileError != null) {
                Spacer(Modifier.height(12.dp))
                ErrorBanner(message = profileError!!)
            }

            Spacer(Modifier.height(22.dp))
            Text("Blocked Accounts (${blocked.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))

            if (blocked.isEmpty()) {
                Text(
                    "You haven't blocked anyone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(blocked, key = { it.id }) { block ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(RoundedCornerShape(16.dp), elevationAlpha = 0.82f)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(block.blockedName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "@${block.blockedUsername}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OutlinedButton(onClick = { socialViewModel.unblockUser(block.blockedUid) }) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CallHistoryScreen(
    currentUser: UserProfile,
    chatListViewModel: ChatListViewModel,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val calls by chatListViewModel.callHistory.collectAsStateWithLifecycle()
    val profiles by chatListViewModel.peerProfiles.collectAsStateWithLifecycle()
    var selectedFilter by remember { mutableStateOf(CallHistoryFilter.ALL) }
    var permissionError by remember { mutableStateOf<String?>(null) }
    var pendingCall by remember { mutableStateOf<Triple<UserProfile, String, Boolean>?>(null) }

    val callPermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val pending = pendingCall
        pendingCall = null
        val micGranted = perms[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted && pending != null) {
            ConnectroCallManager.startOutgoingCall(
                context = context,
                currentUser = currentUser,
                targetUser = pending.first,
                chatId = pending.second,
                isVideo = pending.third
            )
        } else if (!micGranted && pending != null) {
            permissionError = "Microphone permission is required to start calls."
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier.liquidBackdrop(),
        topBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .liquidGlass(RoundedCornerShape(24.dp), elevationAlpha = 0.90f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = onBack,
                        size = 40.dp,
                        modifier = Modifier.testTag("call_history_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Call History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${calls.size} recorded ${if (calls.size == 1) "call" else "calls"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (permissionError != null) {
                    ErrorBanner(permissionError!!)
                    Spacer(Modifier.height(8.dp))
                }
                CallHistorySection(
                    calls = calls,
                    currentUid = currentUser.uid,
                    profiles = profiles,
                    selectedFilter = selectedFilter,
                    onSelectFilter = { selectedFilter = it },
                    onStartCall = { target, cid, isVideo ->
                        permissionError = null
                        val hasMic = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        val hasCam = !isVideo || ContextCompat.checkSelfPermission(
                            context, Manifest.permission.CAMERA
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic && hasCam) {
                            ConnectroCallManager.startOutgoingCall(
                                context = context,
                                currentUser = currentUser,
                                targetUser = target,
                                chatId = cid,
                                isVideo = isVideo
                            )
                        } else {
                            pendingCall = Triple(target, cid, isVideo)
                            val needed = if (isVideo) {
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                            } else {
                                arrayOf(Manifest.permission.RECORD_AUDIO)
                            }
                            callPermissionsLauncher.launch(needed)
                        }
                    },
                    onOpenChat = { peerUid, cid ->
                        if (cid.isNotBlank()) {
                            onOpenChat(cid)
                        } else {
                            chatListViewModel.openDirectChat(peerUid, cid, onOpenChat)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
