package com.paisapulse.ui.settings

import android.app.Application
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import com.paisapulse.ui.theme.Palette
import com.paisapulse.ui.components.screenBottomPadding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paisapulse.BuildConfig
import com.paisapulse.app.AppContainer
import com.paisapulse.core.money.Money
import com.paisapulse.notification.TrackingState
import com.paisapulse.settings.NotificationVerbosity
import com.paisapulse.settings.ThemeMode
import com.paisapulse.ui.common.BudgetDialog
import com.paisapulse.ui.common.ConfirmDestructiveDialog
import com.paisapulse.ui.common.NotificationAccessDialog
import com.paisapulse.ui.common.containerViewModel
import com.paisapulse.ui.common.rememberSmsEnabler
import com.paisapulse.ui.common.rememberSmsScanner
import com.paisapulse.ui.components.Pill
import com.paisapulse.ui.components.PulseCard
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing
import com.paisapulse.utils.Permissions
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(container: AppContainer) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val vm = containerViewModel { SettingsViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val s = state.settings
    val c = PulseTheme.colors

    LifecycleResumeEffect(Unit) {
        vm.refreshPermissions()
        onPauseOrDispose { }
    }

    var showBudget by rememberSaveable { mutableStateOf(false) }
    var showAccess by rememberSaveable { mutableStateOf(false) }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    var showTroubleshooting by rememberSaveable { mutableStateOf(false) }
    val enableSms = rememberSmsEnabler(container)
    val scanSms = rememberSmsScanner(container)
    val smsOn = s.smsTrackingEnabled && state.permissions.sms

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = Spacing.md, bottom = screenBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineMedium) }

        // ---------------- Budget ----------------
        item { GroupTitle("Budget") }
        item {
            SettingsGroup {
                NavRow(Icons.Outlined.AccountBalanceWallet, "Daily budget", Money.format(s.dailyBudgetPaise)) { showBudget = true }
                Divider()
                SliderRow(
                    icon = Icons.Outlined.Insights,
                    title = "Awareness at",
                    value = s.awarePercent,
                    range = 10f..90f,
                    onChange = vm::setAware,
                    hint = "A gentle indicator appears once you've used this much.",
                )
                Divider()
                SliderRow(
                    icon = Icons.Outlined.WarningAmber,
                    title = "Warning at",
                    value = s.warningPercent,
                    range = 50f..99f,
                    onChange = vm::setWarning,
                    hint = "You'll get an alert when spending crosses this share of your budget.",
                )
                Divider()
                DropdownRow(
                    icon = Icons.Outlined.Schedule,
                    title = "New day starts at",
                    subtitle = "Spending resets on your phone's local time. History is never deleted.",
                    current = hourLabel(s.dayStartHour),
                    options = (0..5).map(::hourLabel),
                    onSelect = vm::setDayStart,
                )
                Divider()
                InfoRow(Icons.Outlined.CurrencyRupee, "Currency", "Indian Rupee (₹ INR)")
            }
        }

        // ---------------- Tracking ----------------
        item { GroupTitle("Tracking") }
        item {
            SettingsGroup {
                val accessColor = if (state.permissions.notificationAccess) c.accent else c.warning
                Row(
                    Modifier.fillMaxWidth().padding(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowIcon(Icons.Outlined.NotificationsActive)
                    Column(Modifier.weight(1f)) {
                        Text("Notification access", style = MaterialTheme.typography.bodyLarge)
                        Text(trackingText(state.tracking), style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    Pill(if (state.permissions.notificationAccess) "Granted" else "Off", accentFor(accessColor), accessColor.copy(alpha = 0.14f))
                }
                Row(Modifier.padding(start = 60.dp, end = Spacing.md, bottom = Spacing.sm)) {
                    TextButton(onClick = {
                        if (state.permissions.notificationAccess) Permissions.openNotificationAccessSettings(context) else showAccess = true
                    }) { Text(if (state.permissions.notificationAccess) "Manage access" else "Grant access") }
                    if (state.tracking == TrackingState.DISCONNECTED) TextButton(onClick = vm::reconnect) { Text("Reconnect") }
                }
                Divider()
                SwitchRow(Icons.Outlined.Radar, "Automatic detection", "Detect payments from the apps below", s.detectionEnabled, vm::setDetection)
                Divider()
                Text(
                    "Supported payment apps",
                    style = MaterialTheme.typography.labelLarge, color = c.textSecondary,
                    modifier = Modifier.padding(start = Spacing.md, top = Spacing.md),
                )
                state.apps.forEach { row ->
                    SwitchRow(
                        Icons.Outlined.PhoneAndroid,
                        row.name,
                        if (row.installed) "Installed" else "Not installed on this phone",
                        row.enabled,
                        enabled = s.detectionEnabled,
                    ) { vm.setAppEnabled(row.packageName, it) }
                }
                Divider()
                DropdownRow(
                    icon = Icons.Outlined.ContentCopy,
                    title = "Duplicate check window",
                    subtitle = "Same amount to the same payee within this time is flagged for review - never auto-merged.",
                    current = windowLabel(s.duplicateWindowSeconds),
                    options = DUP_WINDOWS.map(::windowLabel),
                    onSelect = { vm.setDuplicateWindow(DUP_WINDOWS[it]) },
                )
                Divider()
                NavRow(Icons.Outlined.HelpOutline, "Troubleshooting", if (showTroubleshooting) "Hide" else "Show") {
                    showTroubleshooting = !showTroubleshooting
                }
                AnimatedVisibility(showTroubleshooting) { Troubleshooting(onAppInfo = { Permissions.openAppDetails(context) }) }
            }
        }

        // ---------------- Bank SMS ----------------
        item { GroupTitle("Bank SMS") }
        item {
            SettingsGroup {
                SwitchRow(
                    Icons.Outlined.Sms,
                    "Track from bank SMS",
                    when {
                        smsOn -> "On - debit/credit SMS from banks are recorded"
                        s.smsTrackingEnabled -> "SMS permission missing - tap to grant"
                        else -> "Works even when payment-app notifications don't"
                    },
                    smsOn,
                ) { on -> if (on) enableSms() else vm.disableSms() }
                AnimatedVisibility(smsOn) {
                    Column {
                        Divider()
                        NavRow(Icons.Outlined.Refresh, "Scan this month's SMS", "Adds missed bank debits since the 1st") { scanSms() }
                    }
                }
                Divider()
                Text(
                    "Only messages from bank sender IDs (like AX-HDFCBK) are read. OTPs, promotions and personal messages are ignored, and the SMS text is never stored. " +
                        "A payment seen in both an app notification and an SMS is counted once.",
                    style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                    modifier = Modifier.padding(start = 60.dp, end = Spacing.md, top = Spacing.sm, bottom = Spacing.md),
                )
            }
        }

        // ---------------- Notifications ----------------
        item { GroupTitle("Budget notifications") }
        item {
            SettingsGroup {
                NavRow(
                    Icons.Outlined.Notifications,
                    "System notification permission",
                    if (state.permissions.postNotifications) "Allowed" else "Blocked - tap to fix",
                ) { Permissions.openAppNotificationSettings(context) }
                Divider()
                SwitchRow(Icons.Outlined.NotificationAdd, "Spending updates", "Notify after each confirmed payment", s.budgetNotificationsEnabled, vm::setBudgetNotifications)
                Divider()
                DropdownRow(
                    icon = Icons.Outlined.Tune,
                    title = "Detail level",
                    subtitle = s.verbosity.description,
                    current = s.verbosity.label,
                    options = NotificationVerbosity.entries.map { it.label },
                    onSelect = { vm.setVerbosity(NotificationVerbosity.entries[it]) },
                )
                Divider()
                SwitchRow(
                    Icons.Outlined.Lock,
                    "Show amounts on lock screen",
                    "Off by default - lock screen shows only “Spending updated”",
                    s.showAmountsOnLockScreen,
                    vm::setLockScreenAmounts,
                )
            }
        }

        // ---------------- Privacy ----------------
        item { GroupTitle("Privacy & data") }
        item {
            SettingsGroup {
                Column(Modifier.padding(Spacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RowIcon(Icons.Outlined.Shield)
                        Text("Your data stays on this phone", style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        "PaisaPulse has no internet permission, no account and no analytics. Transactions are stored in a private database on this device and excluded from cloud backups. " +
                            "Only amount, payee, app, time and reference are kept - the notification or SMS text itself is never stored. SMS is read only from bank senders, and only if you turn on Bank SMS.",
                        style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                        modifier = Modifier.padding(start = 44.dp),
                    )
                }
                Divider()
                NavRow(Icons.Outlined.DeleteSweep, "Clear transaction history", null, tint = c.error) { confirmClear = true }
                Divider()
                NavRow(Icons.Outlined.DeleteForever, "Delete all data", "History and settings", tint = c.error) { confirmDeleteAll = true }
            }
        }

        // ---------------- Appearance ----------------
        item { GroupTitle("Appearance") }
        item {
            SettingsGroup {
                Column(Modifier.padding(Spacing.md)) {
                    Text("Theme", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(Spacing.sm))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val modes = listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                        modes.forEachIndexed { i, (mode, label) ->
                            SegmentedButton(
                                selected = s.themeMode == mode,
                                onClick = { vm.setTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                            ) { Text(label) }
                        }
                    }
                }
            }
        }

        // ---------------- About ----------------
        item { GroupTitle("About") }
        item {
            SettingsGroup {
                Column(Modifier.padding(Spacing.lg), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PaisaPulse", style = MaterialTheme.typography.titleLarge)
                    Text("Every Payment. Every Rupee. In Control.", style = MaterialTheme.typography.bodySmall, color = c.accent)
                    Spacer(Modifier.height(Spacing.xs))
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Spacer(Modifier.height(Spacing.sm))
                    Text(
                        "PaisaPulse is a spending-awareness tool, not a payment app. It never initiates payments, never asks for UPI PINs, OTPs or bank passwords, and never interacts with other apps. " +
                            "Notification formats of payment apps can change; detection may miss or misread payments, so uncertain ones are flagged for review.",
                        style = MaterialTheme.typography.bodySmall, color = c.textSecondary,
                    )
                }
            }
        }
    }

    if (showBudget) BudgetDialog(s.dailyBudgetPaise, onDismiss = { showBudget = false }) { vm.setBudget(it); showBudget = false }
    if (showAccess) NotificationAccessDialog(
        onDismiss = { showAccess = false },
        onOpenSettings = { showAccess = false; Permissions.openNotificationAccessSettings(context) },
    )
    if (confirmClear) ConfirmDestructiveDialog(
        title = "Clear transaction history?",
        message = "All transactions on this device will be permanently deleted. Your budget and settings stay. This cannot be undone.",
        confirmLabel = "Clear history",
        onDismiss = { confirmClear = false },
    ) {
        confirmClear = false
        vm.clearHistory { Toast.makeText(context, "Transaction history cleared", Toast.LENGTH_SHORT).show() }
    }
    if (confirmDeleteAll) ConfirmDestructiveDialog(
        title = "Delete all PaisaPulse data?",
        message = "This permanently deletes every transaction and resets all settings to defaults. Notification access must be removed separately in Android settings. This cannot be undone.",
        confirmLabel = "Delete everything",
        onDismiss = { confirmDeleteAll = false },
    ) {
        confirmDeleteAll = false
        vm.deleteAllData { Toast.makeText(context, "All data deleted", Toast.LENGTH_SHORT).show() }
    }
}

private val DUP_WINDOWS = listOf(30, 60, 120, 300, 600)
private fun windowLabel(seconds: Int) = if (seconds < 60) "$seconds sec" else "${seconds / 60} min"
private fun hourLabel(h: Int) = if (h == 0) "Midnight" else "$h:00 AM"

private fun trackingText(t: TrackingState) = when (t) {
    TrackingState.ACTIVE -> "Active - payments are detected automatically"
    TrackingState.NEEDS_ACCESS -> "Not granted - automatic detection is off"
    TrackingState.PAUSED -> "Granted, but detection is paused"
    TrackingState.DISCONNECTED -> "Granted, waiting for Android to connect"
    TrackingState.NO_APPS -> "Granted, but no payment apps are selected"
    TrackingState.SMS_ONLY -> "Not active - payments are tracked from bank SMS instead"
}

@Composable
private fun accentFor(color: Color) = color

@Composable
private fun GroupTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = PulseTheme.colors.textSecondary,
        modifier = Modifier.padding(start = Spacing.xs, top = Spacing.xs),
    )
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    PulseCard(contentPadding = PaddingValues(0.dp)) { content() }
}

