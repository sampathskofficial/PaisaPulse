package com.paisapulse.app

import android.content.Context
import com.paisapulse.utils.Permissions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PermissionSnapshot(
    val notificationAccess: Boolean,
    val postNotifications: Boolean,
    val sms: Boolean = false,
)

/**
 * Snapshot of permission state, refreshed whenever the app returns to the foreground so that
 * revocations made in system settings are detected immediately.
 */
class PermissionMonitor(private val context: Context) {
    private val _state = MutableStateFlow(read())
    val state: StateFlow<PermissionSnapshot> = _state.asStateFlow()

    fun refresh() { _state.value = read() }

    private fun read() = PermissionSnapshot(
        notificationAccess = Permissions.isNotificationAccessGranted(context),
        postNotifications = Permissions.isPostNotificationsGranted(context),
        sms = com.paisapulse.sms.SmsPermissions.granted(context),
    )
}
