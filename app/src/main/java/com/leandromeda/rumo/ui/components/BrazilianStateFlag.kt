package com.leandromeda.rumo.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.domain.logic.BrazilianState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Crisp native-vector flag badge for all 27 Brazilian states (26 states + Distrito Federal).
 * Renders offline at infinite DPI with subtle frame contrast for both light and dark themes.
 */
@Composable
fun BrazilianStateFlag(
    state: BrazilianState,
    modifier: Modifier = Modifier,
    width: Dp = 36.dp,
    height: Dp = 25.dp
) {
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .clip(RoundedCornerShape(5.dp))
            .border(0.75.dp, borderColor, RoundedCornerShape(5.dp))
            .semantics { contentDescription = "Bandeira de ${state.fullName}" }
    ) {
        drawStateFlag(state)
    }
}

private val FlagGreen = Color(0xFF009B3A)
private val FlagDarkGreen = Color(0xFF007A33)
private val FlagYellow = Color(0xFFFEDF00)
private val FlagBlue = Color(0xFF002776)
private val FlagSkyBlue = Color(0xFF3FA9F5)
private val FlagRed = Color(0xFFD52B1E)
private val FlagWhite = Color(0xFFFFFFFF)
private val FlagBlack = Color(0xFF141414)
private val FlagPink = Color(0xFFF39AC1)

