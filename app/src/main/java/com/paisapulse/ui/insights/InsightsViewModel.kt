package com.paisapulse.ui.insights

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.paisapulse.app.AppContainer
import com.paisapulse.budget.DayWindow
import com.paisapulse.budget.Insights
import com.paisapulse.budget.InsightsCalculator
import com.paisapulse.budget.TimeRange
import com.paisapulse.core.time.DateTicker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class InsightsUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val insights: Insights? = null,
    val dailyBudgetPaise: Long = 0,
)

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModel(app: Application, container: AppContainer) : ViewModel() {

    private val repo = container.transactionRepository
    private val settings = container.settingsRepository.settings

    private val window = combine(DateTicker.observe(app), settings) { t, s ->
        val w = DayWindow(t.zone, s.dayStartHour.coerceIn(0, 23))
        w to w.dateOf(t.now)
    }.distinctUntilChanged()

    val state: StateFlow<InsightsUiState> = window.flatMapLatest { (w, today) ->
        // Cover the month, the current week (may start in the previous month) and the last 7 days.
        val start = minOf(w.monthRange(today).start, w.weekRange(today).start, w.dayRange(today.minusDays(6)).start)
        val end = w.dayRange(today).end
        combine(repo.observeBetween(TimeRange(start, end)), repo.observeMatchedRefunds(), settings) { txs, refunds, s ->
            InsightsUiState(
                loading = false,
                today = today,
                insights = InsightsCalculator.compute(today, w, txs, refunds),
                dailyBudgetPaise = s.dailyBudgetPaise,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())
}
