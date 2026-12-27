package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.PostReactionType

/**
 * Glossy vector reaction badges matching Connectro's unified web & mobile design.
 */
@Composable
fun ReactionBadgeIcon(
    type: PostReactionType,
    size: Dp = 34.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 40f
        when (type) {
            PostReactionType.LIKE -> drawLikeBadge(s)
            PostReactionType.LOVE -> drawLoveBadge(s)
            PostReactionType.CARE -> drawCareBadge(s)
            PostReactionType.HAHA -> drawHahaBadge(s)
            PostReactionType.WOW -> drawWowBadge(s)
            PostReactionType.SAD -> drawSadBadge(s)
            PostReactionType.ANGRY -> drawAngryBadge(s)
        }
    }
}

@Composable
fun ReactionBadgeStack(
    types: List<PostReactionType>,
    badgeSize: Dp = 19.dp,
    ringColor: Color = MaterialTheme.colorScheme.surface,
    modifier: Modifier = Modifier
) {
    val shown = if (types.isEmpty()) listOf(PostReactionType.LIKE) else types.take(3)
    val step = badgeSize - 4.dp
    Box(
        modifier = modifier
            .width(badgeSize + step * (shown.size - 1))
            .height(badgeSize),
        contentAlignment = Alignment.CenterStart
    ) {
        shown.reversed().forEachIndexed { revIdx, rType ->
            val idx = shown.lastIndex - revIdx
            Box(
                modifier = Modifier
                    .offset(x = step * idx)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .border(1.5.dp, ringColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                ReactionBadgeIcon(type = rType, size = badgeSize - 1.dp)
            }
        }
    }
}

private fun DrawScope.drawGlossHighlight(s: Float, alpha: Float = 0.22f, cy: Float = 9.5f) {
    drawOval(
        color = Color.White.copy(alpha = alpha),
        topLeft = Offset(7f * s, (cy - 3.3f) * s),
        size = Size(15f * s, 6.6f * s)
    )
}

private fun DrawScope.drawLikeBadge(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF3B93FF), Color(0xFF1877F2), Color(0xFF0C56C9)),
            start = Offset(6f * s, 2f * s),
            end = Offset(34f * s, 38f * s)
        ),
        radius = 19f * s,
        center = Offset(20f * s, 20f * s)
    )
    drawGlossHighlight(s, 0.18f)
    // Cuff
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(10.2f * s, 18.2f * s),
        size = Size(4.5f * s, 11.2f * s),
        cornerRadius = CornerRadius(1.6f * s, 1.6f * s)
    )
    // Thumb & hand
    val hand = Path().apply {
        moveTo(16.4f * s, 18.8f * s)
        lineTo(16.4f * s, 28.4f * s)
        cubicTo(16.4f * s, 29f * s, 16.9f * s, 29.4f * s, 17.5f * s, 29.4f * s)
        lineTo(25.7f * s, 29.4f * s)
        cubicTo(27.2f * s, 29.4f * s, 28.4f * s, 28.4f * s, 28.7f * s, 26.9f * s)
        lineTo(30.2f * s, 20.4f * s)
        cubicTo(30.6f * s, 18.6f * s, 29.2f * s, 16.8f * s, 27.3f * s, 16.8f * s)
        lineTo(22.6f * s, 16.8f * s)
        lineTo(23.5f * s, 12.6f * s)
        cubicTo(23.8f * s, 11.2f * s, 23f * s, 9.7f * s, 21.6f * s, 9.3f * s)
        cubicTo(20.9f * s, 9.1f * s, 20.2f * s, 9.4f * s, 19.9f * s, 10f * s)
        lineTo(16.4f * s, 17.5f * s)
        close()
    }
    drawPath(hand, color = Color.White)
}

