package com.example.data

import android.content.Context
import com.example.model.UserProfile

class ContactSyncStore(context: Context, private val uid: String) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "connectro_contacts_${uid.ifBlank { "anon" }}",
        Context.MODE_PRIVATE
    )

    fun saveExtractedHashes(hashes: Set<String>) {
        if (uid.isBlank() || hashes.isEmpty()) return
        synchronized(this) {
            prefs.edit().putStringSet(KEY_HASHES, hashes.toSet()).apply()
        }
    }

    fun getSavedHashes(): Set<String> {
        if (uid.isBlank()) return emptySet()
        synchronized(this) {
            return prefs.getStringSet(KEY_HASHES, emptySet())?.toSet() ?: emptySet()
        }
    }

    fun isSeeded(): Boolean {
        if (uid.isBlank()) return false
        synchronized(this) {
            return prefs.getBoolean(KEY_SEEDED, false)
        }
    }

    /**
     * Records matched contact UIDs.
     * - On initial sync (not yet seeded), silently seeds all currently matched contacts and returns emptyList()
     *   so existing Connectro users don't flood the user with notifications.
     * - On subsequent live checks, returns ONLY newly discovered users whose phoneHash is confirmed in savedHashes.
     */
    fun markSeededAndGetNewMatches(matchedUsers: List<UserProfile>): List<UserProfile> {
        if (uid.isBlank()) return emptyList()
        synchronized(this) {
            val savedHashes = prefs.getStringSet(KEY_HASHES, emptySet()) ?: emptySet()
            val validContacts = matchedUsers.filter {
                it.uid.isNotBlank() &&
                    it.uid != uid &&
                    !it.banned &&
                    it.phoneHash.isNotBlank() &&
                    savedHashes.contains(it.phoneHash)
            }
            val knownUids = prefs.getStringSet(KEY_KNOWN_UIDS, emptySet())?.toMutableSet() ?: mutableSetOf()
            val seeded = prefs.getBoolean(KEY_SEEDED, false)
            if (!seeded) {
                validContacts.forEach { knownUids.add(it.uid) }
                prefs.edit()
                    .putStringSet(KEY_KNOWN_UIDS, knownUids)
                    .putBoolean(KEY_SEEDED, true)
                    .apply()
                return emptyList()
            }
            val newlyJoined = validContacts.filter { knownUids.add(it.uid) }
            if (newlyJoined.isNotEmpty()) {
                prefs.edit().putStringSet(KEY_KNOWN_UIDS, knownUids).apply()
            }
            return newlyJoined
        }
    }

    companion object {
        private const val KEY_HASHES = "phone_hashes"
        private const val KEY_KNOWN_UIDS = "known_contact_uids"
        private const val KEY_SEEDED = "contacts_seeded"
    }
}
