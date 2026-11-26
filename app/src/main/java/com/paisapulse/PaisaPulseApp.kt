package com.paisapulse

import android.app.Application
import androidx.glance.appwidget.updateAll
import com.paisapulse.app.AppContainer
import com.paisapulse.app.MaintenanceWorker
import com.paisapulse.budget.DayWindow
import com.paisapulse.core.time.DateTicker
import com.paisapulse.notification.NotificationChannels
import com.paisapulse.widget.PulseWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class PaisaPulseApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationChannels.ensure(this)
        MaintenanceWorker.schedule(this)
        keepWidgetFresh()
    }

    /**
     * Refreshes the home-screen widget whenever transactions or settings change, and when the budget
     * day rolls over, for as long as the app process is alive. The widget's own 30-minute update
     * period covers the rest.
     */
    @OptIn(FlowPreview::class)
    private fun keepWidgetFresh() {
        appScope.launch {
            combine(
                container.transactionRepository.observeAll(),
                container.settingsRepository.settings,
                DateTicker.observe(this@PaisaPulseApp),
            ) { txs, s, t ->
                val window = DayWindow(t.zone, s.dayStartHour.coerceIn(0, 23))
                Triple(txs, s, window.dateOf(t.now))
            }
                .distinctUntilChanged()
                .drop(1) // the widget renders fresh data on its own when first placed / updated
                .debounce(700)
                .collect { runCatching { PulseWidget().updateAll(this@PaisaPulseApp) } }
        }
    }
}
