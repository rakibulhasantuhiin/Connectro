package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.example.notifications.ConnectroLiveSyncManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.util.Patterns
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.AuthService
import com.example.data.FirestoreProvider
import com.example.data.MediaUtils
import com.example.data.ThemePreferences
import com.example.data.UsernameGenerator
import com.example.model.AccountPrivacy
import com.example.model.UserProfile
import com.example.ui.components.AvatarView
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LiquidGlassIconButton
import com.example.ui.components.liquidBackdrop
import com.example.ui.components.liquidGlass
import com.example.ui.theme.CobaltDark
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MotionSpecs
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.VioletAccent
import com.example.viewmodel.SessionViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private val LimitsBlue = Color(0xFF60A5FA)
private val LimitsCyan = Color(0xFF22D3EE)
private val LimitsEmerald = Color(0xFF34D399)

@Composable
private fun ConnectroAuroraBackground(
    isDark: Boolean,
    showOrbitalCenter: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "connectro_aurora")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_drift"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aurora_pulse"
    )

    val baseBrush = if (isDark) {
        Brush.verticalGradient(
            listOf(Color(0xFF02060E), Color(0xFF040B16), Color(0xFF02050B))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xFFF2F7FF), Color(0xFFFFFFFF), Color(0xFFEAFBF7))
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush)
    ) {
        val w = size.width
        val h = size.height
        val minDim = size.minDimension

        // Slowly drifting aurora glow orbs matched to "limits." (blue -> cyan -> emerald)
        val blueCenter = Offset(
            x = w * (0.24f + 0.14f * cos(drift)),
            y = h * (0.22f + 0.08f * sin(drift))
        )
        val blueRadius = minDim * 0.78f * pulse
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LimitsBlue.copy(alpha = if (isDark) 0.28f else 0.18f),
                    Color.Transparent
                ),
                center = blueCenter,
                radius = blueRadius
            ),
            radius = blueRadius,
            center = blueCenter
        )

        val cyanCenter = Offset(
            x = w * (0.78f - 0.14f * sin(drift)),
            y = h * (0.34f + 0.10f * cos(drift))
        )
        val cyanRadius = minDim * 0.72f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LimitsCyan.copy(alpha = if (isDark) 0.24f else 0.16f),
                    Color.Transparent
                ),
                center = cyanCenter,
                radius = cyanRadius
            ),
            radius = cyanRadius,
            center = cyanCenter
        )

        val emeraldCenter = Offset(
            x = w * (0.50f + 0.18f * cos(drift + 2.1f)),
            y = h * (0.76f + 0.08f * sin(drift + 1.4f))
        )
        val emeraldRadius = minDim * 0.76f * (2.0f - pulse).coerceIn(0.88f, 1.12f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    LimitsEmerald.copy(alpha = if (isDark) 0.22f else 0.15f),
                    Color.Transparent
                ),
                center = emeraldCenter,
                radius = emeraldRadius
            ),
            radius = emeraldRadius,
            center = emeraldCenter
        )

        if (showOrbitalCenter) {
            val orbCenter = Offset(w * 0.5f, h * 0.34f)
            val sweepColors = listOf(
                LimitsBlue.copy(alpha = 0.05f),
                LimitsBlue.copy(alpha = 0.55f),
                LimitsCyan.copy(alpha = 0.65f),
                LimitsEmerald.copy(alpha = 0.50f),
                LimitsEmerald.copy(alpha = 0.04f)
            )

            // Outer ambient halo
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        LimitsCyan.copy(alpha = 0.18f * pulse),
                        LimitsBlue.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = orbCenter,
                    radius = minDim * 0.48f
                ),
                radius = minDim * 0.48f,
                center = orbCenter
            )

            // Faint base rings
            val outerR = minDim * 0.36f
            val innerR = minDim * 0.25f
            drawCircle(
                color = Color.White.copy(alpha = 0.06f),
                radius = outerR,
                center = orbCenter,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = innerR,
                center = orbCenter,
                style = Stroke(width = 1.dp.toPx())
            )

            // Luminous animated orbital arcs
            val deg = (drift * 180f / PI.toFloat())
            drawArc(
                brush = Brush.horizontalGradient(sweepColors, startX = orbCenter.x - outerR, endX = orbCenter.x + outerR),
                startAngle = deg,
                sweepAngle = 115f,
                useCenter = false,
                topLeft = Offset(orbCenter.x - outerR, orbCenter.y - outerR),
                size = Size(outerR * 2f, outerR * 2f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.horizontalGradient(sweepColors.reversed(), startX = orbCenter.x - innerR, endX = orbCenter.x + innerR),
                startAngle = -deg * 1.4f + 40f,
                sweepAngle = 95f,
                useCenter = false,
                topLeft = Offset(orbCenter.x - innerR, orbCenter.y - innerR),
                size = Size(innerR * 2f, innerR * 2f),
                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
            )

            // Orbiting luminous dot nodes
            val outerNodeAngle = drift + 2.0f
            val outerNode = Offset(
                x = orbCenter.x + outerR * cos(outerNodeAngle),
                y = orbCenter.y + outerR * sin(outerNodeAngle)
            )
            drawCircle(
                color = LimitsCyan.copy(alpha = 0.35f),
                radius = 9.dp.toPx(),
                center = outerNode
            )
            drawCircle(
                color = Color.White,
                radius = 3.2.dp.toPx(),
                center = outerNode
            )

            val innerNodeAngle = -drift * 1.4f + 2.35f
            val innerNode = Offset(
                x = orbCenter.x + innerR * cos(innerNodeAngle),
                y = orbCenter.y + innerR * sin(innerNodeAngle)
            )
            drawCircle(
                color = LimitsEmerald.copy(alpha = 0.38f),
                radius = 7.dp.toPx(),
                center = innerNode
            )
            drawCircle(
                color = LimitsEmerald,
                radius = 3.dp.toPx(),
                center = innerNode
            )
        }
    }
}

