package com.paisapulse.ui.home

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.paisapulse.ui.common.rememberSmsEnabler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import com.paisapulse.ui.components.glass
import com.paisapulse.ui.components.screenBottomPadding
import com.paisapulse.ui.theme.Palette
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paisapulse.app.AppContainer
import com.paisapulse.budget.BudgetLevel
import com.paisapulse.core.money.Money
import com.paisapulse.notification.TrackingState
import com.paisapulse.ui.common.BudgetDialog
import com.paisapulse.ui.common.NotificationAccessDialog
import com.paisapulse.ui.common.TransactionEditorSheet
import com.paisapulse.ui.common.containerViewModel
import com.paisapulse.ui.components.BudgetProgressBar
import com.paisapulse.ui.components.EmptyState
import com.paisapulse.ui.components.Pill
import com.paisapulse.ui.components.PulseCard
import com.paisapulse.ui.components.SectionHeader
import com.paisapulse.ui.components.StatColumn
import com.paisapulse.ui.components.TransactionRow
import com.paisapulse.ui.components.formatDayLabel
import com.paisapulse.ui.components.levelStyle
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing
import com.paisapulse.utils.Permissions
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    container: AppContainer,
    onOpenTransactions: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm = containerViewModel { HomeViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        vm.refreshPermissions()
        onPauseOrDispose { }
    }

    var showBudget by rememberSaveable { mutableStateOf(false) }
    var showAccess by rememberSaveable { mutableStateOf(false) }
    var editorFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAdd by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = Spacing.md, bottom = screenBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item("header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        state.today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)).uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = PulseTheme.colors.textSecondary,
                    )
                    Text(state.greeting, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                }
                Box(
                    Modifier.size(44.dp).glass(CircleShape).clickable(onClick = onOpenSettings),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = PulseTheme.colors.accent) }
            }
        }

        item("tracking") {
            val enableSms = rememberSmsEnabler(container)
            TrackingCard(
                state = state.tracking,
                appCount = state.enabledAppCount,
                smsActive = state.smsActive,
                onEnable = { showAccess = true },
                onUseSms = enableSms,
                onResume = { vm.setDetectionEnabled(true) },
                onReconnect = { Permissions.requestListenerRebind(context); vm.refreshPermissions() },
                onOpenSettings = onOpenSettings,
            )
        }

        item("hero") {
            BudgetHeroCard(state = state, onEditBudget = { showBudget = true })
        }

        item("actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                QuickAction(Icons.Outlined.Add, "Add", Palette.Blue, Modifier.weight(1f)) { showAdd = true }
                QuickAction(Icons.Outlined.Tune, "Budget", Palette.Orange, Modifier.weight(1f)) { showBudget = true }
                QuickAction(Icons.Outlined.Insights, "Insights", Palette.Purple, Modifier.weight(1f), onClick = onOpenInsights)
                QuickAction(Icons.Outlined.ReceiptLong, "History", Palette.Green, Modifier.weight(1f), onClick = onOpenTransactions)
            }
        }

        if (!state.notificationsAllowed) {
            item("notif-perm") {
                PulseCard(onClick = { Permissions.openAppNotificationSettings(context) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.NotificationsOff, null, tint = PulseTheme.colors.warning)
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text("Budget alerts are off", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Tracking still works. Allow notifications to get remaining-budget updates.",
                                style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                            )
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = PulseTheme.colors.textSecondary)
                    }
                }
            }
        }

        if (state.pendingCount > 0) {
            item("pending") {
                PulseCard(onClick = onOpenTransactions, tint = PulseTheme.colors.warningSoft) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PendingActions, null, tint = PulseTheme.colors.warning)
                        Spacer(Modifier.width(Spacing.sm))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (state.pendingCount == 1) "1 transaction needs review" else "${state.pendingCount} transactions need review",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                "Uncertain payments aren't counted until you confirm them.",
                                style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                            )
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = PulseTheme.colors.textSecondary)
                    }
                }
            }
        }

        item("recent-header") {
            SectionHeader("Recent activity", action = if (state.recent.isNotEmpty()) "See all" else null, onAction = onOpenTransactions)
        }
        if (state.recent.isEmpty() && !state.loading) {
            item("empty") {
                PulseCard {
                    EmptyState(
                        icon = Icons.Outlined.ReceiptLong,
                        title = "No transactions yet",
                        message = if (state.tracking == TrackingState.ACTIVE || state.tracking == TrackingState.SMS_ONLY)
                            "Pay with a supported UPI app and it will appear here automatically. You can also add expenses manually."
                        else "Turn on automatic tracking or add an expense manually.",
                        action = { FilledTonalButton(onClick = { showAdd = true }) { Text("Add expense") } },
                    )
                }
            }
        } else {
            state.recentDays.forEach { day ->
                item("day-${day.date}") {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                            Text(formatDayLabel(day.date, state.today), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (day.countedTotalPaise > 0) {
                                Text(
                                    Money.format(day.countedTotalPaise),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = PulseTheme.colors.textSecondary,
                                )
                            }
                        }
                        PulseCard(contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xs)) {
                            day.items.forEach { tx -> TransactionRow(tx, onClick = { editorFor = tx.id }) }
                        }
                    }
                }
            }
        }
    }

    if (showBudget) {
        BudgetDialog(state.summary.limitPaise, onDismiss = { showBudget = false }) {
            vm.setDailyBudget(it); showBudget = false
        }
    }
    if (showAccess) {
        NotificationAccessDialog(
            onDismiss = { showAccess = false },
            onOpenSettings = { showAccess = false; Permissions.openNotificationAccessSettings(context) },
        )
    }
    if (showAdd) TransactionEditorSheet(container, null) { showAdd = false }
    editorFor?.let { id -> TransactionEditorSheet(container, id) { editorFor = null } }
}

