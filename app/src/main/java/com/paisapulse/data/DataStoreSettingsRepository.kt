package com.paisapulse.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.paisapulse.settings.NotificationVerbosity
import com.paisapulse.settings.SettingsRepository
import com.paisapulse.settings.ThemeMode
import com.paisapulse.settings.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class DataStoreSettingsRepository(context: Context) : SettingsRepository {

    private val store = context.applicationContext.dataStore

    private object Keys {
        val BUDGET = longPreferencesKey("daily_budget_paise")
        val AWARE = intPreferencesKey("aware_percent")
        val WARNING = intPreferencesKey("warning_percent")
        val DAY_START = intPreferencesKey("day_start_hour")
        val DETECTION = booleanPreferencesKey("detection_enabled")
        val PACKAGES = stringSetPreferencesKey("enabled_packages")
        val BUDGET_NOTIFS = booleanPreferencesKey("budget_notifications_enabled")
        val VERBOSITY = stringPreferencesKey("verbosity")
        val LOCK_AMOUNTS = booleanPreferencesKey("show_amounts_lock_screen")
        val THEME = stringPreferencesKey("theme_mode")
        val DUP_WINDOW = intPreferencesKey("duplicate_window_seconds")
        val PERM_ASKED = booleanPreferencesKey("notification_permission_asked")
        val ONBOARDING = booleanPreferencesKey("onboarding_seen")
        val SMS = booleanPreferencesKey("sms_tracking_enabled")
    }

    override val settings: Flow<UserSettings> = store.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map(::fromPrefs)

    override suspend fun current(): UserSettings = settings.first()

    override suspend fun update(transform: (UserSettings) -> UserSettings) {
        store.edit { prefs ->
            val next = transform(fromPrefs(prefs))
            prefs[Keys.BUDGET] = next.dailyBudgetPaise.coerceAtLeast(0)
            prefs[Keys.AWARE] = next.awarePercent
            prefs[Keys.WARNING] = next.warningPercent
            prefs[Keys.DAY_START] = next.dayStartHour
            prefs[Keys.DETECTION] = next.detectionEnabled
            prefs[Keys.PACKAGES] = next.enabledPackages
            prefs[Keys.BUDGET_NOTIFS] = next.budgetNotificationsEnabled
            prefs[Keys.VERBOSITY] = next.verbosity.name
            prefs[Keys.LOCK_AMOUNTS] = next.showAmountsOnLockScreen
            prefs[Keys.THEME] = next.themeMode.name
            prefs[Keys.DUP_WINDOW] = next.duplicateWindowSeconds
            prefs[Keys.PERM_ASKED] = next.notificationPermissionAsked
            prefs[Keys.ONBOARDING] = next.onboardingSeen
            prefs[Keys.SMS] = next.smsTrackingEnabled
        }
    }

    override suspend fun reset() {
        store.edit { it.clear() }
    }

    private fun fromPrefs(p: Preferences): UserSettings {
        val d = UserSettings()
        return UserSettings(
            dailyBudgetPaise = p[Keys.BUDGET] ?: d.dailyBudgetPaise,
            awarePercent = p[Keys.AWARE] ?: d.awarePercent,
            warningPercent = p[Keys.WARNING] ?: d.warningPercent,
            dayStartHour = p[Keys.DAY_START] ?: d.dayStartHour,
            detectionEnabled = p[Keys.DETECTION] ?: d.detectionEnabled,
            enabledPackages = p[Keys.PACKAGES] ?: d.enabledPackages,
            budgetNotificationsEnabled = p[Keys.BUDGET_NOTIFS] ?: d.budgetNotificationsEnabled,
            verbosity = p[Keys.VERBOSITY]?.let { runCatching { NotificationVerbosity.valueOf(it) }.getOrNull() } ?: d.verbosity,
            showAmountsOnLockScreen = p[Keys.LOCK_AMOUNTS] ?: d.showAmountsOnLockScreen,
            themeMode = p[Keys.THEME]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: d.themeMode,
            duplicateWindowSeconds = p[Keys.DUP_WINDOW] ?: d.duplicateWindowSeconds,
            notificationPermissionAsked = p[Keys.PERM_ASKED] ?: d.notificationPermissionAsked,
            onboardingSeen = p[Keys.ONBOARDING] ?: d.onboardingSeen,
            smsTrackingEnabled = p[Keys.SMS] ?: d.smsTrackingEnabled,
        )
    }
}
