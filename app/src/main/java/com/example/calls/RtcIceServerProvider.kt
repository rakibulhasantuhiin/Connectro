package com.example.calls

import android.content.Context
import android.util.Log
import com.example.data.FirestoreProvider
import com.example.model.RtcRelayConfig
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.webrtc.PeerConnection
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ResolvedIceConfig(
    val iceServers: List<PeerConnection.IceServer>,
    val hasTurnRelay: Boolean,
    val forceRelay: Boolean
)

object RtcIceServerProvider {
    private const val TAG = "RtcIceServerProvider"
    private const val CACHE_TTL_MS = 5 * 60 * 1000L

    @Volatile
    private var cachedConfig: ResolvedIceConfig? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    fun invalidateCache() {
        cachedConfig = null
        cachedAtMs = 0L
    }

    fun defaultStunServers(): List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        PeerConnection.IceServer.builder("stun:openrelay.metered.ca:80").createIceServer()
    )

    private fun builtInFallbackTurnServers(): List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("turn:openrelay.metered.ca:80")
            .setUsername("openrelayproject")
            .setPassword("openrelayproject")
            .createIceServer(),
        PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443")
            .setUsername("openrelayproject")
            .setPassword("openrelayproject")
            .createIceServer(),
        PeerConnection.IceServer.builder("turn:openrelay.metered.ca:443?transport=tcp")
            .setUsername("openrelayproject")
            .setPassword("openrelayproject")
            .createIceServer(),
        PeerConnection.IceServer.builder("turns:openrelay.metered.ca:443?transport=tcp")
            .setUsername("openrelayproject")
            .setPassword("openrelayproject")
            .createIceServer()
    )

    suspend fun warmup(context: Context) {
        try {
            resolveIceServers(context.applicationContext)
        } catch (_: Exception) {}
    }

    suspend fun resolveIceServers(context: Context): ResolvedIceConfig = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = cachedConfig
        if (existing != null && (now - cachedAtMs) < CACHE_TTL_MS) {
            return@withContext existing
        }

        val servers = defaultStunServers().toMutableList()
        var hasTurn = false
        var forceRelay = false

        try {
            val db = FirestoreProvider.getInstance(context.applicationContext)
            val snap = withTimeoutOrNull(1800L) {
                db.collection("appConfig").document("rtcConfig").get().await()
            }
            val cfg = snap?.toObject(RtcRelayConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (cfg != null) {
                forceRelay = cfg.forceRelay

                // 1. Metered dynamic ephemeral TURN credentials (20 GB/mo free tier)
                val cleanDomain = cfg.meteredDomain
                    .trim()
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .trimEnd('/')
                val cleanKey = cfg.meteredApiKey.trim()
                if (cleanDomain.isNotBlank() && cleanKey.isNotBlank()) {
                    val meteredServers = fetchMeteredIceServers(cleanDomain, cleanKey)
                    if (meteredServers.isNotEmpty()) {
                        servers.addAll(meteredServers)
                        hasTurn = hasTurn || meteredServers.any { server ->
                            server.urls.any { it.startsWith("turn:", true) || it.startsWith("turns:", true) }
                        }
                    }
                }

                // 2. Custom/static TURN servers (Coturn, ExpressTURN, Cloudflare, Metered static creds)
                val rawUrls = cfg.turnUrls
                    .split(',', '\n', ';')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                val user = cfg.turnUsername.trim()
                val pass = cfg.turnCredential.trim()

                for (rawUrl in rawUrls) {
                    val normalizedUrl = if (
                        rawUrl.startsWith("stun:", true) ||
                        rawUrl.startsWith("turn:", true) ||
                        rawUrl.startsWith("turns:", true)
                    ) {
                        rawUrl
                    } else {
                        "turn:$rawUrl"
                    }
                    val builder = PeerConnection.IceServer.builder(normalizedUrl)
                    if (user.isNotBlank()) builder.setUsername(user)
                    if (pass.isNotBlank()) builder.setPassword(pass)
                    servers.add(builder.createIceServer())
                    if (normalizedUrl.startsWith("turn:", true) || normalizedUrl.startsWith("turns:", true)) {
                        hasTurn = true
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Using fallback STUN/TURN servers (rtcConfig fetch failed: ${e.message})")
        }

        // Always provide built-in TURN relay fallback when admin has not configured dedicated TURN,
        // so Mobile Data (LTE CGNAT) <-> Wi-Fi video & audio calls still traverse symmetric NAT.
        if (!hasTurn) {
            servers.addAll(builtInFallbackTurnServers())
            hasTurn = true
        }

        val resolved = ResolvedIceConfig(
            iceServers = servers.distinctBy { "${it.urls.joinToString(",")}|${it.username}|${it.password}" },
            hasTurnRelay = hasTurn,
            forceRelay = forceRelay && hasTurn
        )
        cachedConfig = resolved
        cachedAtMs = System.currentTimeMillis()
        resolved
    }

    private fun fetchMeteredIceServers(domain: String, apiKey: String): List<PeerConnection.IceServer> {
        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val candidateUrls = listOf(
            "https://$domain/api/v1/turn/credential?apiKey=$encodedKey",
            "https://$domain/api/v1/turn/credentials?apiKey=$encodedKey"
        )
        for (rawEndpoint in candidateUrls) {
            var conn: HttpURLConnection? = null
            try {
                val endpoint = URL(rawEndpoint)
                conn = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 1800
                    readTimeout = 1800
                }
                if (conn.responseCode in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val arr = JSONArray(body)
                    val result = mutableListOf<PeerConnection.IceServer>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val urlsList = mutableListOf<String>()
                        val rawUrls = obj.opt("urls")
                        when (rawUrls) {
                            is String -> if (rawUrls.isNotBlank()) urlsList.add(rawUrls.trim())
                            is JSONArray -> {
                                for (j in 0 until rawUrls.length()) {
                                    val u = rawUrls.optString(j).trim()
                                    if (u.isNotBlank()) urlsList.add(u)
                                }
                            }
                        }
                        if (urlsList.isEmpty()) continue
                        val username = obj.optString("username", "")
                        val credential = obj.optString("credential", "")
                        val builder = PeerConnection.IceServer.builder(urlsList)
                        if (username.isNotBlank()) builder.setUsername(username)
                        if (credential.isNotBlank()) builder.setPassword(credential)
                        result.add(builder.createIceServer())
                    }
                    if (result.isNotEmpty()) return result
                } else {
                    Log.w(TAG, "Metered TURN API ($rawEndpoint) returned HTTP ${conn.responseCode}")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Metered TURN credential fetch error: ${e.message}")
            } finally {
                try {
                    conn?.disconnect()
                } catch (_: Exception) {}
            }
        }
        return emptyList()
    }
}