@Composable
private fun Divider() = HorizontalDivider(thickness = 0.6.dp, color = PulseTheme.colors.border, modifier = Modifier.padding(start = 60.dp))

/** iOS Settings-style icon: white glyph on a coloured rounded square. Colour is stable per icon. */
private val ICON_COLORS = listOf(Palette.Blue, Palette.Green, Palette.Orange, Palette.Purple, Palette.Pink, Palette.Teal, Palette.Indigo, Palette.Red, Palette.Mint, Palette.Gray)

@Composable
private fun RowIcon(icon: ImageVector, tint: Color? = null) {
    val color = tint ?: ICON_COLORS[Math.floorMod(icon.name.hashCode(), ICON_COLORS.size)]
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color)))
            .background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.28f), 0.5f to Color.Transparent)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
    Spacer(Modifier.width(14.dp))
}

@Composable
private fun NavRow(icon: ImageVector, title: String, value: String?, tint: Color? = null, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon, tint)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = if (tint == PulseTheme.colors.error) tint!! else MaterialTheme.colorScheme.onSurface)
                if (value != null) Text(value, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = PulseTheme.colors.textTertiary)
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, title: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        RowIcon(icon)
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textSecondary)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) =
    SwitchRow(icon, title, subtitle, checked, enabled = true, onChange = onChange)

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Surface(onClick = { if (enabled) onChange(!checked) }, color = Color.Transparent, enabled = enabled) {
        Row(Modifier.fillMaxWidth().padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary)
            }
            Spacer(Modifier.width(Spacing.xs))
            Switch(
                checked = checked, onCheckedChange = onChange, enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = if (PulseTheme.colors.isDark) Palette.GreenDark else Palette.Green,
                    checkedThumbColor = Color.White,
                    checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = Color(0x29787880),
                    uncheckedThumbColor = Color.White,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(icon: ImageVector, title: String, value: Int, range: ClosedFloatingPointRange<Float>, onChange: (Int) -> Unit, hint: String) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${local.roundToInt()}%", style = MaterialTheme.typography.titleMedium)
        }
        val fraction = ((local - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        val fill = PulseTheme.colors.accent
        val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local.roundToInt()) },
            valueRange = range,
            // iOS-style: thin rail, white round knob with a soft shadow.
            thumb = { Box(Modifier.size(28.dp).shadow(4.dp, CircleShape).background(Color.White, CircleShape)) },
            track = {
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    val y = size.height / 2
                    drawLine(rail, Offset(0f, y), Offset(size.width, y), strokeWidth = size.height, cap = StrokeCap.Round)
                    drawLine(fill, Offset(0f, y), Offset(size.width * fraction, y), strokeWidth = size.height, cap = StrokeCap.Round)
                }
            },
            modifier = Modifier.padding(start = 44.dp),
        )
        Text(hint, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary, modifier = Modifier.padding(start = 44.dp))
    }
}

