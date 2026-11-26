package com.paisapulse.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.paisapulse.core.money.Money
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing

@Composable
fun BudgetDialog(currentPaise: Long, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    var text by rememberSaveable { mutableStateOf(Money.format(currentPaise, withSymbol = false).replace(",", "")) }
    val parsed = Money.parseUserInput(text)
    val valid = parsed != null && parsed > 0 && parsed <= 10_00_000L * 100
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily budget") },
        text = {
            Column {
                Text(
                    "How much do you want to spend at most per day? Your remaining amount updates with every payment.",
                    style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(Spacing.md))
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' }.take(10) },
                    prefix = { Text("₹ ") },
                    singleLine = true,
                    isError = text.isNotEmpty() && !valid,
                    supportingText = { if (text.isNotEmpty() && !valid) Text("Enter an amount between ₹0.01 and ₹10,00,000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    listOf(300L, 500L, 1000L).forEach { r ->
                        AssistChip(onClick = { text = r.toString() }, label = { Text("₹$r") })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onSave) }, enabled = valid) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Explains Notification Access before sending the user to system settings. Never enables it silently. */
@Composable
fun NotificationAccessDialog(onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.NotificationsActive, null, tint = PulseTheme.colors.accent) },
        title = { Text("Turn on automatic tracking") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(
                    "PaisaPulse reads payment notifications from Google Pay, PhonePe, Paytm and BHIM to record what you spend - on your device only.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Bullet(Icons.Outlined.CheckCircleOutline, "Only supported payment apps are processed. Everything else is ignored.")
                Bullet(Icons.Outlined.Lock, "No internet permission. Nothing is uploaded. Notification text is never stored.")
                Bullet(Icons.Outlined.Lock, "PaisaPulse never sees UPI PINs, never reads OTPs and cannot make payments.")
                Text(
                    "On the next screen, find PaisaPulse and allow notification access. If the switch is greyed out, open App info → ⋮ → Allow restricted settings first.",
                    style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                )
            }
        },
        confirmButton = { TextButton(onClick = onOpenSettings) { Text("Open settings") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
    )
}

@Composable
private fun Bullet(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = PulseTheme.colors.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(Spacing.xs))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun ConfirmDestructiveDialog(title: String, message: String, confirmLabel: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = PulseTheme.colors.error)) {
                Text(confirmLabel)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