@Composable
fun WelcomeScreen(onGetStarted: () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val heroProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = MotionSpecs.ModalScaleSpring,
        label = "welcome_hero_enter"
    )
    val contentProgress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "welcome_content_enter"
    )

    val emblemFloat = rememberInfiniteTransition(label = "welcome_emblem_float")
    val emblemOffsetY by emblemFloat.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emblem_float_y"
    )

    val ctaInteraction = remember { MutableInteractionSource() }
    val ctaPressed by ctaInteraction.collectIsPressedAsState()
    val ctaScale by animateFloatAsState(
        targetValue = if (ctaPressed) 0.96f else 1f,
        animationSpec = MotionSpecs.BouncyScaleSpring,
        label = "welcome_cta_scale"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        // Pure deep-black animated aurora background matched to "limits." gradient
        ConnectroAuroraBackground(
            isDark = true,
            showOrbitalCenter = true
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Minimal Top Brand Lockup
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = heroProgress.coerceIn(0f, 1f)
                        translationY = -14f * (1f - heroProgress)
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
                        .padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_connectro_icon_fg),
                        contentDescription = "Connectro logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Connectro",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp
                    )
                }
            }

            // Clean Floating Center Emblem inside the animated orbital rings
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .graphicsLayer {
                            val s = 0.86f + 0.14f * heroProgress
                            scaleX = s
                            scaleY = s
                            alpha = heroProgress.coerceIn(0f, 1f)
                            translationY = emblemOffsetY
                        }
                        .size(104.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    LimitsBlue.copy(alpha = 0.26f),
                                    LimitsCyan.copy(alpha = 0.22f),
                                    LimitsEmerald.copy(alpha = 0.22f)
                                )
                            )
                        )
                        .border(
                            width = 1.4.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    LimitsBlue.copy(alpha = 0.72f),
                                    LimitsCyan.copy(alpha = 0.65f),
                                    LimitsEmerald.copy(alpha = 0.68f)
                                )
                            ),
                            shape = RoundedCornerShape(30.dp)
                        )
                        .padding(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_connectro_icon_fg),
                        contentDescription = "Connectro emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(22.dp))
                    )
                }
            }

            // Bottom Open Editorial Copy + Feature Pills + Luminous CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = contentProgress.coerceIn(0f, 1f)
                        translationY = 30f * (1f - contentProgress)
                    },
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "Talk without",
                    fontSize = 38.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.1).sp,
                    color = Color.White
                )
                Text(
                    text = "limits.",
                    fontSize = 40.sp,
                    lineHeight = 44.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1.1).sp,
                    style = TextStyle(
                        brush = Brush.horizontalGradient(
                            listOf(LimitsBlue, LimitsCyan, LimitsEmerald)
                        )
                    )
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = "Instant chats, crystal-clear HD calls, and stories — crafted with smooth liquid glass speed.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color(0xFFCBD5E1),
                    lineHeight = 23.sp
                )

                Spacer(Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WelcomeFeaturePill(
                        icon = Icons.Filled.Bolt,
                        label = "Instant",
                        accent = LimitsBlue,
                        modifier = Modifier.weight(1f)
                    )
                    WelcomeFeaturePill(
                        icon = Icons.Filled.Videocam,
                        label = "HD Calls",
                        accent = LimitsCyan,
                        modifier = Modifier.weight(1f)
                    )
                    WelcomeFeaturePill(
                        icon = Icons.Filled.Lock,
                        label = "Private",
                        accent = LimitsEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(24.dp))

                // Hero Pill Get Started Button matched to "limits." gradient
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .graphicsLayer {
                            scaleX = ctaScale
                            scaleY = ctaScale
                        }
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(29.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF2563EB),
                                    Color(0xFF0891B2),
                                    Color(0xFF10B981)
                                )
                            )
                        )
                        .border(
                            width = 1.2.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.50f),
                                    Color.White.copy(alpha = 0.14f)
                                )
                            ),
                            shape = RoundedCornerShape(29.dp)
                        )
                        .clickable(
                            interactionSource = ctaInteraction,
                            indication = null,
                            onClick = onGetStarted
                        )
                        .padding(start = 24.dp, end = 8.dp)
                        .testTag("welcome_get_started_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Spacer(Modifier.width(42.dp))
                        Text(
                            text = "Get Started",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.2.sp,
                            color = Color.White
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun WelcomeFeaturePill(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.92f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun GoogleBrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.19f
        val pad = stroke / 2f
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val topLeft = Offset(pad, pad)
        // Red
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = -140f,
            sweepAngle = 98f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Yellow
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 140f,
            sweepAngle = 82f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Green
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 42f,
            sweepAngle = 98f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue arc
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -10f,
            sweepAngle = 54f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Butt)
        )
        // Blue crossbar
        val cy = size.height / 2f
        drawLine(
            color = Color(0xFF4285F4),
            start = Offset(size.width * 0.50f, cy),
            end = Offset(size.width - pad, cy),
            strokeWidth = stroke,
            cap = StrokeCap.Butt
        )
    }
}

