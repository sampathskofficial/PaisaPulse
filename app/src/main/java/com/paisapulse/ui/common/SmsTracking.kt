package com.paisapulse.ui.common

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.paisapulse.app.AppContainer
import com.paisapulse.sms.ScanResult
import com.paisapulse.sms.SmsPermissions
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Start of the current calendar month in the phone's zone - the default range for an inbox scan. */
fun startOfMonthMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    LocalDate.now(zone).withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()

fun ScanResult.summary(): String = when {
    scanned == 0 -> "No bank SMS found this month"
    recorded == 0 && merged == 0 && needsReview == 0 -> "Checked $scanned bank SMS - nothing new"
    else -> buildList {
        if (recorded > 0) add("$recorded added")
        if (merged > 0) add("$merged matched app payments")
        if (needsReview > 0) add("$needsReview need review")
    }.joinToString(", ", prefix = "Bank SMS: ")
}

/**
 * Returns a callback that turns on bank-SMS tracking: asks for RECEIVE_SMS/READ_SMS through the
 * system dialog (never silently), stores the opt-in, then back-fills this month from the inbox.
 */
@Composable
fun rememberSmsEnabler(container: AppContainer): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun enableAndScan() {
        scope.launch {
            container.settingsRepository.update { it.copy(smsTrackingEnabled = true) }
            container.permissionMonitor.refresh()
            val result = runCatching { container.smsScanner.scan(startOfMonthMillis()) }.getOrNull()
            Toast.makeText(
                context,
                result?.summary() ?: "Bank SMS tracking on. Couldn't read the inbox right now.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        container.permissionMonitor.refresh()
        if (SmsPermissions.REQUIRED.all { grants[it] == true }) enableAndScan()
        else Toast.makeText(
            context,
            "SMS permission not granted. If the dialog didn't appear, allow SMS in App info → Permissions.",
            Toast.LENGTH_LONG,
        ).show()
    }

    return {
        if (SmsPermissions.granted(context)) enableAndScan()
        else launcher.launch(SmsPermissions.REQUIRED)
    }
}

/** Returns a callback that re-scans this month's inbox and reports the result in a toast. */
@Composable
fun rememberSmsScanner(container: AppContainer): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val result = runCatching { container.smsScanner.scan(startOfMonthMillis()) }.getOrNull()
            Toast.makeText(context, result?.summary() ?: "Couldn't read SMS - check the permission", Toast.LENGTH_LONG).show()
        }
    }
}