private fun DrawScope.drawStateFlag(state: BrazilianState) {
    val w = size.width
    val h = size.height

    when (state) {
        BrazilianState.SC -> {
            // Red-White-Red horizontal bands + green diamond with yellow emblem
            drawHorizontalBands(listOf(FlagRed, FlagWhite, FlagRed))
            drawDiamond(w * 0.5f, h * 0.5f, w * 0.30f, h * 0.38f, FlagGreen)
            drawCircle(FlagYellow, radius = min(w, h) * 0.13f, center = Offset(w * 0.5f, h * 0.5f))
            drawCircle(FlagSkyBlue, radius = min(w, h) * 0.06f, center = Offset(w * 0.5f, h * 0.5f))
        }

        BrazilianState.RS -> {
            // Green-Red-Yellow diagonal triband + white oval coat of arms
            drawRect(FlagRed)
            drawTriangle(Offset(0f, 0f), Offset(w * 0.65f, 0f), Offset(0f, h * 0.75f), FlagGreen)
            drawTriangle(Offset(w, h), Offset(w * 0.35f, h), Offset(w, h * 0.25f), FlagYellow)
            drawOval(
                color = FlagWhite,
                topLeft = Offset(w * 0.38f, h * 0.28f),
                size = Size(w * 0.24f, h * 0.44f)
            )
            drawCircle(FlagGreen, radius = min(w, h) * 0.08f, center = Offset(w * 0.5f, h * 0.5f))
        }

        BrazilianState.PR -> {
            // Green field, white diagonal bend, blue globe with white band & stars
            drawRect(FlagGreen)
            val bend = Path().apply {
                moveTo(0f, h * 0.14f)
                lineTo(w * 0.22f, 0f)
                lineTo(w, h * 0.86f)
                lineTo(w * 0.78f, h)
                close()
            }
            drawPath(bend, FlagWhite)
            val r = min(w, h) * 0.27f
            drawCircle(FlagBlue, radius = r, center = Offset(w * 0.5f, h * 0.5f))
            drawLine(
                color = FlagWhite,
                start = Offset(w * 0.5f - r * 0.9f, h * 0.5f - r * 0.22f),
                end = Offset(w * 0.5f + r * 0.9f, h * 0.5f + r * 0.18f),
                strokeWidth = h * 0.07f
            )
            drawStar(Offset(w * 0.5f, h * 0.5f), r * 0.28f, FlagWhite)
        }

        BrazilianState.SP -> {
            // 13 black & white stripes + red canton with 4 gold stars & white circle
            val stripes = 13
            val sh = h / stripes
            for (i in 0 until stripes) {
                drawRect(
                    color = if (i % 2 == 0) FlagBlack else FlagWhite,
                    topLeft = Offset(0f, i * sh),
                    size = Size(w, sh + 0.5f)
                )
            }
            val cw = w * 0.42f
            val ch = sh * 5f
            drawRect(FlagRed, topLeft = Offset.Zero, size = Size(cw, ch))
            val cr = min(cw, ch) * 0.34f
            drawCircle(FlagWhite, radius = cr, center = Offset(cw * 0.5f, ch * 0.5f))
            drawCircle(FlagSkyBlue, radius = cr * 0.52f, center = Offset(cw * 0.52f, ch * 0.52f))
            val sr = min(cw, ch) * 0.11f
            drawStar(Offset(cw * 0.18f, ch * 0.22f), sr, FlagYellow)
            drawStar(Offset(cw * 0.82f, ch * 0.22f), sr, FlagYellow)
            drawStar(Offset(cw * 0.18f, ch * 0.78f), sr, FlagYellow)
            drawStar(Offset(cw * 0.82f, ch * 0.78f), sr, FlagYellow)
        }

        BrazilianState.RJ -> {
            // Quarterly white & sky blue + centered golden/blue crest
            drawRect(FlagWhite, Offset(0f, 0f), Size(w * 0.5f, h * 0.5f))
            drawRect(FlagSkyBlue, Offset(w * 0.5f, 0f), Size(w * 0.5f, h * 0.5f))
            drawRect(FlagSkyBlue, Offset(0f, h * 0.5f), Size(w * 0.5f, h * 0.5f))
            drawRect(FlagWhite, Offset(w * 0.5f, h * 0.5f), Size(w * 0.5f, h * 0.5f))
            drawOval(
                color = FlagSkyBlue,
                topLeft = Offset(w * 0.41f, h * 0.30f),
                size = Size(w * 0.18f, h * 0.40f)
            )
            drawOval(
                color = FlagYellow,
                topLeft = Offset(w * 0.41f, h * 0.30f),
                size = Size(w * 0.18f, h * 0.40f),
                style = Stroke(width = h * 0.06f)
            )
        }

        BrazilianState.MG -> {
            // White field with iconic red equilateral triangle
            drawRect(FlagWhite)
            drawTriangle(
                Offset(w * 0.5f, h * 0.18f),
                Offset(w * 0.28f, h * 0.80f),
                Offset(w * 0.72f, h * 0.80f),
                FlagRed
            )
        }

        BrazilianState.ES -> {
            // Sky blue, white, pink horizontal triband
            drawHorizontalBands(listOf(FlagSkyBlue, FlagWhite, FlagPink))
            drawLine(
                color = FlagBlue.copy(alpha = 0.75f),
                start = Offset(w * 0.22f, h * 0.5f),
                end = Offset(w * 0.78f, h * 0.5f),
                strokeWidth = h * 0.06f
            )
        }

        BrazilianState.BA -> {
            // 4 alternating white & red horizontal stripes + blue canton with white triangle
            drawHorizontalBands(listOf(FlagWhite, FlagRed, FlagWhite, FlagRed))
            val cw = w * 0.38f
            val ch = h * 0.5f
            drawRect(FlagBlue, Offset.Zero, Size(cw, ch))
            drawTriangle(
                Offset(cw * 0.5f, ch * 0.14f),
                Offset(cw * 0.18f, ch * 0.86f),
                Offset(cw * 0.82f, ch * 0.86f),
                FlagWhite
            )
        }

        BrazilianState.PE -> {
            // Blue sky (top ~72%) + white base (bottom ~28%), rainbow arc, yellow sun, white star, red cross
            drawRect(FlagBlue, Offset.Zero, Size(w, h * 0.72f))
            drawRect(FlagWhite, Offset(0f, h * 0.72f), Size(w, h * 0.28f))
            val arcCenter = Offset(w * 0.5f, h * 0.72f)
            listOf(
                Triple(FlagRed, w * 0.36f, h * 0.08f),
                Triple(FlagYellow, w * 0.30f, h * 0.08f),
                Triple(FlagGreen, w * 0.24f, h * 0.08f)
            ).forEach { (col, rad, sw) ->
                drawArc(
                    color = col,
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(arcCenter.x - rad, arcCenter.y - rad * 0.85f),
                    size = Size(rad * 2f, rad * 1.7f),
                    style = Stroke(width = sw)
                )
            }
            drawStar(Offset(w * 0.5f, h * 0.16f), min(w, h) * 0.09f, FlagWhite)
            drawCircle(FlagYellow, radius = min(w, h) * 0.09f, center = Offset(w * 0.5f, h * 0.56f))
            // Red Latin cross in white band
            drawLine(FlagRed, Offset(w * 0.5f, h * 0.76f), Offset(w * 0.5f, h * 0.96f), strokeWidth = w * 0.045f)
            drawLine(FlagRed, Offset(w * 0.43f, h * 0.83f), Offset(w * 0.57f, h * 0.83f), strokeWidth = w * 0.045f)
        }

        BrazilianState.CE -> {
            // Green field, yellow diamond, white circle with green/blue emblem
            drawRect(FlagGreen)
            drawDiamond(w * 0.5f, h * 0.5f, w * 0.40f, h * 0.40f, FlagYellow)
            val r = min(w, h) * 0.24f
            drawCircle(FlagWhite, radius = r, center = Offset(w * 0.5f, h * 0.5f))
            drawCircle(FlagDarkGreen, radius = r * 0.5f, center = Offset(w * 0.5f, h * 0.5f))
        }

        BrazilianState.RN -> {
            // Green over white + central yellow shield
            drawHorizontalBands(listOf(FlagGreen, FlagWhite))
            drawRect(
                color = FlagYellow,
                topLeft = Offset(w * 0.37f, h * 0.28f),
                size = Size(w * 0.26f, h * 0.44f)
            )
            drawCircle(FlagSkyBlue, radius = min(w, h) * 0.11f, center = Offset(w * 0.5f, h * 0.5f))
        }

        BrazilianState.PB -> {
            // Black hoist third + red fly two-thirds
            drawRect(FlagBlack, Offset.Zero, Size(w * 0.34f, h))
            drawRect(FlagRed, Offset(w * 0.34f, 0f), Size(w * 0.66f, h))
            drawLine(
                color = FlagWhite,
                start = Offset(w * 0.46f, h * 0.5f),
                end = Offset(w * 0.88f, h * 0.5f),
                strokeWidth = h * 0.10f
            )
        }

        BrazilianState.AL -> {
            // Red, white, blue vertical triband + central crest
            val bw = w / 3f
            drawRect(FlagRed, Offset(0f, 0f), Size(bw + 0.5f, h))
            drawRect(FlagWhite, Offset(bw, 0f), Size(bw + 0.5f, h))
            drawRect(FlagBlue, Offset(bw * 2f, 0f), Size(bw + 0.5f, h))
            drawCircle(FlagYellow, radius = min(w, h) * 0.15f, center = Offset(w * 0.5f, h * 0.5f))
            drawCircle(FlagGreen, radius = min(w, h) * 0.08f, center = Offset(w * 0.5f, h * 0.5f))
        }

        BrazilianState.SE -> {
            // 4 green/yellow horizontal stripes + blue canton with 5 white stars
            drawHorizontalBands(listOf(FlagGreen, FlagYellow, FlagGreen, FlagYellow))
            val cw = w * 0.40f
            val ch = h * 0.5f
            drawRect(FlagBlue, Offset.Zero, Size(cw, ch))
            val sr = min(cw, ch) * 0.16f
            drawStar(Offset(cw * 0.5f, ch * 0.5f), sr * 1.25f, FlagWhite)
            drawStar(Offset(cw * 0.22f, ch * 0.25f), sr * 0.75f, FlagWhite)
            drawStar(Offset(cw * 0.78f, ch * 0.25f), sr * 0.75f, FlagWhite)
            drawStar(Offset(cw * 0.22f, ch * 0.75f), sr * 0.75f, FlagWhite)
            drawStar(Offset(cw * 0.78f, ch * 0.75f), sr * 0.75f, FlagWhite)
        }

        BrazilianState.MA -> {
            // 9 stripes (white, red, black pattern) + blue canton with white star
            val pattern = listOf(FlagWhite, FlagRed, FlagWhite, FlagBlack, FlagWhite, FlagRed, FlagWhite, FlagBlack, FlagWhite)
            drawHorizontalBands(pattern)
            val cw = w * 0.36f
            val ch = h * (5f / 9f)
            drawRect(FlagBlue, Offset.Zero, Size(cw, ch))
            drawStar(Offset(cw * 0.5f, ch * 0.5f), min(cw, ch) * 0.32f, FlagWhite)
        }

        BrazilianState.PI -> {
            // 13 green & yellow stripes + blue canton with white star
            val stripes = 13
            val sh = h / stripes
            for (i in 0 until stripes) {
                drawRect(
                    color = if (i % 2 == 0) FlagGreen else FlagYellow,
                    topLeft = Offset(0f, i * sh),
                    size = Size(w, sh + 0.5f)
                )
            }
            val cw = w * 0.38f
            val ch = sh * 5f
            drawRect(FlagBlue, Offset.Zero, Size(cw, ch))
            drawStar(Offset(cw * 0.5f, ch * 0.5f), min(cw, ch) * 0.34f, FlagWhite)
        }

        BrazilianState.DF -> {
            // White field with green square & iconic yellow Brasília cross
            drawRect(FlagWhite)
            val sq = min(w, h) * 0.56f
            val left = (w - sq) * 0.5f
            val top = (h - sq) * 0.5f
            drawRect(FlagGreen, Offset(left, top), Size(sq, sq))
            drawLine(FlagYellow, Offset(w * 0.5f, top + sq * 0.14f), Offset(w * 0.5f, top + sq * 0.86f), strokeWidth = sq * 0.18f)
            drawLine(FlagYellow, Offset(left + sq * 0.14f, h * 0.5f), Offset(left + sq * 0.86f, h * 0.5f), strokeWidth = sq * 0.18f)
        }

        BrazilianState.GO -> {
            // 8 alternating green/yellow stripes + blue canton with 5 white stars
            val stripes = 8
            val sh = h / stripes
            for (i in 0 until stripes) {
                drawRect(
                    color = if (i % 2 == 0) FlagGreen else FlagYellow,
                    topLeft = Offset(0f, i * sh),
                    size = Size(w, sh + 0.5f)
                )
            }
            val cw = w * 0.40f
            val ch = sh * 4f
            drawRect(FlagBlue, Offset.Zero, Size(cw, ch))
            val sr = min(cw, ch) * 0.14f
            drawStar(Offset(cw * 0.5f, ch * 0.5f), sr, FlagWhite)
            drawStar(Offset(cw * 0.22f, ch * 0.26f), sr, FlagWhite)
            drawStar(Offset(cw * 0.78f, ch * 0.26f), sr, FlagWhite)
            drawStar(Offset(cw * 0.22f, ch * 0.74f), sr, FlagWhite)
            drawStar(Offset(cw * 0.78f, ch * 0.74f), sr, FlagWhite)
        }

        BrazilianState.MT -> {
            // Blue field, white diamond, green circle with yellow star
            drawRect(FlagBlue)
            drawDiamond(w * 0.5f, h * 0.5f, w * 0.42f, h * 0.42f, FlagWhite)
            val r = min(w, h) * 0.26f
            drawCircle(FlagGreen, radius = r, center = Offset(w * 0.5f, h * 0.5f))
            drawStar(Offset(w * 0.5f, h * 0.5f), r * 0.78f, FlagYellow)
        }

        BrazilianState.MS -> {
            // Green upper-left triangle, white diagonal stripe, sky-blue lower-right with yellow star
            drawRect(FlagSkyBlue)
            val whiteDiag = Path().apply {
                moveTo(0f, h)
                lineTo(w * 0.72f, 0f)
                lineTo(w * 0.90f, 0f)
                lineTo(w * 0.18f, h)
                close()
            }
            drawTriangle(Offset(0f, 0f), Offset(w * 0.74f, 0f), Offset(0f, h), FlagGreen)
            drawPath(whiteDiag, FlagWhite)
            drawStar(Offset(w * 0.74f, h * 0.68f), min(w, h) * 0.18f, FlagYellow)
        }

        BrazilianState.AM -> {
            // White-Red-White horizontal bands + blue canton with stars
            drawHorizontalBands(listOf(FlagWhite, FlagRed, FlagWhite))
            val cw = w * 0.44f
            val ch = h * (2f / 3f)
            drawRect(FlagBlue, Offset.Zero, Size(cw, ch))
            drawStar(Offset(cw * 0.5f, ch * 0.5f), min(cw, ch) * 0.22f, FlagWhite)
            listOf(0.20f, 0.35f, 0.65f, 0.80f).forEach { rx ->
                drawCircle(FlagWhite, radius = min(cw, ch) * 0.06f, center = Offset(cw * rx, ch * 0.25f))
                drawCircle(FlagWhite, radius = min(cw, ch) * 0.06f, center = Offset(cw * rx, ch * 0.75f))
            }
        }

        BrazilianState.PA -> {
            // Red field, white diagonal band (top-left to bottom-right), blue star in center
            drawRect(FlagRed)
            val diag = Path().apply {
                moveTo(0f, 0f)
                lineTo(w * 0.18f, 0f)
                lineTo(w, h * 0.82f)
                lineTo(w, h)
                lineTo(w * 0.82f, h)
                lineTo(0f, h * 0.18f)
                close()
            }
            drawPath(diag, FlagWhite)
            drawStar(Offset(w * 0.5f, h * 0.5f), min(w, h) * 0.20f, FlagBlue)
        }

        BrazilianState.TO -> {
            // Blue upper-left, yellow lower-right, white diagonal band with golden sun
            drawRect(FlagYellow)
            drawTriangle(Offset(0f, 0f), Offset(w * 0.70f, 0f), Offset(0f, h * 0.82f), FlagBlue)
            val whiteBand = Path().apply {
                moveTo(w * 0.60f, 0f)
                lineTo(w, 0f)
                lineTo(w * 0.40f, h)
                lineTo(0f, h)
                close()
            }
            drawPath(whiteBand, FlagWhite)
            drawCircle(FlagYellow, radius = min(w, h) * 0.20f, center = Offset(w * 0.5f, h * 0.5f))
        }

        BrazilianState.AC -> {
            // Yellow upper-left + green lower-right + red star at top-left
            drawRect(FlagGreen)
            drawTriangle(Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), FlagYellow)
            drawStar(Offset(w * 0.22f, h * 0.28f), min(w, h) * 0.18f, FlagRed)
        }

        BrazilianState.RO -> {
            // Sky-blue upper half, green & yellow lower chevrons, large white star in center
            drawRect(FlagSkyBlue)
            drawTriangle(Offset(0f, h), Offset(w * 0.5f, h * 0.5f), Offset(w, h), FlagGreen)
            drawTriangle(Offset(0f, h * 0.52f), Offset(w * 0.5f, h * 0.5f), Offset(0f, h), FlagYellow)
            drawTriangle(Offset(w, h * 0.52f), Offset(w * 0.5f, h * 0.5f), Offset(w, h), FlagYellow)
            drawStar(Offset(w * 0.5f, h * 0.48f), min(w, h) * 0.24f, FlagWhite)
        }

        BrazilianState.RR -> {
            // Sky-blue upper-left, white diagonal, green lower-right, thin red line, gold star
            drawRect(FlagGreen)
            val whiteDiag = Path().apply {
                moveTo(0f, h * 0.82f)
                lineTo(w * 0.82f, 0f)
                lineTo(w, 0f)
                lineTo(w, h * 0.18f)
                lineTo(w * 0.18f, h)
                lineTo(0f, h)
                close()
            }
            drawTriangle(Offset(0f, 0f), Offset(w * 0.82f, 0f), Offset(0f, h * 0.82f), FlagSkyBlue)
            drawPath(whiteDiag, FlagWhite)
            drawLine(FlagRed, Offset(0f, h * 0.78f), Offset(w, h * 0.78f), strokeWidth = h * 0.06f)
            drawStar(Offset(w * 0.5f, h * 0.46f), min(w, h) * 0.20f, FlagYellow)
        }

        BrazilianState.AP -> {
            // Blue-Green-Yellow horizontal bands with black/white fimbriation + white hoist triangle
            drawRect(FlagBlue, Offset(0f, 0f), Size(w, h * 0.34f))
            drawRect(FlagGreen, Offset(0f, h * 0.34f), Size(w, h * 0.32f))
            drawRect(FlagYellow, Offset(0f, h * 0.66f), Size(w, h * 0.34f))
            drawLine(FlagWhite, Offset(0f, h * 0.34f), Offset(w, h * 0.34f), strokeWidth = h * 0.05f)
            drawLine(FlagWhite, Offset(0f, h * 0.66f), Offset(w, h * 0.66f), strokeWidth = h * 0.05f)
            drawTriangle(Offset(0f, 0f), Offset(w * 0.36f, h * 0.5f), Offset(0f, h), FlagWhite)
            drawTriangle(Offset(0f, h * 0.12f), Offset(w * 0.28f, h * 0.5f), Offset(0f, h * 0.88f), FlagBlack)
            drawTriangle(Offset(0f, h * 0.22f), Offset(w * 0.22f, h * 0.5f), Offset(0f, h * 0.78f), FlagWhite)
        }
    }
}

private fun DrawScope.drawHorizontalBands(colors: List<Color>) {
    val bandH = size.height / colors.size
    colors.forEachIndexed { idx, color ->
        drawRect(
            color = color,
            topLeft = Offset(0f, idx * bandH),
            size = Size(size.width, bandH + 0.5f)
        )
    }
}

private fun DrawScope.drawTriangle(p1: Offset, p2: Offset, p3: Offset, color: Color) {
    val path = Path().apply {
        moveTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawDiamond(cx: Float, cy: Float, rx: Float, ry: Float, color: Color) {
    val path = Path().apply {
        moveTo(cx, cy - ry)
        lineTo(cx + rx, cy)
        lineTo(cx, cy + ry)
        lineTo(cx - rx, cy)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawStar(center: Offset, outerRadius: Float, color: Color) {
    val innerRadius = outerRadius * 0.42f
    val path = Path()
    for (i in 0 until 10) {
        val angle = -PI / 2.0 + i * (PI / 5.0)
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}
