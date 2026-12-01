package com.example

import com.example.data.NetworkStatus
import com.example.data.UserRepository
import com.example.data.UsernameGenerator
import com.example.model.AccountPrivacy
import com.example.model.AppReleaseInfo
import com.example.model.CallStatus
import com.example.model.Message
import com.example.model.UserProfile
import com.example.model.VoiceCall
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class ConnectroLogicTest {

    @Test
    fun `username validation enforces lowercase alphanumeric and underscore rules`() {
        assertNull(UsernameGenerator.validate("rakibul_01"))
        assertNotNull(UsernameGenerator.validate("ab"))
        assertNotNull(UsernameGenerator.validate("Alice"))
        assertNotNull(UsernameGenerator.validate("alice bob"))
        assertNotNull(UsernameGenerator.validate("alice-bob"))
    }

    @Test
    fun `username normalization strips disallowed characters and lowercases`() {
        assertEquals("john_doe99", UsernameGenerator.normalize("John Doe!@#99"))
    }

    @Test
    fun `username suggestions generate 5 to 8 valid unique handles`() {
        val suggestions = UsernameGenerator.generateSuggestions("Rakibul Hasan", "uid123abc")
        assertTrue(suggestions.size in 5..8)
        assertTrue(suggestions.all { UsernameGenerator.validate(it) == null })
        assertEquals(suggestions.distinct().size, suggestions.size)
    }

    @Test
    fun `presence freshness treats stale heartbeat as offline`() {
        val now = 1_700_000_000_000L
        val fresh = UserProfile(
            uid = "u1",
            online = true,
            lastHeartbeatAt = Timestamp(Date(now - 30_000L))
        )
        val stale = UserProfile(
            uid = "u2",
            online = true,
            lastHeartbeatAt = Timestamp(Date(now - 120_000L))
        )
        assertTrue(fresh.isActuallyOnline(now))
        assertFalse(stale.isActuallyOnline(now))
        assertTrue(UserProfile(accountPrivacy = AccountPrivacy.PRIVATE.name).isPrivateAccount())
    }

    @Test
    fun `hashEmail normalizes whitespace and casing to deterministic sha256`() {
        val h1 = UserRepository.hashEmail("  RakibulHasanTohin@Gmail.com ")
        val h2 = UserRepository.hashEmail("rakibulhasantohin@gmail.com")
        val h3 = UserRepository.hashEmail("someone@gmail.com")
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun `offline message pending flag and app release defaults are valid`() {
        val msg = Message(id = "m1", text = "Hello")
        val release = AppReleaseInfo(versionCode = 2L, versionName = "1.1", downloadUrl = "https://example.com")
        val net = NetworkStatus()
        assertFalse(msg.isPendingSync)
        assertEquals(2L, release.versionCode)
        assertTrue(net.isConnected)
    }

    @Test
    fun `user profile formattedBirthDate renders day month and year`() {
        val profile = UserProfile(birthDay = 15L, birthMonth = 8L, birthYear = 1998L)
        assertEquals("15 August 1998", profile.formattedBirthDate())

        val clamped = UserProfile(birthDay = 1L, birthMonth = 12L, birthYear = 2002L)
        assertEquals("1 December 2002", clamped.formattedBirthDate())
    }

    @Test
    fun `validateBirthDate handles leap years and invalid calendar dates`() {
        assertNull(UsernameGenerator.validateBirthDate(29, 2, 2000))
        assertNotNull(UsernameGenerator.validateBirthDate(29, 2, 2001))
        assertNotNull(UsernameGenerator.validateBirthDate(31, 4, 2000))
        assertNull(UsernameGenerator.validateBirthDate(30, 4, 2000))
    }

    @Test
    fun `username 60 day cooldown calculates remaining days accurately`() {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_750_000_000_000L

        val incomplete = UserProfile(username = "", profileCompleted = false)
        assertEquals(0, incomplete.daysUntilUsernameChange(now))

        val recent = UserProfile(
            username = "rakibul_01",
            profileCompleted = true,
            usernameChangedAt = Timestamp(Date(now - 10L * dayMs))
        )
        assertEquals(50, recent.daysUntilUsernameChange(now))

        val exact60 = UserProfile(
            username = "rakibul_01",
            profileCompleted = true,
            usernameChangedAt = Timestamp(Date(now - 60L * dayMs))
        )
        assertEquals(0, exact60.daysUntilUsernameChange(now))

        val after60 = UserProfile(
            username = "rakibul_01",
            profileCompleted = true,
            usernameChangedAt = Timestamp(Date(now - 65L * dayMs))
        )
        assertEquals(0, after60.daysUntilUsernameChange(now))
    }

    @Test
    fun `voice call and call status defaults resolve safely`() {
        val call = VoiceCall(callId = "c1", callerUid = "u1", calleeUid = "u2")
        assertEquals(CallStatus.RINGING.name, call.status)
        assertEquals(CallStatus.ACCEPTED, CallStatus.safeValueOf("ACCEPTED"))
        assertEquals(CallStatus.ENDED, CallStatus.safeValueOf("UNKNOWN_STATUS"))
    }
}
