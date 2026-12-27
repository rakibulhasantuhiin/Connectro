package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset

/**
 * Shared spring physics tokens tuned for low-end-friendly GPU-composited transitions.
 * Keep stiffness high enough that taps feel instant while preserving a subtle, natural settle.
 */
object MotionSpecs {
    val NavSlideSpring = spring<IntOffset>(
        dampingRatio = 0.86f,
        stiffness = 460f
    )

    val ModalSlideSpring = spring<IntOffset>(
        dampingRatio = 0.84f,
        stiffness = 420f
    )

    val ModalScaleSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 460f
    )

    val BouncyScaleSpring = spring<Float>(
        dampingRatio = 0.62f,
        stiffness = 480f
    )

    val SnappyFloatSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = 520f
    )

    val BannerSlideSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    val OverlayFadeSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 540f
    )

    val PaneSlideSpring = spring<IntOffset>(
        dampingRatio = 0.85f,
        stiffness = 480f
    )

    val TabSlideSpring = spring<IntOffset>(
        dampingRatio = 0.94f,
        stiffness = 1250f
    )

    val TabIndicatorSpring = spring<Float>(
        dampingRatio = 0.88f,
        stiffness = 1150f
    )

    val TabIconScaleSpring = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = 950f
    )
}

/**
 * Lightweight GPU-only spring entrance for dialog content (scale + slight vertical lift + alpha).
 * Runs inside graphicsLayer so child subtrees never re-measure or recompose during the spring.
 */
@Composable
fun SpringModalEntrance(
    modifier: Modifier = Modifier,
    initialScale: Float = 0.90f,
    initialTranslationY: Float = 28f,
    content: @Composable () -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = MotionSpecs.ModalScaleSpring,
        label = "spring_modal_entrance"
    )

    Box(
        modifier = modifier.graphicsLayer {
            val clamped = progress.coerceIn(0f, 1.08f)
            val s = initialScale + (1f - initialScale) * clamped
            scaleX = s
            scaleY = s
            translationY = initialTranslationY * (1f - clamped)
            alpha = progress.coerceIn(0f, 1f)
        }
    ) {
        content()
    }
}

/**
 * Gentle spring rise for content inside bottom sheets so opening feels tactile and responsive.
 */
@Composable
fun SpringSheetContentEntrance(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = MotionSpecs.SnappyFloatSpring,
        label = "spring_sheet_entrance"
    )

    Box(
        modifier = modifier.graphicsLayer {
            val clamped = progress.coerceIn(0f, 1.04f)
            translationY = 22f * (1f - clamped)
            alpha = progress.coerceIn(0f, 1f)
        }
    ) {
        content()
    }
}
