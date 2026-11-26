package com.paisapulse.notification

/** Overall automatic-detection health, shown on Home and in Settings. */
enum class TrackingState {
    /** Access granted, detection on, listener connected. */
    ACTIVE,
    /** User has not granted (or has revoked) Notification Access. */
    NEEDS_ACCESS,
    /** User turned detection off inside PaisaPulse. */
    PAUSED,
    /** Access granted but Android has not (re)connected the listener yet. */
    DISCONNECTED,
    /** Access and detection OK, but every supported app is disabled. */
    NO_APPS,
    /** App-notification tracking unavailable, but bank SMS tracking is active. */
    SMS_ONLY,
}

object TrackingStatusResolver {
    fun resolve(
        accessGranted: Boolean,
        detectionEnabled: Boolean,
        listenerConnected: Boolean,
        enabledAppCount: Int,
        smsActive: Boolean = false,
    ): TrackingState = when {
        !detectionEnabled -> TrackingState.PAUSED
        accessGranted && enabledAppCount > 0 && listenerConnected -> TrackingState.ACTIVE
        smsActive -> TrackingState.SMS_ONLY
        !accessGranted -> TrackingState.NEEDS_ACCESS
        enabledAppCount == 0 -> TrackingState.NO_APPS
        else -> TrackingState.DISCONNECTED
    }
}

/** Abstraction over Android's NotificationManager so the processor can be tested without Android. */
interface BudgetNotifier {
    /** @return true if a notification was posted, false if suppressed (permission denied, disabled). */
    fun notify(message: BudgetMessage, showAmountsOnLockScreen: Boolean): Boolean
}
