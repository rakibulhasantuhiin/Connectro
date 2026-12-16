package com.example.data

import com.example.model.Chat
import com.example.model.ChatMember
import com.example.model.Message
import com.example.model.UserProfile
import java.util.Collections

/**
 * Thread-safe, zero-latency in-memory cache for recent messages, chats, members, and profiles.
 * Allows screens to render instantaneously (0ms) on navigation without blocking the main thread
 * on JSON disk deserialization.
 */
object MessageMemoryCache {
    private const val MAX_CHATS = 32
    private const val MAX_MESSAGES_PER_CHAT = 40

    private val lock = Any()
    private val cache: MutableMap<String, List<Message>> = Collections.synchronizedMap(
        object : LinkedHashMap<String, List<Message>>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Message>>?): Boolean {
                return size > MAX_CHATS
            }
        }
    )

    private var cachedOwnerUid: String? = null
    private var chatsCache: List<Chat> = emptyList()
    private var chatMembersCache: Map<String, ChatMember> = emptyMap()
    private var profilesCache: Map<String, UserProfile> = emptyMap()

    private fun ensureOwnerLocked(uid: String) {
        if (uid.isNotBlank() && cachedOwnerUid != uid) {
            cachedOwnerUid = uid
            chatsCache = emptyList()
            chatMembersCache = emptyMap()
            profilesCache = emptyMap()
            cache.clear()
        }
    }

    fun get(chatId: String): List<Message>? = synchronized(lock) {
        cache[chatId]
    }

    fun put(chatId: String, messages: List<Message>) {
        if (chatId.isBlank()) return
        synchronized(lock) {
            cache[chatId] = messages.take(MAX_MESSAGES_PER_CHAT)
        }
    }

    fun getChats(uid: String): List<Chat> = synchronized(lock) {
        if (cachedOwnerUid == uid) chatsCache else emptyList()
    }

    fun putChats(uid: String, chats: List<Chat>) = synchronized(lock) {
        ensureOwnerLocked(uid)
        chatsCache = chats
    }

    fun getChatMembers(uid: String): Map<String, ChatMember> = synchronized(lock) {
        if (cachedOwnerUid == uid) chatMembersCache else emptyMap()
    }

    fun putChatMembers(uid: String, members: Map<String, ChatMember>) = synchronized(lock) {
        ensureOwnerLocked(uid)
        chatMembersCache = members
    }

    fun getProfiles(uid: String): Map<String, UserProfile> = synchronized(lock) {
        if (cachedOwnerUid == uid) profilesCache else emptyMap()
    }

    fun putProfiles(uid: String, profiles: Map<String, UserProfile>) = synchronized(lock) {
        ensureOwnerLocked(uid)
        profilesCache = if (profilesCache.isEmpty()) profiles else (profilesCache + profiles)
    }

    fun clear() {
        synchronized(lock) {
            cachedOwnerUid = null
            chatsCache = emptyList()
            chatMembersCache = emptyMap()
            profilesCache = emptyMap()
            cache.clear()
        }
    }
}
