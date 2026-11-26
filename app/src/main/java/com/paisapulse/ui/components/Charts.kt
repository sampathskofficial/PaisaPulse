package com.paisapulse.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paisapulse.core.money.Money
import com.paisapulse.ui.theme.PulseTheme

data class BarDatum(val label: String, val valuePaise: Long, val highlight: Boolean = false)

/** Simple vertical bar chart with an optional budget reference line. */
@Composable
fun BarChart(data: List<BarDatum>, modifier: Modifier = Modifier, referencePaise: Long? = null, height: Dp = 160.dp) {
    val c = PulseTheme.colors
    val maxValue = (data.maxOfOrNull { it.valuePaise } ?: 0L).coerceAtLeast(referencePaise ?: 0L).coerceAtLeast(1L)
    val progress = remember(data) { Animatable(0f) }
    LaunchedEffect(data) { progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val description = data.joinToString { "${it.label} ${Money.format(it.valuePaise)}" }

    Column(modifier.semantics { contentDescription = "Spending chart: $description" }) {
        Box(Modifier.fillMaxWidth().height(height)) {
            Row(
                Modifier.fillMaxWidth().fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                data.forEach { d ->
                    val fraction = (d.valuePaise.toFloat() / maxValue) * progress.value
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(fraction.coerceAtLeast(if (d.valuePaise > 0) 0.02f else 0.01f))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .background(if (d.highlight) c.accent else c.accent.copy(alpha = 0.55f)),
                        )
                    }
                }
            }
            if (referencePaise != null && referencePaise > 0) {
                val lineColor = c.warning
                Canvas(Modifier.fillMaxWidth().height(height)) {
                    val y = size.height * (1f - referencePaise.toFloat() / maxValue)
                    drawLine(
                        color = lineColor.copy(alpha = 0.7f),
                        start = Offset(0f, y), end = Offset(size.width, y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            data.forEach { d ->
                Text(
                    d.label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (d.highlight) MaterialTheme.colorScheme.onSurface else c.textSecondary,
                )
            }
        }
    }
}

data class DonutSlice(val label: String, val valuePaise: Long, val color: Color)

@Composable
fun DonutChart(slices: List<DonutSlice>, centerLabel: String, centerValue: String, modifier: Modifier = Modifier, size: Dp = 168.dp) {
    val total = slices.sumOf { it.valuePaise }.coerceAtLeast(1L)
    val progress = remember(slices) { Animatable(0f) }
    LaunchedEffect(slices) { progress.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    Box(
        modifier.size(size).semantics { contentDescription = "Category breakdown: " + slices.joinToString { "${it.label} ${Money.format(it.valuePaise)}" } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = 18.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            var start = -90f
            val gap = if (slices.size > 1) 2.5f else 0f
            slices.forEach { s ->
                val sweep = 360f * s.valuePaise / total * progress.value
                if (sweep > gap) {
                    drawArc(s.color, start + gap / 2, sweep - gap, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
                }
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centerValue, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
            Text(centerLabel, style = MaterialTheme.typography.labelSmall, color = PulseTheme.colors.textSecondary)
        }
    }
}

@Composable
fun LegendRow(color: Color, label: String, value: String, share: Float, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(4.dp).clip(CircleShape).background(color))
        }
    }
}
