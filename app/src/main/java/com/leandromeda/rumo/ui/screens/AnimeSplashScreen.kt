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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
 * - Editorial anime title card reveal ("R U M O") with spring emblem & expanding gold rule.
 * - Tap anywhere to skip immediately.
 */
@Composable
fun AnimeSplashScreen(
    onFinished: () -> Unit
) {
    val bgScale = remember { Animatable(1.13f) }
    val emblemScale = remember { Animatable(0.76f) }
    val emblemAlpha = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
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
            // Slow cinematic camera settle
            launch {
                bgScale.animateTo(
                    targetValue = 1.0f,
                    animationSpec = tween(durationMillis = 2350, easing = LinearOutSlowInEasing)
                )
            }
            // Continuous wind particles & sun shimmer
            launch {
                ambientClock.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 2400, easing = LinearEasing)
                )
            }
            // Emblem spring entrance
            launch {
                delay(120)
                launch { emblemAlpha.animateTo(1f, tween(380)) }
                emblemScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
            // Shooting star gliding diagonally across twilight sky
            launch {
                delay(280)
                shootingStar.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 920, easing = FastOutSlowInEasing)
                )
            }
            // Editorial title + golden hairline rule reveal
            launch {
                delay(320)
                launch { titleAlpha.animateTo(1f, tween(480)) }
                ruleProgress.animateTo(1f, tween(560, easing = FastOutSlowInEasing))
            }
            // Exit cross-fade into the app
            launch {
                delay(2050)
                screenAlpha.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
                onFinished()
            }
        }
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

        // 2. Atmospheric twilight vignette for clean title legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.92f }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle top & bottom gradient scrim
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color(0x9906121A),
                        0.34f to Color(0x4D091B24),
                        0.68f to Color(0x18000000),
                        1.0f to Color(0xAA071419)
                    )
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
                    val headY = size.height * (0.10f + 0.15f * starP)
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
                    // Bright star tip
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

        // 3. Upper-Center Anime Editorial Title Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 112.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .graphicsLayer {
                        scaleX = emblemScale.value
                        scaleY = emblemScale.value
                        alpha = emblemAlpha.value
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .border(
                        width = 1.5.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color(0xCCFFE3A3),
                                Color(0xAA4FD1A5),
                                Color(0x44FFFFFF)
                            )
                        ),
                        shape = RoundedCornerShape(26.dp)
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
                text = "RUMO",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (10f - 3.5f * ruleProgress.value).sp
                ),
                color = Color(0xFFFDFBF5),
                modifier = Modifier.alpha(titleAlpha.value)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Expanding luminous golden-mint anime title rule
            Box(
                modifier = Modifier
                    .width((124f * ruleProgress.value).dp)
                    .height(2.dp)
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

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "viagens & contas em harmonia",
                style = MaterialTheme.typography.bodyMedium.copy(
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = Color(0xE6EAE7DC),
                modifier = Modifier.alpha(titleAlpha.value)
            )
        }
    }
}