@Composable
private fun BudgetHeroCard(state: HomeUiState, onEditBudget: () -> Unit) {
    val s = state.summary
    val style = levelStyle(s.level)
    val c = PulseTheme.colors
    PulseCard(modifier = Modifier.fillMaxWidth().animateContentSize(), contentPadding = PaddingValues(Spacing.xl)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
            Pill(style.label, style.color, style.soft, icon = style.icon)
        }
        Spacer(Modifier.height(Spacing.lg))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BudgetRing(fraction = s.progressFraction, color = style.color, overflow = s.isExceeded, modifier = Modifier.size(196.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (s.isExceeded) "Over by" else "Left to spend",
                    style = MaterialTheme.typography.labelMedium, color = c.textSecondary,
                )
                Text(
                    Money.format(if (s.isExceeded) s.overspentPaise else s.remainingPaise),
                    style = MaterialTheme.typography.displayMedium,
                    color = if (s.isExceeded) c.error else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 36.dp),
                )
                Text("${s.percentUsed}% used", style = MaterialTheme.typography.labelMedium, color = style.color)
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f)).padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatColumn("Spent", Money.format(s.spentPaise), Modifier.weight(1f), valueColor = if (s.isExceeded) c.error else MaterialTheme.colorScheme.onSurface)
            StatColumn("Daily budget", Money.format(s.limitPaise), Modifier.weight(1f))
            StatColumn("Payments", state.todayCount.toString(), Modifier.weight(0.8f))
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.accent).clickable(onClick = onEditBudget),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Edit, contentDescription = "Change daily budget", tint = Color.White, modifier = Modifier.size(18.dp)) }
        }
        AnimatedVisibility(s.level == BudgetLevel.WARNING) {
            Text(
                "Heads up - you're close to today's limit.",
                style = MaterialTheme.typography.bodySmall, color = c.warning, modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

/** Apple-Fitness-style ring: soft track, gradient arc with a rounded cap and a gentle glow. */
@Composable
private fun BudgetRing(fraction: Float, color: Color, overflow: Boolean, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessVeryLow),
        label = "ring",
    )
    Canvas(modifier) {
        val stroke = 22.dp.toPx()
        val inset = stroke / 2 + 4.dp.toPx()
        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
        val topLeft = Offset(inset, inset)
        drawArc(color.copy(alpha = 0.16f), -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        if (animated > 0f) {
            val sweep = 360f * if (overflow) 1f else animated
            // glow
            drawArc(color.copy(alpha = 0.18f), -90f, sweep, false, topLeft, arcSize, style = Stroke(stroke + 10.dp.toPx(), cap = StrokeCap.Round))
            rotate(-90f) {
                drawArc(
                    brush = Brush.sweepGradient(0f to color.copy(alpha = 0.65f), (sweep / 360f).coerceAtLeast(0.01f) to color, 1f to color.copy(alpha = 0.65f)),
                    startAngle = 0f, sweepAngle = sweep, useCenter = false, topLeft = topLeft, size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
private fun TrackingCard(
    state: TrackingState,
    appCount: Int,
    smsActive: Boolean,
    onEnable: () -> Unit,
    onUseSms: () -> Unit,
    onResume: () -> Unit,
    onReconnect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = PulseTheme.colors
    when (state) {
        TrackingState.ACTIVE, TrackingState.SMS_ONLY -> Row(
            Modifier.glass(CircleShape).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(c.success))
            Spacer(Modifier.width(Spacing.xs))
            Text(
                when {
                    state == TrackingState.SMS_ONLY -> "Live tracking · Bank SMS"
                    smsActive -> "Live tracking · $appCount payment app${if (appCount == 1) "" else "s"} + bank SMS"
                    else -> "Live tracking · $appCount payment app${if (appCount == 1) "" else "s"}"
                },
                style = MaterialTheme.typography.labelMedium, color = c.textSecondary,
            )
        }
        else -> {
            val (title, body, button, action) = when (state) {
                TrackingState.NEEDS_ACCESS -> Quad("Automatic tracking is off", "Allow notification access so UPI payments are recorded instantly.", "Enable", onEnable)
                TrackingState.PAUSED -> Quad("Tracking paused", "Payment detection is turned off in PaisaPulse.", "Resume", onResume)
                TrackingState.NO_APPS -> Quad("No payment apps selected", "Choose which UPI apps to track in Settings.", "Choose", onOpenSettings)
                else -> Quad("Waiting for Android to connect", "Access is granted but the listener isn't connected yet. This usually resolves itself.", "Reconnect", onReconnect)
            }
            PulseCard(tint = c.warningSoft.copy(alpha = 0.10f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(RoundedCornerShape(11.dp)).background(c.warning),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Outlined.NotificationsPaused, null, tint = Color.White) }
                    Spacer(Modifier.width(Spacing.sm))
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(body, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    Spacer(Modifier.width(Spacing.xs))
                    Button(onClick = action, contentPadding = PaddingValues(horizontal = 14.dp)) { Text(button) }
                }
                if (!smsActive && state != TrackingState.PAUSED) {
                    TextButton(onClick = onUseSms, modifier = Modifier.padding(start = 48.dp)) {
                        Text("Or track from bank SMS")
                    }
                }
            }
        }
    }
}

private data class Quad(val a: String, val b: String, val c: String, val d: () -> Unit)

@Composable
private fun QuickAction(icon: ImageVector, label: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.glass(RoundedCornerShape(22.dp)).clickable(onClick = onClick).padding(vertical = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color)))
                .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.3f), 0.5f to Color.Transparent)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(Spacing.xs))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
