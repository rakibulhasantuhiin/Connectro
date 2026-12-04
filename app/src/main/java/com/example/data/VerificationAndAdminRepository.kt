package com.example.data

import android.content.Context
import com.example.R
import com.example.calls.RtcIceServerProvider
import com.example.model.AdminDashboardMetrics
import com.example.model.AdminLog
import com.example.model.AdminUserRow
import com.example.model.AnalyticsSummary
import com.example.model.RtcRelayConfig
import com.example.model.UserPrivate
import com.example.model.UserProfile
import com.example.model.UserReport
import com.example.model.VerificationRequest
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
import java.util.Calendar
import java.util.UUID

class VerificationAndAdminRepository(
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
            ?: throw IllegalStateException("Authentication required.")

    fun observeMyVerificationRequest(uid: String): Flow<VerificationRequest?> =
        db.collection("verificationRequests")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(VerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .maxByOrNull { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fe == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "verificationRequests")
                throw error
            }

    suspend fun submitVerificationRequest(
        user: UserProfile,
        category: String,
        reason: String,
        referenceLink: String
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanReason = reason.trim().take(500)
        if (cleanReason.length < 5) {
            return Result.failure(IllegalArgumentException("Please enter a reason of at least 5 characters."))
        }
        return try {
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "displayName" to user.displayName.ifBlank { "Connectro User" }.take(80),
                "username" to user.username.take(30),
                "category" to category.trim().ifBlank { "Creator" }.take(60),
                "reason" to cleanReason,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (user.avatarData.isNotBlank()) payload["avatarData"] = user.avatarData.take(160_000)
            if (referenceLink.isNotBlank()) payload["referenceLink"] = referenceLink.trim().take(300)

            val requestId = "ver_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
            db.collection("verificationRequests").document(requestId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "verificationRequests/$uid")
            Result.failure(e)
        }
    }

    suspend fun loadAdminDashboard(): Result<AdminDashboardMetrics> {
        requireUserId()
        return try {
            val usersSnap = db.collection("users").limit(500).get().await()
            val users = usersSnap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val nowMs = System.currentTimeMillis()

            val dayCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val startOfDayMs = dayCal.timeInMillis
            val thirtyDaysAgoMs = nowMs - 30L * 24L * 60L * 60L * 1000L

            val onlineCount = users.count { it.isActuallyOnline(nowMs) }.toLong()
            val dailyNew = users.count { (it.createdAt?.toDate()?.time ?: 0L) >= startOfDayMs }.toLong()
            val mauCount = users.count {
                val seen = (it.lastHeartbeatAt ?: it.lastSeenAt ?: it.updatedAt)?.toDate()?.time ?: 0L
                seen >= thirtyDaysAgoMs
            }.toLong()
            val bannedCount = users.count { it.banned }.toLong()

            val summarySnap = db.collection("analytics").document("summary").get().await()
            val summary = summarySnap.toObject(AnalyticsSummary::class.java)

            val pendingVerif = db.collection("verificationRequests")
                .whereEqualTo("status", "PENDING")
                .get()
                .await()
                .size()
                .toLong()

            val openReports = db.collection("userReports")
                .whereEqualTo("status", "OPEN")
                .get()
                .await()
                .size()
                .toLong()

            Result.success(
                AdminDashboardMetrics(
                    totalRegisteredUsers = users.size.toLong(),
                    currentlyOnlineUsers = onlineCount,
                    monthlyActiveUsers = mauCount,
                    dailyNewRegistrations = dailyNew,
                    totalMessages = summary?.totalMessages ?: 0L,
                    pendingVerifications = pendingVerif,
                    bannedAccounts = bannedCount,
                    openReports = openReports
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "admin_dashboard")
            Result.failure(e)
        }
    }

    suspend fun loadAdminUsers(query: String = ""): Result<List<AdminUserRow>> {
        requireUserId()
        return try {
            val usersSnap = db.collection("users").limit(300).get().await()
            val users = usersSnap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val privateSnap = db.collection("userPrivate").limit(300).get().await()
            val emailsByUid = privateSnap.toObjects(UserPrivate::class.java).associate { it.userId to it.email }

            val rows = users.map { AdminUserRow(it, emailsByUid[it.uid] ?: "") }
            val q = query.trim().lowercase().removePrefix("@")
            val filtered = if (q.isBlank()) {
                rows.sortedByDescending { it.profile.createdAt?.toDate()?.time ?: 0L }
            } else {
                rows.filter {
                    it.profile.displayNameLower.contains(q) ||
                        it.profile.username.contains(q) ||
                        it.email.lowercase().contains(q) ||
                        it.profile.uid.lowercase().contains(q)
                }
            }
            Result.success(filtered)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(e)
        }
    }

    suspend fun setUserVerified(targetUid: String, verified: Boolean): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("users").document(targetUid).update(
                mapOf(
                    "verified" to verified,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction(
                adminUid = adminUid,
                action = if (verified) "VERIFY_USER" else "UNVERIFY_USER",
                targetUid = targetUid,
                details = if (verified) "Granted blue verification badge" else "Removed verification badge"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun setUserBanned(targetUid: String, banned: Boolean): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val snap = db.collection("users").document(targetUid).get().await()
            val completed = snap.getBoolean("profileCompleted") ?: false
            db.collection("users").document(targetUid).update(
                mapOf(
                    "banned" to banned,
                    "discoverable" to (!banned && completed),
                    "online" to if (banned) false else (snap.getBoolean("online") ?: false),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction(
                adminUid = adminUid,
                action = if (banned) "BAN_USER" else "UNBAN_USER",
                targetUid = targetUid,
                details = if (banned) "Account banned by admin" else "Account unbanned by admin"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun loadVerificationRequests(): Result<List<VerificationRequest>> {
        requireUserId()
        return try {
            val snap = db.collection("verificationRequests").limit(200).get().await()
            val list = snap.toObjects(VerificationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "verificationRequests")
            Result.failure(e)
        }
    }

    suspend fun reviewVerificationRequest(
        req: VerificationRequest,
        approve: Boolean,
        adminNote: String
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val status = if (approve) "APPROVED" else "REJECTED"
            db.collection("verificationRequests").document(req.id).update(
                mapOf(
                    "status" to status,
                    "adminNote" to adminNote.trim().take(300),
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("users").document(req.userId).update(
                mapOf(
                    "verified" to approve,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction(
                adminUid = adminUid,
                action = if (approve) "APPROVE_VERIFICATION" else "REJECT_VERIFICATION",
                targetUid = req.userId,
                details = "Verification $status: ${adminNote.take(150)}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "verificationRequests/${req.id}")
            Result.failure(e)
        }
    }

    suspend fun loadUserReports(): Result<List<UserReport>> {
        requireUserId()
        return try {
            val snap = db.collection("userReports").limit(200).get().await()
            val list = snap.toObjects(UserReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "userReports")
            Result.failure(e)
        }
    }

    suspend fun resolveReport(
        report: UserReport,
        status: String,
        adminAction: String,
        alsoBanUser: Boolean
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("userReports").document(report.id).update(
                mapOf(
                    "status" to status,
                    "adminAction" to adminAction.trim().take(200),
                    "reviewedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (alsoBanUser) {
                setUserBanned(report.reportedUid, true)
            }
            logAdminAction(
                adminUid = adminUid,
                action = "MODERATION_$status",
                targetUid = report.reportedUid,
                details = adminAction.ifBlank { report.reason }.take(300)
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "userReports/${report.id}")
            Result.failure(e)
        }
    }

    suspend fun loadAdminLogs(): Result<List<AdminLog>> {
        requireUserId()
        return try {
            val snap = db.collection("adminLogs").limit(100).get().await()
            val list = snap.toObjects(AdminLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "adminLogs")
            Result.failure(e)
        }
    }

    suspend fun publishAppRelease(
        versionCode: Long,
        versionName: String,
        title: String,
        changelog: String,
        downloadUrl: String,
        mandatory: Boolean
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanVersion = versionName.trim().take(40)
        val cleanTitle = title.trim().take(100)
        val cleanChangelog = changelog.trim().take(1000)
        val cleanUrl = downloadUrl.trim().take(500)
        if (versionCode < 1L) return Result.failure(IllegalArgumentException("Version code must be >= 1."))
        if (cleanVersion.isBlank()) return Result.failure(IllegalArgumentException("Version name is required."))
        if (cleanTitle.isBlank()) return Result.failure(IllegalArgumentException("Update title is required."))
        if (cleanChangelog.isBlank()) return Result.failure(IllegalArgumentException("Changelog is required."))
        if (!cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("Release URL must start with https://"))
        }

        return try {
            db.collection("appConfig").document("latestRelease").set(
                mapOf(
                    "versionCode" to versionCode,
                    "versionName" to cleanVersion,
                    "title" to cleanTitle,
                    "changelog" to cleanChangelog,
                    "downloadUrl" to cleanUrl,
                    "mandatory" to mandatory,
                    "publishedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAdminAction(
                adminUid = adminUid,
                action = "PUBLISH_APP_UPDATE",
                targetUid = "latestRelease",
                details = "Published v$cleanVersion ($versionCode): $cleanTitle"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "appConfig/latestRelease")
            Result.failure(e)
        }
    }

    suspend fun loadRtcRelayConfig(): Result<RtcRelayConfig?> {
        requireUserId()
        return try {
            val snap = db.collection("appConfig").document("rtcConfig").get().await()
            val cfg = if (snap.exists()) {
                snap.toObject(RtcRelayConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
            Result.success(cfg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "appConfig/rtcConfig")
            Result.failure(e)
        }
    }

    suspend fun saveRtcRelayConfig(
        meteredDomain: String,
        meteredApiKey: String,
        turnUrls: String,
        turnUsername: String,
        turnCredential: String,
        forceRelay: Boolean
    ): Result<Unit> {
        val adminUid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanDomain = meteredDomain.trim().removePrefix("https://").removePrefix("http://").trimEnd('/').take(160)
        val cleanApiKey = meteredApiKey.trim().take(256)
        val cleanTurnUrls = turnUrls.trim().take(1000)
        val cleanUsername = turnUsername.trim().take(200)
        val cleanCredential = turnCredential.trim().take(200)

        return try {
            db.collection("appConfig").document("rtcConfig").set(
                mapOf(
                    "meteredDomain" to cleanDomain,
                    "meteredApiKey" to cleanApiKey,
                    "turnUrls" to cleanTurnUrls,
                    "turnUsername" to cleanUsername,
                    "turnCredential" to cleanCredential,
                    "forceRelay" to forceRelay,
                    "publishedBy" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            RtcIceServerProvider.invalidateCache()
            logAdminAction(
                adminUid = adminUid,
                action = "UPDATE_RTC_RELAY",
                targetUid = "rtcConfig",
                details = "Updated cross-network TURN relay (metered=${cleanDomain.isNotBlank()}, custom=${cleanTurnUrls.isNotBlank()}, forceRelay=$forceRelay)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "appConfig/rtcConfig")
            Result.failure(e)
        }
    }

    private suspend fun logAdminAction(
        adminUid: String,
        action: String,
        targetUid: String,
        details: String
    ) {
        try {
            val id = "log_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
            db.collection("adminLogs").document(id).set(
                mapOf(
                    "adminUid" to adminUid,
                    "adminEmail" to (auth.currentUser?.email ?: UserRepository.ADMIN_EMAIL),
                    "action" to action.take(100),
                    "targetUid" to targetUid.take(128),
                    "details" to details.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {}
    }
}
