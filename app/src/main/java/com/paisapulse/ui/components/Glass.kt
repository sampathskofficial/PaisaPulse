package com.paisapulse.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Soft, slowly drifting colour mesh drawn behind every screen. Glass surfaces on top let it shine
 * through, which is what gives them their frosted, iOS-like depth.
 */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit = {}) {
    val c = PulseTheme.colors
    val t by rememberInfiniteTransition(label = "mesh").animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(36_000, easing = LinearEasing), RepeatMode.Restart),
        label = "mesh-phase",
    )
    Box(modifier.fillMaxSize().background(c.backdropBase)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val r = max(w, h)
            // (x, y, radius, phase) as fractions of the screen.
            val blobs = listOf(
                floatArrayOf(0.05f, 0.04f, 0.72f, 0f),
                floatArrayOf(0.98f, 0.16f, 0.62f, 1.7f),
                floatArrayOf(0.12f, 0.58f, 0.60f, 3.1f),
                floatArrayOf(0.95f, 0.78f, 0.66f, 4.4f),
                floatArrayOf(0.50f, 1.02f, 0.55f, 5.6f),
            )
            val alpha = if (c.isDark) 0.85f else 0.75f
            blobs.forEachIndexed { i, b ->
                val dx = cos(t + b[3]) * w * 0.06f
                val dy = sin(t * 0.8f + b[3]) * h * 0.035f
                val center = Offset(b[0] * w + dx, b[1] * h + dy)
                val color = c.blobs[i % c.blobs.size]
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.35f), Color.Transparent),
                        center = center,
                        radius = b[2] * r * 0.75f,
                    ),
                    radius = b[2] * r * 0.75f,
                    center = center,
                )
            }
        }
        content()
    }
}

/**
 * Frosted-glass surface: translucent fill, a top-lit specular sheen and a light edge that fades
 * toward the bottom, like light catching the rim of a glass pane.
 */
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(26.dp),
    strong: Boolean = false,
    tint: Color? = null,
): Modifier = composed {
    val c = PulseTheme.colors
    val fill = if (strong) c.glassFillStrong else c.glassFill
    this
        .clip(shape)
        .background(fill, shape)
        .then(if (tint != null) Modifier.background(tint, shape) else Modifier)
        .background(Brush.verticalGradient(0f to c.glassShine, 0.45f to Color.Transparent), shape)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(c.glassEdgeTop, c.glassEdgeBottom, c.glassEdgeTop.copy(alpha = 0.25f))),
            shape = shape,
        )
}

/** Bottom padding that keeps the last list item clear of the floating glass tab bar. */
@Composable
fun screenBottomPadding(): Dp =
    Spacing.tabBarClearance + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
