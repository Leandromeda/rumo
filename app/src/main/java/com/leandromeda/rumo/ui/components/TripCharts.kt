package com.leandromeda.rumo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.leandromeda.rumo.domain.logic.ExpenseDayGrouper
import com.leandromeda.rumo.domain.model.Expense
import com.leandromeda.rumo.domain.model.ExpenseCategory
import com.leandromeda.rumo.domain.model.ParticipantBalance
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private data class CategorySlice(
    val category: ExpenseCategory,
    val totalCents: Long,
    val fraction: Float
)

/**
 * Interactive minimalist visual insights card for a trip's expenses:
 * - Animated Donut Chart by category with color-coded legend & percentages.
 * - Animated Daily Bar Chart when expenses span 2+ days.
 */
@Composable
fun TripVisualInsightsCard(
    expenses: List<Expense>,
    currencyCode: String
) {
    if (expenses.isEmpty()) return

    val totalCents = remember(expenses) { expenses.sumOf { it.amountCents } }
    if (totalCents <= 0L) return

    val categorySlices = remember(expenses, totalCents) {
        expenses.groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amountCents }
                CategorySlice(
                    category = cat,
                    totalCents = sum,
                    fraction = sum.toFloat() / totalCents.toFloat()
                )
            }
            .sortedByDescending { it.totalCents }
    }

    val dailyGroups = remember(expenses) {
        ExpenseDayGrouper.groupByDay(expenses)
            .take(7)
            .reversed() // chronological left -> right
    }
    val hasMultipleDays = dailyGroups.size >= 2

    var expanded by remember { mutableStateOf(true) }
    var chartTab by remember { mutableIntStateOf(0) } // 0 = Categorias, 1 = Por dia

    LaunchedEffect(hasMultipleDays) {
        if (!hasMultipleDays && chartTab == 1) chartTab = 0
    }

    var played by remember { mutableStateOf(false) }
    LaunchedEffect(expenses.size, chartTab, expanded) {
        played = true
    }
    val animProgress by animateFloatAsState(
        targetValue = if (played) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "chartProgress"
    )

    MinimalCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (chartTab == 0) Icons.Rounded.PieChart else Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "Resumo visual",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (chartTab == 0) {
                            "${categorySlices.size} ${if (categorySlices.size == 1) "categoria" else "categorias"}"
                        } else {
                            "Últimos ${dailyGroups.size} dias com gastos"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Recolher gráficos" else "Mostrar gráficos",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                if (hasMultipleDays) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        FilterChip(
                            selected = chartTab == 0,
                            onClick = { chartTab = 0 },
                            leadingIcon = {
                                Icon(Icons.Rounded.PieChart, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text("Categorias") }
                        )
                        FilterChip(
                            selected = chartTab == 1,
                            onClick = { chartTab = 1 },
                            leadingIcon = {
                                Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(15.dp))
                            },
                            label = { Text("Por dia") }
                        )
                    }
                }

                if (chartTab == 0) {
                    CategoryDonutContent(
                        slices = categorySlices,
                        totalCents = totalCents,
                        currencyCode = currencyCode,
                        progress = animProgress
                    )
                } else {
                    DailySpendingBarsContent(
                        groups = dailyGroups,
                        currencyCode = currencyCode,
                        progress = animProgress
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryDonutContent(
    slices: List<CategorySlice>,
    totalCents: Long,
    currencyCode: String,
    progress: Float
) {
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(124.dp)) {
                val strokePx = 18.dp.toPx()
                val inset = strokePx / 2f + 2.dp.toPx()
                val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                val topLeft = Offset(inset, inset)

                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx)
                )

                var startAngle = -90f
                val gapDegrees = if (slices.size > 1) 2.5f else 0f
                slices.forEach { slice ->
                    val rawSweep = slice.fraction * 360f * progress
                    val sweep = (rawSweep - gapDegrees).coerceAtLeast(if (rawSweep > 1f) 1.5f else 0f)
                    if (sweep > 0f) {
                        drawArc(
                            color = slice.category.tintColor(),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                        )
                    }
                    startAngle += rawSweep
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = Formatters.currency(totalCents, currencyCode),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            slices.take(5).forEach { slice ->
                val pct = (slice.fraction * 100f).roundToInt().coerceAtLeast(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(slice.category.tintColor())
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = slice.category.labelPt,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$pct%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (slices.size > 5) {
                Text(
                    text = "+${slices.size - 5} outras",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DailySpendingBarsContent(
    groups: List<com.leandromeda.rumo.domain.logic.ExpenseDayGroup>,
    currencyCode: String,
    progress: Float
) {
    val maxDayCents = remember(groups) { groups.maxOfOrNull { it.totalCents }?.coerceAtLeast(1L) ?: 1L }
    val dayFmt = remember { DateTimeFormatter.ofPattern("dd/MM", Locale("pt", "BR")) }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        groups.forEach { group ->
            val ratio = (group.totalCents.toFloat() / maxDayCents.toFloat()).coerceIn(0.08f, 1f) * progress
            val isPeak = group.totalCents == maxDayCents
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = compactMoney(group.totalCents),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Normal,
                    color = if (isPeak) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .fillMaxHeight(ratio.coerceIn(0.06f, 1f))
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                            .background(if (isPeak) primary else secondary)
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = group.date.format(dayFmt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        text = "Pico diário: ${Formatters.currency(maxDayCents, currencyCode)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Clean horizontal Paid vs. Share visual comparison bar rendered inside each participant's balance card.
 */
@Composable
fun ParticipantPaidVsShareBar(
    balance: ParticipantBalance,
    maxReferenceCents: Long,
    paidBarColor: androidx.compose.ui.graphics.Color
) {
    val ref = max(maxReferenceCents, 1L).toFloat()
    val paidRatio = (balance.paidCents.toFloat() / ref).coerceIn(0f, 1f)
    val shareRatio = (balance.shareCents.toFloat() / ref).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val shareBarColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor)
        ) {
            if (paidRatio > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(paidRatio.coerceAtLeast(0.04f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(paidBarColor)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor)
        ) {
            if (shareRatio > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(shareRatio.coerceAtLeast(0.04f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(shareBarColor)
                )
            }
        }
    }
}

/**
 * Subtle shared vs. private spending proportion bar for TripOverviewCard on the home screen.
 */
@Composable
fun SharedPrivateProportionBar(
    sharedCents: Long,
    privateCents: Long
) {
    val total = sharedCents + privateCents
    if (total <= 0L) return
    val sharedFraction = (sharedCents.toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (sharedFraction > 0f) {
            Box(
                modifier = Modifier
                    .weight(sharedFraction.coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        val privateFraction = 1f - sharedFraction
        if (privateFraction > 0f) {
            Box(
                modifier = Modifier
                    .weight(privateFraction.coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f))
            )
        }
    }
}

private fun compactMoney(cents: Long): String {
    val units = cents / 100.0
    return when {
        units >= 1000.0 -> String.format(Locale("pt", "BR"), "%.1fk", units / 1000.0)
        units >= 100.0 -> "${units.roundToInt()}"
        else -> String.format(Locale("pt", "BR"), "%.0f", units)
    }
}
