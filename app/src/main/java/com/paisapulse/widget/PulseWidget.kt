package com.paisapulse.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.paisapulse.MainActivity
import com.paisapulse.PaisaPulseApp
import com.paisapulse.R
import com.paisapulse.budget.BudgetCalculator
import com.paisapulse.budget.BudgetLevel
import com.paisapulse.budget.BudgetSummary
import com.paisapulse.budget.DayWindow
import com.paisapulse.core.money.Money
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxType
import com.paisapulse.ui.components.formatTime
import kotlinx.coroutines.flow.first
import java.time.ZoneId

/** Snapshot the widget renders. Read once per update; the widget never holds a live database connection. */
data class WidgetData(val summary: BudgetSummary, val payments: Int, val recent: List<Transaction>)

/**
 * Resizable home-screen widget: ring only when small, ring + numbers when wide, plus recent payments
 * when tall. Data stays on the device; tapping opens PaisaPulse.
 */
class PulseWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = load(context)
        provideContent { Content(data) }
    }

    private suspend fun load(context: Context): WidgetData {
        val container = (context.applicationContext as PaisaPulseApp).container
        val settings = container.settingsRepository.current()
        val window = DayWindow(ZoneId.systemDefault(), settings.dayStartHour.coerceIn(0, 23))
        val range = window.dayRange(window.dateOf(System.currentTimeMillis()))
        val repo = container.transactionRepository
        val spent = repo.netSpending(range)
        val today = repo.getBetween(range)
        val recent = repo.observeRecent(4).first()
        return WidgetData(
            summary = BudgetCalculator.summarize(settings.dailyBudgetPaise, spent, settings.thresholds),
            payments = today.count { it.isCountedExpense },
            recent = recent,
        )
    }

    @Composable
    private fun Content(data: WidgetData) {
        val size = LocalSize.current
        val s = data.summary
        val level = levelColor(s.level)
        Box(
            GlanceModifier
                .fillMaxSize()
                .background(ImageProvider(R.drawable.widget_background))
                .cornerRadius(26.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(14.dp),
        ) {
            when {
                size.width < MEDIUM.width -> Small(s, level)
                size.height < LARGE.height -> Medium(data, level)
                else -> Column(GlanceModifier.fillMaxSize()) {
                    Medium(data, level)
                    Spacer(GlanceModifier.height(10.dp))
                    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(Separator)) {}
                    Spacer(GlanceModifier.height(6.dp))
                    Recent(data.recent)
                }
            }
        }
    }

    @Composable
    private fun Small(s: BudgetSummary, level: Color) {
        Column(GlanceModifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            Ring(s, level, 96)
            Spacer(GlanceModifier.height(4.dp))
            Text(
                if (s.isExceeded) "over budget" else "of ${Money.format(s.limitPaise)} left",
                style = TextStyle(color = Secondary, fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }

    @Composable
    private fun Medium(data: WidgetData, level: Color) {
        val s = data.summary
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Ring(s, level, 92)
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text("PAISAPULSE · TODAY", style = TextStyle(color = Secondary, fontSize = 10.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                Text(
                    Money.format(if (s.isExceeded) s.overspentPaise else s.remainingPaise),
                    style = TextStyle(color = if (s.isExceeded) ColorProvider(level, level) else Primary, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Text(if (s.isExceeded) "over budget" else "left to spend", style = TextStyle(color = Secondary, fontSize = 12.sp), maxLines = 1)
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    "${Money.format(s.spentPaise)} of ${Money.format(s.limitPaise)} · ${data.payments} paid",
                    style = TextStyle(color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Text(levelLabel(s.level), style = TextStyle(color = ColorProvider(level, level), fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            }
        }
    }

    @Composable
    private fun Recent(items: List<Transaction>) {
        if (items.isEmpty()) {
            Text("No payments yet", style = TextStyle(color = Secondary, fontSize = 13.sp))
            return
        }
        Column(GlanceModifier.fillMaxWidth()) {
            items.forEach { tx ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(GlanceModifier.defaultWeight()) {
                        Text(tx.merchant, style = TextStyle(color = Primary, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        Text("${formatTime(tx.timestamp)} · ${tx.sourceAppName}", style = TextStyle(color = Secondary, fontSize = 11.sp), maxLines = 1)
                    }
                    val refund = tx.type == TxType.REFUND
                    Text(
                        (if (refund) "+" else "−") + Money.format(tx.amountPaise),
                        style = TextStyle(color = if (refund) ColorProvider(Green, Green) else Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }

    @Composable
    private fun Ring(s: BudgetSummary, color: Color, sizeDp: Int) {
        Box(GlanceModifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
            Image(ImageProvider(ringBitmap(if (s.isExceeded) 1f else s.progressFraction, color)), contentDescription = null, modifier = GlanceModifier.size(sizeDp.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${s.percentUsed}%", style = TextStyle(color = Primary, fontSize = if (sizeDp > 94) 22.sp else 20.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Text("used", style = TextStyle(color = Secondary, fontSize = 10.sp), maxLines = 1)
            }
        }
    }

    companion object {
        val SMALL = DpSize(110.dp, 110.dp)
        val MEDIUM = DpSize(250.dp, 110.dp)
        val LARGE = DpSize(250.dp, 250.dp)

        private val Primary = ColorProvider(day = Color(0xFF000000), night = Color(0xFFFFFFFF))
        private val Secondary = ColorProvider(day = Color(0xFF6C6C70), night = Color(0xFF98989F))
        private val Separator = ColorProvider(day = Color(0x1F3C3C43), night = Color(0x29FFFFFF))
        private val Green = Color(0xFF30C85A)

        fun levelColor(level: BudgetLevel) = when (level) {
            BudgetLevel.NORMAL -> Green
            BudgetLevel.AWARE -> Color(0xFFF5B800)
            BudgetLevel.WARNING -> Color(0xFFFF9500)
            BudgetLevel.EXCEEDED -> Color(0xFFFF3B30)
        }

        fun levelLabel(level: BudgetLevel) = when (level) {
            BudgetLevel.NORMAL -> "On track"
            BudgetLevel.AWARE -> "Halfway there"
            BudgetLevel.WARNING -> "Approaching limit"
            BudgetLevel.EXCEEDED -> "Over budget"
        }

        /** Apple-Fitness-style ring drawn to a bitmap (widgets can't draw arcs directly). */
        fun ringBitmap(fraction: Float, color: Color, px: Int = 300): Bitmap {
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val stroke = px * 0.11f
            val inset = stroke / 2 + px * 0.02f
            val rect = RectF(inset, inset, px - inset, px - inset)
            val argb = color.toArgb()
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = stroke; this.color = color.copy(alpha = 0.2f).toArgb()
            }
            c.drawArc(rect, 0f, 360f, false, track)
            val sweep = 360f * fraction.coerceIn(0f, 1f)
            if (sweep > 0f) {
                val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND
                    shader = SweepGradient(px / 2f, px / 2f, intArrayOf(color.copy(alpha = 0.7f).toArgb(), argb, argb), floatArrayOf(0f, (sweep / 360f).coerceAtLeast(0.01f), 1f))
                }
                c.save()
                c.rotate(-90f, px / 2f, px / 2f)
                c.drawArc(rect, 0f, sweep, false, arc)
                c.restore()
            }
            return bmp
        }
    }
}

class PulseWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = PulseWidget()
}
