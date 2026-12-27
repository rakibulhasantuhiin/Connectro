package com.example.data

import com.example.model.ChatType
import com.example.model.FeedPost
import com.example.model.Message
import com.example.model.MessageType
import com.example.model.SavedMessage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SavedMessagesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in to manage Saved Messages.")

    private fun userSavedCollection(uid: String) =
        db.collection("users").document(uid).collection("savedMessages")

    fun observeSavedMessages(uid: String, limitCount: Long = 100L): Flow<List<SavedMessage>> =
        userSavedCollection(uid)
            .limit(limitCount.coerceIn(1L, 150L))
            .snapshots()
            .map { snap ->
                snap.toObjects(SavedMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending {
                        (it.savedAt ?: it.messageCreatedAt)?.toDate()?.time ?: 0L
                    }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, "users/$uid/savedMessages")
                }
                throw error
            }

    /**
     * Toggles bookmark state atomically inside a Firestore transaction.
     * Returns Result.success(true) if saved, or Result.success(false) if removed.
     */
    suspend fun toggleBookmark(
        message: Message,
        chatTitle: String,
        chatType: ChatType
    ): Result<Boolean> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val chatId = message.chatId.trim()
        val messageId = message.id.trim()
        if (chatId.isBlank() || messageId.isBlank()) {
            return Result.failure(IllegalArgumentException("Message cannot be bookmarked yet."))
        }
        if (message.deleted) {
            return Result.failure(IllegalArgumentException("Deleted messages cannot be saved."))
        }
        val bookmarkId = bookmarkIdFor(chatId, messageId)
        val docRef = userSavedCollection(uid).document(bookmarkId)
        val path = "users/$uid/savedMessages/$bookmarkId"
        return try {
            val savedNow = db.runTransaction { tx ->
                val existing = tx.get(docRef)
                if (existing.exists()) {
                    tx.delete(docRef)
                    false
                } else {
                    val safeChatType = if (chatType == ChatType.GROUP) ChatType.GROUP.name else ChatType.DIRECT.name
                    val safeType = MessageType.safeValueOf(message.type).name
                    val payload = hashMapOf<String, Any>(
                        "userId" to uid,
                        "chatId" to chatId.take(128),
                        "chatTitle" to chatTitle.trim().ifBlank { "Chat" }.take(120),
                        "chatType" to safeChatType,
                        "messageId" to messageId.take(128),
                        "senderId" to message.senderId.trim().ifBlank { uid }.take(128),
                        "senderName" to message.senderName.trim().take(80),
                        "type" to safeType,
                        "text" to message.text.take(4000),
                        "savedAt" to FieldValue.serverTimestamp()
                    )
                    if (message.mediaData.isNotBlank() && message.mediaData.length <= 820_000) {
                        payload["mediaData"] = message.mediaData
                    }
                    if (message.fileName.isNotBlank()) {
                        payload["fileName"] = message.fileName.take(200)
                    }
                    if (message.audioDurationMs > 0L) {
                        payload["audioDurationMs"] = message.audioDurationMs.coerceIn(0L, 300_000L)
                    }
                    val msgTs = message.createdAt
                    if (!message.isPendingSync && msgTs != null &&
                        msgTs.toDate().time <= System.currentTimeMillis() - 1000L
                    ) {
                        payload["messageCreatedAt"] = msgTs
                    }
                    tx.set(docRef, payload)
                    true
                }
            }.await()
            Result.success(savedNow)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(Exception(unwrapFirestoreMessage(e, "Failed to update Saved Messages.")))
        }
    }

    /**
     * Toggles bookmark state for any Feed post (own or another user's public post).
     * Returns Result.success(true) if saved, or Result.success(false) if removed.
     */
    suspend fun togglePostBookmark(post: FeedPost): Result<Boolean> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val postId = post.id.trim()
        if (postId.isBlank()) {
            return Result.failure(IllegalArgumentException("Post cannot be bookmarked right now."))
        }
        val bookmarkId = postBookmarkIdFor(postId)
        val docRef = userSavedCollection(uid).document(bookmarkId)
        val path = "users/$uid/savedMessages/$bookmarkId"
        return try {
            val savedNow = db.runTransaction { tx ->
                val existing = tx.get(docRef)
                if (existing.exists()) {
                    tx.delete(docRef)
                    false
                } else {
                    val payload = hashMapOf<String, Any>(
                        "userId" to uid,
                        "chatId" to FEED_CHAT_ID,
                        "chatTitle" to "Home Feed",
                        "chatType" to "FEED",
                        "messageId" to postId.take(128),
                        "senderId" to post.authorUid.trim().ifBlank { uid }.take(128),
                        "senderName" to post.authorName.trim().ifBlank { "Connectro User" }.take(80),
                        "type" to "POST",
                        "text" to post.text.take(4000),
                        "savedAt" to FieldValue.serverTimestamp()
                    )
                    if (post.mediaData.isNotBlank() && post.mediaData.length <= 820_000) {
                        payload["mediaData"] = post.mediaData
                    }
                    if (post.moodTag.isNotBlank()) {
                        payload["fileName"] = post.moodTag.take(200)
                    } else if (post.location.isNotBlank()) {
                        payload["fileName"] = post.location.take(200)
                    }
                    val postTs = post.createdAt
                    if (postTs != null && postTs.toDate().time <= System.currentTimeMillis() - 1000L) {
                        payload["messageCreatedAt"] = postTs
                    }
                    tx.set(docRef, payload)
                    true
                }
            }.await()
            Result.success(savedNow)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(Exception(unwrapFirestoreMessage(e, "Failed to update Saved items.")))
        }
    }

    suspend fun removeSavedMessage(bookmarkId: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanId = bookmarkId.trim()
        if (cleanId.isBlank()) return Result.success(Unit)
        val path = "users/$uid/savedMessages/$cleanId"
        return try {
            userSavedCollection(uid).document(cleanId).delete().await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(Exception(unwrapFirestoreMessage(e, "Failed to remove saved item.")))
        }
    }

    companion object {
        const val FEED_CHAT_ID = "feed"
        fun bookmarkIdFor(chatId: String, messageId: String): String = "${chatId}_${messageId}"
        fun postBookmarkIdFor(postId: String): String = "${FEED_CHAT_ID}_${postId}"
    }
}
