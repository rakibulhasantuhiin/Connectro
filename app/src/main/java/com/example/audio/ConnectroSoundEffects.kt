package com.example.audio

import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.net.Uri
import android.os.SystemClock
import com.example.R
import java.util.concurrent.ConcurrentHashMap

/**
 * Low-latency subtle Messenger-style sound effects for send, receive, and incoming call rings.
 * Respects system Silent / Vibrate ringer modes and debounces bursts for low-end friendliness.
 */
object ConnectroSoundEffects {
    private const val SEND_DEBOUNCE_MS = 120L
    private const val RECEIVE_DEBOUNCE_MS = 350L

    private const val SEND_VOLUME = 0.55f
    private const val RECEIVE_VOLUME = 0.62f

    @Volatile
    private var soundPool: SoundPool? = null
    private var sendSoundId: Int = 0
    private var receiveSoundId: Int = 0
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()
    private val pendingPlay = ConcurrentHashMap<Int, Float>()

    @Volatile
    private var lastSendPlayedMs: Long = 0L

    @Volatile
    private var lastReceivePlayedMs: Long = 0L

    fun warmup(context: Context) {
        ensurePool(context.applicationContext)
    }

    fun playMessageSend(context: Context) {
        val appCtx = context.applicationContext
        if (!shouldPlaySubtleUiSound(appCtx)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastSendPlayedMs < SEND_DEBOUNCE_MS) return
        lastSendPlayedMs = now
        val pool = ensurePool(appCtx) ?: return
        playClip(pool, sendSoundId, SEND_VOLUME)
    }

    fun playMessageReceive(context: Context) {
        val appCtx = context.applicationContext
        if (!shouldPlaySubtleUiSound(appCtx)) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastReceivePlayedMs < RECEIVE_DEBOUNCE_MS) return
        lastReceivePlayedMs = now
        val pool = ensurePool(appCtx) ?: return
        playClip(pool, receiveSoundId, RECEIVE_VOLUME)
    }

    fun getIncomingRingUri(context: Context): Uri {
        return Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath(R.raw.sfx_incoming_ring.toString())
            .build()
    }

    fun getMessageReceiveUri(context: Context): Uri {
        return Uri.Builder()
            .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
            .authority(context.packageName)
            .appendPath(R.raw.sfx_message_receive.toString())
            .build()
    }

    private fun shouldPlaySubtleUiSound(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
            am.ringerMode == AudioManager.RINGER_MODE_NORMAL
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    private fun ensurePool(appContext: Context): SoundPool? {
        soundPool?.let { return it }
        return try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val pool = SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(attrs)
                .build()
            pool.setOnLoadCompleteListener { sp, sampleId, status ->
                if (status == 0) {
                    loadedIds.add(sampleId)
                    val vol = pendingPlay.remove(sampleId)
                    if (vol != null) {
                        try {
                            sp.play(sampleId, vol, vol, 1, 0, 1f)
                        } catch (_: Exception) {}
                    }
                } else {
                    pendingPlay.remove(sampleId)
                }
            }
            sendSoundId = pool.load(appContext, R.raw.sfx_message_send, 1)
            receiveSoundId = pool.load(appContext, R.raw.sfx_message_receive, 1)
            soundPool = pool
            pool
        } catch (_: Exception) {
            null
        }
    }

    private fun playClip(pool: SoundPool, soundId: Int, volume: Float) {
        if (soundId == 0) return
        try {
            if (loadedIds.contains(soundId)) {
                pool.play(soundId, volume, volume, 1, 0, 1f)
            } else {
                pendingPlay[soundId] = volume
            }
        } catch (_: Exception) {}
    }
}
