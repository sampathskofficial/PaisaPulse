package com.paisapulse.settings

import com.paisapulse.budget.BudgetThresholds
import com.paisapulse.parser.SupportedApps
import kotlinx.coroutines.flow.Flow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class NotificationVerbosity(val label: String, val description: String) {
    DETAILED("Detailed", "Amount, spent today and remaining"),
    COMPACT("Compact", "Just what's left today"),
    ALERTS_ONLY("Alerts only", "Only when nearing or exceeding the budget"),
}

data class UserSettings(
    val dailyBudgetPaise: Long = DEFAULT_DAILY_BUDGET_PAISE,
    val awarePercent: Int = 50,
    val warningPercent: Int = 80,
    /** Hour (0-5) at which a new budget day begins, in local time. 0 = midnight. */
    val dayStartHour: Int = 0,
    val detectionEnabled: Boolean = true,
    val enabledPackages: Set<String> = SupportedApps.allPackages,
    val budgetNotificationsEnabled: Boolean = true,
    val verbosity: NotificationVerbosity = NotificationVerbosity.DETAILED,
    /** When false (default) lock-screen notifications hide amounts. */
    val showAmountsOnLockScreen: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** Window for "possible duplicate" detection. */
    val duplicateWindowSeconds: Int = 120,
    val notificationPermissionAsked: Boolean = false,
    val onboardingSeen: Boolean = false,
    /** Opt-in bank SMS tracking. Off by default. */
    val smsTrackingEnabled: Boolean = false,
) {
    /** Sources the processor accepts: enabled payment apps plus bank SMS when opted in. */
    val activeSources: Set<String>
        get() = if (smsTrackingEnabled) enabledPackages + com.paisapulse.parser.SmsSource.PACKAGE else enabledPackages

    val thresholds: BudgetThresholds
        get() = BudgetThresholds(
            awarePercent.coerceIn(1, 99),
            warningPercent.coerceIn(1, 99).coerceAtLeast(awarePercent.coerceIn(1, 99)),
        )

    companion object {
        const val DEFAULT_DAILY_BUDGET_PAISE = 500L * 100
        const val CURRENCY_CODE = "INR"
    }
}

interface SettingsRepository {
    val settings: Flow<UserSettings>
    suspend fun current(): UserSettings
    suspend fun update(transform: (UserSettings) -> UserSettings)
    suspend fun reset()
}