private fun DrawScope.drawLoveBadge(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFF6B86), Color(0xFFF33E58), Color(0xFFD11C3B)),
            start = Offset(8f * s, 2f * s),
            end = Offset(32f * s, 38f * s)
        ),
        radius = 19f * s,
        center = Offset(20f * s, 20f * s)
    )
    drawGlossHighlight(s, 0.2f)
    val heart = Path().apply {
        moveTo(20f * s, 30.2f * s)
        cubicTo(19.6f * s, 30.2f * s, 19.2f * s, 30f * s, 18.9f * s, 29.8f * s)
        cubicTo(13.6f * s, 25.5f * s, 9.8f * s, 21.9f * s, 9.8f * s, 17.2f * s)
        cubicTo(9.8f * s, 13.8f * s, 12.5f * s, 11.2f * s, 15.7f * s, 11.2f * s)
        cubicTo(17.6f * s, 11.2f * s, 19.2f * s, 12.1f * s, 20f * s, 13.5f * s)
        cubicTo(20.8f * s, 12.1f * s, 22.4f * s, 11.2f * s, 24.3f * s, 11.2f * s)
        cubicTo(27.5f * s, 11.2f * s, 30.2f * s, 13.8f * s, 30.2f * s, 17.2f * s)
        cubicTo(30.2f * s, 21.9f * s, 26.4f * s, 25.5f * s, 21.1f * s, 29.8f * s)
        cubicTo(20.8f * s, 30f * s, 20.4f * s, 30.2f * s, 20f * s, 30.2f * s)
        close()
    }
    drawPath(heart, color = Color.White)
}

