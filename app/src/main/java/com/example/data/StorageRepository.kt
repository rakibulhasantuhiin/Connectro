package com.example.data

import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.UUID

class StorageRepository(
    private val storage: FirebaseStorage = Firebase.storage,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before uploading media.")

    suspend fun uploadVoiceMessage(
        chatId: String,
        audioBytes: ByteArray,
        timeoutMs: Long = 4_000L
    ): Result<String> {
        return try {
            requireUserId()
            if (audioBytes.isEmpty()) {
                return Result.failure(IllegalArgumentException("Recorded voice note is empty."))
            }
            storage.maxUploadRetryTimeMillis = timeoutMs
            storage.maxOperationRetryTimeMillis = timeoutMs

            val fileId = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            val ref = storage.reference
                .child("voice_messages")
                .child(chatId)
                .child("$fileId.m4a")
            val metadata = storageMetadata {
                contentType = "audio/mp4"
            }

            try {
                val downloadUrl = withTimeout(timeoutMs + 800L) {
                    ref.putBytes(audioBytes, metadata).await()
                    ref.downloadUrl.await().toString()
                }
                return Result.success(downloadUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (storageEx: Exception) {
                // Seamless fallback to Firestore-embedded AAC M4A when Storage is unconfigured/offline.
                // 600 KB raw AAC ~= 800 KB base64 (< 820,000 char Firestore rule limit), enough for ~3 min voice notes.
                if (audioBytes.size <= 600_000) {
                    val b64 = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
                    return Result.success("data:audio/mp4;base64,$b64")
                }
                return Result.failure(
                    IllegalStateException(
                        "Voice note is larger than 600 KB and Cloud Storage could not be reached: ${storageEx.localizedMessage ?: storageEx.message}",
                        storageEx
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Voice upload failed: ${e.localizedMessage ?: e.message}",
                    e
                )
            )
        }
    }

    suspend fun uploadStoryImage(uid: String, imageBytes: ByteArray, timeoutMs: Long = 5_000L): Result<String> {
        return try {
            val authUid = requireUserId()
            if (authUid != uid || imageBytes.isEmpty()) {
                return Result.failure(IllegalArgumentException("Invalid story image payload."))
            }
            storage.maxUploadRetryTimeMillis = timeoutMs
            storage.maxOperationRetryTimeMillis = timeoutMs
            val fileId = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            val ref = storage.reference
                .child("stories")
                .child(uid)
                .child("$fileId.jpg")
            val metadata = storageMetadata {
                contentType = "image/jpeg"
            }
            val url = withTimeout(timeoutMs + 1_500L) {
                ref.putBytes(imageBytes, metadata).await()
                ref.downloadUrl.await().toString()
            }
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadToCacheFile(remoteUrl: String, cacheFile: File): Result<File> {
        return try {
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return Result.success(cacheFile)
            }
            storage.maxDownloadRetryTimeMillis = 6_000L
            val ref = storage.getReferenceFromUrl(remoteUrl)
            withTimeout(8_000L) {
                ref.getFile(cacheFile).await()
            }
            Result.success(cacheFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
