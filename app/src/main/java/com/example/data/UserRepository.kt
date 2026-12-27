package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AccountPrivacy
import com.example.model.AppNotification
import com.example.model.AppReleaseInfo
import com.example.model.Block
import com.example.model.Follow
import com.example.model.FollowRequest
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val ADMIN_EMAIL = "rakibulhasantohin@gmail.com"
        private const val PROFILE_CACHE_TTL_MS = 30L * 60L * 1000L
        private val profileMemoryCache = ConcurrentHashMap<String, Pair<UserProfile, Long>>()

        private fun cacheProfile(profile: UserProfile?) {
            if (profile != null && profile.uid.isNotBlank()) {
                profileMemoryCache[profile.uid] = profile to System.currentTimeMillis()
            }
        }

        private fun getCachedProfile(uid: String): UserProfile? {
            val (profile, ts) = profileMemoryCache[uid] ?: return null
            return if (System.currentTimeMillis() - ts < PROFILE_CACHE_TTL_MS) profile else null
        }

        fun hashEmail(email: String): String {
            val normalized = email.trim().lowercase()
            val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun hashPhoneNumber(phone: String): String {
            val normalized = phone.replace(Regex("[^0-9+]"), "").trim()
            if (normalized.length < 5) return ""
            val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }

    private var lastPresenceWriteMs: Long = 0L
    private var lastPresenceOnlineState: Boolean? = null

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    suspend fun ensureUserBootstrap(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        return try {
            val userRef = db.collection("users").document(uid)
            val snap = userRef.get().await()
            val email = firebaseUser.email ?: ""
            val googleName = firebaseUser.displayName?.takeIf { it.isNotBlank() }?.take(80) ?: "Connectro User"
            val googlePhoto = firebaseUser.photoUrl?.toString()?.take(160_000) ?: ""

            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "displayName" to googleName,
                    "displayNameLower" to googleName.lowercase(),
                    "username" to "",
                    "birthDay" to 1L,
                    "birthMonth" to 1L,
                    "birthYear" to 2000L,
                    "bio" to "",
                    "accountPrivacy" to AccountPrivacy.PUBLIC.name,
                    "verified" to false,
                    "banned" to false,
                    "online" to true,
                    "profileCompleted" to false,
                    "discoverable" to false,
                    "followersCount" to 0L,
                    "followingCount" to 0L,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "lastHeartbeatAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (googlePhoto.isNotBlank()) {
                    payload["avatarData"] = googlePhoto
                }
                userRef.set(payload).await()

                try {
                    val summaryRef = db.collection("analytics").document("summary")
                    val summarySnap = summaryRef.get().await()
                    if (!summarySnap.exists()) {
                        summaryRef.set(
                            mapOf(
                                "totalUsers" to 1L,
                                "totalMessages" to 0L,
                                "dailyNewUsers" to 1L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        summaryRef.update(
                            mapOf(
                                "totalUsers" to FieldValue.increment(1L),
                                "dailyNewUsers" to FieldValue.increment(1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {}
            }

            val privateRef = db.collection("userPrivate").document(uid)
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                privateRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else if (email.isNotBlank() && privateSnap.getString("email") != email) {
                privateRef.update(
                    mapOf(
                        "email" to email,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (email.equals(ADMIN_EMAIL, ignoreCase = false) && firebaseUser.isEmailVerified) {
                val adminRef = db.collection("admins").document(uid)
                if (!adminRef.get().await().exists()) {
                    adminRef.set(
                        mapOf(
                            "userId" to uid,
                            "email" to ADMIN_EMAIL,
                            "role" to "ADMIN",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            if (email.isNotBlank()) {
                try {
                    val hash = hashEmail(email)
                    val regRef = db.collection("emailRegistry").document(hash)
                    if (!regRef.get().await().exists()) {
                        regRef.set(
                            mapOf(
                                "ownerUid" to uid,
                                "registered" to true,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (_: Exception) {}
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(uid: String): Boolean {
        return try {
            val adminDoc = db.collection("admins").document(uid).get().await()
            val user = auth.currentUser
            adminDoc.exists() &&
                adminDoc.getString("role") == "ADMIN" &&
                user != null &&
                user.uid == uid &&
                user.email == ADMIN_EMAIL &&
                user.isEmailVerified
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/$uid")
            false
        }
    }

    fun observeUser(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.also { cacheProfile(it) }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid != null) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$uid")
                }
                throw error
            }

    suspend fun getUser(uid: String, forceRefresh: Boolean = false): Result<UserProfile?> = try {
        if (!forceRefresh) {
            getCachedProfile(uid)?.let { return Result.success(it) }
        }
        val snap = db.collection("users").document(uid).get().await()
        val profile = if (snap.exists()) {
            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.also { cacheProfile(it) }
        } else null
        Result.success(profile)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "users/$uid")
        Result.failure(e)
    }

    suspend fun isUsernameAvailable(username: String, currentUid: String): Result<Boolean> = try {
        val normalized = UsernameGenerator.normalize(username)
        if (UsernameGenerator.validate(normalized) != null) {
            Result.success(false)
        } else {
            val doc = db.collection("usernames").document(normalized).get().await()
            Result.success(!doc.exists() || doc.getString("uid") == currentUid)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.GET, "usernames/$username")
        Result.failure(e)
    }

    suspend fun saveProfileAndReserveUsername(
        displayName: String,
        newUsername: String,
        oldUsername: String,
        birthDay: Int = 1,
        birthMonth: Int = 1,
        birthYear: Int,
        bio: String,
        avatarData: String,
        privacy: AccountPrivacy,
        isBanned: Boolean = false,
        phoneNumber: String = ""
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = displayName.trim().take(80)
        val cleanUsername = UsernameGenerator.normalize(newUsername)
        val cleanBio = bio.trim().take(300)
        val cleanPhone = phoneNumber.trim().take(30)
        val phoneHashVal = if (cleanPhone.isNotBlank()) hashPhoneNumber(cleanPhone) else ""
        val validationError = UsernameGenerator.validate(cleanUsername)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Display name is required."))
        if (validationError != null) return Result.failure(IllegalArgumentException(validationError))
        val dobError = UsernameGenerator.validateBirthDate(birthDay, birthMonth, birthYear)
        if (dobError != null) return Result.failure(IllegalArgumentException(dobError))

        return try {
            val userRef = db.collection("users").document(uid)
            val newUsernameRef = db.collection("usernames").document(cleanUsername)
            val oldUsernameClean = oldUsername.trim().lowercase()
            val oldUsernameRef = if (oldUsernameClean.isNotBlank() && oldUsernameClean != cleanUsername) {
                db.collection("usernames").document(oldUsernameClean)
            } else null

            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val targetSnap = tx.get(newUsernameRef)
                val oldSnap = oldUsernameRef?.let { tx.get(it) }

                val existingUsername = userSnap.getString("username").orEmpty().trim().lowercase()
                val isFirstUsername = existingUsername.isBlank()
                val isUsernameChanging = !isFirstUsername && existingUsername != cleanUsername

                if (isUsernameChanging) {
                    val lastChangedMs = userSnap.getTimestamp("usernameChangedAt")?.toDate()?.time
                        ?: userSnap.getTimestamp("createdAt")?.toDate()?.time
                        ?: 0L
                    val cooldownMs = 60L * 24L * 60L * 60L * 1000L
                    val elapsedMs = System.currentTimeMillis() - lastChangedMs
                    if (lastChangedMs > 0L && elapsedMs < cooldownMs) {
                        val dayMs = 24L * 60L * 60L * 1000L
                        val daysLeft = ((cooldownMs - elapsedMs + dayMs - 1L) / dayMs).toInt().coerceAtLeast(1)
                        throw IllegalStateException("You can change your @username once every 60 days. Try again in $daysLeft day(s).")
                    }
                }

                if (targetSnap.exists() && targetSnap.getString("uid") != uid) {
                    throw IllegalStateException("Username @$cleanUsername is already taken.")
                }
                if (oldUsernameRef != null && oldSnap != null && oldSnap.exists() && oldSnap.getString("uid") == uid) {
                    tx.delete(oldUsernameRef)
                }
                if (!targetSnap.exists()) {
                    tx.set(
                        newUsernameRef,
                        mapOf(
                            "uid" to uid,
                            "username" to cleanUsername,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val updates = mutableMapOf<String, Any>(
                    "displayName" to cleanName,
                    "displayNameLower" to cleanName.lowercase(),
                    "username" to cleanUsername,
                    "birthDay" to birthDay.toLong(),
                    "birthMonth" to birthMonth.toLong(),
                    "birthYear" to birthYear.toLong(),
                    "bio" to cleanBio,
                    "accountPrivacy" to privacy.name,
                    "profileCompleted" to true,
                    "discoverable" to !isBanned,
                    "phoneNumber" to cleanPhone,
                    "phoneHash" to phoneHashVal,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isFirstUsername || isUsernameChanging) {
                    updates["usernameChangedAt"] = FieldValue.serverTimestamp()
                }
                if (avatarData.isNotBlank()) {
                    updates["avatarData"] = avatarData.take(160_000)
                }
                tx.update(userRef, updates)
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateAccountPrivacy(privacy: AccountPrivacy): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "accountPrivacy" to privacy.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateCoverPhoto(coverData: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "coverData" to coverData.take(540_000),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePresence(
        online: Boolean,
        sessionId: String,
        knownBanned: Boolean = false,
        knownActiveSessionId: String = "",
        force: Boolean = false
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (knownBanned) return Result.success(Unit)
        val now = System.currentTimeMillis()
        if (!force && lastPresenceOnlineState == online) {
            val minGap = if (online) 300_000L else 60_000L
            if (now - lastPresenceWriteMs < minGap) {
                return Result.success(Unit)
            }
        }
        return try {
            val docRef = db.collection("users").document(uid)
            if (!online) {
                val activeSession = knownActiveSessionId.ifBlank {
                    val snap = docRef.get().await()
                    if (!snap.exists() || snap.getBoolean("banned") == true) return Result.success(Unit)
                    snap.getString("activeSessionId") ?: ""
                }
                // Multi-device guard: if going offline from a backgrounded device while another device
                // holds a fresher active session, do not clobber the active session's online status.
                if (activeSession.isNotBlank() && activeSession != sessionId) {
                    return Result.success(Unit)
                }
            }
            lastPresenceWriteMs = now
            lastPresenceOnlineState = online
            val updates = mutableMapOf<String, Any>(
                "online" to online,
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (online) {
                updates["lastHeartbeatAt"] = FieldValue.serverTimestamp()
                updates["activeSessionId"] = sessionId
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun touchPresenceIfStale(sessionId: String, knownBanned: Boolean = false) {
        if (knownBanned) return
        val now = System.currentTimeMillis()
        if (lastPresenceOnlineState == true && now - lastPresenceWriteMs < 300_000L) return
        try {
            updatePresence(online = true, sessionId = sessionId, knownBanned = false, force = true)
        } catch (_: Exception) {}
    }

    suspend fun findUserByExactUsername(rawQuery: String, currentUid: String): UserProfile? {
        val clean = rawQuery.trim().lowercase().removePrefix("@")
        if (clean.length < 3 || !clean.matches(Regex("[a-z0-9._]+"))) return null
        return try {
            val unameSnap = db.collection("usernames").document(clean).get().await()
            val ownerUid = unameSnap.getString("uid").orEmpty()
            if (ownerUid.isBlank() || ownerUid == currentUid) return null
            val profile = getUser(ownerUid).getOrNull()
            if (profile != null && !profile.banned && profile.discoverable) profile else null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchDiscoverableUsers(query: String, currentUid: String): Result<List<UserProfile>> = try {
        val trimmed = query.trim().lowercase().removePrefix("@")
        val snap = db.collection("users")
            .whereEqualTo("discoverable", true)
            .limit(80)
            .get()
            .await()
        val all = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .onEach { cacheProfile(it) }
            .filter { it.uid != currentUid && !it.banned }
        val filtered = if (trimmed.isBlank()) {
            all.sortedBy { it.displayNameLower }
        } else {
            val matched = all.filter {
                it.displayNameLower.contains(trimmed) ||
                    it.username.contains(trimmed) ||
                    it.uid.lowercase() == trimmed
            }.sortedBy { it.displayNameLower }
            if (matched.isNotEmpty()) {
                matched
            } else {
                listOfNotNull(findUserByExactUsername(trimmed, currentUid))
            }
        }
        Result.success(filtered)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "users")
        Result.failure(e)
    }

    suspend fun getUsersByIds(uids: List<String>, forceRefresh: Boolean = false): Map<String, UserProfile> = coroutineScope {
        val uniqueUids = uids.distinct().filter { it.isNotBlank() }.take(80)
        if (uniqueUids.isEmpty()) return@coroutineScope emptyMap()
        val resolved = LinkedHashMap<String, UserProfile>(uniqueUids.size)
        val toFetch = ArrayList<String>()
        for (uid in uniqueUids) {
            val cached = if (!forceRefresh) getCachedProfile(uid) else null
            if (cached != null) {
                resolved[uid] = cached
            } else {
                toFetch.add(uid)
            }
        }
        if (toFetch.isNotEmpty()) {
            val fetched = toFetch.map { uid ->
                async {
                    try {
                        val snap = db.collection("users").document(uid).get().await()
                        val profile = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (profile != null) {
                            cacheProfile(profile)
                            uid to profile
                        } else null
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll()
            fetched.filterNotNull().forEach { (id, prof) -> resolved[id] = prof }
        }
        resolved
    }

    suspend fun followOrRequestUser(currentUser: UserProfile, targetUser: UserProfile): Result<String> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (uid == targetUser.uid) return Result.failure(IllegalArgumentException("Cannot follow yourself."))

        return try {
            val docId = "${uid}_${targetUser.uid}"
            val currentRef = db.collection("users").document(uid)
            val targetRef = db.collection("users").document(targetUser.uid)
            val targetSnap = targetRef.get().await()
            if (!targetSnap.exists()) return Result.failure(IllegalStateException("User not found."))
            val currentSnap = currentRef.get().await()

            val targetIsPrivate = targetSnap.getString("accountPrivacy") == AccountPrivacy.PRIVATE.name
            val currentIsPrivate = currentSnap.getString("accountPrivacy") == AccountPrivacy.PRIVATE.name

            if (targetIsPrivate) {
                val reqRef = db.collection("followRequests").document(docId)
                val existingReq = reqRef.get().await()
                if (existingReq.exists() && existingReq.getString("status") == "PENDING") {
                    return Result.success("REQUESTED")
                }
                val safeName = (currentSnap.getString("displayName") ?: currentUser.displayName)
                    .trim().ifBlank { "Connectro User" }.take(80)
                val safeUsername = (currentSnap.getString("username") ?: currentUser.username)
                    .trim().lowercase().take(30)
                val safeAvatar = (currentSnap.getString("avatarData") ?: currentUser.avatarData).take(160_000)

                if (existingReq.exists()) {
                    val updatePayload = mutableMapOf<String, Any>(
                        "fromName" to safeName,
                        "fromUsername" to safeUsername,
                        "status" to "PENDING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safeAvatar.isNotBlank()) {
                        updatePayload["fromAvatar"] = safeAvatar
                    }
                    reqRef.update(updatePayload).await()
                } else {
                    val payload = mutableMapOf<String, Any>(
                        "fromUid" to uid,
                        "toUid" to targetUser.uid,
                        "fromName" to safeName,
                        "fromUsername" to safeUsername,
                        "status" to "PENDING",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safeAvatar.isNotBlank()) {
                        payload["fromAvatar"] = safeAvatar
                    }
                    reqRef.set(payload).await()
                }
                sendNotification(
                    targetUserId = targetUser.uid,
                    actor = currentUser,
                    type = "FOLLOW_REQUEST",
                    title = "Follow Request",
                    body = "$safeName requested to follow you",
                    targetId = uid
                )
                Result.success("REQUESTED")
            } else {
                val followRef = db.collection("follows").document(docId)
                var becameRequest = false
                db.runTransaction { tx ->
                    val existing = tx.get(followRef)
                    val liveTarget = tx.get(targetRef)
                    val liveCurrent = tx.get(currentRef)
                    if (liveTarget.getString("accountPrivacy") == AccountPrivacy.PRIVATE.name) {
                        becameRequest = true
                        return@runTransaction null
                    }
                    if (!existing.exists()) {
                        val payload = mutableMapOf<String, Any>(
                            "followerId" to uid,
                            "followingId" to targetUser.uid,
                            "publicFollowingId" to targetUser.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        val liveCurrentIsPublic = liveCurrent.getString("accountPrivacy") == AccountPrivacy.PUBLIC.name ||
                            (!liveCurrent.exists() && !currentIsPrivate)
                        if (liveCurrentIsPublic) {
                            payload["publicFollowerId"] = uid
                        }
                        tx.set(followRef, payload)
                        tx.update(
                            targetRef,
                            mapOf(
                                "followersCount" to FieldValue.increment(1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        tx.update(
                            currentRef,
                            mapOf(
                                "followingCount" to FieldValue.increment(1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    null
                }.await()
                if (becameRequest) {
                    return followOrRequestUser(currentUser, targetUser.copy(accountPrivacy = AccountPrivacy.PRIVATE.name))
                }
                sendNotification(
                    targetUserId = targetUser.uid,
                    actor = currentUser,
                    type = "FOLLOW",
                    title = "New Follower",
                    body = "${currentUser.displayName} started following you",
                    targetId = uid
                )
                Result.success("FOLLOWING")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "follows/${uid}_${targetUser.uid}")
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(targetUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val docId = "${uid}_${targetUid}"
            val followRef = db.collection("follows").document(docId)
            val currentRef = db.collection("users").document(uid)
            val targetRef = db.collection("users").document(targetUid)
            db.runTransaction { tx ->
                val snap = tx.get(followRef)
                val me = tx.get(currentRef)
                val target = tx.get(targetRef)
                if (snap.exists()) {
                    tx.delete(followRef)
                    val curFollowing = (me.getLong("followingCount") ?: 0L)
                    if (curFollowing > 0L) {
                        tx.update(
                            currentRef,
                            mapOf(
                                "followingCount" to (curFollowing - 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    val targetFollowers = (target.getLong("followersCount") ?: 0L)
                    if (targetFollowers > 0L) {
                        tx.update(
                            targetRef,
                            mapOf(
                                "followersCount" to (targetFollowers - 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                null
            }.await()
            try {
                val reqRef = db.collection("followRequests").document(docId)
                if (reqRef.get().await().exists()) {
                    reqRef.delete().await()
                }
            } catch (_: Exception) {}
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "follows/${uid}_${targetUid}")
            Result.failure(e)
        }
    }

    suspend fun cancelFollowRequest(targetUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("followRequests").document("${uid}_${targetUid}").delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "followRequests/${uid}_${targetUid}")
            Result.failure(e)
        }
    }

    suspend fun respondToFollowRequest(
        request: FollowRequest,
        accept: Boolean,
        currentUser: UserProfile
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val reqRef = db.collection("followRequests").document("${request.fromUid}_${uid}")
            val followRef = db.collection("follows").document("${request.fromUid}_${uid}")
            val currentRef = db.collection("users").document(uid)
            val fromRef = db.collection("users").document(request.fromUid)

            db.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                if (!reqSnap.exists()) return@runTransaction null
                if (reqSnap.getString("status") != "PENDING") return@runTransaction null
                val currentSnap = tx.get(currentRef)
                val fromSnap = tx.get(fromRef)
                val followSnap = tx.get(followRef)
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to if (accept) "ACCEPTED" else "REJECTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (accept && !followSnap.exists()) {
                    val followPayload = mutableMapOf<String, Any>(
                        "followerId" to request.fromUid,
                        "followingId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    if (currentSnap.getString("accountPrivacy") == AccountPrivacy.PUBLIC.name) {
                        followPayload["publicFollowingId"] = uid
                    }
                    if (fromSnap.getString("accountPrivacy") == AccountPrivacy.PUBLIC.name) {
                        followPayload["publicFollowerId"] = request.fromUid
                    }
                    tx.set(followRef, followPayload)
                    tx.update(
                        currentRef,
                        mapOf(
                            "followersCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        fromRef,
                        mapOf(
                            "followingCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()

            if (accept) {
                sendNotification(
                    targetUserId = request.fromUid,
                    actor = currentUser,
                    type = "FOLLOW_ACCEPTED",
                    title = "Follow Request Accepted",
                    body = "${currentUser.displayName} accepted your follow request",
                    targetId = uid
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "followRequests/${request.fromUid}_${uid}")
            Result.failure(e)
        }
    }

    suspend fun getRelationshipStatus(currentUid: String, targetUid: String): String {
        return try {
            val follow = db.collection("follows").document("${currentUid}_${targetUid}").get().await()
            if (follow.exists()) return "FOLLOWING"
            val req = db.collection("followRequests").document("${currentUid}_${targetUid}").get().await()
            if (req.exists() && req.getString("status") == "PENDING") return "REQUESTED"
            "NONE"
        } catch (_: Exception) {
            "NONE"
        }
    }

    suspend fun getFollowers(targetUid: String, currentUid: String, isPublic: Boolean): Result<List<UserProfile>> = try {
        if (targetUid != currentUid && !isPublic) {
            return Result.failure(IllegalStateException("This account is private. Follower lists are hidden."))
        }
        val snap = if (targetUid == currentUid) {
            db.collection("follows").whereEqualTo("followingId", targetUid).limit(100).get().await()
        } else {
            db.collection("follows").whereEqualTo("publicFollowingId", targetUid).limit(100).get().await()
        }
        val uids = snap.toObjects(Follow::class.java).map { it.followerId }.distinct()
        val profiles = getUsersByIds(uids).values.toList()
        Result.success(profiles)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "follows")
        Result.failure(e)
    }

    suspend fun getFollowing(targetUid: String, currentUid: String, isPublic: Boolean): Result<List<UserProfile>> = try {
        if (targetUid != currentUid && !isPublic) {
            return Result.failure(IllegalStateException("This account is private. Following lists are hidden."))
        }
        val snap = if (targetUid == currentUid) {
            db.collection("follows").whereEqualTo("followerId", targetUid).limit(100).get().await()
        } else {
            db.collection("follows").whereEqualTo("publicFollowerId", targetUid).limit(100).get().await()
        }
        val uids = snap.toObjects(Follow::class.java).map { it.followingId }.distinct()
        val profiles = getUsersByIds(uids).values.toList()
        Result.success(profiles)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "follows")
        Result.failure(e)
    }

    fun observeIncomingFollowRequests(uid: String): Flow<List<FollowRequest>> =
        db.collection("followRequests")
            .whereEqualTo("toUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(FollowRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.status == "PENDING" }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "followRequests")
                throw error
            }

    fun observeBlockedUsers(uid: String): Flow<List<Block>> =
        db.collection("blocks")
            .whereEqualTo("blockerUid", uid)
            .snapshots()
            .map { it.toObjects(Block::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "blocks")
                throw error
            }

    suspend fun isBlockedBetween(uidA: String, uidB: String): Boolean {
        return try {
            val aBlockedB = db.collection("blocks").document("${uidA}_${uidB}").get().await().exists()
            val bBlockedA = db.collection("blocks").document("${uidB}_${uidA}").get().await().exists()
            aBlockedB || bBlockedA
        } catch (_: Exception) {
            false
        }
    }

    suspend fun blockUser(target: UserProfile): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("blocks").document("${uid}_${target.uid}").set(
                mapOf(
                    "blockerUid" to uid,
                    "blockedUid" to target.uid,
                    "blockedName" to target.displayName.ifBlank { "User" },
                    "blockedUsername" to target.username,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "blocks/${uid}_${target.uid}")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("blocks").document("${uid}_${blockedUid}").delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "blocks/${uid}_${blockedUid}")
            Result.failure(e)
        }
    }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        db.collection("notifications")
            .whereEqualTo("userId", uid)
            .limit(35)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "notifications")
                throw error
            }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> = try {
        requireUserId()
        db.collection("notifications").document(notificationId).update("read", true).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
        Result.failure(e)
    }

    suspend fun sendNotification(
        targetUserId: String,
        actor: UserProfile,
        type: String,
        title: String,
        body: String,
        targetId: String = ""
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (targetUserId == uid || targetUserId.isBlank()) return
        try {
            val id = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            val payload = mutableMapOf<String, Any>(
                "userId" to targetUserId,
                "actorUid" to uid,
                "actorName" to actor.displayName.ifBlank { "Connectro User" }.take(80),
                "type" to type,
                "title" to title.take(100),
                "body" to body.take(300),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (actor.avatarData.isNotBlank()) {
                payload["actorAvatar"] = actor.avatarData.take(160_000)
            }
            if (targetId.isNotBlank()) {
                payload["targetId"] = targetId.take(128)
            }
            db.collection("notifications").document(id).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
        }
    }

    fun observeLatestRelease(): Flow<AppReleaseInfo?> =
        db.collection("appConfig").document("latestRelease")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(AppReleaseInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                emit(null)
            }

    fun extractPhoneHashesFromDevice(context: Context): Set<String> {
        val phoneHashes = mutableSetOf<String>()
        val cr = context.contentResolver
        val cursor = cr.query(
            android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )
        cursor?.use {
            val numIdx = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (it.moveToNext()) {
                if (numIdx >= 0) {
                    val raw = it.getString(numIdx).orEmpty()
                    val cleaned = raw.replace(Regex("[^0-9+]"), "").trim()
                    if (cleaned.length >= 5) {
                        hashPhoneNumber(cleaned).takeIf { h -> h.isNotBlank() }?.let { h -> phoneHashes.add(h) }
                        val digits = cleaned.filter { ch -> ch.isDigit() }
                        if (digits.length >= 10) {
                            val last10 = digits.takeLast(10)
                            hashPhoneNumber(last10).takeIf { h -> h.isNotBlank() }?.let { h -> phoneHashes.add(h) }
                            hashPhoneNumber("0$last10").takeIf { h -> h.isNotBlank() }?.let { h -> phoneHashes.add(h) }
                            hashPhoneNumber("+880$last10").takeIf { h -> h.isNotBlank() }?.let { h -> phoneHashes.add(h) }
                        }
                    }
                }
            }
        }
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isNotBlank() && phoneHashes.isNotEmpty()) {
            ContactSyncStore(context, uid).saveExtractedHashes(phoneHashes)
        }
        return phoneHashes
    }

    suspend fun getRegisteredContactsByPhone(context: Context): Result<List<UserProfile>> {
        val phoneHashes = try {
            extractPhoneHashesFromDevice(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val currentUid = auth.currentUser?.uid.orEmpty()
        if (phoneHashes.isEmpty()) {
            if (currentUid.isNotBlank()) {
                ContactSyncStore(context, currentUid).markSeededAndGetNewMatches(emptyList())
            }
            return Result.success(emptyList())
        }

        return try {
            val matched = mutableListOf<UserProfile>()
            val chunks = phoneHashes.chunked(30)
            for (chunk in chunks) {
                val snap = db.collection("users")
                    .whereEqualTo("discoverable", true)
                    .whereIn("phoneHash", chunk)
                    .get()
                    .await()
                val users = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.uid != currentUid && !it.banned }
                matched.addAll(users)
            }
            val deduped = matched.distinctBy { it.uid }.sortedBy { it.displayNameLower }
            if (currentUid.isNotBlank()) {
                ContactSyncStore(context, currentUid).markSeededAndGetNewMatches(deduped)
            }
            Result.success(deduped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(e)
        }
    }

    suspend fun deleteAccount(username: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = user.uid
        return try {
            val email = user.email.orEmpty()
            if (email.isNotBlank()) {
                try {
                    val regRef = db.collection("emailRegistry").document(hashEmail(email))
                    if (regRef.get().await().exists()) {
                        regRef.delete().await()
                    }
                } catch (_: Exception) {}
            }
            if (username.isNotBlank()) {
                val unameDoc = db.collection("usernames").document(username.lowercase()).get().await()
                if (unameDoc.exists() && unameDoc.getString("uid") == uid) {
                    db.collection("usernames").document(username.lowercase()).delete().await()
                }
            }
            db.collection("userPrivate").document(uid).delete().await()
            db.collection("users").document(uid).delete().await()
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }
}
