package com.example.data

import com.example.model.Message
import java.util.Collections

/**
 * Thread-safe, zero-latency in-memory LRU cache for recent messages per chat.
 * Allows ChatDetailScreen to render messages instantaneously (0ms) on navigation
 * before Firestore's snapshot listener or disk JSON cache completes.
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

    fun get(chatId: String): List<Message>? = synchronized(lock) {
        cache[chatId]
    }

    fun put(chatId: String, messages: List<Message>) {
        if (chatId.isBlank()) return
        synchronized(lock) {
            cache[chatId] = messages.take(MAX_MESSAGES_PER_CHAT)
        }
    }

    fun clear() {
        synchronized(lock) {
            cache.clear()
        }
    }
}
