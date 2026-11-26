package com.paisapulse.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.paisapulse.budget.BudgetLevel
import com.paisapulse.core.money.Money
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PulseCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    /** Optional colour wash over the glass (e.g. a soft warning tint). */
    tint: Color? = null,
    strong: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.glass(shape, strong, tint), shape = shape, color = Color.Transparent) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Column(modifier.glass(shape, strong, tint).padding(contentPadding), content = content)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f).padding(start = 4.dp))
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action, style = MaterialTheme.typography.bodyLarge, color = PulseTheme.colors.accent) }
        }
    }
}

@Composable
fun Pill(text: String, color: Color, background: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier = modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

data class LevelStyle(val label: String, val color: Color, val soft: Color, val icon: ImageVector)

@Composable
fun levelStyle(level: BudgetLevel): LevelStyle {
    val c = PulseTheme.colors
    return when (level) {
        BudgetLevel.NORMAL -> LevelStyle("On track", c.success, c.successSoft, Icons.Outlined.CheckCircle)
        BudgetLevel.AWARE -> LevelStyle("Halfway there", c.aware, c.aware.copy(alpha = 0.14f), Icons.Outlined.Insights)
        BudgetLevel.WARNING -> LevelStyle("Approaching limit", c.warning, c.warningSoft, Icons.Outlined.WarningAmber)
        BudgetLevel.EXCEEDED -> LevelStyle("Over budget", c.error, c.errorSoft, Icons.Outlined.ErrorOutline)
    }
}

/** Rounded progress track with animated fill and a marker at the warning threshold. */
@Composable
fun BudgetProgressBar(fraction: Float, level: BudgetLevel, warningPercent: Int, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessVeryLow),
        label = "budget-progress",
    )
    val style = levelStyle(level)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(track)) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .height(height)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(listOf(style.color.copy(alpha = 0.7f), style.color)))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent))),
        )
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().height(height)) {
            Box(
                Modifier
                    .padding(start = maxWidth * (warningPercent / 100f))
                    .width(2.dp)
                    .height(height)
                    .background(Color.White.copy(alpha = 0.7f)),
            )
        }
    }
}

fun categoryIcon(category: Category): ImageVector = when (category) {
    Category.FOOD -> Icons.Outlined.Restaurant
    Category.GROCERIES -> Icons.Outlined.LocalGroceryStore
    Category.TRANSPORT -> Icons.Outlined.DirectionsCar
    Category.SHOPPING -> Icons.Outlined.ShoppingBag
    Category.BILLS -> Icons.Outlined.ReceiptLong
    Category.ENTERTAINMENT -> Icons.Outlined.Movie
    Category.HEALTH -> Icons.Outlined.LocalHospital
    Category.EDUCATION -> Icons.Outlined.School
    Category.TRAVEL -> Icons.Outlined.Flight
    Category.OTHER -> Icons.Outlined.Category
}

@Composable
fun categoryColor(category: Category): Color = PulseTheme.colors.chart[category.ordinal % PulseTheme.colors.chart.size]

@Composable
fun CategoryBadge(category: Category, size: Dp = 42.dp) {
    val color = categoryColor(category)
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color)))
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.28f), 0.5f to Color.Transparent)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(categoryIcon(category), contentDescription = category.label, tint = Color.White, modifier = Modifier.size(size * 0.52f))
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val dayYearFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)

fun formatTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(millis).atZone(zone).format(timeFormat)

fun formatDayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> if (date.year == today.year) date.format(dayFormat) else date.format(dayYearFormat)
}

@Composable
fun TransactionRow(tx: Transaction, onClick: () -> Unit, modifier: Modifier = Modifier, showTime: Boolean = true) {
    val c = PulseTheme.colors
    Surface(onClick = onClick, color = Color.Transparent, shape = RoundedCornerShape(16.dp), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(tx.category)
            Spacer(Modifier.width(Spacing.sm))
            Column(Modifier.weight(1f)) {
                Text(tx.merchant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val meta = buildList {
                    add(tx.sourceAppName)
                    if (showTime) add(formatTime(tx.timestamp))
                    add(tx.category.label)
                }.joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.width(Spacing.xs))
            Column(horizontalAlignment = Alignment.End) {
                val isRefund = tx.type == TxType.REFUND
                val counted = tx.status == TxStatus.CONFIRMED
                Text(
                    (if (isRefund) "+" else "−") + Money.format(tx.amountPaise),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = when {
                        !counted -> c.textSecondary
                        isRefund -> c.success
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )
                statusLabel(tx)?.let { (label, color) ->
                    Spacer(Modifier.height(2.dp))
                    Text(label, style = MaterialTheme.typography.labelSmall, color = color)
                }
            }
        }
    }
}

@Composable
fun statusLabel(tx: Transaction): Pair<String, Color>? {
    val c = PulseTheme.colors
    return when {
        tx.isPossibleDuplicate -> "Possible duplicate" to c.warning
        tx.type == TxType.REFUND && tx.status == TxStatus.CONFIRMED -> "Refund" to c.success
        tx.type == TxType.REFUND -> "Refund · needs match" to c.warning
        tx.status == TxStatus.PENDING -> "Needs review" to c.warning
        tx.status == TxStatus.FAILED -> "Failed" to c.error
        tx.status == TxStatus.DISMISSED -> "Not counted" to c.textSecondary
        tx.isManual -> null
        else -> null
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(vertical = Spacing.xxl, horizontal = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(CircleShape).background(PulseTheme.colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = PulseTheme.colors.accent, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(Spacing.md))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.xxs))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textSecondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(Spacing.md))
            action()
        }
    }
}

@Composable
fun StatColumn(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = PulseTheme.colors.textSecondary)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = valueColor, maxLines = 1)
    }
}
