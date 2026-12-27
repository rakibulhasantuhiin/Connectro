package com.example.data

import com.example.model.FeedPost
import com.example.model.PostComment
import com.example.model.PostReaction
import com.example.model.PostReactionType
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FeedRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to use the Connectro feed.")

    fun observePublicPosts(uid: String, limitCount: Long = 25L): Flow<List<FeedPost>> =
        db.collection("posts")
            .whereEqualTo("visibility", "PUBLIC")
            .limit(limitCount.coerceIn(10L, 120L))
            .snapshots()
            .map { snap ->
                snap.toObjects(FeedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(fe ?: error, OperationType.LIST, "posts")
                }
                throw error
            }

    fun observePostsByAuthor(authorUid: String, limitCount: Long = 50L): Flow<List<FeedPost>> =
        db.collection("posts")
            .whereEqualTo("visibility", "PUBLIC")
            .whereEqualTo("authorUid", authorUid)
            .limit(limitCount.coerceIn(1L, 100L))
            .snapshots()
            .map { snap ->
                snap.toObjects(FeedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                handleFirestoreError(fe ?: error, OperationType.LIST, "posts")
                throw error
            }

    fun observePostById(postId: String): Flow<FeedPost?> =
        db.collection("posts")
            .document(postId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(FeedPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                handleFirestoreError(fe ?: error, OperationType.GET, "posts/$postId")
                throw error
            }

    suspend fun createPost(
        author: UserProfile,
        text: String,
        mediaData: String = "",
        moodTag: String = "",
        feeling: String = "",
        location: String = "",
        cardTheme: String = ""
    ): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanText = text.trim().take(1000)
        val cleanMedia = mediaData.take(820_000)
        val cleanMood = moodTag.trim().take(24)
        val cleanFeeling = feeling.trim().take(40)
        val cleanLocation = location.trim().take(80)
        val cleanCardTheme = if (cleanMedia.isBlank()) cardTheme.trim().take(24) else ""
        if (cleanText.isEmpty() && cleanMedia.isEmpty()) {
            return Result.failure(IllegalArgumentException("Write something or attach a photo to post."))
        }
        val postId = "post_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        return try {
            val payload = mutableMapOf<String, Any>(
                "authorUid" to uid,
                "authorName" to author.displayName.ifBlank { "Connectro User" }.take(80),
                "authorUsername" to author.username.take(30),
                "authorVerified" to author.verified,
                "text" to cleanText,
                "visibility" to "PUBLIC",
                "reactionsCount" to 0L,
                "reactionCounts" to emptyMap<String, Long>(),
                "commentsCount" to 0L,
                "sharesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (author.avatarData.isNotBlank()) {
                payload["authorAvatar"] = author.avatarData.take(550_000)
            }
            if (cleanMedia.isNotBlank()) {
                payload["mediaData"] = cleanMedia
            }
            if (cleanMood.isNotBlank()) {
                payload["moodTag"] = cleanMood
            }
            if (cleanFeeling.isNotBlank()) {
                payload["feeling"] = cleanFeeling
            }
            if (cleanLocation.isNotBlank()) {
                payload["location"] = cleanLocation
            }
            if (cleanCardTheme.isNotBlank()) {
                payload["cardTheme"] = cleanCardTheme
            }
            db.collection("posts").document(postId).set(payload).await()
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts/$postId")
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> = try {
        requireUserId()
        db.collection("posts").document(postId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "posts/$postId")
        Result.failure(e)
    }

    suspend fun getMyReaction(postId: String, uid: String): PostReactionType? {
        if (postId.isBlank() || uid.isBlank()) return null
        val ref = db.collection("posts").document(postId)
            .collection("reactions").document(uid)
        val cached = try {
            val snap = ref.get(Source.CACHE).await()
            if (snap.exists()) return PostReactionType.safeValueOf(snap.getString("type"))
            false
        } catch (_: Exception) {
            false
        }
        return if (cached) null else try {
            val snap = ref.get().await()
            if (!snap.exists()) null else PostReactionType.safeValueOf(snap.getString("type"))
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Atomically creates, switches, or removes the current user's single reaction on a post.
     * Deterministic doc ID = userId guarantees one user can NEVER be counted twice.
     */
    suspend fun toggleOrSetReaction(
        post: FeedPost,
        reactor: UserProfile,
        requestedType: PostReactionType,
        forceSetWithoutToggleOff: Boolean = false
    ): Result<PostReactionType?> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val postRef = db.collection("posts").document(post.id)
        val reactionRef = postRef.collection("reactions").document(uid)

        return try {
            var isNewReaction = false
            val finalType: PostReactionType? = db.runTransaction { tx ->
                val postSnap = tx.get(postRef)
                if (!postSnap.exists()) {
                    throw IllegalStateException("This post is no longer available.")
                }
                val reactionSnap = tx.get(reactionRef)
                val existingRaw = if (reactionSnap.exists()) reactionSnap.getString("type") else null
                val existingType = PostReactionType.safeValueOf(existingRaw)

                val currentTotal = (postSnap.get("reactionsCount") as? Number)?.toLong() ?: 0L
                val rawMap = postSnap.get("reactionCounts") as? Map<*, *>
                val nextCounts = mutableMapOf<String, Long>()
                rawMap?.forEach { (k, v) ->
                    val key = k as? String ?: return@forEach
                    val num = (v as? Number)?.toLong() ?: 0L
                    if (num > 0L && PostReactionType.safeValueOf(key) != null) {
                        nextCounts[key] = num
                    }
                }

                val resultType: PostReactionType?
                val totalDelta: Long
                when {
                    existingType == requestedType && forceSetWithoutToggleOff -> {
                        return@runTransaction existingType
                    }
                    existingType == requestedType -> {
                        tx.delete(reactionRef)
                        val decremented = ((nextCounts[requestedType.name] ?: 1L) - 1L).coerceAtLeast(0L)
                        if (decremented == 0L) nextCounts.remove(requestedType.name)
                        else nextCounts[requestedType.name] = decremented
                        totalDelta = -1L
                        resultType = null
                    }
                    existingType != null -> {
                        val updates = mutableMapOf<String, Any>(
                            "userName" to reactor.displayName.ifBlank { "Connectro User" }.take(80),
                            "userUsername" to reactor.username.take(30),
                            "type" to requestedType.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (reactor.avatarData.isNotBlank()) {
                            updates["userAvatar"] = reactor.avatarData.take(550_000)
                        }
                        tx.update(reactionRef, updates)
                        val decOld = ((nextCounts[existingType.name] ?: 1L) - 1L).coerceAtLeast(0L)
                        if (decOld == 0L) nextCounts.remove(existingType.name)
                        else nextCounts[existingType.name] = decOld
                        nextCounts[requestedType.name] = (nextCounts[requestedType.name] ?: 0L) + 1L
                        totalDelta = 0L
                        resultType = requestedType
                    }
                    else -> {
                        isNewReaction = true
                        val payload = mutableMapOf<String, Any>(
                            "postId" to post.id,
                            "userId" to uid,
                            "userName" to reactor.displayName.ifBlank { "Connectro User" }.take(80),
                            "userUsername" to reactor.username.take(30),
                            "type" to requestedType.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (reactor.avatarData.isNotBlank()) {
                            payload["userAvatar"] = reactor.avatarData.take(550_000)
                        }
                        tx.set(reactionRef, payload)
                        nextCounts[requestedType.name] = (nextCounts[requestedType.name] ?: 0L) + 1L
                        totalDelta = 1L
                        resultType = requestedType
                    }
                }

                val updatedTotal = (currentTotal + totalDelta).coerceAtLeast(0L)
                tx.update(
                    postRef,
                    mapOf(
                        "reactionsCount" to updatedTotal,
                        "reactionCounts" to nextCounts,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                resultType
            }.await()

            if (isNewReaction && finalType != null && post.authorUid.isNotBlank() && post.authorUid != uid) {
                sendPostNotification(
                    recipientUid = post.authorUid,
                    actor = reactor,
                    type = "POST_REACTION",
                    title = "${reactor.displayName.ifBlank { "Someone" }} reacted ${finalType.emoji}",
                    body = "Reacted ${finalType.label} to your post",
                    postId = post.id
                )
            }
            Result.success(finalType)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/${post.id}/reactions/$uid")
            Result.failure(e)
        }
    }

    fun observePostReactions(postId: String): Flow<List<PostReaction>> =
        db.collection("posts").document(postId)
            .collection("reactions")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(PostReaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                handleFirestoreError(fe ?: error, OperationType.LIST, "posts/$postId/reactions")
                throw error
            }

    fun observePostComments(postId: String): Flow<List<PostComment>> =
        db.collection("posts").document(postId)
            .collection("comments")
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                handleFirestoreError(fe ?: error, OperationType.LIST, "posts/$postId/comments")
                throw error
            }

    /**
     * Deterministic doc ID = userId guarantees each user can post at most ONE comment
     * per post (editing updates the existing comment without double-counting).
     */
    suspend fun upsertComment(
        post: FeedPost,
        author: UserProfile,
        text: String
    ): Result<Boolean> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanText = text.trim().take(500)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please write a comment."))
        }
        val postRef = db.collection("posts").document(post.id)
        val commentRef = postRef.collection("comments").document(uid)

        return try {
            val isNew = db.runTransaction { tx ->
                val postSnap = tx.get(postRef)
                if (!postSnap.exists()) {
                    throw IllegalStateException("This post is no longer available.")
                }
                val commentSnap = tx.get(commentRef)
                if (commentSnap.exists()) {
                    val updates = mutableMapOf<String, Any>(
                        "text" to cleanText,
                        "userName" to author.displayName.ifBlank { "Connectro User" }.take(80),
                        "userUsername" to author.username.take(30),
                        "userVerified" to author.verified,
                        "edited" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (author.avatarData.isNotBlank()) {
                        updates["userAvatar"] = author.avatarData.take(550_000)
                    }
                    tx.update(commentRef, updates)
                    false
                } else {
                    val payload = mutableMapOf<String, Any>(
                        "postId" to post.id,
                        "userId" to uid,
                        "userName" to author.displayName.ifBlank { "Connectro User" }.take(80),
                        "userUsername" to author.username.take(30),
                        "userVerified" to author.verified,
                        "text" to cleanText,
                        "edited" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (author.avatarData.isNotBlank()) {
                        payload["userAvatar"] = author.avatarData.take(550_000)
                    }
                    tx.set(commentRef, payload)
                    val currentCount = (postSnap.get("commentsCount") as? Number)?.toLong() ?: 0L
                    tx.update(
                        postRef,
                        mapOf(
                            "commentsCount" to (currentCount + 1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()

            if (isNew && post.authorUid.isNotBlank() && post.authorUid != uid) {
                sendPostNotification(
                    recipientUid = post.authorUid,
                    actor = author,
                    type = "POST_COMMENT",
                    title = "${author.displayName.ifBlank { "Someone" }} commented",
                    body = cleanText.take(120),
                    postId = post.id
                )
            }
            Result.success(isNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/${post.id}/comments/$uid")
            Result.failure(e)
        }
    }

    suspend fun deleteComment(postId: String, commentOwnerUid: String): Result<Unit> {
        try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val postRef = db.collection("posts").document(postId)
        val commentRef = postRef.collection("comments").document(commentOwnerUid)
        return try {
            db.runTransaction { tx ->
                val postSnap = tx.get(postRef)
                val commentSnap = tx.get(commentRef)
                if (!commentSnap.exists()) return@runTransaction
                tx.delete(commentRef)
                if (postSnap.exists()) {
                    val currentCount = (postSnap.get("commentsCount") as? Number)?.toLong() ?: 0L
                    tx.update(
                        postRef,
                        mapOf(
                            "commentsCount" to (currentCount - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "posts/$postId/comments/$commentOwnerUid")
            Result.failure(e)
        }
    }

    suspend fun incrementShareCount(postId: String): Result<Unit> = try {
        requireUserId()
        db.collection("posts").document(postId).update(
            mapOf(
                "sharesCount" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "posts/$postId")
        Result.failure(e)
    }

    private suspend fun sendPostNotification(
        recipientUid: String,
        actor: UserProfile,
        type: String,
        title: String,
        body: String,
        postId: String
    ) {
        try {
            val uid = auth.currentUser?.uid ?: return
            val notifId = "ntf_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
            val payload = mutableMapOf<String, Any>(
                "userId" to recipientUid,
                "actorUid" to uid,
                "actorName" to actor.displayName.ifBlank { "Connectro User" }.take(80),
                "type" to type,
                "title" to title.take(100),
                "body" to body.ifBlank { "New activity" }.take(300),
                "targetId" to postId.take(128),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (actor.avatarData.isNotBlank()) {
                payload["actorAvatar"] = actor.avatarData.take(550_000)
            }
            db.collection("notifications").document(notifId).set(payload).await()
        } catch (_: Exception) {}
    }
}
