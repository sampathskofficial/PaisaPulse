package com.paisapulse.ui.insights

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.paisapulse.app.AppContainer
import com.paisapulse.core.money.Money
import com.paisapulse.ui.common.containerViewModel
import com.paisapulse.ui.components.BarChart
import com.paisapulse.ui.components.BarDatum
import com.paisapulse.ui.components.DonutChart
import com.paisapulse.ui.components.DonutSlice
import com.paisapulse.ui.components.EmptyState
import com.paisapulse.ui.components.LegendRow
import com.paisapulse.ui.components.PulseCard
import com.paisapulse.ui.components.SectionHeader
import com.paisapulse.ui.components.StatColumn
import com.paisapulse.ui.components.categoryColor
import com.paisapulse.ui.components.formatDayLabel
import com.paisapulse.ui.components.screenBottomPadding
import com.paisapulse.ui.theme.PulseTheme
import com.paisapulse.ui.theme.Spacing
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun InsightsScreen(container: AppContainer) {
    val app = LocalContext.current.applicationContext as Application
    val vm = containerViewModel { InsightsViewModel(app, container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val insights = state.insights

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen, top = Spacing.md, bottom = screenBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item {
            Column {
                Text("Insights", style = MaterialTheme.typography.headlineMedium)
                Text(
                    state.today.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)) + " · calculated on this device",
                    style = MaterialTheme.typography.bodyMedium, color = PulseTheme.colors.textSecondary,
                )
            }
        }
        if (state.loading || insights == null) {
            item { Box(Modifier.fillMaxWidth().padding(Spacing.xxl), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            return@LazyColumn
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                PeriodCard("Today", insights.todayPaise, Modifier.weight(1f))
                PeriodCard("This week", insights.weekPaise, Modifier.weight(1f))
                PeriodCard("This month", insights.monthPaise, Modifier.weight(1f))
            }
        }

        if (insights.monthTransactionCount == 0 && insights.weekPaise == 0L) {
            item {
                PulseCard {
                    EmptyState(
                        Icons.Outlined.Insights, "Insights appear as you spend",
                        "Once payments are recorded you'll see trends, categories and sources here.",
                    )
                }
            }
            return@LazyColumn
        }

        item {
            PulseCard {
                Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Dashed line marks your daily budget",
                    style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(Spacing.md))
                BarChart(
                    data = insights.lastSevenDays.map {
                        BarDatum(it.date.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)), it.netPaise, highlight = it.date == state.today)
                    },
                    referencePaise = state.dailyBudgetPaise,
                )
            }
        }

        item {
            PulseCard {
                Row {
                    StatColumn("Average per day", Money.format(insights.averageDailyPaise), Modifier.weight(1f))
                    StatColumn(
                        "Highest day",
                        insights.highestDay?.let { "${Money.format(it.netPaise)}" } ?: "—",
                        Modifier.weight(1f),
                    )
                }
                insights.highestDay?.let {
                    Spacer(Modifier.height(Spacing.xxs))
                    Row {
                        Spacer(Modifier.weight(1f))
                        Text(
                            formatDayLabel(it.date, state.today),
                            style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary, modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    "${insights.monthTransactionCount} counted payment${if (insights.monthTransactionCount == 1) "" else "s"} this month",
                    style = MaterialTheme.typography.bodySmall, color = PulseTheme.colors.textSecondary,
                )
            }
        }

        if (insights.byCategory.isNotEmpty()) {
            item { SectionHeader("Where it went") }
            item {
                PulseCard {
                    val total = insights.byCategory.sumOf { it.amountPaise }.coerceAtLeast(1)
                    val slices = insights.byCategory.map { DonutSlice(it.key.label, it.amountPaise, categoryColor(it.key)) }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        DonutChart(slices, centerLabel = "this month", centerValue = Money.format(insights.monthPaise))
                    }
                    Spacer(Modifier.height(Spacing.lg))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        insights.byCategory.forEach { share ->
                            LegendRow(
                                color = categoryColor(share.key),
                                label = "${share.key.label} · ${share.count}",
                                value = Money.format(share.amountPaise),
                                share = share.amountPaise.toFloat() / total,
                            )
                        }
                    }
                }
            }
        }

        if (insights.bySource.isNotEmpty()) {
            item { SectionHeader("By payment app") }
            item {
                PulseCard {
                    val total = insights.bySource.sumOf { it.amountPaise }.coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        insights.bySource.forEachIndexed { i, share ->
                            LegendRow(
                                color = PulseTheme.colors.chart[(i + 1) % PulseTheme.colors.chart.size],
                                label = "${share.key} · ${share.count}",
                                value = Money.format(share.amountPaise),
                                share = share.amountPaise.toFloat() / total,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PeriodCard(label: String, paise: Long, modifier: Modifier = Modifier) {
    PulseCard(modifier = modifier, contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.md)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = PulseTheme.colors.textSecondary)
        Spacer(Modifier.height(Spacing.xxs))
        // Whole rupees keep big monthly totals readable in a narrow tile.
        val text = Money.format((paise + 50) / 100 * 100)
        Text(
            text,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", fontSize = if (text.length > 8) 15.sp else 17.sp),
            maxLines = 1, softWrap = false,
        )
    }
}