private fun DrawScope.drawCareBadge(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFE97A), Color(0xFFFFC940), Color(0xFFF59E0B)),
            start = Offset(10f * s, 3f * s),
            end = Offset(30f * s, 38f * s)
        ),
        radius = 18f * s,
        center = Offset(20f * s, 19.5f * s)
    )
    drawGlossHighlight(s, 0.22f)
    // Rosy cheeks
    drawOval(Color(0x52FF7B54), Offset(8.3f * s, 17.5f * s), Size(6.4f * s, 4f * s))
    drawOval(Color(0x52FF7B54), Offset(25.3f * s, 17.5f * s), Size(6.4f * s, 4f * s))
    // Eyebrows
    val lb = Path().apply {
        moveTo(10.5f * s, 11.8f * s)
        cubicTo(11.6f * s, 10.6f * s, 13.6f * s, 10.2f * s, 15.1f * s, 10.9f * s)
    }
    val rb = Path().apply {
        moveTo(29.5f * s, 11.8f * s)
        cubicTo(28.4f * s, 10.6f * s, 26.4f * s, 10.2f * s, 24.9f * s, 10.9f * s)
    }
    drawPath(lb, Color(0xFF7A3E10), style = Stroke(1.7f * s, cap = StrokeCap.Round))
    drawPath(rb, Color(0xFF7A3E10), style = Stroke(1.7f * s, cap = StrokeCap.Round))
    // Sweet closed eyes
    val le = Path().apply {
        moveTo(11.6f * s, 16.6f * s)
        cubicTo(12.3f * s, 15.2f * s, 14.3f * s, 15.1f * s, 15.1f * s, 16.5f * s)
    }
    val re = Path().apply {
        moveTo(24.9f * s, 16.5f * s)
        cubicTo(25.7f * s, 15.1f * s, 27.7f * s, 15.2f * s, 28.4f * s, 16.6f * s)
    }
    drawPath(le, Color(0xFF3B2314), style = Stroke(2.1f * s, cap = StrokeCap.Round))
    drawPath(re, Color(0xFF3B2314), style = Stroke(2.1f * s, cap = StrokeCap.Round))
    // Gentle smile
    val sm = Path().apply {
        moveTo(17.2f * s, 19.6f * s)
        cubicTo(18.3f * s, 20.9f * s, 21.7f * s, 20.9f * s, 22.8f * s, 19.6f * s)
    }
    drawPath(sm, Color(0xFF3B2314), style = Stroke(1.8f * s, cap = StrokeCap.Round))
    // Red hugged heart
    val heart = Path().apply {
        moveTo(19.8f * s, 38.2f * s)
        cubicTo(19.3f * s, 38.2f * s, 18.8f * s, 38f * s, 18.5f * s, 37.7f * s)
        cubicTo(13.8f * s, 33.8f * s, 10.7f * s, 30.8f * s, 10.7f * s, 27.1f * s)
        cubicTo(10.7f * s, 24.1f * s, 13f * s, 21.9f * s, 15.9f * s, 21.9f * s)
        cubicTo(17.6f * s, 21.9f * s, 19f * s, 22.7f * s, 19.8f * s, 24f * s)
        cubicTo(20.6f * s, 22.7f * s, 22f * s, 21.9f * s, 23.7f * s, 21.9f * s)
        cubicTo(26.6f * s, 21.9f * s, 28.9f * s, 24.1f * s, 28.9f * s, 27.1f * s)
        cubicTo(28.9f * s, 30.8f * s, 25.8f * s, 33.8f * s, 21.1f * s, 37.7f * s)
        cubicTo(20.8f * s, 38f * s, 20.3f * s, 38.2f * s, 19.8f * s, 38.2f * s)
        close()
    }
    drawPath(
        heart,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFF5F78), Color(0xFFE11D48)),
            start = Offset(12f * s, 20f * s),
            end = Offset(27f * s, 37f * s)
        )
    )
    rotate(-25f, pivot = Offset(15.3f * s, 25.5f * s)) {
        drawOval(Color.White.copy(alpha = 0.35f), Offset(13.1f * s, 24.3f * s), Size(4.4f * s, 2.4f * s))
    }
    // Hugging arms
    val la = Path().apply {
        moveTo(5.5f * s, 23.8f * s)
        cubicTo(7.8f * s, 26.8f * s, 11.4f * s, 28.3f * s, 14.3f * s, 29f * s)
        cubicTo(15.5f * s, 29.3f * s, 16.1f * s, 30.7f * s, 15.4f * s, 31.8f * s)
        cubicTo(14.8f * s, 32.8f * s, 13.5f * s, 33.1f * s, 12.2f * s, 32.7f * s)
        cubicTo(8.2f * s, 31.6f * s, 4.6f * s, 29f * s, 3f * s, 25.6f * s)
        cubicTo(2.5f * s, 24.6f * s, 4.6f * s, 22.6f * s, 5.5f * s, 23.8f * s)
        close()
    }
    val ra = Path().apply {
        moveTo(34.5f * s, 23.8f * s)
        cubicTo(32.2f * s, 26.8f * s, 28.6f * s, 28.3f * s, 25.7f * s, 29f * s)
        cubicTo(24.5f * s, 29.3f * s, 23.9f * s, 30.7f * s, 24.6f * s, 31.8f * s)
        cubicTo(25.2f * s, 32.8f * s, 26.5f * s, 33.1f * s, 27.8f * s, 32.7f * s)
        cubicTo(31.8f * s, 31.6f * s, 35.4f * s, 29f * s, 37f * s, 25.6f * s)
        cubicTo(37.5f * s, 24.6f * s, 35.4f * s, 22.6f * s, 34.5f * s, 23.8f * s)
        close()
    }
    drawPath(la, Color(0xFFFBBF24))
    drawPath(la, Color(0xFFD97706), style = Stroke(0.9f * s))
    drawPath(ra, Color(0xFFFBBF24))
    drawPath(ra, Color(0xFFD97706), style = Stroke(0.9f * s))
}

