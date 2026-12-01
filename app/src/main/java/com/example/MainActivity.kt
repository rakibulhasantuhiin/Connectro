package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.NetworkMonitor
import com.example.data.NetworkStatus
import com.example.data.ThemePreferences
import com.example.model.ThemeMode
import com.example.notifications.ConnectroNotificationManager
import com.example.ui.navigation.ConnectroApp
import com.example.ui.theme.ConnectroTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class DeepLinkAction(
    val chatId: String? = null,
    val userUid: String? = null,
    val tab: String? = null,
    val openUpdateSheet: Boolean = false
)

class MainActivity : ComponentActivity() {
    private val deepLinkState = MutableStateFlow<DeepLinkAction?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ConnectroNotificationManager.ensureChannels(applicationContext)
        handleNotificationIntent(intent)

        setContent {
            val prefs = remember { ThemePreferences(applicationContext) }
            val themeMode by prefs.themeModeFlow.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val lowDataMode by prefs.lowDataModeFlow.collectAsStateWithLifecycle(initialValue = false)
            val backgroundNotificationsEnabled by prefs.backgroundNotificationsFlow.collectAsStateWithLifecycle(initialValue = true)
            val networkStatus by remember {
                NetworkMonitor.observeStatus(applicationContext)
            }.collectAsStateWithLifecycle(initialValue = NetworkMonitor.currentStatus(applicationContext))
            val pendingDeepLink by deepLinkState.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            ConnectroTheme(themeMode = themeMode) {
                ConnectroApp(
                    themeMode = themeMode,
                    onChangeTheme = { mode ->
                        scope.launch { prefs.setThemeMode(mode) }
                    },
                    lowDataMode = lowDataMode,
                    onToggleLowDataMode = { enabled ->
                        scope.launch { prefs.setLowDataMode(enabled) }
                    },
                    backgroundNotificationsEnabled = backgroundNotificationsEnabled,
                    onToggleBackgroundNotifications = { enabled ->
                        scope.launch { prefs.setBackgroundNotifications(enabled) }
                    },
                    networkStatus = networkStatus,
                    deepLinkAction = pendingDeepLink,
                    onConsumeDeepLink = { deepLinkState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        val chatId = intent.getStringExtra(ConnectroNotificationManager.EXTRA_OPEN_CHAT_ID)?.takeIf { it.isNotBlank() }
        val userUid = intent.getStringExtra(ConnectroNotificationManager.EXTRA_OPEN_USER_UID)?.takeIf { it.isNotBlank() }
        val tab = intent.getStringExtra(ConnectroNotificationManager.EXTRA_OPEN_TAB)?.takeIf { it.isNotBlank() }
        val openUpdate = intent.getBooleanExtra(ConnectroNotificationManager.EXTRA_OPEN_UPDATE_SHEET, false)

        if (chatId != null || userUid != null || tab != null || openUpdate) {
            deepLinkState.value = DeepLinkAction(
                chatId = chatId,
                userUid = userUid,
                tab = tab,
                openUpdateSheet = openUpdate
            )
            intent.removeExtra(ConnectroNotificationManager.EXTRA_OPEN_CHAT_ID)
            intent.removeExtra(ConnectroNotificationManager.EXTRA_OPEN_USER_UID)
            intent.removeExtra(ConnectroNotificationManager.EXTRA_OPEN_TAB)
            intent.removeExtra(ConnectroNotificationManager.EXTRA_OPEN_UPDATE_SHEET)
        }
    }
}
