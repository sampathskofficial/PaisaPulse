package com.paisapulse.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.paisapulse.app.AppContainer
import com.paisapulse.core.money.Money
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.ui.components.CategoryBadge
import com.paisapulse.ui.components.Pill
import com.paisapulse.ui.components.formatTime
import com.paisapulse.ui.components.statusLabel
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TransactionEditorViewModel(private val container: AppContainer, private val transactionId: Long?) : ViewModel() {

    private val repo = container.transactionRepository
    private val actions = container.transactionActions

    val transaction: StateFlow<Transaction?> =
        (transactionId?.let { repo.observeById(it) } ?: flowOf(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The linked transaction: original payment for a refund, or the suspected original for a duplicate. */
    val linked: StateFlow<Transaction?> = transaction
        .flatMapLatest { tx -> tx?.matchedTransactionId?.let { repo.observeById(it) } ?: flowOf(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _candidates = MutableStateFlow<List<Transaction>?>(null)
    val refundCandidates: StateFlow<List<Transaction>?> = _candidates

    fun loadRefundCandidates(refund: Transaction) = viewModelScope.launch {
        _candidates.value = runCatching { actions.refundCandidates(refund) }.getOrDefault(emptyList())
    }

    fun run(onDone: () -> Unit, block: suspend () -> Unit) = viewModelScope.launch {
        runCatching { block() }
        onDone()
    }

    fun addManual(amount: Long, merchant: String, category: Category, timestamp: Long, note: String, onDone: () -> Unit) =
        run(onDone) { actions.addManual(amount, merchant, category, timestamp, note) }

    fun save(tx: Transaction, merchant: String, category: Category, note: String, amount: Long?, timestamp: Long?, onDone: () -> Unit) =
        run(onDone) { actions.saveEdits(tx, merchant, category, note, amount, timestamp) }

    fun confirm(tx: Transaction, onDone: () -> Unit) = run(onDone) { actions.confirm(tx) }
    fun dismiss(tx: Transaction, onDone: () -> Unit) = run(onDone) { actions.dismiss(tx) }
    fun restore(tx: Transaction, onDone: () -> Unit) = run(onDone) { actions.restore(tx) }
    fun delete(tx: Transaction, onDone: () -> Unit) = run(onDone) { actions.delete(tx) }
    fun linkRefund(refund: Transaction, original: Transaction, onDone: () -> Unit) = run(onDone) { actions.linkRefund(refund, original) }
    fun unlinkRefund(refund: Transaction, onDone: () -> Unit) = run(onDone) { actions.unlinkRefund(refund) }
}

/**
 * Bottom sheet for adding a manual expense (transactionId == null) or reviewing / editing an
 * existing transaction.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(container: AppContainer, transactionId: Long?, onDismiss: () -> Unit) {
    val vm = containerViewModel(key = "editor-${transactionId ?: "new"}") { TransactionEditorViewModel(container, transactionId) }
    val existing by vm.transaction.collectAsStateWithLifecycle()
    val linked by vm.linked.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    if (transactionId != null && existing == null) {
        // Still loading (or deleted) - render an empty sheet briefly.
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) { Spacer(Modifier.height(120.dp)) }
        return
    }
    val tx = existing
    val isNew = tx == null
    val isManual = isNew || tx?.isManual == true
    val zone = ZoneId.systemDefault()

    var amountText by rememberSaveable(tx?.id) { mutableStateOf(tx?.let { Money.format(it.amountPaise, withSymbol = false).replace(",", "") } ?: "") }
    var merchant by rememberSaveable(tx?.id) { mutableStateOf(tx?.merchant ?: "") }
    var category by rememberSaveable(tx?.id) { mutableStateOf(tx?.category ?: Category.OTHER) }
    var note by rememberSaveable(tx?.id) { mutableStateOf(tx?.note ?: "") }
    var dateTime by rememberSaveable(tx?.id) {
        mutableStateOf(Instant.ofEpochMilli(tx?.timestamp ?: System.currentTimeMillis()).atZone(zone).toLocalDateTime().withSecond(0).withNano(0))
    }
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showLinkPicker by remember { mutableStateOf(false) }

    val amountPaise = Money.parseUserInput(amountText)
    val amountError = amountText.isNotEmpty() && (amountPaise == null || amountPaise <= 0)
    val canSave = if (isManual) amountPaise != null && amountPaise > 0 else merchant.isNotBlank()
    val done = onDismiss

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl)
                .padding(bottom = Spacing.xl)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Text(
                if (isNew) "Add expense" else if (tx!!.type == TxType.REFUND) "Refund" else "Transaction",
                style = MaterialTheme.typography.headlineSmall,
            )
            if (tx != null) {
                Spacer(Modifier.height(Spacing.xs))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        "${tx.sourceAppName} · ${dateTime.format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH))}",
                        style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                    )
                    statusLabel(tx)?.let { (label, color) -> Pill(label, color, color.copy(alpha = 0.12f)) }
                }
            }
            Spacer(Modifier.height(Spacing.lg))

            // --- Review banners ---
            if (tx != null) ReviewSection(tx, linked, vm, done, onLinkRequest = {
                vm.loadRefundCandidates(tx); showLinkPicker = true
            })

            OutlinedTextField(
                value = amountText,
                onValueChange = { v -> amountText = v.filter { it.isDigit() || it == '.' || it == ',' }.take(12) },
                label = { Text("Amount (₹)") },
                prefix = { Text("₹ ") },
                singleLine = true,
                enabled = isManual,
                isError = amountError,
                supportingText = {
                    if (amountError) Text("Enter a valid amount, up to 2 decimals")
                    else if (!isManual) Text("Detected from ${tx?.sourceAppName}; amount can't be changed")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.xs))
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it.take(48) },
                label = { Text(if (isManual) "Merchant or description" else "Merchant") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.md))
            Text("Category", style = MaterialTheme.typography.labelLarge, color = PulseTheme.colors.textSecondary)
            Spacer(Modifier.height(Spacing.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Category.entries.forEach { c ->
                    FilterChip(
                        selected = c == category,
                        onClick = { category = c },
                        label = { Text(c.label) },
                        leadingIcon = if (c == category) {
                            { CategoryBadge(c, size = 18.dp) }
                        } else null,
                    )
                }
            }
            if (isManual) {
                Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    OutlinedButton(onClick = { showDate = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.CalendarToday, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.xs))
                        Text(dateTime.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)))
                    }
                    OutlinedButton(onClick = { showTime = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(Spacing.xs))
                        Text(dateTime.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)))
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xs))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(140) },
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Spacing.lg))
            Button(
                onClick = {
                    val ts = dateTime.atZone(zone).toInstant().toEpochMilli()
                    if (tx == null) vm.addManual(amountPaise!!, merchant, category, ts, note, done)
                    else vm.save(tx, merchant, category, note, amountPaise, ts, done)
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (isNew) "Add expense" else "Save changes") }

            if (tx != null) {
                Spacer(Modifier.height(Spacing.xs))
                TextButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = PulseTheme.colors.error),
                ) {
                    Icon(Icons.Outlined.DeleteOutline, null)
                    Spacer(Modifier.width(Spacing.xs))
                    Text("Delete transaction")
                }
            }
        }
    }

    if (showDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = dateTime.toLocalDate().atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        dateTime = LocalDateTime.of(d, dateTime.toLocalTime())
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = state) }
    }
    if (showTime) {
        val state = rememberTimePickerState(initialHour = dateTime.hour, initialMinute = dateTime.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    dateTime = LocalDateTime.of(dateTime.toLocalDate(), LocalTime.of(state.hour, state.minute))
                    showTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } },
            text = { TimePicker(state = state) },
        )
    }
    if (confirmDelete && tx != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this transaction?") },
            text = { Text("${Money.format(tx.amountPaise)} · ${tx.merchant} will be permanently removed from this device. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; vm.delete(tx, done) },
                    colors = ButtonDefaults.textButtonColors(contentColor = PulseTheme.colors.error),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (showLinkPicker && tx != null) {
        val candidates by vm.refundCandidates.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { showLinkPicker = false },
            title = { Text("Link to original payment") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    when {
                        candidates == null -> Text("Loading…")
                        candidates!!.isEmpty() -> Text("No confirmed payment of at least ${Money.format(tx.amountPaise)} in the last 45 days.")
                        else -> candidates!!.forEach { c ->
                            TextButton(onClick = { showLinkPicker = false; vm.linkRefund(tx, c, done) }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text("${Money.format(c.amountPaise)} · ${c.merchant}", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${c.sourceAppName} · ${Instant.ofEpochMilli(c.timestamp).atZone(zone).toLocalDate()} ${formatTime(c.timestamp)}",
                                        style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLinkPicker = false }) { Text("Close") } },
        )
    }
}

@Composable
private fun ReviewSection(tx: Transaction, linked: Transaction?, vm: TransactionEditorViewModel, done: () -> Unit, onLinkRequest: () -> Unit) {
    val c = PulseTheme.colors
    @Composable
    fun Banner(title: String, body: String, buttons: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.lg)
                .then(Modifier),
        ) {
            com.paisapulse.ui.components.PulseCard(tint = c.warningSoft) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(Spacing.xxs))
                Text(body, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                Spacer(Modifier.height(Spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) { buttons() }
            }
        }
    }
    when {
        tx.isPossibleDuplicate -> Banner(
            "Possible duplicate",
            "This looks like " + (linked?.let { "${Money.format(it.amountPaise)} to ${it.merchant} (${it.sourceAppName}, ${formatTime(it.timestamp)})" } ?: "another payment") +
                ". It isn't counted until you decide.",
        ) {
            Button(onClick = { vm.dismiss(tx, done) }) { Text("It's a duplicate") }
            OutlinedButton(onClick = { vm.confirm(tx, done) }) { Text("Count it") }
        }
        tx.type == TxType.PAYMENT && tx.status == TxStatus.PENDING -> Banner(
            "Needs review",
            "PaisaPulse couldn't fully verify this payment (confidence ${tx.confidence}%). It isn't counted yet.",
        ) {
            Button(onClick = { vm.confirm(tx, done) }) { Text("Count it") }
            OutlinedButton(onClick = { vm.dismiss(tx, done) }) { Text("Not a payment") }
        }
        tx.type == TxType.REFUND && tx.matchedTransactionId == null && tx.status != TxStatus.DISMISSED -> Banner(
            "Refund not matched",
            "Link it to the original payment to reduce that day's spending. Unmatched refunds are not counted.",
        ) {
            Button(onClick = onLinkRequest) {
                Icon(Icons.Outlined.Link, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Link payment")
            }
            OutlinedButton(onClick = { vm.dismiss(tx, done) }) { Text("Ignore") }
        }
        tx.type == TxType.REFUND && tx.matchedTransactionId != null -> Banner(
            "Matched refund",
            "Reduces spending of " + (linked?.let { "${Money.format(it.amountPaise)} · ${it.merchant}" } ?: "the original payment") + ".",
        ) {
            OutlinedButton(onClick = { vm.unlinkRefund(tx, done) }) { Text("Unlink") }
        }
        tx.status == TxStatus.DISMISSED || tx.status == TxStatus.FAILED -> Banner(
            if (tx.status == TxStatus.FAILED) "Failed payment" else "Not counted",
            "This transaction is excluded from your budget.",
        ) {
            OutlinedButton(onClick = { vm.restore(tx, done) }) { Text("Count it again") }
        }
        else -> Unit
    }
}
