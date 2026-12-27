package com.example.data

import android.content.Context
import java.io.File

data class PostDraft(
    val text: String = "",
    val mediaData: String = "",
    val moodTag: String = "",
    val feeling: String = "",
    val location: String = "",
    val cardTheme: String = "",
    val updatedAtMs: Long = 0L
) {
    fun hasContent(): Boolean =
        text.isNotBlank() ||
            mediaData.isNotBlank() ||
            moodTag.isNotBlank() ||
            feeling.isNotBlank() ||
            location.isNotBlank() ||
            cardTheme.isNotBlank()
}

/**
 * Local per-user draft storage for Create Post.
 * Metadata is kept in SharedPreferences; base64 photo data is stored in an app-private file
 * so SharedPreferences stays tiny and reads remain instant.
 */
object PostDraftStorage {
    private const val PREFS_NAME = "connectro_post_drafts"

    private fun key(uid: String, field: String) = "${uid}_$field"

    private fun mediaFile(context: Context, uid: String): File {
        val safeUid = uid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(64)
        return File(context.filesDir, "post_draft_media_$safeUid.txt")
    }

    fun hasDraft(context: Context, uid: String): Boolean {
        if (uid.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val hasMeta = !prefs.getString(key(uid, "text"), "").isNullOrBlank() ||
            !prefs.getString(key(uid, "mood"), "").isNullOrBlank() ||
            !prefs.getString(key(uid, "feeling"), "").isNullOrBlank() ||
            !prefs.getString(key(uid, "location"), "").isNullOrBlank() ||
            !prefs.getString(key(uid, "theme"), "").isNullOrBlank()
        if (hasMeta) return true
        return try {
            val f = mediaFile(context, uid)
            f.exists() && f.length() > 0L
        } catch (_: Exception) {
            false
        }
    }

    fun loadDraft(context: Context, uid: String): PostDraft? {
        if (uid.isBlank()) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val media = try {
            val f = mediaFile(context, uid)
            if (f.exists() && f.length() <= 900_000L) f.readText() else ""
        } catch (_: Exception) {
            ""
        }
        val draft = PostDraft(
            text = prefs.getString(key(uid, "text"), "").orEmpty(),
            mediaData = media,
            moodTag = prefs.getString(key(uid, "mood"), "").orEmpty(),
            feeling = prefs.getString(key(uid, "feeling"), "").orEmpty(),
            location = prefs.getString(key(uid, "location"), "").orEmpty(),
            cardTheme = prefs.getString(key(uid, "theme"), "").orEmpty(),
            updatedAtMs = prefs.getLong(key(uid, "updatedAt"), 0L)
        )
        return if (draft.hasContent()) draft else null
    }

    fun saveDraft(context: Context, uid: String, draft: PostDraft) {
        if (uid.isBlank()) return
        if (!draft.hasContent()) {
            clearDraft(context, uid)
            return
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(key(uid, "text"), draft.text.take(1000))
            .putString(key(uid, "mood"), draft.moodTag.take(24))
            .putString(key(uid, "feeling"), draft.feeling.take(40))
            .putString(key(uid, "location"), draft.location.take(80))
            .putString(key(uid, "theme"), if (draft.mediaData.isBlank()) draft.cardTheme.take(24) else "")
            .putLong(key(uid, "updatedAt"), System.currentTimeMillis())
            .apply()
        try {
            val f = mediaFile(context, uid)
            if (draft.mediaData.isNotBlank() && draft.mediaData.length <= 850_000) {
                f.writeText(draft.mediaData)
            } else if (f.exists()) {
                f.delete()
            }
        } catch (_: Exception) {}
    }

    fun clearDraft(context: Context, uid: String) {
        if (uid.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(key(uid, "text"))
            .remove(key(uid, "mood"))
            .remove(key(uid, "feeling"))
            .remove(key(uid, "location"))
            .remove(key(uid, "theme"))
            .remove(key(uid, "updatedAt"))
            .apply()
        try {
            val f = mediaFile(context, uid)
            if (f.exists()) f.delete()
        } catch (_: Exception) {}
    }
}
