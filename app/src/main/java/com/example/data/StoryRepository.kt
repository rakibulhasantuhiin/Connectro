package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Follow
import com.example.model.Story
import com.example.model.StoryFeedItem
import com.example.model.StoryMediaType
import com.example.model.StoryReaction
import com.example.model.StoryReactionType
import com.example.model.StoryView
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class StoryRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private val viewedStoryKeys = ConcurrentHashMap.newKeySet<String>()
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing stories.")

    fun observePublicStories(uid: String): Flow<List<Story>> =
        db.collection("stories")
            .whereEqualTo("visibility", "PUBLIC")
            .limit(40)
            .snapshots()
            .map { snap ->
                val now = Date()
                snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { (it.expiresAt?.toDate()?.after(now)) == true }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "stories")
                throw error
            }

    fun observeOwnStories(uid: String): Flow<List<Story>> =
        db.collection("stories")
            .whereEqualTo("userId", uid)
            .limit(40)
            .snapshots()
            .map { snap ->
                val now = Date()
                snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { (it.expiresAt?.toDate()?.after(now)) == true }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "stories")
                throw error
            }

    suspend fun loadFollowedPrivateStories(uid: String): Result<List<Story>> = try {
        val now = Date()
        val feedSnap = db.collection("storyFeed").document(uid).collection("items")
            .limit(40)
            .get()
            .await()
        val items = feedSnap.toObjects(StoryFeedItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val stories = mutableListOf<Story>()
        for (item in items) {
            val exp = item.expiresAt?.toDate()
            if (exp == null || !exp.after(now)) {
                try {
                    db.collection("storyFeed").document(uid).collection("items").document(item.id).delete().await()
                } catch (_: Exception) {}
                continue
            }
            try {
                val storySnap = db.collection("stories").document(item.storyId).get().await()
                val story = storySnap.toObject(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (story != null && (story.expiresAt?.toDate()?.after(now) == true)) {
                    stories.add(story)
                }
            } catch (_: Exception) {}
        }
        Result.success(stories.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "storyFeed/$uid/items")
        Result.failure(e)
    }

    suspend fun createStory(
        author: UserProfile,
        mediaType: StoryMediaType,
        mediaData: String,
        caption: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (mediaData.isBlank()) return Result.failure(IllegalArgumentException("Please select story media."))
        val storyId = "st_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val visibility = if (author.isPrivateAccount()) "FOLLOWERS" else "PUBLIC"
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))

        return try {
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "authorName" to author.displayName.ifBlank { "Connectro User" }.take(80),
                "authorUsername" to author.username.take(30),
                "authorVerified" to author.verified,
                "mediaType" to mediaType.name,
                "mediaData" to mediaData.take(820_000),
                "caption" to caption.trim().take(300),
                "visibility" to visibility,
                "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to expiresAt
            )
            if (author.avatarData.isNotBlank()) {
                payload["authorAvatar"] = author.avatarData.take(160_000)
            }
            db.collection("stories").document(storyId).set(payload).await()

            // Fan out to approved followers if account is private
            if (visibility == "FOLLOWERS") {
                val followersSnap = db.collection("follows")
                    .whereEqualTo("followingId", uid)
                    .limit(100)
                    .get()
                    .await()
                val followerIds = followersSnap.toObjects(Follow::class.java).map { it.followerId }.distinct()
                for (followerId in followerIds) {
                    try {
                        db.collection("storyFeed").document(followerId)
                            .collection("items").document(storyId)
                            .set(
                                mapOf(
                                    "storyId" to storyId,
                                    "authorId" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "expiresAt" to expiresAt
                                )
                            ).await()
                    } catch (_: Exception) {}
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "stories/$storyId")
            Result.failure(e)
        }
    }

    suspend fun recordStoryView(story: Story, viewer: UserProfile) {
        val uid = auth.currentUser?.uid ?: return
        if (story.userId == uid) return
        val viewId = "${story.id}_${uid}"
        if (!viewedStoryKeys.add(viewId)) return
        try {
            val payload = mutableMapOf<String, Any>(
                "storyId" to story.id,
                "storyOwnerId" to story.userId,
                "viewerId" to uid,
                "viewerName" to viewer.displayName.ifBlank { "Connectro User" }.take(80),
                "viewerUsername" to viewer.username.take(30),
                "viewedAt" to FieldValue.serverTimestamp()
            )
            if (viewer.avatarData.isNotBlank()) {
                payload["viewerAvatar"] = viewer.avatarData.take(160_000)
            }
            db.collection("storyViews").document(viewId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            viewedStoryKeys.remove(viewId)
        }
    }

    suspend fun getStoryViewers(storyId: String): Result<List<StoryView>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection("storyViews")
                .whereEqualTo("storyOwnerId", uid)
                .limit(200)
                .get()
                .await()
            val viewers = snap.toObjects(StoryView::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.storyId == storyId }
                .sortedByDescending { it.viewedAt?.toDate()?.time ?: 0L }
            Result.success(viewers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "storyViews")
            Result.failure(e)
        }
    }

    suspend fun getMyStoryReaction(storyId: String): StoryReactionType? {
        val uid = auth.currentUser?.uid ?: return null
        return try {
            val snap = db.collection("storyReactions").document("${storyId}_$uid").get().await()
            if (!snap.exists()) null else StoryReactionType.safeValueOf(snap.getString("reactionType"))
        } catch (_: Exception) {
            null
        }
    }

    suspend fun reactToStory(
        story: Story,
        reactor: UserProfile,
        reactionType: StoryReactionType
    ): Result<StoryReactionType?> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (story.id.isBlank() || story.userId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid story."))
        }
        val docId = "${story.id}_$uid"
        val ref = db.collection("storyReactions").document(docId)
        return try {
            val existing = ref.get().await()
            if (existing.exists()) {
                val currentType = StoryReactionType.safeValueOf(existing.getString("reactionType"))
                if (currentType == reactionType) {
                    ref.delete().await()
                    return Result.success(null)
                }
                val updates = mutableMapOf<String, Any>(
                    "reactorName" to reactor.displayName.ifBlank { "Connectro User" }.take(80),
                    "reactorUsername" to reactor.username.take(30),
                    "reactionType" to reactionType.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (reactor.avatarData.isNotBlank()) {
                    updates["reactorAvatar"] = reactor.avatarData.take(160_000)
                }
                ref.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "storyId" to story.id,
                    "storyOwnerId" to story.userId,
                    "reactorUid" to uid,
                    "reactorName" to reactor.displayName.ifBlank { "Connectro User" }.take(80),
                    "reactorUsername" to reactor.username.take(30),
                    "reactionType" to reactionType.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (reactor.avatarData.isNotBlank()) {
                    payload["reactorAvatar"] = reactor.avatarData.take(160_000)
                }
                ref.set(payload).await()
            }

            if (story.userId != uid) {
                try {
                    val notifId = "ntf_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
                    val notifPayload = mutableMapOf<String, Any>(
                        "userId" to story.userId,
                        "actorUid" to uid,
                        "actorName" to reactor.displayName.ifBlank { "Connectro User" }.take(80),
                        "type" to "STORY_REACTION",
                        "title" to "${reactor.displayName.ifBlank { "Someone" }} reacted ${reactionType.emoji}",
                        "body" to "Reacted ${reactionType.label} to your story",
                        "targetId" to uid,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    if (reactor.avatarData.isNotBlank()) {
                        notifPayload["actorAvatar"] = reactor.avatarData.take(160_000)
                    }
                    db.collection("notifications").document(notifId).set(notifPayload).await()
                } catch (_: Exception) {}
            }
            Result.success(reactionType)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "storyReactions/$docId")
            Result.failure(e)
        }
    }

    suspend fun getStoryReactions(storyId: String): Result<List<StoryReaction>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection("storyReactions")
                .whereEqualTo("storyOwnerId", uid)
                .limit(200)
                .get()
                .await()
            val list = snap.toObjects(StoryReaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.storyId == storyId }
                .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "storyReactions")
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> = try {
        requireUserId()
        db.collection("stories").document(storyId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "stories/$storyId")
        Result.failure(e)
    }

    suspend fun cleanupExpiredOwnStories(uid: String) {
        try {
            val now = Date()
            val snap = db.collection("stories").whereEqualTo("userId", uid).limit(40).get().await()
            for (doc in snap.documents) {
                val exp = doc.getTimestamp("expiresAt")?.toDate()
                if (exp != null && !exp.after(now)) {
                    doc.reference.delete().await()
                }
            }
        } catch (_: Exception) {}
    }
}
