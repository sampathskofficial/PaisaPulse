package com.paisapulse.ui.home

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.paisapulse.app.AppContainer
import com.paisapulse.budget.BudgetCalculator
import com.paisapulse.budget.BudgetSummary
import com.paisapulse.budget.BudgetThresholds
import com.paisapulse.budget.DayWindow
import com.paisapulse.core.time.DateTicker
import com.paisapulse.domain.model.Transaction
import com.paisapulse.notification.ListenerState
import com.paisapulse.ui.transactions.DayGroup
import com.paisapulse.notification.TrackingState
import com.paisapulse.notification.TrackingStatusResolver
import com.paisapulse.settings.UserSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class HomeUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.now(),
    val greeting: String = "Hello",
    val summary: BudgetSummary = BudgetCalculator.summarize(UserSettings.DEFAULT_DAILY_BUDGET_PAISE, 0, BudgetThresholds()),
    val thresholds: BudgetThresholds = BudgetThresholds(),
    val todayCount: Int = 0,
    val recent: List<Transaction> = emptyList(),
    /** Recent payments grouped by budget day, newest day first. */
    val recentDays: List<DayGroup> = emptyList(),
    val pendingCount: Int = 0,
    val tracking: TrackingState = TrackingState.NEEDS_ACCESS,
    val enabledAppCount: Int = 0,
    val notificationsAllowed: Boolean = true,
    val smsActive: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(app: Application, private val container: AppContainer) : ViewModel() {

    private val repo = container.transactionRepository
    private val settingsFlow = container.settingsRepository.settings

    /** Budget day re-derived on midnight / timezone / clock changes and day-start setting changes. */
    private val dayFlow = combine(DateTicker.observe(app), settingsFlow) { t, s ->
        val window = DayWindow(t.zone, s.dayStartHour.coerceIn(0, 23))
        window to window.dateOf(t.now)
    }.distinctUntilChanged()

    private val todayData = dayFlow.flatMapLatest { (window, date) ->
        combine(repo.observeBetween(window.dayRange(date)), repo.observeMatchedRefunds()) { txs, refunds ->
            Triple(date, BudgetCalculator.netSpending(txs, refunds), txs.count { it.isCountedExpense })
        }
    }

    /** Last payments grouped into budget days (Today / Yesterday / date) with each day's counted total. */
    private val recentDaysFlow = dayFlow.flatMapLatest { (window, _) ->
        repo.observeRecent(15).map { list ->
            list.groupBy { window.dateOf(it.timestamp) }
                .toSortedMap(compareByDescending { it })
                .map { (date, items) -> DayGroup(date, items.filter { it.isCountedExpense }.sumOf { it.amountPaise }, items) }
                .take(4)
        }
    }

    private val statusFlow = combine(settingsFlow, container.permissionMonitor.state, ListenerState.connected) { s, perms, connected ->
        Triple(
            TrackingStatusResolver.resolve(perms.notificationAccess, s.detectionEnabled, connected, s.enabledPackages.size, s.smsTrackingEnabled && perms.sms),
            s.enabledPackages.size,
            perms.postNotifications to (s.smsTrackingEnabled && perms.sms),
        )
    }

    val state: StateFlow<HomeUiState> = combine(
        todayData,
        settingsFlow,
        recentDaysFlow,
        repo.observePendingCount(),
        statusFlow,
    ) { (date, spent, count), settings, recentDays, pending, (tracking, apps, flags) ->
        val (notifs, smsOn) = flags
        HomeUiState(
            loading = false,
            today = date,
            greeting = greetingFor(LocalTime.now(ZoneId.systemDefault())),
            summary = BudgetCalculator.summarize(settings.dailyBudgetPaise, spent, settings.thresholds),
            thresholds = settings.thresholds,
            todayCount = count,
            recent = recentDays.flatMap { it.items },
            recentDays = recentDays,
            pendingCount = pending,
            tracking = tracking,
            enabledAppCount = apps,
            notificationsAllowed = notifs,
            smsActive = smsOn,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setDailyBudget(paise: Long) = viewModelScope.launch {
        container.settingsRepository.update { it.copy(dailyBudgetPaise = paise.coerceAtLeast(0)) }
    }

    fun setDetectionEnabled(enabled: Boolean) = viewModelScope.launch {
        container.settingsRepository.update { it.copy(detectionEnabled = enabled) }
    }

    fun refreshPermissions() = container.permissionMonitor.refresh()

    companion object {
        fun greetingFor(time: LocalTime): String = when (time.hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Hello, night owl"
        }
    }
}
