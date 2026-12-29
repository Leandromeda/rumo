package com.leandromeda.rumo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leandromeda.rumo.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private data class WindParticle(
    val startX: Float,
    val startY: Float,
    val driftX: Float,
    val driftY: Float,
    val radiusDp: Float,
    val phase: Float,
    val tintGold: Boolean
)

/**
 * Makoto Shinkai-inspired animated anime splash screen for Rumo:
 * - Scenic coastal road-trip twilight backdrop with slow cinematic Ken Burns zoom.
 * - Real-time Canvas shooting star streak, warm horizon sun-flare shimmer,
 *   and drifting luminous breeze particles.
 * - Vertically centered brand emblem with large handwritten fade-in typography below it.
 * - Tap anywhere to skip immediately.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun AnimeSplashScreen(
    onFinished: () -> Unit
) {
    val handwrittenFamily = remember {
        FontFamily(
            Font(
                resId = R.font.caveat_handwritten,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(550))
            ),
            Font(
                resId = R.font.caveat_handwritten,
                weight = FontWeight.Bold,
                variationSettings = FontVariation.Settings(FontVariation.weight(700))
            )
        )
    }

    val bgScale = remember { Animatable(1.13f) }
    val emblemScale = remember { Animatable(0.76f) }
    val emblemAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val subtitleAlpha = remember { Animatable(0f) }
    val ruleProgress = remember { Animatable(0f) }
    val shootingStar = remember { Animatable(0f) }
    val ambientClock = remember { Animatable(0f) }
    val screenAlpha = remember { Animatable(1f) }

    val particles = remember {
        listOf(
            WindParticle(0.14f, 0.72f, 0.14f, -0.22f, 3.0f, 0.1f, true),
            WindParticle(0.28f, 0.58f, 0.18f, -0.18f, 2.2f, 0.4f, false),
            WindParticle(0.45f, 0.80f, 0.16f, -0.26f, 2.8f, 0.7f, true),
            WindParticle(0.62f, 0.66f, 0.15f, -0.20f, 2.0f, 0.2f, false),
            WindParticle(0.78f, 0.76f, 0.12f, -0.24f, 3.4f, 0.9f, true),
            WindParticle(0.22f, 0.36f, 0.10f, -0.10f, 1.8f, 0.5f, false),
            WindParticle(0.84f, 0.48f, 0.10f, -0.16f, 2.4f, 0.3f, true),
            WindParticle(0.52f, 0.50f, 0.14f, -0.14f, 2.1f, 0.8f, false),
            WindParticle(0.35f, 0.88f, 0.18f, -0.22f, 2.6f, 0.6f, true),
            WindParticle(0.70f, 0.32f, 0.10f, -0.10f, 1.7f, 0.0f, false)
        )
    }

    LaunchedEffect(Unit) {
        coroutineScope {
            // Unhurried cinematic camera settle
            launch {
                bgScale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = tween(durationMillis = 4000, easing = LinearOutSlowInEasing)
                )
            }
            // Continuous wind particles & sun shimmer
            launch {
                ambientClock.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 4100, easing = LinearEasing)
                )
            }
            // Emblem gentle spring entrance
            launch {
                delay(240)
                launch { emblemAlpha.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
                emblemScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessVeryLow
                    )
                )
            }
            // Shooting star gliding slowly across twilight sky
            launch {
                delay(550)
                shootingStar.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1550, easing = FastOutSlowInEasing)
                )
            }
            // Large handwritten title fade-in below the logo
            launch {
                delay(720)
                launch {
                    titleAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
                    )
                }
                ruleProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 980, easing = FastOutSlowInEasing)
                )
            }
            // Staggered handwritten subtitle fade-in
            launch {
                delay(1220)
                subtitleAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing)
                )
            }
            // Smooth exit cross-fade into the app
            launch {
                delay(3450)
                screenAlpha.animateTo(0f, tween(550, easing = FastOutSlowInEasing))
                onFinished()
            }
        }
    }

    val textShadow = remember {
        Shadow(
            color = Color(0xCC041017),
            offset = Offset(0f, 4f),
            blurRadius = 16f
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(screenAlpha.value)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
    ) {
        // 1. Scenic Anime Coastal Road Backdrop with Ken Burns motion
        Image(
            painter = painterResource(id = R.drawable.splash_anime_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = bgScale.value
                    scaleY = bgScale.value
                }
        )

        // 2. Atmospheric scrim + real-time anime effects
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.94f }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Soft vertical scrim + subtle centered radial backing for crisp handwritten contrast
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0x8806121A),
                        0.45f to Color(0x66081922),
                        0.72f to Color(0x38071419),
                        1.0f to Color(0x99071419)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x5A06151D),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = size.width * 0.72f
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.5f, size.height * 0.5f)
                )

                val t = ambientClock.value

                // Warm anime sunset halo bloom near the right horizon
                val pulse = 0.85f + 0.15f * sin(t * 2f * PI.toFloat())
                val sunCenter = Offset(size.width * 0.77f, size.height * 0.62f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x55FFE4A8).copy(alpha = 0.34f * pulse),
                            Color(0x22FFAE70).copy(alpha = 0.16f * pulse),
                            Color.Transparent
                        ),
                        center = sunCenter,
                        radius = size.width * 0.62f
                    ),
                    radius = size.width * 0.62f,
                    center = sunCenter
                )

                // Makoto Shinkai shooting star streaking across upper sky
                val starP = shootingStar.value
                if (starP > 0.01f && starP < 0.99f) {
                    val starAlpha = sin(starP * PI.toFloat()).coerceIn(0f, 1f)
                    val headX = size.width * (0.14f + 0.68f * starP)
                    val headY = size.height * (0.11f + 0.14f * starP)
                    val tailX = headX - size.width * 0.22f
                    val tailY = headY - size.height * 0.048f

                    drawLine(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xAA9CEFD3).copy(alpha = 0.55f * starAlpha),
                                Color(0xFFFFF6DB).copy(alpha = 0.95f * starAlpha)
                            ),
                            start = Offset(tailX, tailY),
                            end = Offset(headX, headY)
                        ),
                        start = Offset(tailX, tailY),
                        end = Offset(headX, headY),
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = Color(0xFFFFF9E6).copy(alpha = starAlpha),
                        radius = 3.2.dp.toPx(),
                        center = Offset(headX, headY)
                    )
                }

                // Floating sea-breeze bokeh particles
                for (p in particles) {
                    val px = size.width * (p.startX + p.driftX * t)
                    val py = size.height * (p.startY + p.driftY * t)
                    val twinkle = (0.35f + 0.65f * sin((t * 1.8f + p.phase) * PI.toFloat()).coerceAtLeast(0f))
                    val color = if (p.tintGold) Color(0xFFFFE5A3) else Color(0xFF8BF0CE)
                    val r = p.radiusDp.dp.toPx()

                    drawCircle(
                        color = color.copy(alpha = 0.22f * twinkle),
                        radius = r * 2.6f,
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = color.copy(alpha = 0.85f * twinkle),
                        radius = r,
                        center = Offset(px, py)
                    )
                }
            }
        }

        // 3. Vertically Centered Brand Emblem + Large Handwritten Fade-In Typography Below
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        scaleX = emblemScale.value
                        scaleY = emblemScale.value
                        alpha = emblemAlpha.value
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        width = 1.6.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color(0xDDFFE3A3),
                                Color(0xBB4FD1A5),
                                Color(0x55FFFFFF)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.rumo_brand_icon),
                    contentDescription = "Rumo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Rumo",
                style = TextStyle(
                    fontFamily = handwrittenFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 68.sp,
                    lineHeight = 72.sp,
                    letterSpacing = 1.sp,
                    shadow = textShadow
                ),
                color = Color(0xFFFFFDF7),
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(titleAlpha.value)
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Expanding luminous golden-mint anime hairline rule
            Box(
                modifier = Modifier
                    .width((150f * ruleProgress.value).dp)
                    .height(2.2.dp)
                    .alpha(titleAlpha.value)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color(0xFFFFDF9B),
                                Color(0xFF6FE6BE),
                                Color.Transparent
                            )
                        ),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "viagens & contas em harmonia",
                style = TextStyle(
                    fontFamily = handwrittenFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    shadow = textShadow
                ),
                color = Color(0xF5F7F4E9),
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(subtitleAlpha.value)
            )
        }
    }
}