private fun DrawScope.drawHahaBadge(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFE97A), Color(0xFFFFC940), Color(0xFFF59E0B)),
            start = Offset(10f * s, 2f * s),
            end = Offset(30f * s, 38f * s)
        ),
        radius = 19f * s,
        center = Offset(20f * s, 20f * s)
    )
    drawGlossHighlight(s, 0.24f)
    val le = Path().apply {
        moveTo(9.6f * s, 13.8f * s)
        lineTo(15.6f * s, 16.3f * s)
        lineTo(9.6f * s, 18.8f * s)
    }
    val re = Path().apply {
        moveTo(30.4f * s, 13.8f * s)
        lineTo(24.4f * s, 16.3f * s)
        lineTo(30.4f * s, 18.8f * s)
    }
    drawPath(le, Color(0xFF3B2314), style = Stroke(2.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(re, Color(0xFF3B2314), style = Stroke(2.5f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    val mouth = Path().apply {
        moveTo(8.5f * s, 22.6f * s)
        cubicTo(8.5f * s, 21.8f * s, 9.2f * s, 21.3f * s, 10f * s, 21.3f * s)
        lineTo(30f * s, 21.3f * s)
        cubicTo(30.8f * s, 21.3f * s, 31.5f * s, 21.8f * s, 31.5f * s, 22.6f * s)
        cubicTo(31.2f * s, 29.3f * s, 26.2f * s, 33.8f * s, 20f * s, 33.8f * s)
        cubicTo(13.8f * s, 33.8f * s, 8.8f * s, 29.3f * s, 8.5f * s, 22.6f * s)
        close()
    }
    drawPath(mouth, Color(0xFF4A210B))
    val tongue = Path().apply {
        moveTo(13.2f * s, 29.9f * s)
        cubicTo(15.1f * s, 27.6f * s, 17.4f * s, 26.7f * s, 20f * s, 26.7f * s)
        cubicTo(22.6f * s, 26.7f * s, 24.9f * s, 27.6f * s, 26.8f * s, 29.9f * s)
        cubicTo(24.9f * s, 32.3f * s, 22.6f * s, 33.5f * s, 20f * s, 33.5f * s)
        cubicTo(17.4f * s, 33.5f * s, 15.1f * s, 32.3f * s, 13.2f * s, 29.9f * s)
        close()
    }
    drawPath(tongue, Color(0xFFF45B7A))
}

private fun DrawScope.drawWowBadge(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFE97A), Color(0xFFFFC940), Color(0xFFF59E0B)),
            start = Offset(10f * s, 2f * s),
            end = Offset(30f * s, 38f * s)
        ),
        radius = 19f * s,
        center = Offset(20f * s, 20f * s)
    )
    drawGlossHighlight(s, 0.24f)
    val lb = Path().apply {
        moveTo(9.8f * s, 11.4f * s)
        cubicTo(11.4f * s, 9.2f * s, 14.3f * s, 9.2f * s, 15.9f * s, 10.9f * s)
    }
    val rb = Path().apply {
        moveTo(24.1f * s, 10.9f * s)
        cubicTo(25.7f * s, 9.2f * s, 28.6f * s, 9.2f * s, 30.2f * s, 11.4f * s)
    }
    drawPath(lb, Color(0xFF7A3E10), style = Stroke(2.1f * s, cap = StrokeCap.Round))
    drawPath(rb, Color(0xFF7A3E10), style = Stroke(2.1f * s, cap = StrokeCap.Round))
    drawOval(Color(0xFF3B2314), Offset(11f * s, 14f * s), Size(4.8f * s, 6.4f * s))
    drawOval(Color(0xFF3B2314), Offset(24.2f * s, 14f * s), Size(4.8f * s, 6.4f * s))
    drawOval(Color(0xFF4A210B), Offset(15.1f * s, 21.4f * s), Size(9.8f * s, 12.8f * s))
    drawOval(Color(0x738C3F28), Offset(16.9f * s, 29.7f * s), Size(6.2f * s, 3.6f * s))
}

