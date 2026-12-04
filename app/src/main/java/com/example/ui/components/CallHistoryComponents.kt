package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.CallStatus
import com.example.model.UserProfile
import com.example.model.VoiceCall
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.OnlineGreen

enum class CallHistoryFilter(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    VOICE("Voice"),
    MISSED("Missed")
}

private fun isUnansweredCall(call: VoiceCall): Boolean {
    val status = CallStatus.safeValueOf(call.status)
    val dur = call.resolvedDurationSec()
    if (status == CallStatus.MISSED || status == CallStatus.DECLINED) return true
    if (status == CallStatus.ENDED && dur == 0L && call.answerSdp.isBlank()) return true
    return false
}

private fun resolveCallPeerProfile(
    call: VoiceCall,
    currentUid: String,
    profiles: Map<String, UserProfile>
): UserProfile? {
    val isOutgoing = call.callerUid == currentUid
    val peerUid = if (isOutgoing) call.calleeUid else call.callerUid
    if (peerUid.isBlank()) return null
    return profiles[peerUid] ?: UserProfile(
        id = peerUid,
        uid = peerUid,
        displayName = (if (isOutgoing) call.calleeName else call.callerName).ifBlank { "Connectro User" },
        username = if (isOutgoing) call.calleeUsername else call.callerUsername,
        avatarData = if (isOutgoing) call.calleeAvatar else call.callerAvatar,
        verified = if (isOutgoing) call.calleeVerified else call.callerVerified
    )
}

@Composable
fun CallHistorySection(
    calls: List<VoiceCall>,
    currentUid: String,
    profiles: Map<String, UserProfile>,
    selectedFilter: CallHistoryFilter,
    onSelectFilter: (CallHistoryFilter) -> Unit,
    onStartCall: ((UserProfile, String, Boolean) -> Unit)? = null,
    onOpenChat: ((peerUid: String, chatId: String) -> Unit)? = null,
    emptyTitle: String = "No call history yet",
    emptySubtitle: String = "Past audio and video calls will appear here with duration and time.",
    modifier: Modifier = Modifier
) {
    val filteredCalls = remember(calls, selectedFilter) {
        calls.filter { call ->
            val isVideo = call.resolvedIsVideo()
            when (selectedFilter) {
                CallHistoryFilter.ALL -> true
                CallHistoryFilter.VIDEO -> isVideo
                CallHistoryFilter.VOICE -> !isVideo
                CallHistoryFilter.MISSED -> isUnansweredCall(call)
            }
        }
    }

    Column(modifier = modifier) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(CallHistoryFilter.entries) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.label) },
                    modifier = Modifier.testTag("call_history_filter_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filteredCalls.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(20.dp), elevationAlpha = 0.80f)
                    .padding(horizontal = 20.dp, vertical = 28.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = emptyTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = emptySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(filteredCalls, key = { it.callId.ifBlank { it.id } }) { call ->
                    CallHistoryRow(
                        call = call,
                        currentUid = currentUid,
                        profiles = profiles,
                        onStartCall = onStartCall,
                        onOpenChat = onOpenChat
                    )
                }
            }
        }
    }
}

@Composable
private fun CallHistoryRow(
    call: VoiceCall,
    currentUid: String,
    profiles: Map<String, UserProfile>,
    onStartCall: ((UserProfile, String, Boolean) -> Unit)?,
    onOpenChat: ((peerUid: String, chatId: String) -> Unit)?
) {
    val isOutgoing = call.callerUid == currentUid
    val peerProfile = remember(call, currentUid, profiles) {
        resolveCallPeerProfile(call, currentUid, profiles)
    }
    val peerName = peerProfile?.displayName ?: "Connectro User"
    val isVideo = call.resolvedIsVideo()
    val status = CallStatus.safeValueOf(call.status)
    val durationSec = call.resolvedDurationSec()
    val unanswered = isUnansweredCall(call)
    val showRedAlert = status == CallStatus.DECLINED || (!isOutgoing && unanswered)

    val outcomeText = when {
        status == CallStatus.DECLINED -> "Declined"
        status == CallStatus.MISSED -> if (isOutgoing) "No answer" else "Missed"
        status == CallStatus.RINGING -> if (isOutgoing) "Ringing" else "Incoming"
        durationSec > 0L -> formatCallDurationSeconds(durationSec)
        call.answerSdp.isNotBlank() -> "0:00"
        else -> if (isOutgoing) "Canceled" else "Missed"
    }
    val directionLabel = if (isOutgoing) "Outgoing" else "Incoming"
    val mediaLabel = if (isVideo) "video" else "voice"
    val timestampText = formatCallTimestamp(call.createdAt)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(18.dp), elevationAlpha = 0.86f)
            .testTag("call_history_item_${call.callId.ifBlank { call.id }}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            AvatarView(
                avatarData = peerProfile?.avatarData ?: "",
                displayName = peerName,
                size = 44.dp,
                isOnline = peerProfile?.isActuallyOnline() == true
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                NameWithBadge(
                    name = peerName,
                    verified = peerProfile?.verified == true,
                    maxLines = 1,
                    enableMarquee = false,
                    textStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    val dirIcon = when {
                        showRedAlert -> Icons.AutoMirrored.Filled.CallMissed
                        isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                        else -> Icons.AutoMirrored.Filled.CallReceived
                    }
                    val dirColor = when {
                        showRedAlert -> Color(0xFFEF4444)
                        isOutgoing -> CobaltPrimary
                        else -> OnlineGreen
                    }
                    Icon(
                        imageVector = dirIcon,
                        contentDescription = directionLabel,
                        tint = dirColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "$directionLabel $mediaLabel • $outcomeText",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (showRedAlert || durationSec > 0L) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (showRedAlert) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = timestampText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (peerProfile != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onOpenChat != null) {
                        LiquidGlassIconButton(
                            onClick = { onOpenChat(peerProfile.uid, call.chatId) },
                            size = 40.dp,
                            modifier = Modifier.testTag("call_history_chat_${call.callId}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = "Open chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (onStartCall != null) {
                        LiquidGlassIconButton(
                            onClick = { onStartCall(peerProfile, call.chatId, false) },
                            size = 40.dp,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("call_history_voice_${call.callId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = "Voice call",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        LiquidGlassIconButton(
                            onClick = { onStartCall(peerProfile, call.chatId, true) },
                            size = 40.dp,
                            accentTint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("call_history_video_${call.callId}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Videocam,
                                contentDescription = "Video call",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