@Composable
private fun DropdownRow(icon: ImageVector, title: String, subtitle: String?, current: String, options: List<String>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Surface(onClick = { expanded = true }, color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            RowIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary)
            }
            Spacer(Modifier.width(Spacing.xs))
            Column {
                Text(current, style = MaterialTheme.typography.labelLarge, color = PulseTheme.colors.accent)
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { expanded = false; onSelect(i) }) }
                }
            }
        }
    }
}

@Composable
private fun Troubleshooting(onAppInfo: () -> Unit) {
    val steps = listOf(
        "Grant access: Settings → Notifications → Device & app notifications (Notification access) → PaisaPulse → Allow.",
        "Switch greyed out? Android 13+ restricts sideloaded apps. Open App info → ⋮ menu → “Allow restricted settings”, then try again.",
        "Payments not detected? Make sure notifications are enabled inside the payment app itself.",
        "Some phones (Xiaomi, Oppo, Vivo, Realme, Samsung) stop background services. Set PaisaPulse battery usage to “Unrestricted” and allow autostart.",
        "Still stuck? Turn notification access off and on again for PaisaPulse, or restart the phone.",
        "Missed a payment? Add it manually from Home or Transactions - it counts the same way.",
    )
    Column(Modifier.padding(start = 60.dp, end = Spacing.md, bottom = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        steps.forEachIndexed { i, step ->
            Text("${i + 1}. $step", style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary)
        }
        TextButton(onClick = onAppInfo) { Text("Open App info") }
    }
}
