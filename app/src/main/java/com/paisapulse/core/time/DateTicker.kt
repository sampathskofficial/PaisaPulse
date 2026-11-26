package com.paisapulse.core.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Current zone + a tick token; re-emits on midnight rollover, clock and timezone changes. */
data class TimeContext(val zone: ZoneId, val now: Long)

object DateTicker {

    /**
     * Emits immediately, then on ACTION_DATE_CHANGED / TIME_SET / TIMEZONE_CHANGED and once a minute
     * (minute ticks are coarse so the budget day rolls over promptly at midnight without a wakelock).
     * Consumers should derive their date with [com.paisapulse.budget.DayWindow] and distinct the result.
     */
    fun observe(context: Context): Flow<TimeContext> = callbackFlow {
        fun emitNow() { trySend(TimeContext(ZoneId.systemDefault(), System.currentTimeMillis())) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) = emitNow()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        emitNow()
        val job = launch {
            while (true) {
                delay(60_000)
                emitNow()
            }
        }
        awaitClose {
            job.cancel()
            runCatching { context.unregisterReceiver(receiver) }
        }
    }.distinctUntilChanged()
}
