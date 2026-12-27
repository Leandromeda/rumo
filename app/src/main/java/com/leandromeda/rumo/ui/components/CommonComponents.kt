package com.leandromeda.rumo.ui.components

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.domain.model.ExpenseVisibility
import com.leandromeda.rumo.ui.theme.AvatarColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MinimalCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = containerColor,
            border = border
        ) {
            Column(modifier = Modifier.padding(16.dp), content = content)
        }
    }
}

/**
 * Draws a smooth, GPU-accelerated luminous border beam orbiting around a rounded card
 * using a rotated [SweepGradient] local matrix so non-square card corners stay exact.
 */
fun Modifier.rotatingSavedBorder(
    highlightToken: Long?,
    accentColor: Color,
    cornerRadius: Dp = 20.dp,
    strokeWidth: Dp = 2.6.dp,
    onAnimationFinished: (Long) -> Unit = {}
): Modifier = composed {
    val rotation = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    val shaderMatrix = remember { Matrix() }

    LaunchedEffect(highlightToken) {
        if (highlightToken == null) {
            alpha.snapTo(0f)
            return@LaunchedEffect
        }
        // Brief pause so navigation transition back to the list completes first
        delay(160)
        rotation.snapTo(0f)
        alpha.snapTo(0f)
        coroutineScope {
            launch {
                alpha.animateTo(1f, tween(durationMillis = 180))
                delay(1420)
                alpha.animateTo(0f, tween(durationMillis = 450, easing = FastOutSlowInEasing))
            }
            rotation.animateTo(
                targetValue = 720f,
                animationSpec = tween(durationMillis = 2050, easing = LinearOutSlowInEasing)
            )
        }
        onAnimationFinished(highlightToken)
    }

    val glowColor = remember(accentColor) {
        lerp(accentColor, Color.White, 0.45f)
    }

    this.drawWithContent {
        drawContent()
        val currentAlpha = alpha.value
        if (currentAlpha > 0.005f && size.width > 0f && size.height > 0f) {
            val strokePx = strokeWidth.toPx()
            val halfStroke = strokePx / 2f
            val radiusPx = cornerRadius.toPx()

            // Subtle surface wash to guide focus to the newly saved item
            drawRoundRect(
                color = accentColor.copy(alpha = 0.06f * currentAlpha),
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )

            // Faint base halo + orbiting comet beam via rotated SweepGradient
            drawRoundRect(
                color = accentColor.copy(alpha = 0.22f * currentAlpha),
                topLeft = Offset(halfStroke, halfStroke),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx * 0.65f)
            )

            val sweepShader = SweepGradient(
                center.x,
                center.y,
                intArrayOf(
                    Color.Transparent.toArgb(),
                    Color.Transparent.toArgb(),
                    accentColor.copy(alpha = 0.35f * currentAlpha).toArgb(),
                    accentColor.copy(alpha = 0.95f * currentAlpha).toArgb(),
                    glowColor.copy(alpha = currentAlpha).toArgb(),
                    Color.Transparent.toArgb()
                ),
                floatArrayOf(0.0f, 0.48f, 0.72f, 0.89f, 0.96f, 1.0f)
            )
            shaderMatrix.reset()
            shaderMatrix.setRotate(rotation.value, center.x, center.y)
            sweepShader.setLocalMatrix(shaderMatrix)

            drawRoundRect(
                brush = ShaderBrush(sweepShader),
                topLeft = Offset(halfStroke, halfStroke),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx)
            )
        }
    }
}

@Composable
fun ParticipantAvatar(
    name: String,
    colorIndex: Int,
    size: Dp = 36.dp
) {
    val bgColor = AvatarColors[colorIndex.mod(AvatarColors.size)]
    val initials = name.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "?" }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

@Composable
fun VisibilityBadge(
    visibility: ExpenseVisibility,
    modifier: Modifier = Modifier
) {
    val isShared = visibility == ExpenseVisibility.SHARED
    val bg = if (isShared) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val fg = if (isShared) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (isShared) Icons.Rounded.Groups else Icons.Rounded.Lock,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = if (isShared) "Compartilhado" else "Particular",
            style = MaterialTheme.typography.labelSmall,
            color = fg
        )
    }
}
