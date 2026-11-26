package com.paisapulse.sms

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.util.Log
import androidx.core.content.ContextCompat
import com.paisapulse.BuildConfig
import com.paisapulse.PaisaPulseApp
import com.paisapulse.parser.BankSenderFilter
import com.paisapulse.parser.RawNotification
import com.paisapulse.parser.SmsSource
import com.paisapulse.transaction.ProcessingOutcome
import com.paisapulse.transaction.TransactionProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Converts one bank SMS into the processor's input type. SMS body is held in memory only. */
fun bankSmsToRaw(sender: String, body: String, timestamp: Long) = RawNotification(
    packageName = SmsSource.PACKAGE,
    title = sender,
    text = body,
    bigText = null,
    subText = null,
    postedAt = timestamp,
    key = SmsSource.key(sender, timestamp),
)

object SmsPermissions {
    val REQUIRED = arrayOf(Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS)

    fun granted(context: Context) = REQUIRED.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Real-time bank SMS. Messages from non-bank senders (personal numbers, promotions, OTP services
 * that are not banks) are dropped by sender ID before the body is read.
 */
class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull() ?: return
        if (messages.isEmpty()) return
        val sender = messages.first().originatingAddress ?: return
        if (!BankSenderFilter.isBank(sender)) return

        val body = messages.joinToString("") { it.messageBody.orEmpty() }
        val timestamp = messages.first().timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
        val container = (context.applicationContext as PaisaPulseApp).container
        val pending = goAsync()
        scope.launch {
            try {
                if (!container.settingsRepository.current().smsTrackingEnabled) return@launch
                val outcome = container.processor.process(bankSmsToRaw(sender, body, timestamp))
                if (BuildConfig.DEBUG) Log.d(TAG, "sms outcome=${outcome.javaClass.simpleName}")
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) Log.w(TAG, "sms failed: ${t.javaClass.simpleName}")
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "PaisaPulseSms"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}

data class ScanResult(val scanned: Int, val recorded: Int, val merged: Int, val needsReview: Int)

/**
 * One-off import of bank SMS already in the inbox (e.g. when SMS tracking is first enabled).
 * Runs silently - no budget notifications - and relies on processing fingerprints, so re-scanning
 * never double counts.
 */
class SmsInboxScanner(private val context: Context, private val processor: TransactionProcessor) {

    suspend fun scan(sinceMillis: Long): ScanResult = withContext(Dispatchers.IO) {
        if (!SmsPermissions.granted(context)) return@withContext ScanResult(0, 0, 0, 0)
        val rows = mutableListOf<Triple<String, String, Long>>()
        runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
                "${Telephony.Sms.DATE} >= ?",
                arrayOf(sinceMillis.toString()),
                "${Telephony.Sms.DATE} ASC",
            )?.use { c ->
                val iAddr = c.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val iBody = c.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val iDate = c.getColumnIndexOrThrow(Telephony.Sms.DATE)
                while (c.moveToNext()) {
                    val sender = c.getString(iAddr) ?: continue
                    if (!BankSenderFilter.isBank(sender)) continue // body of non-bank SMS is never read
                    rows += Triple(sender, c.getString(iBody).orEmpty(), c.getLong(iDate))
                }
            }
        }
        var recorded = 0; var merged = 0; var review = 0
        for ((sender, body, date) in rows) {
            when (val o = processor.process(bankSmsToRaw(sender, body, date), silent = true)) {
                is ProcessingOutcome.Recorded -> if (o.transaction.isCountedExpense) recorded++ else review++
                is ProcessingOutcome.Upgraded, is ProcessingOutcome.Duplicate -> merged++
                is ProcessingOutcome.PossibleDuplicate -> review++
                is ProcessingOutcome.RefundRecorded -> if (o.matchedOriginalId == null) review++ else recorded++
                else -> Unit
            }
        }
        ScanResult(rows.size, recorded, merged, review)
    }
}
