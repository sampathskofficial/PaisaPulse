package com.paisapulse.notification

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.paisapulse.BuildConfig
import com.paisapulse.PaisaPulseApp
import com.paisapulse.parser.RawNotification
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Thin Android adapter. It only:
 *  1. drops notifications from non-supported / disabled packages (before reading any text),
 *  2. copies the few text fields needed into a [RawNotification],
 *  3. hands it to the [com.paisapulse.transaction.TransactionProcessor].
 * All logic lives in the processing layer.
 */
class PaymentNotificationListener : NotificationListenerService() {

    private val errorHandler = CoroutineExceptionHandler { _, t ->
        if (BuildConfig.DEBUG) Log.w(TAG, "processing failed: ${t.javaClass.simpleName}")
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + errorHandler)

    private val container get() = (application as PaisaPulseApp).container

    override fun onListenerConnected() {
        super.onListenerConnected()
        ListenerState.setConnected(true)
        // Catch up on supported-app notifications posted while we were disconnected (e.g. after reboot).
        // Processing fingerprints prevent anything from being counted twice.
        scope.launch {
            val enabled = container.settingsRepository.current().enabledPackages
            val cutoff = System.currentTimeMillis() - CATCH_UP_WINDOW_MILLIS
            val active = runCatching { activeNotifications }.getOrNull().orEmpty()
            active.filter { it.postTime >= cutoff && container.notificationFilter.isCandidatePackage(it.packageName, enabled) }
                .sortedBy { it.postTime }
                .forEach { sbn -> toRaw(sbn)?.let { container.processor.process(it) } }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ListenerState.setConnected(false)
        // Ask Android to bind us again (e.g. after the process was killed under memory pressure).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            runCatching { requestRebind(ComponentName(this, PaymentNotificationListener::class.java)) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        // Cheap package check first; unrelated notifications are never read.
        if (sbn.packageName !in container.parserRegistry.packages) return
        val raw = toRaw(sbn) ?: return
        scope.launch {
            val outcome = container.processor.process(raw)
            if (BuildConfig.DEBUG) Log.d(TAG, "outcome=${outcome.javaClass.simpleName}") // no content logged
        }
    }

    override fun onDestroy() {
        ListenerState.setConnected(false)
        scope.cancel()
        super.onDestroy()
    }

    private fun toRaw(sbn: StatusBarNotification): RawNotification? = runCatching {
        val n = sbn.notification ?: return null
        val extras = n.extras ?: return null
        RawNotification(
            packageName = sbn.packageName,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
            postedAt = sbn.postTime,
            key = sbn.key,
            isOngoing = sbn.isOngoing,
            isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
        )
    }.getOrNull()

    companion object {
        private const val TAG = "PaisaPulseListener"
        private const val CATCH_UP_WINDOW_MILLIS = 12L * 60 * 60 * 1000
    }
}
