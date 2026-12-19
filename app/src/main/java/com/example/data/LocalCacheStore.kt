package com.example.data

import android.content.Context
import com.example.model.Chat
import com.example.model.ChatMember
import com.example.model.Message
import com.example.model.UserProfile
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/**
 * Synchronous lightweight offline cache backed by SharedPreferences + JSON.
 * Hydrates ViewModels immediately on launch (offline or online) so names, avatars,
 * chats, and recent messages appear with zero flash or "Direct Message" fallback.
 */
class LocalCacheStore(context: Context, uid: String) {
    private val prefs = context.applicationContext
        .getSharedPreferences("connectro_offline_cache_$uid", Context.MODE_PRIVATE)

    private fun tsToMs(ts: Timestamp?): Long = ts?.toDate()?.time ?: 0L
    private fun msToTs(ms: Long): Timestamp? = if (ms > 0L) Timestamp(Date(ms)) else null

    private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "")
            if (s.isNotEmpty()) out.add(s)
        }
        return out
    }

    private fun jsonArrayToLongs(arr: JSONArray?): List<Long> {
        if (arr == null) return emptyList()
        val out = ArrayList<Long>(arr.length())
        for (i in 0 until arr.length()) {
            out.add(arr.optLong(i, 0L))
        }
        return out
    }

    fun loadProfiles(): Map<String, UserProfile> {
        val raw = prefs.getString("profiles", null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<String, UserProfile>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val uid = o.optString("uid", "")
                if (uid.isBlank()) continue
                val p = UserProfile(
                    id = uid,
                    uid = uid,
                    displayName = o.optString("displayName", ""),
                    displayNameLower = o.optString("displayNameLower", ""),
                    username = o.optString("username", ""),
                    bio = o.optString("bio", ""),
                    avatarData = o.optString("avatarData", ""),
                    accountPrivacy = o.optString("accountPrivacy", "PUBLIC"),
                    verified = o.optBoolean("verified", false),
                    banned = o.optBoolean("banned", false),
                    online = o.optBoolean("online", false),
                    lastSeenAt = msToTs(o.optLong("lastSeenAtMs", 0L)),
                    lastHeartbeatAt = msToTs(o.optLong("lastHeartbeatAtMs", 0L)),
                    profileCompleted = o.optBoolean("profileCompleted", false),
                    discoverable = o.optBoolean("discoverable", false),
                    followersCount = o.optLong("followersCount", 0L),
                    followingCount = o.optLong("followingCount", 0L)
                )
                map[uid] = p
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveProfiles(profiles: Map<String, UserProfile>) {
        if (profiles.isEmpty()) return
        try {
            val arr = JSONArray()
            profiles.values.take(120).forEach { p ->
                val o = JSONObject().apply {
                    put("uid", p.uid)
                    put("displayName", p.displayName)
                    put("displayNameLower", p.displayNameLower)
                    put("username", p.username)
                    put("bio", p.bio)
                    put("avatarData", if (p.avatarData.length <= 165_000) p.avatarData else "")
                    put("accountPrivacy", p.accountPrivacy)
                    put("verified", p.verified)
                    put("banned", p.banned)
                    put("online", p.online)
                    put("lastSeenAtMs", tsToMs(p.lastSeenAt))
                    put("lastHeartbeatAtMs", tsToMs(p.lastHeartbeatAt))
                    put("profileCompleted", p.profileCompleted)
                    put("discoverable", p.discoverable)
                    put("followersCount", p.followersCount)
                    put("followingCount", p.followingCount)
                }
                arr.put(o)
            }
            prefs.edit().putString("profiles", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun loadChats(): List<Chat> {
        val raw = prefs.getString("chats", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<Chat>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "")
                if (id.isBlank()) continue
                list.add(
                    Chat(
                        id = id,
                        type = o.optString("type", "DIRECT"),
                        title = o.optString("title", ""),
                        memberUids = jsonArrayToStrings(o.optJSONArray("memberUids")),
                        adminUids = jsonArrayToStrings(o.optJSONArray("adminUids")),
                        createdBy = o.optString("createdBy", ""),
                        lastMessageText = o.optString("lastMessageText", ""),
                        lastMessageType = o.optString("lastMessageType", "NONE"),
                        lastMessageSenderId = o.optString("lastMessageSenderId", ""),
                        lastMessageAt = msToTs(o.optLong("lastMessageAtMs", 0L)),
                        typingUids = emptyList(),
                        themeId = o.optString("themeId", "classic").ifBlank { "classic" },
                        quickEmoji = o.optString("quickEmoji", "👍").ifBlank { "👍" },
                        nicknames = run {
                            val nickObj = o.optJSONObject("nicknames") ?: return@run emptyMap()
                            val out = LinkedHashMap<String, String>()
                            val keys = nickObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val v = nickObj.optString(k, "")
                                if (k.isNotBlank() && v.isNotBlank()) out[k] = v
                            }
                            out
                        },
                        createdAt = msToTs(o.optLong("createdAtMs", 0L)),
                        updatedAt = msToTs(o.optLong("updatedAtMs", 0L))
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveChats(chats: List<Chat>) {
        try {
            val arr = JSONArray()
            chats.take(80).forEach { c ->
                val o = JSONObject().apply {
                    put("id", c.id)
                    put("type", c.type)
                    put("title", c.title)
                    put("memberUids", JSONArray(c.memberUids))
                    put("adminUids", JSONArray(c.adminUids))
                    put("createdBy", c.createdBy)
                    put("lastMessageText", c.lastMessageText)
                    put("lastMessageType", c.lastMessageType)
                    put("lastMessageSenderId", c.lastMessageSenderId)
                    put("lastMessageAtMs", tsToMs(c.lastMessageAt))
                    put("themeId", c.themeId)
                    put("quickEmoji", c.quickEmoji)
                    put("nicknames", JSONObject(c.nicknames))
                    put("createdAtMs", tsToMs(c.createdAt))
                    put("updatedAtMs", tsToMs(c.updatedAt))
                }
                arr.put(o)
            }
            prefs.edit().putString("chats", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun loadChatMembers(): Map<String, ChatMember> {
        val raw = prefs.getString("chat_members", null) ?: return emptyMap()
        return try {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<String, ChatMember>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val chatId = o.optString("chatId", "")
                if (chatId.isBlank()) continue
                map[chatId] = ChatMember(
                    id = o.optString("id", ""),
                    chatId = chatId,
                    userId = o.optString("userId", ""),
                    memberUids = jsonArrayToStrings(o.optJSONArray("memberUids")),
                    role = o.optString("role", "MEMBER"),
                    unreadCount = o.optLong("unreadCount", 0L),
                    muted = o.optBoolean("muted", false),
                    pinned = o.optBoolean("pinned", false),
                    pinnedAt = msToTs(o.optLong("pinnedAtMs", 0L)),
                    lastReadAt = msToTs(o.optLong("lastReadAtMs", 0L))
                )
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveChatMembers(members: Map<String, ChatMember>) {
        try {
            val arr = JSONArray()
            members.values.take(80).forEach { m ->
                val o = JSONObject().apply {
                    put("id", m.id)
                    put("chatId", m.chatId)
                    put("userId", m.userId)
                    put("memberUids", JSONArray(m.memberUids))
                    put("role", m.role)
                    put("unreadCount", m.unreadCount)
                    put("muted", m.muted)
                    put("pinned", m.pinned)
                    put("pinnedAtMs", tsToMs(m.pinnedAt))
                    put("lastReadAtMs", tsToMs(m.lastReadAt))
                }
                arr.put(o)
            }
            prefs.edit().putString("chat_members", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun loadMessages(chatId: String): List<Message> {
        val raw = prefs.getString("msgs_$chatId", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<Message>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id", "")
                if (id.isBlank()) continue
                list.add(
                    Message(
                        id = id,
                        chatId = o.optString("chatId", chatId),
                        senderId = o.optString("senderId", ""),
                        senderName = o.optString("senderName", ""),
                        memberUids = jsonArrayToStrings(o.optJSONArray("memberUids")),
                        type = o.optString("type", "TEXT"),
                        text = o.optString("text", ""),
                        mediaData = o.optString("mediaData", ""),
                        mediaMimeType = o.optString("mediaMimeType", ""),
                        fileName = o.optString("fileName", ""),
                        mediaSizeBytes = o.optLong("mediaSizeBytes", 0L),
                        audioDurationMs = o.optLong("audioDurationMs", 0L),
                        waveform = jsonArrayToLongs(o.optJSONArray("waveform")),
                        replyToMessageId = o.optString("replyToMessageId", ""),
                        replyToPreview = o.optString("replyToPreview", ""),
                        deliveredTo = jsonArrayToStrings(o.optJSONArray("deliveredTo")),
                        seenBy = jsonArrayToStrings(o.optJSONArray("seenBy")),
                        edited = o.optBoolean("edited", false),
                        editedAt = msToTs(o.optLong("editedAtMs", 0L)),
                        deleted = o.optBoolean("deleted", false),
                        createdAt = msToTs(o.optLong("createdAtMs", 0L)),
                        updatedAt = msToTs(o.optLong("updatedAtMs", 0L)),
                        isPendingSync = o.optBoolean("isPendingSync", false)
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveMessages(chatId: String, messages: List<Message>) {
        try {
            val arr = JSONArray()
            messages.take(35).forEach { m ->
                // Skip massive inline base64 payloads over 90KB so SharedPreferences stays blazing fast
                val cachedMedia = if (m.mediaData.length <= 90_000 || m.mediaData.startsWith("http")) {
                    m.mediaData
                } else ""
                val o = JSONObject().apply {
                    put("id", m.id)
                    put("chatId", m.chatId)
                    put("senderId", m.senderId)
                    put("senderName", m.senderName)
                    put("memberUids", JSONArray(m.memberUids))
                    put("type", m.type)
                    put("text", m.text)
                    put("mediaData", cachedMedia)
                    put("mediaMimeType", m.mediaMimeType)
                    put("fileName", m.fileName)
                    put("mediaSizeBytes", m.mediaSizeBytes)
                    put("audioDurationMs", m.audioDurationMs)
                    put("waveform", JSONArray(m.waveform))
                    put("replyToMessageId", m.replyToMessageId)
                    put("replyToPreview", m.replyToPreview)
                    put("deliveredTo", JSONArray(m.deliveredTo))
                    put("seenBy", JSONArray(m.seenBy))
                    put("edited", m.edited)
                    put("editedAtMs", tsToMs(m.editedAt))
                    put("deleted", m.deleted)
                    put("createdAtMs", tsToMs(m.createdAt))
                    put("updatedAtMs", tsToMs(m.updatedAt))
                    put("isPendingSync", m.isPendingSync)
                }
                arr.put(o)
            }
            prefs.edit().putString("msgs_$chatId", arr.toString()).apply()
        } catch (_: Exception) {}
    }

    fun loadDirectoryCache(ttlMs: Long = 15L * 60L * 1000L): Pair<List<UserProfile>, Boolean> {
        val raw = prefs.getString("directory_users", null) ?: return emptyList<UserProfile>() to false
        val savedAt = prefs.getLong("directory_saved_at_ms", 0L)
        val isFresh = savedAt > 0L && (System.currentTimeMillis() - savedAt) < ttlMs
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<UserProfile>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val uid = o.optString("uid", "")
                if (uid.isBlank()) continue
                list.add(
                    UserProfile(
                        id = uid,
                        uid = uid,
                        displayName = o.optString("displayName", ""),
                        displayNameLower = o.optString("displayNameLower", ""),
                        username = o.optString("username", ""),
                        bio = o.optString("bio", ""),
                        avatarData = o.optString("avatarData", ""),
                        accountPrivacy = o.optString("accountPrivacy", "PUBLIC"),
                        verified = o.optBoolean("verified", false),
                        banned = o.optBoolean("banned", false),
                        online = o.optBoolean("online", false),
                        lastSeenAt = msToTs(o.optLong("lastSeenAtMs", 0L)),
                        lastHeartbeatAt = msToTs(o.optLong("lastHeartbeatAtMs", 0L)),
                        profileCompleted = o.optBoolean("profileCompleted", false),
                        discoverable = o.optBoolean("discoverable", false),
                        followersCount = o.optLong("followersCount", 0L),
                        followingCount = o.optLong("followingCount", 0L)
                    )
                )
            }
            list to isFresh
        } catch (_: Exception) {
            emptyList<UserProfile>() to false
        }
    }

    fun saveDirectoryCache(users: List<UserProfile>) {
        try {
            val arr = JSONArray()
            users.take(80).forEach { p ->
                val o = JSONObject().apply {
                    put("uid", p.uid)
                    put("displayName", p.displayName)
                    put("displayNameLower", p.displayNameLower)
                    put("username", p.username)
                    put("bio", p.bio)
                    put("avatarData", if (p.avatarData.length <= 165_000) p.avatarData else "")
                    put("accountPrivacy", p.accountPrivacy)
                    put("verified", p.verified)
                    put("banned", p.banned)
                    put("online", p.online)
                    put("lastSeenAtMs", tsToMs(p.lastSeenAt))
                    put("lastHeartbeatAtMs", tsToMs(p.lastHeartbeatAt))
                    put("profileCompleted", p.profileCompleted)
                    put("discoverable", p.discoverable)
                    put("followersCount", p.followersCount)
                    put("followingCount", p.followingCount)
                }
                arr.put(o)
            }
            prefs.edit()
                .putString("directory_users", arr.toString())
                .putLong("directory_saved_at_ms", System.currentTimeMillis())
                .apply()
        } catch (_: Exception) {}
    }
}
