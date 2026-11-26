package com.paisapulse.ui.settings

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.paisapulse.app.AppContainer
import com.paisapulse.app.PermissionSnapshot
import com.paisapulse.notification.ListenerState
import com.paisapulse.notification.TrackingState
import com.paisapulse.notification.TrackingStatusResolver
import com.paisapulse.parser.SupportedApps
import com.paisapulse.settings.NotificationVerbosity
import com.paisapulse.settings.ThemeMode
import com.paisapulse.settings.UserSettings
import com.paisapulse.utils.Permissions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppRow(val packageName: String, val name: String, val enabled: Boolean, val installed: Boolean)

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val permissions: PermissionSnapshot = PermissionSnapshot(false, false),
    val tracking: TrackingState = TrackingState.NEEDS_ACCESS,
    val apps: List<AppRow> = emptyList(),
)

class SettingsViewModel(private val app: Application, private val container: AppContainer) : ViewModel() {

    private val repo = container.settingsRepository

    val state: StateFlow<SettingsUiState> = combine(
        repo.settings, container.permissionMonitor.state, ListenerState.connected,
    ) { s, perms, connected ->
        SettingsUiState(
            settings = s,
            permissions = perms,
            tracking = TrackingStatusResolver.resolve(perms.notificationAccess, s.detectionEnabled, connected, s.enabledPackages.size, s.smsTrackingEnabled && perms.sms),
            apps = SupportedApps.all.map {
                AppRow(it.packageName, it.displayName, it.packageName in s.enabledPackages, Permissions.isAppInstalled(app, it.packageName))
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private fun edit(transform: (UserSettings) -> UserSettings) = viewModelScope.launch { repo.update(transform) }

    fun setBudget(paise: Long) = edit { it.copy(dailyBudgetPaise = paise) }
    fun setAware(p: Int) = edit { it.copy(awarePercent = p.coerceIn(10, it.warningPercent - 5)) }
    fun setWarning(p: Int) = edit { it.copy(warningPercent = p.coerceIn(it.awarePercent + 5, 99)) }
    fun setDayStart(h: Int) = edit { it.copy(dayStartHour = h.coerceIn(0, 5)) }
    fun setDetection(enabled: Boolean) = edit { it.copy(detectionEnabled = enabled) }
    fun setAppEnabled(pkg: String, enabled: Boolean) = edit {
        it.copy(enabledPackages = if (enabled) it.enabledPackages + pkg else it.enabledPackages - pkg)
    }
    fun setDuplicateWindow(seconds: Int) = edit { it.copy(duplicateWindowSeconds = seconds) }
    fun setBudgetNotifications(enabled: Boolean) = edit { it.copy(budgetNotificationsEnabled = enabled) }
    fun setVerbosity(v: NotificationVerbosity) = edit { it.copy(verbosity = v) }
    fun setLockScreenAmounts(show: Boolean) = edit { it.copy(showAmountsOnLockScreen = show) }
    fun setTheme(mode: ThemeMode) = edit { it.copy(themeMode = mode) }

    fun disableSms() = edit { it.copy(smsTrackingEnabled = false) }

    fun refreshPermissions() = container.permissionMonitor.refresh()
    fun reconnect() { Permissions.requestListenerRebind(app); refreshPermissions() }

    fun clearHistory(onDone: () -> Unit) = viewModelScope.launch {
        container.transactionActions.deleteAll()
        onDone()
    }

    /** Deletes every transaction, fingerprint, merchant rule and resets all preferences. */
    fun deleteAllData(onDone: () -> Unit) = viewModelScope.launch {
        container.transactionActions.deleteAll()
        repo.reset()
        onDone()
    }
}
