package com.paisapulse.ui.transactions

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paisapulse.app.AppContainer
import com.paisapulse.core.money.Money
import com.paisapulse.domain.model.Category
import com.paisapulse.ui.common.TransactionEditorSheet
import com.paisapulse.ui.common.containerViewModel
import com.paisapulse.ui.components.EmptyState
import com.paisapulse.ui.components.PulseCard
import com.paisapulse.ui.components.TransactionRow
import com.paisapulse.ui.components.formatDayLabel
import com.paisapulse.ui.components.glass
import com.paisapulse.ui.components.screenBottomPadding
import com.paisapulse.ui.theme.PulseTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.paisapulse.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(container: AppContainer) {
    val app = LocalContext.current.applicationContext as Application
    val vm = containerViewModel { TransactionsViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val queryText by vm.queryText.collectAsStateWithLifecycle()

    var editorFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(bottom = screenBottomPadding()),
        ) {
            item("title") {
                Column(Modifier.padding(horizontal = Spacing.screen).padding(top = Spacing.md)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Activity", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(PulseTheme.colors.accent).clickable { showAdd = true },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Outlined.Add, contentDescription = "Add expense", tint = Color.White) }
                    }
                    Spacer(Modifier.height(Spacing.sm))
                    OutlinedTextField(
                        value = queryText,
                        onValueChange = vm::setQuery,
                        placeholder = { Text("Search merchant, app or note") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = {
                            if (queryText.isNotEmpty()) IconButton(onClick = { vm.setQuery("") }) { Icon(Icons.Outlined.Close, "Clear search") }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = PulseTheme.colors.accent.copy(alpha = 0.5f),
                            unfocusedContainerColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)),
                    )
                }
            }
            item("filters") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Spacing.screen, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    item {
                        FilterDropdown(
                            label = if (state.dateFilter.preset == DatePreset.CUSTOM && state.dateFilter.date != null)
                                formatDayLabel(state.dateFilter.date!!, state.today) else state.dateFilter.preset.label,
                            selected = state.dateFilter.preset != DatePreset.ALL,
                            options = DatePreset.entries.map { it.label },
                        ) { idx ->
                            val preset = DatePreset.entries[idx]
                            if (preset == DatePreset.CUSTOM) showDatePicker = true else vm.setDateFilter(DateFilter(preset))
                        }
                    }
                    item {
                        FilterDropdown(
                            label = state.category?.label ?: "Category",
                            selected = state.category != null,
                            options = listOf("All categories") + Category.entries.map { it.label },
                        ) { idx -> vm.setCategory(if (idx == 0) null else Category.entries[idx - 1]) }
                    }
                    item {
                        FilterDropdown(
                            label = state.sources.firstOrNull { it.packageName == state.source }?.displayName ?: "Source",
                            selected = state.source != null,
                            options = listOf("All sources") + state.sources.map { it.displayName },
                        ) { idx -> vm.setSource(if (idx == 0) null else state.sources[idx - 1].packageName) }
                    }
                    if (state.hasFilters) {
                        item { TextButton(onClick = vm::clearFilters) { Text("Clear") } }
                    }
                }
            }

            when {
                state.loading -> item("loading") {
                    Box(Modifier.fillMaxWidth().padding(Spacing.xxl), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                state.groups.isEmpty() -> item("empty") {
                    if (state.hasFilters) {
                        EmptyState(
                            Icons.Outlined.SearchOff, "No matches",
                            "Nothing matches these filters. Try a different search or clear filters.",
                            action = { FilledTonalButton(onClick = vm::clearFilters) { Text("Clear filters") } },
                        )
                    } else {
                        EmptyState(
                            Icons.Outlined.ReceiptLong, "Your history starts here",
                            "Detected UPI payments and manual expenses are kept on this device until you delete them.",
                            action = { FilledTonalButton(onClick = { showAdd = true }) { Text("Add expense") } },
                        )
                    }
                }
                else -> state.groups.forEach { group ->
                    item("h-${group.date}") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Spacing.screen).padding(top = Spacing.md, bottom = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(formatDayLabel(group.date, state.today), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            if (group.countedTotalPaise > 0) {
                                Text(
                                    Money.format(group.countedTotalPaise),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = PulseTheme.colors.textSecondary,
                                )
                            }
                        }
                    }
                    item("g-${group.date}") {
                        PulseCard(
                            modifier = Modifier.padding(horizontal = Spacing.screen),
                            contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.xxs),
                        ) {
                            group.items.forEach { tx -> TransactionRow(tx, onClick = { editorFor = tx.id }) }
                        }
                    }
                }
            }
        }

    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        vm.setDateFilter(DateFilter(DatePreset.CUSTOM, Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()))
                    }
                    showDatePicker = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
    if (showAdd) TransactionEditorSheet(container, null) { showAdd = false }
    editorFor?.let { id -> TransactionEditorSheet(container, id) { editorFor = null } }
}

@Composable
private fun FilterDropdown(label: String, selected: Boolean, options: List<String>, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val c = PulseTheme.colors
        Row(
            Modifier
                .glass(CircleShape, tint = if (selected) c.accent.copy(alpha = 0.16f) else null)
                .clickable { expanded = true }
                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) c.accent else MaterialTheme.colorScheme.onSurface)
            Icon(Icons.Outlined.ExpandMore, null, tint = if (selected) c.accent else c.textSecondary, modifier = Modifier.size(18.dp))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEachIndexed { i, o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { expanded = false; onSelect(i) })
            }
        }
    }
}