private fun DrawScope.drawSadBadge(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFFFE97A), Color(0xFFFFC940), Color(0xFFF59E0B)),
            start = Offset(10f * s, 2f * s),
            end = Offset(30f * s, 38f * s)
        ),
        radius = 19f * s,
        center = Offset(20f * s, 20f * s)
    )
    drawGlossHighlight(s, 0.22f)
    val lb = Path().apply {
        moveTo(9.8f * s, 14.8f * s)
        cubicTo(11.4f * s, 13.4f * s, 13.8f * s, 12.8f * s, 15.8f * s, 12.4f * s)
    }
    val rb = Path().apply {
        moveTo(30.2f * s, 14.8f * s)
        cubicTo(28.6f * s, 13.4f * s, 26.2f * s, 12.8f * s, 24.2f * s, 12.4f * s)
    }
    drawPath(lb, Color(0xFF7A3E10), style = Stroke(2.1f * s, cap = StrokeCap.Round))
    drawPath(rb, Color(0xFF7A3E10), style = Stroke(2.1f * s, cap = StrokeCap.Round))
    drawCircle(Color(0xFF3B2314), 2.6f * s, Offset(13.5f * s, 19.2f * s))
    drawCircle(Color(0xFF3B2314), 2.6f * s, Offset(26.5f * s, 19.2f * s))
    val frown = Path().apply {
        moveTo(14.2f * s, 29.8f * s)
        cubicTo(16.1f * s, 26.4f * s, 23.9f * s, 26.4f * s, 25.8f * s, 29.8f * s)
    }
    drawPath(frown, Color(0xFF4A210B), style = Stroke(2.3f * s, cap = StrokeCap.Round))
    val tear = Path().apply {
        moveTo(11f * s, 22.8f * s)
        cubicTo(11f * s, 22.8f * s, 7.5f * s, 27.6f * s, 7.5f * s, 30.2f * s)
        cubicTo(7.5f * s, 32.3f * s, 9.1f * s, 33.8f * s, 11f * s, 33.8f * s)
        cubicTo(12.9f * s, 33.8f * s, 14.5f * s, 32.3f * s, 14.5f * s, 30.2f * s)
        cubicTo(14.5f * s, 27.6f * s, 11f * s, 22.8f * s, 11f * s, 22.8f * s)
        close()
    }
    drawPath(
        tear,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF6CD4FF), Color(0xFF1877F2)),
            start = Offset(9f * s, 22f * s),
            end = Offset(12f * s, 35f * s)
        )
    )
    rotate(-15f, pivot = Offset(9.8f * s, 29.4f * s)) {
        drawOval(Color.White.copy(alpha = 0.55f), Offset(8.8f * s, 27.6f * s), Size(2f * s, 3.6f * s))
    }
}

private fun DrawScope.drawAngryBadge(s: Float) {
    drawCircle(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFF04724), Color(0xFFFF7A33), Color(0xFFFFCB57)),
            startY = 1f * s,
            endY = 39f * s
        ),
        radius = 19f * s,
        center = Offset(20f * s, 20f * s)
    )
    drawGlossHighlight(s, 0.16f, cy = 9f)
    drawLine(Color(0xFF3B180B), Offset(9.6f * s, 16.4f * s), Offset(17f * s, 19.6f * s), strokeWidth = 2.6f * s, cap = StrokeCap.Round)
    drawLine(Color(0xFF3B180B), Offset(30.4f * s, 16.4f * s), Offset(23f * s, 19.6f * s), strokeWidth = 2.6f * s, cap = StrokeCap.Round)
    drawOval(Color(0xFF3B180B), Offset(11.1f * s, 19.4f * s), Size(4.8f * s, 4.4f * s))
    drawOval(Color(0xFF3B180B), Offset(24.1f * s, 19.4f * s), Size(4.8f * s, 4.4f * s))
    val scowl = Path().apply {
        moveTo(14.2f * s, 30.8f * s)
        cubicTo(14.8f * s, 28.4f * s, 17.2f * s, 27.6f * s, 20f * s, 27.6f * s)
        cubicTo(22.8f * s, 27.6f * s, 25.2f * s, 28.4f * s, 25.8f * s, 30.8f * s)
        cubicTo(25.2f * s, 31.6f * s, 14.8f * s, 31.6f * s, 14.2f * s, 30.8f * s)
        close()
    }
    drawPath(scowl, Color(0xFF4A1E0C))
}
