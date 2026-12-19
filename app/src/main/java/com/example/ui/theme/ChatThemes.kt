package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

@Immutable
class ChatThemeSpec(
    val id: String,
    val label: String,
    val outgoingStart: Color,
    val outgoingEnd: Color,
    val accent: Color,
    val backdropDarkTop: Color,
    val backdropDarkBottom: Color,
    val backdropLightTop: Color,
    val backdropLightBottom: Color
) {
    val outgoingBrush: Brush = Brush.linearGradient(
        listOf(
            outgoingStart.copy(alpha = 0.88f),
            outgoingEnd.copy(alpha = 0.80f)
        )
    )
    val previewBrush: Brush = Brush.linearGradient(
        listOf(outgoingStart, outgoingEnd)
    )
    val backdropDarkBrush: Brush = Brush.verticalGradient(
        listOf(backdropDarkTop, backdropDarkBottom, Color(0xFF070C17))
    )
    val backdropLightBrush: Brush = Brush.verticalGradient(
        listOf(backdropLightTop, backdropLightBottom, Color(0xFFF3F7FE))
    )
}

object ChatThemes {
    val Classic = ChatThemeSpec(
        id = "classic",
        label = "Classic",
        outgoingStart = Color(0xFF1E6FFF),
        outgoingEnd = Color(0xFF00C2A8),
        accent = Color(0xFF2563EB),
        backdropDarkTop = Color(0xFF071022),
        backdropDarkBottom = Color(0xFF0A192F),
        backdropLightTop = Color(0xFFEAF2FF),
        backdropLightBottom = Color(0xFFECF7F8)
    )

    val Love = ChatThemeSpec(
        id = "love",
        label = "Love",
        outgoingStart = Color(0xFFFF3377),
        outgoingEnd = Color(0xFFFF6B9E),
        accent = Color(0xFFE11D64),
        backdropDarkTop = Color(0xFF1E0814),
        backdropDarkBottom = Color(0xFF150A18),
        backdropLightTop = Color(0xFFFFEEF4),
        backdropLightBottom = Color(0xFFFFF4F8)
    )

    val Ocean = ChatThemeSpec(
        id = "ocean",
        label = "Ocean",
        outgoingStart = Color(0xFF0284C7),
        outgoingEnd = Color(0xFF06B6D4),
        accent = Color(0xFF0284C7),
        backdropDarkTop = Color(0xFF041724),
        backdropDarkBottom = Color(0xFF071D2E),
        backdropLightTop = Color(0xFFE0F5FE),
        backdropLightBottom = Color(0xFFEDF9FF)
    )

    val Sunset = ChatThemeSpec(
        id = "sunset",
        label = "Sunset",
        outgoingStart = Color(0xFFF97316),
        outgoingEnd = Color(0xFFEC4899),
        accent = Color(0xFFEA580C),
        backdropDarkTop = Color(0xFF1F100B),
        backdropDarkBottom = Color(0xFF1B0C17),
        backdropLightTop = Color(0xFFFFF1E6),
        backdropLightBottom = Color(0xFFFFEEF4)
    )

    val Berry = ChatThemeSpec(
        id = "berry",
        label = "Berry",
        outgoingStart = Color(0xFF9333EA),
        outgoingEnd = Color(0xFFEC4899),
        accent = Color(0xFF9333EA),
        backdropDarkTop = Color(0xFF160921),
        backdropDarkBottom = Color(0xFF140B1F),
        backdropLightTop = Color(0xFFF6ECFF),
        backdropLightBottom = Color(0xFFFFEFF7)
    )

    val Emerald = ChatThemeSpec(
        id = "emerald",
        label = "Emerald",
        outgoingStart = Color(0xFF059669),
        outgoingEnd = Color(0xFF14B8A6),
        accent = Color(0xFF059669),
        backdropDarkTop = Color(0xFF051A16),
        backdropDarkBottom = Color(0xFF081C1E),
        backdropLightTop = Color(0xFFE6FAF3),
        backdropLightBottom = Color(0xFFECFCF9)
    )

    val Aurora = ChatThemeSpec(
        id = "aurora",
        label = "Aurora",
        outgoingStart = Color(0xFF4F46E5),
        outgoingEnd = Color(0xFF06B6D4),
        accent = Color(0xFF4F46E5),
        backdropDarkTop = Color(0xFF0B0E24),
        backdropDarkBottom = Color(0xFF071A26),
        backdropLightTop = Color(0xFFEEEDFF),
        backdropLightBottom = Color(0xFFEAF8FC)
    )

    val Midnight = ChatThemeSpec(
        id = "midnight",
        label = "Graphite",
        outgoingStart = Color(0xFF334155),
        outgoingEnd = Color(0xFF0F172A),
        accent = Color(0xFF64748B),
        backdropDarkTop = Color(0xFF090D14),
        backdropDarkBottom = Color(0xFF0F141D),
        backdropLightTop = Color(0xFFEEF1F5),
        backdropLightBottom = Color(0xFFF4F6F9)
    )

    val ALL: List<ChatThemeSpec> = listOf(
        Classic,
        Love,
        Ocean,
        Sunset,
        Berry,
        Emerald,
        Aurora,
        Midnight
    )

    private val map: Map<String, ChatThemeSpec> = ALL.associateBy { it.id }

    fun byId(id: String?): ChatThemeSpec =
        if (id.isNullOrBlank()) Classic else (map[id.lowercase()] ?: Classic)

    val QUICK_EMOJIS: List<String> = listOf(
        "👍", "❤️", "😂", "🥰", "😮", "😢",
        "😡", "🔥", "🎉", "👏", "✨", "🙏",
        "💯", "😍", "🤣", "😘", "🫡", "🤝"
    )
}
