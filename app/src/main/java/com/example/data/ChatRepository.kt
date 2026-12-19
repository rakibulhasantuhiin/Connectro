package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CallStatus
import com.example.model.Chat
import com.example.model.ChatMember
import com.example.model.ChatType
import com.example.model.Message
import com.example.model.MessageType
import com.example.model.UserProfile
import com.example.model.VoiceCall
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before messaging.")

    private fun newInvertedMessageId(): String {
        val invTs = (9_999_999_999_999L - System.currentTimeMillis()).coerceAtLeast(0L).toString().padStart(13, '0')
        val rand = UUID.randomUUID().toString().replace("-", "").take(8)
        return "${invTs}_$rand"
    }

    fun observeChats(uid: String): Flow<List<Chat>> =
        db.collection("chats")
            .whereArrayContains("memberUids", uid)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending {
                        (it.lastMessageAt ?: it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L
                    }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "chats")
                throw error
            }

    fun observeChat(chatId: String): Flow<Chat?> =
        db.collection("chats").document(chatId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid != null) handleFirestoreError(fe ?: error, OperationType.GET, "chats/$chatId")
                throw error
            }

    fun observeChatMembers(uid: String): Flow<Map<String, ChatMember>> =
        db.collection("chatMembers")
            .whereEqualTo("userId", uid)
            .limit(60)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChatMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .associateBy { it.chatId }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "chatMembers")
                throw error
            }

    fun observeChatMember(chatId: String, uid: String): Flow<ChatMember?> =
        db.collection("chatMembers").document("${chatId}_${uid}")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(ChatMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, "chatMembers/${chatId}_${uid}")
                throw error
            }

    suspend fun setChatPinned(
        chatId: String,
        memberUids: List<String>,
        pinned: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("chatMembers").document("${chatId}_${uid}")
        return try {
            val updatePayload = mapOf(
                "pinned" to pinned,
                "pinnedAt" to if (pinned) FieldValue.serverTimestamp() else null,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            withTimeoutOrNull(1400L) {
                try {
                    docRef.update(updatePayload).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        val safeMembers = (memberUids + uid).filter { it.isNotBlank() }.distinct()
                        if (safeMembers.size < 2) throw e
                        docRef.set(
                            mapOf(
                                "chatId" to chatId,
                                "userId" to uid,
                                "memberUids" to safeMembers,
                                "role" to "MEMBER",
                                "unreadCount" to 0L,
                                "muted" to false,
                                "pinned" to pinned,
                                "pinnedAt" to if (pinned) FieldValue.serverTimestamp() else null,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        throw e
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chatMembers/${chatId}_${uid}")
            Result.failure(e)
        }
    }

    companion object {
        private val blockedPairCache = ConcurrentHashMap<String, Pair<Boolean, Long>>()
        private val loggedCallIds = ConcurrentHashMap.newKeySet<String>()
        private val markedSeenMsgIds = ConcurrentHashMap.newKeySet<String>()
        private val lastMemberReadWriteMs = ConcurrentHashMap<String, Long>()

        fun formatCallDurationShort(seconds: Long): String {
            val s = seconds.coerceAtLeast(0L)
            val mins = s / 60L
            val rem = s % 60L
            return when {
                mins <= 0L -> "${rem}s"
                rem == 0L -> "${mins}m"
                else -> "${mins}m ${rem}s"
            }
        }
    }

    private suspend fun isBlockedOfflineSafe(uidA: String, uidB: String): Boolean {
        val pairKey = if (uidA <= uidB) "${uidA}_${uidB}" else "${uidB}_${uidA}"
        val now = System.currentTimeMillis()
        blockedPairCache[pairKey]?.let { (cached, ts) ->
            if (now - ts < 120_000L) return cached
        }
        val doc1 = "${uidA}_${uidB}"
        val doc2 = "${uidB}_${uidA}"
        val onlineCheck = withTimeoutOrNull(450L) {
            try {
                coroutineScope {
                    val d1 = async { db.collection("blocks").document(doc1).get(Source.DEFAULT).await().exists() }
                    val d2 = async { db.collection("blocks").document(doc2).get(Source.DEFAULT).await().exists() }
                    d1.await() || d2.await()
                }
            } catch (_: Exception) {
                null
            }
        }
        if (onlineCheck != null) {
            blockedPairCache[pairKey] = onlineCheck to now
            return onlineCheck
        }
        return try {
            val cachedRes = db.collection("blocks").document(doc1).get(Source.CACHE).await().exists() ||
                db.collection("blocks").document(doc2).get(Source.CACHE).await().exists()
            blockedPairCache[pairKey] = cachedRes to now
            cachedRes
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun requiresMessageRequest(currentUid: String, otherUid: String): Boolean {
        return withTimeoutOrNull(1200L) {
            try {
                val targetSnap = db.collection("users").document(otherUid).get(Source.DEFAULT).await()
                val targetPrivacy = targetSnap.getString("accountPrivacy") ?: "PUBLIC"
                if (targetPrivacy != "PRIVATE") return@withTimeoutOrNull false
                val following = db.collection("follows").document("${currentUid}_${otherUid}").get(Source.DEFAULT).await().exists()
                val followedBy = db.collection("follows").document("${otherUid}_${currentUid}").get(Source.DEFAULT).await().exists()
                !(following || followedBy)
            } catch (_: Exception) {
                false
            }
        } ?: try {
            val targetSnap = db.collection("users").document(otherUid).get(Source.CACHE).await()
            val targetPrivacy = targetSnap.getString("accountPrivacy") ?: "PUBLIC"
            if (targetPrivacy != "PRIVATE") false
            else {
                val following = db.collection("follows").document("${currentUid}_${otherUid}").get(Source.CACHE).await().exists()
                val followedBy = db.collection("follows").document("${otherUid}_${currentUid}").get(Source.CACHE).await().exists()
                !(following || followedBy)
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getOrCreateDirectChat(otherUid: String): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid == otherUid) return Result.failure(IllegalArgumentException("Cannot message yourself."))
        val sorted = listOf(uid, otherUid).sorted()
        val chatId = "dm_${sorted[0].take(40)}_${sorted[1].take(40)}"
        return try {
            if (isBlockedOfflineSafe(uid, otherUid)) {
                return Result.failure(IllegalStateException("Messaging is unavailable because one user has blocked the other."))
            }

            val chatRef = db.collection("chats").document(chatId)
            val snap = withTimeoutOrNull(1400L) {
                try {
                    chatRef.get(Source.DEFAULT).await()
                } catch (_: Exception) {
                    null
                }
            } ?: try {
                chatRef.get(Source.CACHE).await()
            } catch (_: Exception) {
                null
            }

            if (snap == null || !snap.exists()) {
                val isRequest = requiresMessageRequest(uid, otherUid)
                val initialAdmins = if (isRequest) listOf(otherUid) else sorted
                val payload = mapOf(
                    "type" to ChatType.DIRECT.name,
                    "title" to "",
                    "memberUids" to sorted,
                    "adminUids" to initialAdmins,
                    "createdBy" to uid,
                    "lastMessageText" to "",
                    "lastMessageType" to "NONE",
                    "lastMessageSenderId" to "",
                    "typingUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val chatTask = chatRef.set(payload)
                val memberTasks = sorted.map { member ->
                    db.collection("chatMembers").document("${chatId}_${member}").set(
                        mapOf(
                            "chatId" to chatId,
                            "userId" to member,
                            "memberUids" to sorted,
                            "role" to if (initialAdmins.contains(member)) "ADMIN" else "MEMBER",
                            "unreadCount" to 0L,
                            "muted" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                withTimeoutOrNull(1600L) {
                    chatTask.await()
                    memberTasks.forEach { it.await() }
                }
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun acceptMessageRequest(chatId: String, memberUids: List<String>): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val admins = memberUids.distinct().sorted()
            db.collection("chats").document(chatId).update(
                mapOf(
                    "adminUids" to admins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            memberUids.filter { it == uid }.forEach {
                try {
                    db.collection("chatMembers").document("${chatId}_${it}").update(
                        mapOf("role" to "ADMIN", "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
                } catch (_: Exception) {}
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun declineMessageRequest(chatId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("chats").document(chatId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun createGroupChat(title: String, selectedMemberUids: List<String>): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanTitle = title.trim().take(100)
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Group name is required."))
        val members = (selectedMemberUids + uid).distinct().take(50)
        if (members.size < 2) return Result.failure(IllegalArgumentException("Select at least one other member."))

        val chatId = "grp_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        return try {
            db.collection("chats").document(chatId).set(
                mapOf(
                    "type" to ChatType.GROUP.name,
                    "title" to cleanTitle,
                    "memberUids" to members,
                    "adminUids" to listOf(uid),
                    "createdBy" to uid,
                    "lastMessageText" to "Group created",
                    "lastMessageType" to "TEXT",
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            for (member in members) {
                db.collection("chatMembers").document("${chatId}_${member}").set(
                    mapOf(
                        "chatId" to chatId,
                        "userId" to member,
                        "memberUids" to members,
                        "role" to if (member == uid) "ADMIN" else "MEMBER",
                        "unreadCount" to 0L,
                        "muted" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    fun observeLatestMessages(chatId: String, uid: String, pageSize: Int = 35): Flow<List<Message>> =
        db.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .limit(pageSize.toLong())
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                val list = snap.documents.mapNotNull { doc ->
                    doc.toObject(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(isPendingSync = doc.metadata.hasPendingWrites())
                }
                MessageMemoryCache.put(chatId, list)
                list
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, "chats/$chatId/messages")
                }
                throw error
            }

    /**
     * Silently warms Firestore local cache + MessageMemoryCache for top recent conversations
     * so tapping a chat opens messages instantaneously.
     */
    suspend fun prefetchLatestMessages(chatId: String, uid: String, pageSize: Int = 30): List<Message> {
        return try {
            val cachedSnap = try {
                db.collection("chats").document(chatId).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .limit(pageSize.toLong())
                    .get(Source.CACHE)
                    .await()
            } catch (_: Exception) {
                null
            }
            val cachedMsgs = cachedSnap?.toObjects(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
            if (cachedMsgs.isNotEmpty()) {
                MessageMemoryCache.put(chatId, cachedMsgs)
                return cachedMsgs
            }
            val netSnap = withTimeoutOrNull(2500L) {
                db.collection("chats").document(chatId).collection("messages")
                    .whereArrayContains("memberUids", uid)
                    .limit(pageSize.toLong())
                    .get(Source.DEFAULT)
                    .await()
            }
            val netMsgs = netSnap?.toObjects(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).orEmpty()
            if (netMsgs.isNotEmpty()) {
                MessageMemoryCache.put(chatId, netMsgs)
            }
            netMsgs
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun loadOlderMessages(
        chatId: String,
        uid: String,
        lastMessageId: String,
        pageSize: Int = 30
    ): Result<List<Message>> = try {
        val snap = db.collection("chats").document(chatId).collection("messages")
            .whereArrayContains("memberUids", uid)
            .orderBy(FieldPath.documentId())
            .startAfter(lastMessageId)
            .limit(pageSize.toLong())
            .get()
            .await()
        Result.success(snap.toObjects(Message::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "chats/$chatId/messages")
        Result.failure(e)
    }

    suspend fun sendMessage(
        chat: Chat,
        sender: UserProfile,
        type: MessageType,
        text: String,
        mediaData: String = "",
        mediaMimeType: String = "",
        fileName: String = "",
        mediaSizeBytes: Long = 0L,
        audioDurationMs: Long = 0L,
        waveform: List<Long> = emptyList(),
        replyTo: Message? = null,
        customReplyPreview: String = ""
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanText = text.trim().take(4000)
        if (type == MessageType.TEXT && cleanText.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }
        val msgId = newInvertedMessageId()
        return try {
            if (ChatType.safeValueOf(chat.type) == ChatType.DIRECT) {
                val otherUid = chat.memberUids.firstOrNull { it != uid }
                if (otherUid != null && isBlockedOfflineSafe(uid, otherUid)) {
                    return Result.failure(IllegalStateException("Message not sent because one user has blocked the other."))
                }
            }
            val payload = mutableMapOf<String, Any>(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to sender.displayName.ifBlank { "Connectro User" }.take(80),
                "memberUids" to chat.memberUids,
                "type" to type.name,
                "text" to cleanText,
                "deliveredTo" to listOf(uid),
                "seenBy" to listOf(uid),
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (mediaData.isNotBlank()) payload["mediaData"] = mediaData
            if (mediaMimeType.isNotBlank()) payload["mediaMimeType"] = mediaMimeType.take(120)
            if (fileName.isNotBlank()) payload["fileName"] = fileName.take(200)
            if (mediaSizeBytes > 0L) payload["mediaSizeBytes"] = mediaSizeBytes
            if (audioDurationMs > 0L) payload["audioDurationMs"] = audioDurationMs
            if (waveform.isNotEmpty()) payload["waveform"] = waveform.take(60)
            if (replyTo != null) {
                payload["replyToMessageId"] = replyTo.id
                val preview = when (MessageType.safeValueOf(replyTo.type)) {
                    MessageType.TEXT -> replyTo.text.take(120)
                    MessageType.VOICE -> "Voice message"
                    MessageType.IMAGE -> "Photo"
                    MessageType.FILE -> replyTo.fileName.ifBlank { "File" }
                    MessageType.CALL -> replyTo.text.ifBlank { "Call" }.take(120)
                }
                payload["replyToPreview"] = "${replyTo.senderName}: $preview".take(280)
            } else if (customReplyPreview.isNotBlank()) {
                payload["replyToPreview"] = customReplyPreview.trim().take(280)
            }

            // Queue message write, chat summary update, and unread increment cleanly.
            // On offline/low-bandwidth SIM data, Firestore persists these locally and syncs automatically!
            val msgTask = db.collection("chats").document(chat.id)
                .collection("messages").document(msgId)
                .set(payload)

            val previewSummary = when (type) {
                MessageType.TEXT -> cleanText.take(120)
                MessageType.VOICE -> "Voice message (${audioDurationMs / 1000}s)"
                MessageType.IMAGE -> "Sent a photo"
                MessageType.FILE -> "File: ${fileName.ifBlank { "attachment" }}".take(120)
                MessageType.CALL -> cleanText.ifBlank { "Call" }.take(120)
            }

            val chatUpdateTask = db.collection("chats").document(chat.id).update(
                mapOf(
                    "lastMessageText" to previewSummary,
                    "lastMessageType" to type.name,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val memberUpdateTasks = chat.memberUids
                .filter { it != uid }
                .map { member ->
                    db.collection("chatMembers").document("${chat.id}_${member}").update(
                        mapOf(
                            "unreadCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

            withTimeoutOrNull(1400L) {
                msgTask.await()
                chatUpdateTask.await()
                memberUpdateTasks.forEach { task ->
                    try {
                        task.await()
                    } catch (_: Exception) {}
                }
                true
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/${chat.id}/messages/$msgId")
            Result.failure(e)
        }
    }

    suspend fun markChatSeen(
        chatId: String,
        messages: List<Message>,
        currentUnreadCount: Long? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val unseen = messages.filter {
            !it.isPendingSync &&
                it.senderId != uid &&
                !it.seenBy.contains(uid) &&
                !markedSeenMsgIds.contains(it.id)
        }.take(15)
        val now = System.currentTimeMillis()
        val lastMemberWrite = lastMemberReadWriteMs[chatId] ?: 0L
        val shouldResetUnread = unseen.isNotEmpty() ||
            (currentUnreadCount != null && currentUnreadCount > 0L) ||
            (currentUnreadCount == null && now - lastMemberWrite > 5L * 60L * 1000L)

        if (!shouldResetUnread && unseen.isEmpty()) {
            return Result.success(Unit)
        }

        return try {
            val tasks = ArrayList<com.google.android.gms.tasks.Task<*>>(unseen.size + 1)
            if (shouldResetUnread) {
                lastMemberReadWriteMs[chatId] = now
                tasks.add(
                    db.collection("chatMembers").document("${chatId}_${uid}").update(
                        mapOf(
                            "unreadCount" to 0L,
                            "lastReadAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }
            unseen.forEach { msg ->
                markedSeenMsgIds.add(msg.id)
                tasks.add(
                    db.collection("chats").document(chatId).collection("messages").document(msg.id).update(
                        mapOf(
                            "deliveredTo" to FieldValue.arrayUnion(uid),
                            "seenBy" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                )
            }
            if (tasks.isNotEmpty()) {
                withTimeoutOrNull(1200L) {
                    com.google.android.gms.tasks.Tasks.whenAllComplete(tasks).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun setTyping(chatId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "typingUids" to if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {}
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> = try {
        requireUserId()
        db.collection("chats").document(chatId).collection("messages").document(messageId).update(
            mapOf(
                "deleted" to true,
                "text" to "Message deleted",
                "mediaData" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
        Result.failure(e)
    }

    suspend fun toggleMessageReaction(
        chatId: String,
        messageId: String,
        currentReactions: Map<String, String>,
        emoji: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        val existingEmoji = currentReactions[uid]
        val nextValue: Any = if (existingEmoji == emoji) FieldValue.delete() else emoji
        db.collection("chats").document(chatId).collection("messages").document(messageId).update(
            mapOf(
                "reactions.$uid" to nextValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
        Result.failure(e)
    }

    suspend fun setChatMuted(
        chatId: String,
        memberUids: List<String>,
        muted: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val docRef = db.collection("chatMembers").document("${chatId}_${uid}")
        return try {
            withTimeoutOrNull(1400L) {
                try {
                    docRef.update(
                        mapOf(
                            "muted" to muted,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                        val safeMembers = (memberUids + uid).filter { it.isNotBlank() }.distinct()
                        if (safeMembers.size < 2) throw e
                        docRef.set(
                            mapOf(
                                "chatId" to chatId,
                                "userId" to uid,
                                "memberUids" to safeMembers,
                                "role" to "MEMBER",
                                "unreadCount" to 0L,
                                "muted" to muted,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        throw e
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chatMembers/${chatId}_${uid}")
            Result.failure(e)
        }
    }

    suspend fun updateChatTheme(chatId: String, themeId: String): Result<Unit> = try {
        requireUserId()
        val safeTheme = themeId.trim().lowercase().take(32).ifBlank { "classic" }
        withTimeoutOrNull(1400L) {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "themeId" to safeTheme,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
        Result.failure(e)
    }

    suspend fun updateQuickEmoji(chatId: String, emoji: String): Result<Unit> = try {
        requireUserId()
        val safeEmoji = emoji.trim().take(12).ifBlank { "👍" }
        withTimeoutOrNull(1400L) {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "quickEmoji" to safeEmoji,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
        Result.failure(e)
    }

    suspend fun updateChatNickname(
        chatId: String,
        targetUid: String,
        nickname: String
    ): Result<Unit> = try {
        requireUserId()
        val clean = nickname.trim().take(40)
        val value: Any = if (clean.isEmpty()) FieldValue.delete() else clean
        withTimeoutOrNull(1400L) {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "nicknames.$targetUid" to value,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
        Result.failure(e)
    }

    suspend fun editMessage(
        chatId: String,
        messageId: String,
        newText: String,
        updateChatPreview: Boolean = false
    ): Result<Unit> = try {
        requireUserId()
        val clean = newText.trim().take(4000)
        require(clean.isNotBlank()) { "Message cannot be empty" }
        withTimeoutOrNull(1400L) {
            db.collection("chats").document(chatId).collection("messages").document(messageId).update(
                mapOf(
                    "text" to clean,
                    "edited" to true,
                    "editedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (updateChatPreview) {
                db.collection("chats").document(chatId).update(
                    mapOf(
                        "lastMessageText" to clean.take(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
        Result.failure(e)
    }

    suspend fun reportUser(
        reportedUid: String,
        reportedUsername: String,
        reason: String,
        details: String,
        chatId: String = "",
        messageId: String = ""
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val reportId = "rep_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
        return try {
            val payload = mutableMapOf<String, Any>(
                "reporterUid" to uid,
                "reportedUid" to reportedUid,
                "reportedUsername" to reportedUsername.take(30),
                "reason" to reason.trim().take(100),
                "details" to details.trim().take(500),
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (chatId.isNotBlank()) payload["chatId"] = chatId
            if (messageId.isNotBlank()) payload["messageId"] = messageId
            db.collection("userReports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "userReports/$reportId")
            Result.failure(e)
        }
    }

    suspend fun sendStoryReply(
        story: com.example.model.Story,
        sender: UserProfile,
        replyText: String
    ): Result<String> {
        val clean = replyText.trim().take(4000)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Reply cannot be empty."))
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val chatIdRes = getOrCreateDirectChat(story.userId)
        val chatId = chatIdRes.getOrElse { return Result.failure(it) }
        val chatSnap = try {
            db.collection("chats").document(chatId).get().await()
        } catch (_: Exception) {
            null
        }
        val chat = chatSnap?.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: Chat(
                id = chatId,
                type = ChatType.DIRECT.name,
                memberUids = listOf(uid, story.userId).distinct().sorted(),
                adminUids = listOf(uid, story.userId).distinct().sorted(),
                createdBy = uid
            )
        val storyLabel = if (story.caption.isNotBlank()) {
            "Story reply (${story.authorName}): ${story.caption.take(90)}"
        } else {
            "Replied to ${story.authorName}'s story"
        }
        return sendMessage(
            chat = chat,
            sender = sender,
            type = MessageType.TEXT,
            text = clean,
            customReplyPreview = storyLabel
        ).map { chatId }
    }

    suspend fun logCallToInbox(
        callId: String,
        chatId: String,
        peerUid: String,
        isVideo: Boolean,
        callStatus: CallStatus,
        callDurationSec: Long,
        ringDurationSec: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (callId.isBlank() || peerUid.isBlank()) return Result.success(Unit)
        if (!loggedCallIds.add(callId)) return Result.success(Unit)

        return try {
            val sorted = listOf(uid, peerUid).distinct().sorted()
            val directId = "dm_${sorted[0].take(40)}_${sorted[1].take(40)}"
            val resolvedChatId = chatId.ifBlank { directId }
            val chatRef = db.collection("chats").document(resolvedChatId)
            var chatSnap = withTimeoutOrNull(1000L) {
                try { chatRef.get(Source.DEFAULT).await() } catch (_: Exception) { null }
            }
            if (chatSnap == null || !chatSnap.exists()) {
                if (resolvedChatId == directId) {
                    getOrCreateDirectChat(peerUid)
                    chatSnap = withTimeoutOrNull(900L) {
                        try { chatRef.get(Source.DEFAULT).await() } catch (_: Exception) { null }
                    }
                } else {
                    val ensuredDirect = getOrCreateDirectChat(peerUid).getOrNull() ?: return Result.success(Unit)
                    chatSnap = withTimeoutOrNull(900L) {
                        try { db.collection("chats").document(ensuredDirect).get(Source.DEFAULT).await() } catch (_: Exception) { null }
                    }
                }
            }
            val finalChatId = chatSnap?.id ?: resolvedChatId
            val memberUids = (chatSnap?.get("memberUids") as? List<*>)
                ?.mapNotNull { it as? String }
                ?.takeIf { it.size >= 2 }
                ?: sorted
            if (!memberUids.contains(uid)) return Result.success(Unit)

            val myName = try {
                val uSnap = db.collection("users").document(uid).get(Source.CACHE).await()
                uSnap.getString("displayName")?.takeIf { it.isNotBlank() }
            } catch (_: Exception) {
                null
            } ?: auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Connectro User"

            val safeDuration = callDurationSec.coerceIn(0L, 86_400L)
            val safeRing = ringDurationSec.coerceIn(0L, 3_600L)
            val kindLabel = if (isVideo) "Video call" else "Voice call"
            val summaryText = when {
                callStatus == CallStatus.ENDED && safeDuration > 0L ->
                    "$kindLabel • ${formatCallDurationShort(safeDuration)}"
                callStatus == CallStatus.DECLINED ->
                    if (isVideo) "Declined video call" else "Declined voice call"
                callStatus == CallStatus.MISSED ->
                    if (safeRing > 0L) {
                        "${if (isVideo) "Missed video call" else "Missed voice call"} • Rang ${formatCallDurationShort(safeRing)}"
                    } else {
                        if (isVideo) "Missed video call" else "Missed voice call"
                    }
                else ->
                    if (safeRing > 0L) {
                        "${if (isVideo) "Canceled video call" else "Canceled voice call"} • Rang ${formatCallDurationShort(safeRing)}"
                    } else {
                        if (isVideo) "Canceled video call" else "Canceled voice call"
                    }
            }.take(300)

            val callStartMs = callId.split("_").getOrNull(1)?.toLongOrNull() ?: System.currentTimeMillis()
            val elapsedSec = if (safeDuration > 0L) safeDuration else safeRing
            val eventMs = callStartMs + (elapsedSec * 1000L)
            val invTs = (9_999_999_999_999L - eventMs).coerceAtLeast(0L).toString().padStart(13, '0')
            val cleanSuffix = callId.replace(Regex("[^a-zA-Z0-9_]"), "").take(36)
            val msgId = "${invTs}_call_${cleanSuffix}"

            val payload = mapOf<String, Any>(
                "chatId" to finalChatId,
                "senderId" to uid,
                "senderName" to myName.take(80),
                "memberUids" to memberUids,
                "type" to MessageType.CALL.name,
                "text" to summaryText,
                "callId" to callId.take(128),
                "callStatus" to callStatus.name,
                "isVideo" to isVideo,
                "callDurationSec" to safeDuration,
                "ringDurationSec" to safeRing,
                "deliveredTo" to listOf(uid),
                "seenBy" to listOf(uid),
                "deleted" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            db.collection("chats").document(finalChatId)
                .collection("messages").document(msgId)
                .set(payload)
                .await()

            db.collection("chats").document(finalChatId).update(
                mapOf(
                    "lastMessageText" to summaryText,
                    "lastMessageType" to MessageType.CALL.name,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loggedCallIds.remove(callId)
            Result.failure(e)
        }
    }

    fun observeCallHistory(uid: String, limitCount: Int = 50): Flow<List<VoiceCall>> =
        db.collection("calls")
            .whereArrayContains("memberUids", uid)
            .limit(limitCount.toLong())
            .snapshots()
            .map { snap ->
                snap.toObjects(VoiceCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.callId.isNotBlank() || it.id.isNotBlank() }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
}
