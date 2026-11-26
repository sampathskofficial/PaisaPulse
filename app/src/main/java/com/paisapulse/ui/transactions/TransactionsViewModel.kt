package com.paisapulse.ui.transactions

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.paisapulse.app.AppContainer
import com.paisapulse.budget.DayWindow
import com.paisapulse.budget.TimeRange
import com.paisapulse.core.time.DateTicker
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.ManualSource
import com.paisapulse.domain.model.Transaction
import com.paisapulse.parser.SupportedApp
import com.paisapulse.parser.SupportedApps
import com.paisapulse.repository.TransactionFilter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

enum class DatePreset(val label: String) { ALL("All time"), TODAY("Today"), LAST_7("Last 7 days"), THIS_MONTH("This month"), CUSTOM("Pick a date") }

data class DateFilter(val preset: DatePreset = DatePreset.ALL, val date: LocalDate? = null)

data class DayGroup(val date: LocalDate, val countedTotalPaise: Long, val items: List<Transaction>)

data class TransactionsUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val groups: List<DayGroup> = emptyList(),
    val query: String = "",
    val dateFilter: DateFilter = DateFilter(),
    val category: Category? = null,
    val source: String? = null,
    val sources: List<SupportedApp> = emptyList(),
) {
    val hasFilters get() = query.isNotBlank() || dateFilter.preset != DatePreset.ALL || category != null || source != null
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class TransactionsViewModel(app: Application, container: AppContainer) : ViewModel() {

    private val repo = container.transactionRepository
    private val query = MutableStateFlow("")
    private val dateFilter = MutableStateFlow(DateFilter())
    private val category = MutableStateFlow<Category?>(null)
    private val source = MutableStateFlow<String?>(null)

    private val sourceOptions = SupportedApps.all +
        SupportedApp(com.paisapulse.parser.SmsSource.PACKAGE, com.paisapulse.parser.SmsSource.NAME) +
        SupportedApp(ManualSource.PACKAGE, ManualSource.NAME)

    private val window = combine(DateTicker.observe(app), container.settingsRepository.settings) { t, s ->
        val w = DayWindow(t.zone, s.dayStartHour.coerceIn(0, 23))
        w to w.dateOf(t.now)
    }.distinctUntilChanged()

    private val filters = combine(query.debounce(200), dateFilter, category, source) { q, d, c, s -> Quad(q, d, c, s) }

    val state: StateFlow<TransactionsUiState> = combine(window, filters) { w, f -> w to f }
        .flatMapLatest { (win, f) ->
            val (w, today) = win
            val range = rangeFor(f.date, w, today)
            repo.observeFiltered(TransactionFilter(range, f.category, f.source, f.query)).map { list ->
                TransactionsUiState(
                    loading = false,
                    today = today,
                    groups = list.groupBy { w.dateOf(it.timestamp) }
                        .toSortedMap(compareByDescending { it })
                        .map { (date, items) -> DayGroup(date, items.filter { it.isCountedExpense }.sumOf { it.amountPaise }, items) },
                    query = query.value,
                    dateFilter = f.date,
                    category = f.category,
                    source = f.source,
                    sources = sourceOptions,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState(sources = sourceOptions))

    /** Raw query for the text field (not debounced). */
    val queryText: StateFlow<String> = query

    fun setQuery(q: String) { query.value = q }
    fun setDateFilter(f: DateFilter) { dateFilter.value = f }
    fun setCategory(c: Category?) { category.value = c }
    fun setSource(s: String?) { source.value = s }
    fun clearFilters() {
        query.value = ""; dateFilter.value = DateFilter(); category.value = null; source.value = null
    }

    private fun rangeFor(f: DateFilter, w: DayWindow, today: LocalDate): TimeRange? = when (f.preset) {
        DatePreset.ALL -> null
        DatePreset.TODAY -> w.dayRange(today)
        DatePreset.LAST_7 -> w.range(today.minusDays(6), today)
        DatePreset.THIS_MONTH -> w.monthRange(today)
        DatePreset.CUSTOM -> f.date?.let { w.dayRange(it) }
    }

    private data class Quad(val query: String, val date: DateFilter, val category: Category?, val source: String?)
}