@Composable
fun GoogleSignInScreen(
    onAuthSuccess: () -> Unit,
    onBackToWelcome: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val prefs = remember(context) { ThemePreferences(context.applicationContext) }
    val db = remember(context) { FirestoreProvider.getInstance(context) }
    val rememberedEmail by prefs.lastSignedInEmailFlow.collectAsStateWithLifecycle(initialValue = "")

    var isLoading by remember { mutableStateOf(false) }
    var isQuickLoginLoading by remember { mutableStateOf(false) }
    var quickEmail by rememberSaveable { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var needsGoogleRegistrationMsg by remember { mutableStateOf<String?>(null) }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val enterHeader by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = MotionSpecs.ModalScaleSpring,
        label = "signin_header_enter"
    )
    val enterCard by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "signin_card_enter"
    )

    val isDark = MaterialTheme.colorScheme.background.red < 0.25f

    // Explicit high-contrast semantic colors so both Dark & Light mode are razor sharp
    val titleColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0A1628)
    val subtitleColor = if (isDark) Color(0xFFCBD5E1) else Color(0xFF475569)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val glassCardBg = if (isDark) {
        Brush.verticalGradient(
            listOf(Color(0xD9101B33), Color(0xE80A1224))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color(0xEBFFFFFF), Color(0xE0F4F8FF))
        )
    }
    val glassCardBorder = if (isDark) {
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.28f), CyanPulse.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
        )
    } else {
        Brush.linearGradient(
            listOf(Color.White, CobaltPrimary.copy(alpha = 0.18f), Color.White.copy(alpha = 0.8f))
        )
    }

    LaunchedEffect(rememberedEmail) {
        if (quickEmail.isBlank() && rememberedEmail.isNotBlank()) {
            quickEmail = rememberedEmail
        }
    }

    LaunchedEffect(Unit) {
        AuthService.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Pure animated color-matched background (no static image)
        ConnectroAuroraBackground(
            isDark = isDark,
            showOrbitalCenter = false
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .widthIn(max = 480.dp)
                .align(Alignment.Center)
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            // Minimal Top Bar: ONLY circular Back button (no Secure Access pill)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .graphicsLayer {
                        alpha = enterHeader.coerceIn(0f, 1f)
                        translationY = -10f * (1f - enterHeader)
                    }
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.88f))
                    .border(
                        1.dp,
                        if (isDark) Color.White.copy(alpha = 0.20f) else LimitsBlue.copy(alpha = 0.22f),
                        CircleShape
                    )
                    .clickable(onClick = onBackToWelcome)
                    .testTag("signin_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = titleColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Centered Clean Sign-In Block (no footer clutter)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = enterHeader.coerceIn(0f, 1f)
                            translationY = 16f * (1f - enterHeader)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(76.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        LimitsBlue.copy(alpha = if (isDark) 0.24f else 0.16f),
                                        LimitsCyan.copy(alpha = if (isDark) 0.20f else 0.14f),
                                        LimitsEmerald.copy(alpha = if (isDark) 0.20f else 0.14f)
                                    )
                                )
                            )
                            .border(
                                1.3.dp,
                                Brush.linearGradient(
                                    listOf(
                                        LimitsBlue.copy(alpha = if (isDark) 0.65f else 0.45f),
                                        LimitsCyan.copy(alpha = if (isDark) 0.55f else 0.40f),
                                        LimitsEmerald.copy(alpha = if (isDark) 0.55f else 0.40f)
                                    )
                                ),
                                RoundedCornerShape(24.dp)
                            )
                            .padding(7.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_connectro_icon_fg),
                            contentDescription = "Connectro logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(17.dp))
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    Text(
                        text = "Sign in to Connectro",
                        fontSize = 29.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.7).sp,
                        textAlign = TextAlign.Center,
                        color = titleColor
                    )

                    Spacer(Modifier.height(8.dp))

                    Text(
                        text = "Register once with Google, then log back in anytime with just your Gmail.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = subtitleColor,
                        lineHeight = 21.sp,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }

                Spacer(Modifier.height(28.dp))

                // Minimal Frosted Liquid Glass Sign-In Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = enterCard.coerceIn(0f, 1f)
                            translationY = 24f * (1f - enterCard)
                            val s = 0.96f + 0.04f * enterCard.coerceIn(0f, 1.04f)
                            scaleX = s
                            scaleY = s
                        }
                        .clip(RoundedCornerShape(28.dp))
                        .background(glassCardBg)
                        .border(1.2.dp, glassCardBorder, RoundedCornerShape(28.dp))
                        .padding(20.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val googleBtnBg = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                        val googleBtnFg = if (isDark) Color(0xFF0F172A) else Color.White
                        val googleInteraction = remember { MutableInteractionSource() }
                        val googlePressed by googleInteraction.collectIsPressedAsState()
                        val googleScale by animateFloatAsState(
                            targetValue = if (googlePressed) 0.97f else 1f,
                            animationSpec = MotionSpecs.BouncyScaleSpring,
                            label = "google_btn_scale"
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .graphicsLayer {
                                    scaleX = googleScale
                                    scaleY = googleScale
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (!isLoading && !isQuickLoginLoading) googleBtnBg
                                    else googleBtnBg.copy(alpha = 0.65f)
                                )
                                .clickable(
                                    enabled = !isLoading && !isQuickLoginLoading,
                                    interactionSource = googleInteraction,
                                    indication = null
                                ) {
                                    isLoading = true
                                    errorMessage = null
                                    needsGoogleRegistrationMsg = null
                                    AuthService.onGoogleSignInClicked(
                                        context = context,
                                        credentialManager = credentialManager,
                                        onAuthSuccess = {
                                            isLoading = false
                                            onAuthSuccess()
                                        },
                                        onAuthError = { msg ->
                                            isLoading = false
                                            errorMessage = msg
                                        },
                                        scope = scope,
                                        onAuthCancelled = {
                                            isLoading = false
                                            errorMessage = "Sign-in was cancelled. Tap Continue with Google to try again."
                                        }
                                    )
                                }
                                .testTag("google_signin_button")
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = googleBtnFg,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                    ) {
                                        GoogleBrandMark(modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = "Continue with Google",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = googleBtnFg
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD5E1)
                            )
                            Text(
                                text = "  OR  ",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.8.sp,
                                color = mutedColor
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD5E1)
                            )
                        }

                        Spacer(Modifier.height(18.dp))

                        OutlinedTextField(
                            value = quickEmail,
                            onValueChange = {
                                quickEmail = it
                                needsGoogleRegistrationMsg = null
                                errorMessage = null
                            },
                            label = { Text("Gmail address") },
                            placeholder = { Text("example@gmail.com") },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Email,
                                    contentDescription = null,
                                    tint = if (isDark) LimitsBlue else CobaltPrimary
                                )
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = titleColor,
                                unfocusedTextColor = titleColor,
                                focusedLabelColor = if (isDark) LimitsCyan else CobaltPrimary,
                                unfocusedLabelColor = mutedColor,
                                focusedPlaceholderColor = mutedColor.copy(alpha = 0.7f),
                                unfocusedPlaceholderColor = mutedColor.copy(alpha = 0.7f),
                                focusedBorderColor = if (isDark) LimitsCyan else CobaltPrimary,
                                unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.20f) else Color(0xFFCBD5E1),
                                focusedContainerColor = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White,
                                unfocusedContainerColor = if (isDark) Color.White.copy(alpha = 0.04f) else Color(0xFFF8FAFC),
                                cursorColor = if (isDark) LimitsCyan else CobaltPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_gmail_input")
                        )

                        Spacer(Modifier.height(14.dp))

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            LimitsBlue.copy(alpha = if (isDark) 0.24f else 0.14f),
                                            LimitsCyan.copy(alpha = if (isDark) 0.20f else 0.12f),
                                            LimitsEmerald.copy(alpha = if (isDark) 0.18f else 0.10f)
                                        )
                                    )
                                )
                                .border(
                                    1.2.dp,
                                    Brush.horizontalGradient(
                                        listOf(
                                            LimitsBlue.copy(alpha = if (isDark) 0.62f else 0.50f),
                                            LimitsCyan.copy(alpha = if (isDark) 0.55f else 0.45f),
                                            LimitsEmerald.copy(alpha = if (isDark) 0.52f else 0.40f)
                                        )
                                    ),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = !isLoading && !isQuickLoginLoading) {
                                    val normalized = quickEmail.trim().lowercase()
                                    errorMessage = null
                                    needsGoogleRegistrationMsg = null
                                    if (normalized.isBlank() || !Patterns.EMAIL_ADDRESS.matcher(normalized).matches()) {
                                        errorMessage = "Please enter a valid Gmail address."
                                        return@clickable
                                    }
                                    isQuickLoginLoading = true
                                    scope.launch {
                                        val isRegistered = AuthService.isEmailRegistered(db, prefs, normalized)
                                        if (!isRegistered) {
                                            isQuickLoginLoading = false
                                            needsGoogleRegistrationMsg =
                                                "\"$normalized\" is not registered yet. Please register first using \"Continue with Google\" above — after that, you can log in directly with this Gmail."
                                            return@launch
                                        }
                                        AuthService.loginWithRegisteredGmail(
                                            context = context,
                                            credentialManager = credentialManager,
                                            expectedEmail = normalized,
                                            scope = scope,
                                            onAuthSuccess = {
                                                isQuickLoginLoading = false
                                                onAuthSuccess()
                                            },
                                            onEmailMismatch = { actual ->
                                                isQuickLoginLoading = false
                                                errorMessage = "You selected \"$actual\" instead of \"$normalized\". Please pick \"$normalized\" or register via Continue with Google."
                                            },
                                            onAuthError = { msg ->
                                                isQuickLoginLoading = false
                                                errorMessage = msg
                                            },
                                            onAuthCancelled = {
                                                isQuickLoginLoading = false
                                                errorMessage = "Quick Gmail verification was cancelled."
                                            }
                                        )
                                    }
                                }
                                .testTag("quick_gmail_login_button")
                        ) {
                            if (isQuickLoginLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = if (isDark) LimitsCyan else CobaltPrimary,
                                    strokeWidth = 2.2.dp
                                )
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Log in with Gmail",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isDark) Color(0xFFE0F2FE) else CobaltPrimary
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = if (isDark) LimitsCyan else CobaltPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = needsGoogleRegistrationMsg != null,
                    enter = expandVertically(spring(dampingRatio = 0.80f, stiffness = 440f)) + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        Spacer(Modifier.height(14.dp))
                        Surface(
                            color = if (isDark) Color(0xFF0F3B36) else MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, LimitsEmerald.copy(alpha = 0.42f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("register_first_banner")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Registration Required First",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isDark) Color(0xFFA7F3D0) else MaterialTheme.colorScheme.onSecondaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = needsGoogleRegistrationMsg.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isDark) Color(0xFFD1FAE5) else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = errorMessage != null,
                    enter = expandVertically(spring(dampingRatio = 0.80f, stiffness = 440f)) + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column {
                        Spacer(Modifier.height(14.dp))
                        ErrorBanner(message = errorMessage.orEmpty())
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProfileSetupScreen(
    sessionViewModel: SessionViewModel,
    existingProfile: UserProfile?,
    isEditing: Boolean = false,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseUser = Firebase.auth.currentUser

    var displayName by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(
            existingProfile?.displayName?.ifBlank { firebaseUser?.displayName ?: "" }
                ?: firebaseUser?.displayName.orEmpty()
        )
    }
    var username by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(existingProfile?.username.orEmpty())
    }
    var birthDayText by rememberSaveable(existingProfile?.uid) {
        mutableStateOf((existingProfile?.birthDay ?: 1L).coerceIn(1L, 31L).toString())
    }
    var selectedBirthMonth by rememberSaveable(existingProfile?.uid) {
        mutableIntStateOf((existingProfile?.birthMonth ?: 1L).toInt().coerceIn(1, 12))
    }
    var monthDropdownExpanded by remember { mutableStateOf(false) }
    var birthYearText by rememberSaveable(existingProfile?.uid) {
        mutableStateOf((existingProfile?.birthYear ?: 2000L).toString())
    }
    var bio by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(existingProfile?.bio.orEmpty())
    }
    var phoneNumber by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(existingProfile?.phoneNumber.orEmpty())
    }
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val targetUid = existingProfile?.uid ?: firebaseUser?.uid.orEmpty()
            if (targetUid.isNotBlank()) {
                ConnectroLiveSyncManager.refreshContactWatchers(context, targetUid)
            }
        }
    }
    var avatarData by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(
            existingProfile?.avatarData?.ifBlank { firebaseUser?.photoUrl?.toString() ?: "" }
                ?: firebaseUser?.photoUrl?.toString().orEmpty()
        )
    }
    var privacy by rememberSaveable(existingProfile?.uid) {
        mutableStateOf(AccountPrivacy.safeValueOf(existingProfile?.accountPrivacy))
    }
    var localMediaError by remember { mutableStateOf<String?>(null) }

    val cooldownDaysLeft = remember(existingProfile?.usernameChangedAt, existingProfile?.createdAt, isEditing) {
        if (isEditing) existingProfile?.daysUntilUsernameChange() ?: 0 else 0
    }
    val isUsernameLocked = isEditing && cooldownDaysLeft > 0

    val usernameAvailable by sessionViewModel.usernameAvailable.collectAsStateWithLifecycle()
    val usernameMsg by sessionViewModel.usernameCheckMessage.collectAsStateWithLifecycle()
    val suggestions by sessionViewModel.suggestions.collectAsStateWithLifecycle()
    val saving by sessionViewModel.savingProfile.collectAsStateWithLifecycle()
    val profileError by sessionViewModel.profileError.collectAsStateWithLifecycle()

    LaunchedEffect(displayName, isEditing) {
        if (!isEditing) {
            sessionViewModel.refreshSuggestions(displayName.ifBlank { firebaseUser?.displayName })
        }
    }

    LaunchedEffect(existingProfile?.username) {
        val initial = existingProfile?.username.orEmpty()
        if (initial.isNotBlank()) {
            if (username.isBlank()) username = initial
            sessionViewModel.checkUsername(username)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                localMediaError = null
                MediaUtils.compressImageToBase64(context, uri, maxDimension = 280, maxBytes = 100_000)
                    .onSuccess { avatarData = it.dataUriOrBase64 }
                    .onFailure { localMediaError = it.message ?: "Failed to process image" }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .liquidBackdrop()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                text = if (isEditing) "Edit Profile" else "Complete Your Profile",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = if (isEditing) "Update your public identity, handle, and privacy." else "Choose your unique @username and set your Connectro presence.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .clickable {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("profile_avatar_picker")
                ) {
                    AvatarView(
                        avatarData = avatarData,
                        displayName = displayName.ifBlank { "C" },
                        size = 96.dp
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.CameraAlt,
                            contentDescription = "Change profile photo",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(80) },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_display_name_input")
            )

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { raw ->
                    if (!isUsernameLocked) {
                        val normalized = UsernameGenerator.normalize(raw)
                        username = normalized
                        sessionViewModel.checkUsername(normalized)
                    }
                },
                enabled = !isUsernameLocked,
                readOnly = isUsernameLocked,
                label = { Text("Unique Username") },
                prefix = { Text("@") },
                singleLine = true,
                supportingText = {
                    if (isUsernameLocked) {
                        Text(
                            text = "Username can be changed once every 60 days ($cooldownDaysLeft day(s) remaining).",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val msg = usernameMsg ?: if (isEditing) {
                            "Available handles apply a 60-day change cooldown"
                        } else {
                            "Lowercase letters, numbers, and underscores only"
                        }
                        val color = when (usernameAvailable) {
                            true -> OnlineGreen
                            false -> MaterialTheme.colorScheme.error
                            null -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(msg, color = color)
                    }
                },
                trailingIcon = {
                    if (isUsernameLocked) {
                        Icon(Icons.Filled.Schedule, contentDescription = "60-day cooldown active", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else if (usernameAvailable == true) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = "Available", tint = OnlineGreen)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_username_input")
            )

            if (!isEditing && suggestions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Suggested usernames",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { suggestion ->
                        AssistChip(
                            onClick = {
                                username = suggestion
                                sessionViewModel.checkUsername(suggestion)
                            },
                            label = { Text("@$suggestion") }
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Date of Birth", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = birthDayText,
                    onValueChange = { birthDayText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Day") },
                    placeholder = { Text("DD") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.75f)
                        .testTag("profile_birth_day_input")
                )

                ExposedDropdownMenuBox(
                    expanded = monthDropdownExpanded,
                    onExpandedChange = { monthDropdownExpanded = it },
                    modifier = Modifier.weight(1.45f)
                ) {
                    OutlinedTextField(
                        value = UsernameGenerator.MONTH_NAMES[(selectedBirthMonth - 1).coerceIn(0, 11)],
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Month") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = monthDropdownExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("profile_birth_month_input")
                    )
                    ExposedDropdownMenu(
                        expanded = monthDropdownExpanded,
                        onDismissRequest = { monthDropdownExpanded = false }
                    ) {
                        UsernameGenerator.MONTH_NAMES.forEachIndexed { idx, monthName ->
                            DropdownMenuItem(
                                text = { Text(monthName) },
                                onClick = {
                                    selectedBirthMonth = idx + 1
                                    monthDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = birthYearText,
                    onValueChange = { birthYearText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Year") },
                    placeholder = { Text("YYYY") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("profile_birth_year_input")
                )
            }

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(300) },
                label = { Text("Bio") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_bio_input")
            )

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it.filter { ch -> ch.isDigit() || ch == '+' }.take(30) },
                label = { Text("Mobile Number (Optional)") },
                placeholder = { Text("+8801XXXXXXXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                supportingText = { Text("Add your mobile number to discover friends on Connectro") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_phone_number_input")
            )

            Spacer(Modifier.height(18.dp))

            Text("Account Privacy", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrivacyChoiceCard(
                    title = "Public",
                    subtitle = "Anyone can follow & view stories",
                    icon = Icons.Filled.Public,
                    selected = privacy == AccountPrivacy.PUBLIC,
                    onClick = { privacy = AccountPrivacy.PUBLIC },
                    modifier = Modifier.weight(1f)
                )
                PrivacyChoiceCard(
                    title = "Private",
                    subtitle = "Approve followers & story viewers",
                    icon = Icons.Filled.Lock,
                    selected = privacy == AccountPrivacy.PRIVATE,
                    onClick = { privacy = AccountPrivacy.PRIVATE },
                    modifier = Modifier.weight(1f)
                )
            }

            val err = localMediaError ?: profileError
            if (err != null) {
                Spacer(Modifier.height(14.dp))
                ErrorBanner(message = err)
            }

            Spacer(Modifier.height(22.dp))

            Button(
                onClick = {
                    localMediaError = null
                    val day = birthDayText.toIntOrNull() ?: 0
                    val year = birthYearText.toIntOrNull() ?: 0
                    val dobValidation = UsernameGenerator.validateBirthDate(day, selectedBirthMonth, year)
                    if (dobValidation != null) {
                        localMediaError = dobValidation
                        return@Button
                    }
                    if (phoneNumber.isNotBlank()) {
                        val hasContactsPerm = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.READ_CONTACTS
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasContactsPerm) {
                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                        } else {
                            val targetUid = existingProfile?.uid ?: firebaseUser?.uid.orEmpty()
                            if (targetUid.isNotBlank()) {
                                ConnectroLiveSyncManager.refreshContactWatchers(context, targetUid)
                            }
                        }
                    }
                    sessionViewModel.saveProfile(
                        displayName = displayName,
                        username = username,
                        oldUsername = existingProfile?.username.orEmpty(),
                        birthDay = day,
                        birthMonth = selectedBirthMonth,
                        birthYear = year,
                        bio = bio,
                        avatarData = avatarData,
                        privacy = privacy,
                        isBanned = existingProfile?.banned ?: false,
                        phoneNumber = phoneNumber,
                        onSuccess = onDone
                    )
                },
                enabled = !saving && username.length >= 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_profile_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (isEditing) "Save Changes" else "Finish Setup")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrivacyChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
