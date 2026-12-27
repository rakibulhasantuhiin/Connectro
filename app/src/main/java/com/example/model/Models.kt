package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AccountPrivacy {
    PUBLIC, PRIVATE;

    companion object {
        fun safeValueOf(raw: String?): AccountPrivacy =
            entries.firstOrNull { it.name == raw } ?: PUBLIC
    }
}

enum class ChatType {
    DIRECT, GROUP;

    companion object {
        fun safeValueOf(raw: String?): ChatType =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class MessageType {
    TEXT, VOICE, IMAGE, FILE, CALL;

    companion object {
        fun safeValueOf(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class StoryMediaType {
    IMAGE, VIDEO;

    companion object {
        fun safeValueOf(raw: String?): StoryMediaType =
            entries.firstOrNull { it.name == raw } ?: IMAGE
    }
}

enum class StoryReactionType(val emoji: String, val label: String) {
    LOVE("❤️", "Love"),
    LIKE("👍", "Like"),
    WOW("😮", "Wow"),
    HAHA("😂", "Haha"),
    ANGRY("😡", "Angry");

    companion object {
        fun safeValueOf(raw: String?): StoryReactionType? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class PostReactionType(val emoji: String, val label: String, val colorHex: Long) {
    LIKE("👍", "Like", 0xFF1E6FFF),
    LOVE("❤️", "Love", 0xFFF43F5E),
    CARE("🥰", "Care", 0xFFF59E0B),
    HAHA("😂", "Haha", 0xFFEAB308),
    WOW("😮", "Wow", 0xFFF97316),
    SAD("😢", "Sad", 0xFF38BDF8),
    ANGRY("😡", "Angry", 0xFFEF4444);

    companion object {
        fun safeValueOf(raw: String?): PostReactionType? =
            entries.firstOrNull { it.name == raw }
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class FeedPost(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val authorVerified: Boolean = false,
    val text: String = "",
    val mediaData: String = "",
    val moodTag: String = "",
    val feeling: String = "",
    val location: String = "",
    val cardTheme: String = "",
    val visibility: String = "PUBLIC",
    val reactionsCount: Long = 0L,
    val reactionCounts: Map<String, Long> = emptyMap(),
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun topReactionTypes(max: Int = 3): List<PostReactionType> =
        reactionCounts.entries
            .filter { it.value > 0L }
            .sortedByDescending { it.value }
            .mapNotNull { PostReactionType.safeValueOf(it.key) }
            .take(max)

    fun resolvedReactionsTotal(): Long {
        val fromMap = reactionCounts.values.filter { it > 0L }.sum()
        return maxOf(reactionsCount, fromMap).coerceAtLeast(0L)
    }

    companion object {
        val MOOD_TAGS: List<String> = listOf(
            "✨ Vibe",
            "📸 Shot",
            "💭 Thought",
            "🎵 Mood",
            "🔥 Hot Take",
            "🎉 Update"
        )

        val FEELING_OPTIONS: List<String> = listOf(
            "😊 Happy",
            "😍 Loved",
            "🥰 Blessed",
            "🔥 Motivated",
            "😎 Chill",
            "🎉 Celebrating",
            "😂 Laughing",
            "🤔 Thinking",
            "☕ Coffee Time",
            "✈️ Traveling",
            "🎵 Vibing",
            "💪 Focused"
        )

        val LOCATION_SUGGESTIONS: List<String> = listOf(
            "Dhaka",
            "Chattogram",
            "Sylhet",
            "Rajshahi",
            "Khulna",
            "Home",
            "Cafe",
            "Office",
            "Campus"
        )

        val CARD_THEMES: List<String> = listOf(
            "OCEAN",
            "SUNSET",
            "AURORA",
            "MIDNIGHT",
            "BERRY",
            "EMERALD"
        )
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class PostReaction(
    @DocumentId val id: String = "",
    val postId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userUsername: String = "",
    val userAvatar: String = "",
    val type: String = PostReactionType.LIKE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userUsername: String = "",
    val userAvatar: String = "",
    val userVerified: Boolean = false,
    val text: String = "",
    val edited: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class SavedMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val chatId: String = "",
    val chatTitle: String = "",
    val chatType: String = ChatType.DIRECT.name,
    val messageId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaData: String = "",
    val fileName: String = "",
    val audioDurationMs: Long = 0L,
    val messageCreatedAt: Timestamp? = null,
    @ServerTimestamp val savedAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Immutable
@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val displayNameLower: String = "",
    val username: String = "",
    val usernameChangedAt: Timestamp? = null,
    val birthDay: Long = 1L,
    val birthMonth: Long = 1L,
    val birthYear: Long = 2000L,
    val bio: String = "",
    val avatarData: String = "",
    val coverData: String = "",
    val accountPrivacy: String = AccountPrivacy.PUBLIC.name,
    val verified: Boolean = false,
    val banned: Boolean = false,
    val online: Boolean = false,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val lastHeartbeatAt: Timestamp? = null,
    val activeSessionId: String = "",
    val profileCompleted: Boolean = false,
    val discoverable: Boolean = false,
    val followersCount: Long = 0L,
    val followingCount: Long = 0L,
    val phoneNumber: String = "",
    val phoneHash: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isActuallyOnline(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!online) return false
        val hb = (lastHeartbeatAt ?: lastSeenAt)?.toDate()?.time ?: return false
        return (nowMillis - hb) <= 750_000L
    }

    fun resolvedLastSeenMs(fallbackRecentMs: Long = 0L): Long {
        val hb = lastHeartbeatAt?.toDate()?.time ?: 0L
        val ls = lastSeenAt?.toDate()?.time ?: 0L
        return maxOf(hb, ls, fallbackRecentMs.coerceAtLeast(0L))
    }

    fun isPrivateAccount(): Boolean =
        AccountPrivacy.safeValueOf(accountPrivacy) == AccountPrivacy.PRIVATE

    fun formattedBirthDate(): String {
        val monthNames = listOf(
            "January", "February", "March", "April", "May", "June",
            "July", "August", "September", "October", "November", "December"
        )
        val day = birthDay.toInt().coerceIn(1, 31)
        val monthIndex = (birthMonth.toInt() - 1).coerceIn(0, 11)
        val year = birthYear.toInt().coerceIn(1900, 2025)
        return "$day ${monthNames[monthIndex]} $year"
    }

    fun daysUntilUsernameChange(nowMillis: Long = System.currentTimeMillis()): Int {
        if (username.isBlank() || !profileCompleted) return 0
        val referenceMs = usernameChangedAt?.toDate()?.time
            ?: createdAt?.toDate()?.time
            ?: return 0
        val cooldownMs = 60L * 24L * 60L * 60L * 1000L
        val elapsedMs = nowMillis - referenceMs
        if (elapsedMs >= cooldownMs) return 0
        val remainingMs = cooldownMs - elapsedMs
        val dayMs = 24L * 60L * 60L * 1000L
        return ((remainingMs + dayMs - 1L) / dayMs).toInt().coerceAtLeast(1)
    }
}

@Keep
@IgnoreExtraProperties
data class UserPrivate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsernameReservation(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val type: String = ChatType.DIRECT.name,
    val title: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val createdBy: String = "",
    val lastMessageText: String = "",
    val lastMessageType: String = "NONE",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUids: List<String> = emptyList(),
    val themeId: String = "classic",
    val quickEmoji: String = "👍",
    val nicknames: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun displayNameFor(uid: String, fallback: String): String =
        nicknames[uid]?.takeIf { it.isNotBlank() } ?: fallback
    fun isPendingDirectRequest(): Boolean =
        ChatType.safeValueOf(type) == ChatType.DIRECT &&
            adminUids.size == 1 &&
            createdBy.isNotBlank() &&
            !adminUids.contains(createdBy)

    fun isIncomingRequestFor(uid: String): Boolean =
        isPendingDirectRequest() && adminUids.contains(uid)

    fun isOutgoingRequestFrom(uid: String): Boolean =
        isPendingDirectRequest() && createdBy == uid
}

@Immutable
@Keep
@IgnoreExtraProperties
data class ChatMember(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val userId: String = "",
    val memberUids: List<String> = emptyList(),
    val role: String = "MEMBER",
    val unreadCount: Long = 0L,
    val muted: Boolean = false,
    val pinned: Boolean = false,
    val pinnedAt: Timestamp? = null,
    @ServerTimestamp val lastReadAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class Message(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaData: String = "",
    val mediaMimeType: String = "",
    val fileName: String = "",
    val mediaSizeBytes: Long = 0L,
    val audioDurationMs: Long = 0L,
    val waveform: List<Long> = emptyList(),
    val replyToMessageId: String = "",
    val replyToPreview: String = "",
    val callId: String = "",
    val callStatus: String = "",
    @get:PropertyName("isVideo") @field:PropertyName("isVideo") val isVideo: Boolean? = null,
    val callDurationSec: Long = 0L,
    val ringDurationSec: Long = 0L,
    val deliveredTo: List<String> = emptyList(),
    val seenBy: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val edited: Boolean = false,
    val editedAt: Timestamp? = null,
    val deleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:Exclude val isPendingSync: Boolean = false
) {
    companion object {
        val MESSENGER_REACTIONS: List<Pair<String, String>> = listOf(
            "❤️" to "Love",
            "👍" to "Like",
            "🥰" to "Care",
            "😂" to "Haha",
            "😮" to "Wow",
            "😢" to "Sad",
            "😡" to "Angry"
        )
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val authorVerified: Boolean = false,
    val mediaType: String = StoryMediaType.IMAGE.name,
    val mediaData: String = "",
    val caption: String = "",
    val visibility: String = "PUBLIC",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
) {
    fun isExpired(): Boolean {
        val exp = expiresAt?.toDate() ?: return false
        return exp.before(java.util.Date())
    }
}

@Keep
@IgnoreExtraProperties
data class StoryFeedItem(
    @DocumentId val id: String = "",
    val storyId: String = "",
    val authorId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryView(
    @DocumentId val id: String = "",
    val storyId: String = "",
    val storyOwnerId: String = "",
    val viewerId: String = "",
    val viewerName: String = "",
    val viewerUsername: String = "",
    val viewerAvatar: String = "",
    @ServerTimestamp val viewedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryReaction(
    @DocumentId val id: String = "",
    val storyId: String = "",
    val storyOwnerId: String = "",
    val reactorUid: String = "",
    val reactorName: String = "",
    val reactorUsername: String = "",
    val reactorAvatar: String = "",
    val reactionType: String = StoryReactionType.LOVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Follow(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followingId: String = "",
    val publicFollowingId: String? = null,
    val publicFollowerId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class FollowRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromAvatar: String = "",
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Block(
    @DocumentId val id: String = "",
    val blockerUid: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    val blockedUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VerificationRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val avatarData: String = "",
    val category: String = "",
    val reason: String = "",
    val referenceLink: String = "",
    val status: String = "PENDING",
    val adminNote: String = "",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val reportedUid: String = "",
    val reportedUsername: String = "",
    val chatId: String = "",
    val messageId: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN",
    val adminAction: String = "",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Immutable
@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorAvatar: String = "",
    val type: String = "SYSTEM",
    val title: String = "",
    val body: String = "",
    val targetId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminEmail: String = "",
    val action: String = "",
    val targetUid: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AnalyticsSummary(
    @DocumentId val id: String = "",
    val totalUsers: Long = 0L,
    val totalMessages: Long = 0L,
    val dailyNewUsers: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AdminDashboardMetrics(
    val totalRegisteredUsers: Long = 0L,
    val currentlyOnlineUsers: Long = 0L,
    val monthlyActiveUsers: Long = 0L,
    val dailyNewRegistrations: Long = 0L,
    val totalMessages: Long = 0L,
    val pendingVerifications: Long = 0L,
    val bannedAccounts: Long = 0L,
    val openReports: Long = 0L
)

data class AdminUserRow(
    val profile: UserProfile,
    val email: String = ""
)

@Keep
@IgnoreExtraProperties
data class AppReleaseInfo(
    @DocumentId val id: String = "",
    val versionCode: Long = 1L,
    val versionName: String = "1.0",
    val title: String = "",
    val changelog: String = "",
    val downloadUrl: String = "",
    val mandatory: Boolean = false,
    val publishedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RtcRelayConfig(
    @DocumentId val id: String = "",
    val meteredDomain: String = "",
    val meteredApiKey: String = "",
    val turnUrls: String = "",
    val turnUsername: String = "",
    val turnCredential: String = "",
    val forceRelay: Boolean = false,
    val publishedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CallStatus {
    RINGING, ACCEPTED, DECLINED, ENDED, MISSED;

    companion object {
        fun safeValueOf(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Immutable
@Keep
@IgnoreExtraProperties
data class VoiceCall(
    @DocumentId val id: String = "",
    val callId: String = "",
    val chatId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val callerUsername: String = "",
    val callerAvatar: String = "",
    val callerVerified: Boolean = false,
    val calleeUid: String = "",
    val calleeName: String = "",
    val calleeUsername: String = "",
    val calleeAvatar: String = "",
    val calleeVerified: Boolean = false,
    val memberUids: List<String> = emptyList(),
    @get:PropertyName("isVideo")
    @field:PropertyName("isVideo")
    val isVideo: Boolean? = null,
    val durationSec: Long? = null,
    val status: String = CallStatus.RINGING.name,
    val offerSdp: String = "",
    val answerSdp: String = "",
    val iceRestartNonce: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    @Exclude
    fun resolvedIsVideo(): Boolean =
        isVideo ?: offerSdp.contains("m=video", ignoreCase = true)

    @Exclude
    fun resolvedDurationSec(): Long {
        durationSec?.let { return it.coerceAtLeast(0L) }
        if (CallStatus.safeValueOf(status) == CallStatus.ENDED && answerSdp.isNotBlank()) {
            val start = createdAt?.toDate()?.time ?: 0L
            val end = updatedAt?.toDate()?.time ?: 0L
            if (start > 0L && end > start) {
                return ((end - start) / 1000L).coerceIn(0L, 86_400L)
            }
        }
        return 0L
    }
}
