package com.shiftcal.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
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
import com.shiftcal.app.MainActivity
import com.shiftcal.app.ShiftCalApplication
import com.shiftcal.app.domain.model.DaySchedule
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.ui.theme.ShiftPalette
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale

object WidgetUpdater {
    suspend fun refreshAll(context: Context) {
        runCatching { MonthlyGlanceWidget().updateAll(context) }
        runCatching { UpcomingShiftsWidget().updateAll(context) }
    }
}

class MonthlyGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ShiftCalApplication
        val prefs = app.preferencesRepository.currentPreferences()
        val month = YearMonth.now()
        val dates = ShiftTimeUtils.monthGridDates(month, prefs.weekStartDay)
        val schedules = app.repository.getSchedulesSnapshot(dates)
        val weekHeaders = ShiftTimeUtils.orderedDaysOfWeek(prefs.weekStartDay)
            .map { it.getDisplayName(JavaTextStyle.NARROW, Locale.getDefault()) }

        provideContent {
            GlanceTheme {
                MonthlyWidgetContent(
                    month = month,
                    weekHeaders = weekHeaders,
                    dates = dates,
                    schedules = schedules,
                )
            }
        }
    }
}

@Composable
private fun MonthlyWidgetContent(
    month: YearMonth,
    weekHeaders: List<String>,
    dates: List<LocalDate>,
    schedules: Map<LocalDate, DaySchedule>,
) {
    val today = LocalDate.now()
    val title = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
    val weeks = dates.chunked(7)
    val surfaceColor = Color(0xFFF8FAFC)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(surfaceColor))
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(8.dp),
    ) {
        Text(
            text = title,
            style = TextStyle(
                color = ColorProvider(Color(0xFF0F172A)),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = GlanceModifier.padding(bottom = 4.dp),
        )

        Row(modifier = GlanceModifier.fillMaxWidth()) {
            weekHeaders.forEach { dayLetter ->
                Box(
                    modifier = GlanceModifier.defaultWeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = dayLetter,
                        style = TextStyle(
                            color = ColorProvider(Color(0xFF64748B)),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
            }
        }

        Spacer(GlanceModifier.height(3.dp))

        weeks.forEach { week ->
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .defaultWeight(),
            ) {
                week.forEach { date ->
                    val schedule = schedules[date]
                    val shift = schedule?.primaryShift
                    val isCurrentMonth = YearMonth.from(date) == month
                    val cellColor = if (shift != null) {
                        ShiftPalette.colorFromArgb(shift.colorArgb)
                            .copy(alpha = if (isCurrentMonth) 0.28f else 0.12f)
                            .compositeOver(Color.White)
                    } else {
                        if (date == today) Color(0xFFE0F2FE) else Color.White
                    }

                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .padding(1.dp)
                            .background(ColorProvider(cellColor))
                            .cornerRadius(5.dp)
                            .padding(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = TextStyle(
                                color = ColorProvider(
                                    when {
                                        date == today -> Color(0xFF0284C7)
                                        isCurrentMonth -> Color(0xFF0F172A)
                                        else -> Color(0xFF94A3B8)
                                    },
                                ),
                                fontSize = 9.sp,
                                fontWeight = if (date == today || shift != null) FontWeight.Bold else FontWeight.Normal,
                            ),
                        )
                        if (shift != null) {
                            Text(
                                text = shift.shortCode,
                                style = TextStyle(
                                    color = ColorProvider(Color(0xFF1E293B)),
                                    fontSize = 7.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                            )
                        }
                        if (schedule != null && schedule.events.isNotEmpty()) {
                            val dotColor = ShiftPalette.colorFromArgb(schedule.events.first().colorArgb)
                            Box(
                                modifier = GlanceModifier
                                    .size(4.dp)
                                    .cornerRadius(2.dp)
                                    .background(ColorProvider(dotColor)),
                            ) {}
                        }
                    }
                }
            }
        }
    }
}

class MonthlyGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthlyGlanceWidget()
}

class UpcomingShiftsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as ShiftCalApplication
        val today = LocalDate.now()
        val dates = List(6) { idx -> today.plusDays(idx.toLong()) }
        val schedules = app.repository.getSchedulesSnapshot(dates)

        provideContent {
            GlanceTheme {
                UpcomingWidgetContent(dates = dates, schedules = schedules)
            }
        }
    }
}

@Composable
private fun UpcomingWidgetContent(
    dates: List<LocalDate>,
    schedules: Map<LocalDate, DaySchedule>,
) {
    val dayFmt = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xFFF8FAFC)))
            .cornerRadius(16.dp)
            .clickable(actionStartActivity<MainActivity>())
            .padding(10.dp),
    ) {
        Text(
            text = "Upcoming Shifts",
            style = TextStyle(
                color = ColorProvider(Color(0xFF0F172A)),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = GlanceModifier.padding(bottom = 6.dp),
        )

        dates.forEach { date ->
            val schedule = schedules[date] ?: DaySchedule(date)
            val shift = schedule.primaryShift
            val rowBg = if (shift != null) {
                ShiftPalette.colorFromArgb(shift.colorArgb).copy(alpha = 0.22f).compositeOver(Color.White)
            } else {
                Color.White
            }

            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .background(ColorProvider(rowBg))
                    .cornerRadius(8.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = date.format(dayFmt),
                    style = TextStyle(
                        color = ColorProvider(Color(0xFF0F172A)),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = GlanceModifier.width(50.dp),
                )
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = shift?.let { "${it.title} · ${it.formattedTimeRange}" } ?: "No shift",
                        style = TextStyle(
                            color = ColorProvider(if (shift != null) Color(0xFF0F172A) else Color(0xFF64748B)),
                            fontSize = 11.sp,
                            fontWeight = if (shift != null) FontWeight.Medium else FontWeight.Normal,
                        ),
                        maxLines = 1,
                    )
                    if (schedule.events.isNotEmpty()) {
                        val summary = schedule.events.take(2).joinToString(" · ") { it.title }
                        Text(
                            text = summary,
                            style = TextStyle(
                                color = ColorProvider(Color(0xFF334155)),
                                fontSize = 9.sp,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

class UpcomingShiftsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = UpcomingShiftsWidget()
}
