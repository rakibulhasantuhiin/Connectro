package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.model.UiState
import com.example.ui.components.AvatarView
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.LoadingView
import com.example.ui.components.NameWithBadge
import com.example.ui.components.formatTimestamp
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.OnlineGreen
import com.example.viewmodel.AdminViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminViewModel: AdminViewModel,
    onBack: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenVerifications: () -> Unit,
    onOpenReports: () -> Unit
) {
    val dashboardState by adminViewModel.dashboardState.collectAsStateWithLifecycle()
    val actionMessage by adminViewModel.actionMessage.collectAsStateWithLifecycle()
    val rtcConfig by adminViewModel.rtcConfigState.collectAsStateWithLifecycle()
    var showPublishUpdateDialog by remember { mutableStateOf(false) }
    var showRtcRelayDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        adminViewModel.loadDashboard()
        adminViewModel.loadRtcRelayConfig()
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
                    Text(
                        "Admin Dashboard",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassIconButton(
                        onClick = { adminViewModel.loadDashboard() },
                        size = 40.dp,
                        accentTint = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Refresh metrics",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        when (val state = dashboardState) {
            is UiState.Loading -> LoadingView("Loading admin metrics...", modifier = Modifier.padding(innerPadding))
            is UiState.Error -> ErrorBanner(
                message = state.message,
                onRetry = { adminViewModel.loadDashboard() },
                modifier = Modifier.padding(innerPadding).padding(16.dp)
            )
            is UiState.Success -> {
                val m = state.data
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Registered Users", m.totalRegisteredUsers.toString(), Modifier.weight(1f))
                        MetricCard("Online Now", m.currentlyOnlineUsers.toString(), Modifier.weight(1f), OnlineGreen)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Monthly Active", m.monthlyActiveUsers.toString(), Modifier.weight(1f))
                        MetricCard("New Today", m.dailyNewRegistrations.toString(), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Total Messages", m.totalMessages.toString(), Modifier.weight(1f))
                        MetricCard("Pending Verifications", m.pendingVerifications.toString(), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Open Reports", m.openReports.toString(), Modifier.weight(1f))
                        MetricCard("Banned Accounts", m.bannedAccounts.toString(), Modifier.weight(1f), MaterialTheme.colorScheme.error)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.82f)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Metrics above reflect verified Firestore registered accounts and aggregate message counters (private message bodies remain hidden). For device app installation counts, check Google Play Console.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    AdminNavCard(
                        icon = Icons.Filled.ManageAccounts,
                        title = "User Management",
                        subtitle = "Search by name, @username, email, or UID; verify or ban",
                        onClick = onOpenUsers,
                        modifier = Modifier.testTag("admin_users_nav")
                    )
                    AdminNavCard(
                        icon = Icons.Filled.Verified,
                        title = "Verification Requests (${m.pendingVerifications})",
                        subtitle = "Approve or reject blue tick badge requests",
                        onClick = onOpenVerifications,
                        modifier = Modifier.testTag("admin_verif_nav")
                    )
                    AdminNavCard(
                        icon = Icons.Filled.Report,
                        title = "Reports & Moderation (${m.openReports})",
                        subtitle = "Review reported accounts and immutable admin audit logs",
                        onClick = onOpenReports,
                        modifier = Modifier.testTag("admin_reports_nav")
                    )
                    AdminNavCard(
                        icon = Icons.Filled.Public,
                        title = "Cross-Network Call Relay (TURN)",
                        subtitle = "Configure free Metered (20 GB/mo) or custom TURN relay for Wi-Fi & mobile data calls",
                        onClick = { showRtcRelayDialog = true },
                        modifier = Modifier.testTag("admin_rtc_relay_nav")
                    )
                    AdminNavCard(
                        icon = Icons.Filled.SystemUpdate,
                        title = "Push App Update Alert",
                        subtitle = "Notify all installed Connectro devices when a new build is released",
                        onClick = { showPublishUpdateDialog = true },
                        modifier = Modifier.testTag("admin_publish_update_nav")
                    )
                    if (actionMessage != null) {
                        Text(
                            text = actionMessage!!,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showPublishUpdateDialog) {
        var verCodeText by remember { mutableStateOf((BuildConfig.VERSION_CODE + 1).toString()) }
        var verName by remember { mutableStateOf("1.${BuildConfig.VERSION_CODE}") }
        var updateTitle by remember { mutableStateOf("Connectro Update Available") }
        var changelog by remember { mutableStateOf("Faster animations, instant direct-reply notifications & Full HD stories.") }
        var downloadUrl by remember { mutableStateOf("https://") }
        var mandatory by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showPublishUpdateDialog = false },
            title = { Text("Publish App Update Notification") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = verCodeText,
                        onValueChange = { verCodeText = it.filter(Char::isDigit).take(6) },
                        label = { Text("New Version Code (current: ${BuildConfig.VERSION_CODE})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = verName,
                        onValueChange = { verName = it.take(40) },
                        label = { Text("Version Name (e.g. 1.2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = updateTitle,
                        onValueChange = { updateTitle = it.take(100) },
                        label = { Text("Notification Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = changelog,
                        onValueChange = { changelog = it.take(1000) },
                        label = { Text("What's New / Changes") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = downloadUrl,
                        onValueChange = { downloadUrl = it.take(500) },
                        label = { Text("HTTPS Update / APK Release URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Required update", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = mandatory, onCheckedChange = { mandatory = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminViewModel.publishAppRelease(
                            versionCode = verCodeText.toLongOrNull() ?: 2L,
                            versionName = verName,
                            title = updateTitle,
                            changelog = changelog,
                            downloadUrl = downloadUrl,
                            mandatory = mandatory
                        ) {
                            showPublishUpdateDialog = false
                        }
                    }
                ) { Text("Push Update") }
            },
            dismissButton = {
                TextButton(onClick = { showPublishUpdateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRtcRelayDialog) {
        var meteredDomain by remember(rtcConfig, showRtcRelayDialog) {
            mutableStateOf(rtcConfig?.meteredDomain.orEmpty())
        }
        var meteredApiKey by remember(rtcConfig, showRtcRelayDialog) {
            mutableStateOf(rtcConfig?.meteredApiKey.orEmpty())
        }
        var turnUrls by remember(rtcConfig, showRtcRelayDialog) {
            mutableStateOf(rtcConfig?.turnUrls.orEmpty())
        }
        var turnUsername by remember(rtcConfig, showRtcRelayDialog) {
            mutableStateOf(rtcConfig?.turnUsername.orEmpty())
        }
        var turnCredential by remember(rtcConfig, showRtcRelayDialog) {
            mutableStateOf(rtcConfig?.turnCredential.orEmpty())
        }
        var forceRelay by remember(rtcConfig, showRtcRelayDialog) {
            mutableStateOf(rtcConfig?.forceRelay == true)
        }

        AlertDialog(
            onDismissRequest = { showRtcRelayDialog = false },
            title = { Text("Cross-Network Call Relay (TURN)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Enables voice & video calls across mobile data (CGNAT) and different Wi-Fi networks. Get a free 20 GB/mo key at metered.ca/tools/openrelay or paste any TURN server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = meteredDomain,
                        onValueChange = { meteredDomain = it.take(160) },
                        label = { Text("Metered Domain (e.g. yourapp.metered.live)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = meteredApiKey,
                        onValueChange = { meteredApiKey = it.take(256) },
                        label = { Text("Metered API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnUrls,
                        onValueChange = { turnUrls = it.take(1000) },
                        label = { Text("Custom TURN URLs (comma/newline separated)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnUsername,
                        onValueChange = { turnUsername = it.take(200) },
                        label = { Text("Custom TURN Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnCredential,
                        onValueChange = { turnCredential = it.take(200) },
                        label = { Text("Custom TURN Credential") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Force TURN relay only",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Switch(checked = forceRelay, onCheckedChange = { forceRelay = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        adminViewModel.saveRtcRelayConfig(
                            meteredDomain = meteredDomain,
                            meteredApiKey = meteredApiKey,
                            turnUrls = turnUrls,
                            turnUsername = turnUsername,
                            turnCredential = turnCredential,
                            forceRelay = forceRelay
                        ) {
                            showRtcRelayDialog = false
                        }
                    }
                ) { Text("Save Relay") }
            },
            dismissButton = {
                TextButton(onClick = { showRtcRelayDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary
) {
    Box(
        modifier = modifier.liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = accent)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AdminNavCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
            .clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminUsersScreen(
    adminViewModel: AdminViewModel,
    onBack: () -> Unit,
    onOpenUserProfile: (String) -> Unit
) {
    val usersState by adminViewModel.usersState.collectAsStateWithLifecycle()
    val msg by adminViewModel.actionMessage.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        adminViewModel.loadUsers("")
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
                    Text("Admin User Management", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    adminViewModel.loadUsers(it)
                },
                placeholder = { Text("Search name, @username, email, or UID") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (msg != null) {
                Spacer(Modifier.height(6.dp))
                Text(msg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(10.dp))

            when (val state = usersState) {
                is UiState.Loading -> LoadingView("Loading users...")
                is UiState.Error -> ErrorBanner(state.message, onRetry = { adminViewModel.loadUsers(query) })
                is UiState.Success -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.data, key = { it.profile.uid }) { row ->
                            val u = row.profile
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.clickable { onOpenUserProfile(u.uid) }
                                    ) {
                                        AvatarView(u.avatarData, u.displayName, size = 44.dp, isOnline = u.isActuallyOnline())
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            NameWithBadge(u.displayName, u.verified)
                                            Text("@${u.username} • ${u.accountPrivacy}", style = MaterialTheme.typography.bodySmall)
                                            if (row.email.isNotBlank()) {
                                                Text(row.email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(
                                                "UID: ${u.uid.take(16)}... • Joined ${formatTimestamp(u.createdAt)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { adminViewModel.toggleVerifyUser(u.uid, !u.verified) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (u.verified) "Unverify" else "Verify")
                                        }
                                        Button(
                                            onClick = { adminViewModel.toggleBanUser(u.uid, !u.banned) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (u.banned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(if (u.banned) "Unban" else "Ban")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminVerificationsScreen(
    adminViewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val state by adminViewModel.verifState.collectAsStateWithLifecycle()
    val msg by adminViewModel.actionMessage.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        adminViewModel.loadVerificationRequests()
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
                    Text("Verification Requests", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).navigationBarsPadding().padding(16.dp)) {
            if (msg != null) {
                Text(msg!!, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(8.dp))
            }
            when (val s = state) {
                is UiState.Loading -> LoadingView("Loading requests...")
                is UiState.Error -> ErrorBanner(s.message, onRetry = { adminViewModel.loadVerificationRequests() })
                is UiState.Success -> {
                    if (s.data.isEmpty()) {
                        EmptyStateView("No verification requests", "Pending and reviewed requests appear here.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(s.data, key = { it.id }) { req ->
                                Box(modifier = Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            AvatarView(req.avatarData, req.displayName, size = 40.dp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${req.displayName} (@${req.username})", style = MaterialTheme.typography.titleSmall)
                                                Text("${req.category} • ${req.status}", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(req.reason, style = MaterialTheme.typography.bodySmall)
                                        if (req.referenceLink.isNotBlank()) {
                                            Text("Ref: ${req.referenceLink}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                        if (req.status == "PENDING") {
                                            Spacer(Modifier.height(10.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { adminViewModel.reviewVerification(req, false, "Did not meet criteria") },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Filled.Close, null)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Reject")
                                                }
                                                Button(
                                                    onClick = { adminViewModel.reviewVerification(req, true, "Verified by admin") },
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Filled.Check, null)
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Approve")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminReportsScreen(
    adminViewModel: AdminViewModel,
    onBack: () -> Unit
) {
    val reportsState by adminViewModel.reportsState.collectAsStateWithLifecycle()
    val logsState by adminViewModel.logsState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        adminViewModel.loadReportsAndLogs()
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
                    Text("Reports & Audit Logs", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).navigationBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item { Text("Reported Accounts", style = MaterialTheme.typography.titleMedium) }
            when (val r = reportsState) {
                is UiState.Loading -> item { LoadingView("Loading reports...", Modifier.height(140.dp)) }
                is UiState.Error -> item { ErrorBanner(r.message) }
                is UiState.Success -> {
                    if (r.data.isEmpty()) {
                        item { EmptyStateView("No reports", "User abuse reports appear here.") }
                    } else {
                        items(r.data, key = { it.id }) { rep ->
                            Box(modifier = Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.85f)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Reported: @${rep.reportedUsername} (${rep.status})", style = MaterialTheme.typography.titleSmall)
                                    Text("Reason: ${rep.reason}", style = MaterialTheme.typography.bodySmall)
                                    if (rep.details.isNotBlank()) {
                                        Text(rep.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (rep.status == "OPEN") {
                                        Spacer(Modifier.height(10.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = { adminViewModel.resolveReport(rep, "DISMISSED", "Dismissed by admin", false) },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Dismiss") }
                                            Button(
                                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                                onClick = { adminViewModel.resolveReport(rep, "RESOLVED", "Banned account", true) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Filled.Block, null)
                                                Spacer(Modifier.width(4.dp))
                                                Text("Ban User")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                Text("Recent Admin Audit Logs", style = MaterialTheme.typography.titleMedium)
            }
            when (val l = logsState) {
                is UiState.Success -> {
                    items(l.data.take(25), key = { it.id }) { log ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .liquidGlass(RoundedCornerShape(14.dp), elevationAlpha = 0.78f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("${log.action} • ${formatTimestamp(log.createdAt)}", style = MaterialTheme.typography.labelMedium)
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                is UiState.Error -> item { ErrorBanner(l.message) }
                is UiState.Loading -> {}
            }
        }
    }
}
