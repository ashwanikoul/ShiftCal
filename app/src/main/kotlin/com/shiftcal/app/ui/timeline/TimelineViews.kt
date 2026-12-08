package com.shiftcal.app.ui.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.DaySchedule
import com.shiftcal.app.domain.model.ResolvedShift
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.ui.theme.LocalShiftCalDarkTheme
import com.shiftcal.app.ui.theme.ShiftPalette
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun WeekTimelineView(
    weekDates: List<LocalDate>,
    selectedDate: LocalDate,
    schedules: Map<LocalDate, DaySchedule>,
    onDayHeaderClick: (LocalDate) -> Unit,
    onEventClick: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalShiftCalDarkTheme.current
    val today = LocalDate.now()
    val hourHeight = 52.dp
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    LaunchedEffect(Unit) {
        // Scroll initially to 06:00 for quick daylight visibility
        val sixAmPx = with(density) { (hourHeight * 6).roundToPx() }
        scrollState.scrollTo(sixAmPx)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Week header row with shift badges & all-day chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 44.dp, end = 4.dp, top = 4.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            weekDates.forEach { date ->
                val schedule = schedules[date] ?: DaySchedule(date)
                val shift = schedule.primaryShift
                val isToday = date == today
                val isSelected = date == selectedDate
                val headerBg = if (shift != null) {
                    ShiftPalette.pastelCellBackground(
                        shift.colorArgb,
                        isDark,
                        MaterialTheme.colorScheme.surfaceContainerLowest,
                    )
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLowest
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(headerBg)
                        .border(
                            width = if (isSelected) 1.5.dp else 0.5.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onDayHeaderClick(date) }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(3),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Box(
                        modifier = if (isToday) {
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        } else {
                            Modifier
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = date.dayOfMonth.toString(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (shift != null) {
                        val badgeBg = ShiftPalette.shiftBadgeContainer(shift.colorArgb, isDark)
                        Text(
                            text = shift.shortCode,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = ShiftPalette.readableOnColor(badgeBg),
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeBg)
                                .padding(horizontal = 3.dp, vertical = 1.dp),
                        )
                    }
                    // All-day event indicators
                    schedule.events.filter { it.isAllDay }.take(2).forEach { ev ->
                        val bg = ShiftPalette.eventPillBackground(ev.colorArgb, isDark)
                        Text(
                            text = ev.title,
                            fontSize = 7.5.sp,
                            color = ShiftPalette.readableOnColor(bg),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(3.dp))
                                .background(bg)
                                .clickable { onEventClick(ev) }
                                .padding(horizontal = 2.dp),
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        // 24-hour grid
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hourHeight * 24),
            ) {
                // Time gutter
                TimeGutter(hourHeight = hourHeight, width = 44.dp)

                // 7 day columns
                weekDates.forEach { date ->
                    val schedule = schedules[date] ?: DaySchedule(date)
                    DayTimelineColumn(
                        date = date,
                        schedule = schedule,
                        hourHeight = hourHeight,
                        isCompact = true,
                        onColumnClick = { onDayHeaderClick(date) },
                        onEventClick = onEventClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@Composable
fun DayTimelineView(
    date: LocalDate,
    schedule: DaySchedule,
    onEditShiftClick: () -> Unit,
    onAddEventClick: () -> Unit,
    onEventClick: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalShiftCalDarkTheme.current
    val hourHeight = 60.dp
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val dateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())

    LaunchedEffect(date) {
        val targetHour = schedule.primaryShift?.takeIf { !it.isAllDay }?.startMinute?.div(60)?.minus(1)?.coerceIn(0, 18) ?: 7
        val px = with(density) { (hourHeight * targetHour).roundToPx() }
        scrollState.scrollTo(px)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Day summary card
        val shift = schedule.primaryShift
        val cardBg = if (shift != null) {
            ShiftPalette.pastelCellBackground(shift.colorArgb, isDark, MaterialTheme.colorScheme.surfaceContainerLow)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }

        Surface(
            color = cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .clickable(onClick = onEditShiftClick),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = date.format(dateFormatter),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (shift != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (shift.isOvernight) {
                                Icon(Icons.Default.NightsStay, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                            Text(
                                text = "${shift.title} · ${shift.formattedTimeRange}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            shift.secondaryTagCode?.let { code ->
                                Text(
                                    text = "[$code]",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "No shift assigned · Tap to assign",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                FilledTonalButton(onClick = onAddEventClick) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Event")
                }
            }
        }

        // All-day events bar
        val allDayEvents = schedule.events.filter { it.isAllDay }
        if (allDayEvents.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                allDayEvents.forEach { ev ->
                    val bg = ShiftPalette.eventPillBackground(ev.colorArgb, isDark)
                    Surface(
                        color = bg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEventClick(ev) },
                    ) {
                        Text(
                            text = "All day · ${ev.title}",
                            color = ShiftPalette.readableOnColor(bg),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        // 24-hour vertical timeline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hourHeight * 24),
            ) {
                TimeGutter(hourHeight = hourHeight, width = 54.dp)
                DayTimelineColumn(
                    date = date,
                    schedule = schedule,
                    hourHeight = hourHeight,
                    isCompact = false,
                    onColumnClick = onEditShiftClick,
                    onEventClick = onEventClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun TimeGutter(
    hourHeight: Dp,
    width: Dp,
) {
    Column(modifier = Modifier.width(width)) {
        for (hour in 0..23) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hourHeight),
                contentAlignment = Alignment.TopEnd,
            ) {
                Text(
                    text = "%02d:00".format(hour),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.padding(end = 6.dp, top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun DayTimelineColumn(
    date: LocalDate,
    schedule: DaySchedule,
    hourHeight: Dp,
    isCompact: Boolean,
    onColumnClick: () -> Unit,
    onEventClick: (CalendarEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalShiftCalDarkTheme.current
    val zone = ZoneId.systemDefault()
    val gridLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    val baseSurface = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier
            .border(width = 0.5.dp, color = gridLineColor)
            .clickable(onClick = onColumnClick),
    ) {
        // 24 hourly divider lines
        for (hour in 0..23) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = hourHeight * hour)
                    .height(0.5.dp)
                    .background(gridLineColor),
            )
        }

        // 1. Overnight spillover band from yesterday (00:00 -> endMinute)
        schedule.overnightSpilloverFromPreviousDay?.let { prevShift ->
            if (!prevShift.isAllDay && prevShift.endMinute > 0) {
                ShiftBandBlock(
                    shift = prevShift,
                    startMinute = 0,
                    endMinute = prevShift.endMinute.coerceIn(15, 1440),
                    hourHeight = hourHeight,
                    label = if (isCompact) "←${prevShift.shortCode}" else "${prevShift.title} (overnight until ${ShiftTimeUtils.formatMinute(prevShift.endMinute)})",
                    isDark = isDark,
                    baseSurface = baseSurface,
                )
            }
        }

        // 2. Today's primary shift background band
        schedule.primaryShift?.let { shift ->
            if (!shift.isAllDay) {
                val endMin = if (shift.isOvernight || shift.endMinute <= shift.startMinute) {
                    1440
                } else {
                    shift.endMinute.coerceAtLeast(shift.startMinute + 30)
                }
                ShiftBandBlock(
                    shift = shift,
                    startMinute = shift.startMinute,
                    endMinute = endMin,
                    hourHeight = hourHeight,
                    label = if (isCompact) shift.shortCode else "${shift.title} · ${shift.formattedTimeRange}",
                    isDark = isDark,
                    baseSurface = baseSurface,
                )
            }
        }

        // 3. Timed Google Calendar events in foreground
        val timedEvents = schedule.events.filter { !it.isAllDay }
        timedEvents.forEach { event ->
            val dayStartMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEndMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val clampedStart = event.startMillis.coerceIn(dayStartMillis, dayEndMillis)
            val clampedEnd = event.endMillis.coerceIn(clampedStart + 15 * 60_000L, dayEndMillis)

            val startLocal = Instant.ofEpochMilli(clampedStart).atZone(zone)
            val startMinutes = startLocal.hour * 60 + startLocal.minute
            val durationMins = ((clampedEnd - clampedStart) / 60_000L).toInt().coerceAtLeast(25)

            val topOffset = hourHeight * (startMinutes / 60f)
            val blockHeight = (hourHeight * (durationMins / 60f)).coerceAtLeast(22.dp)
            val pillBg = ShiftPalette.eventPillBackground(event.colorArgb, isDark)
            val pillFg = ShiftPalette.readableOnColor(pillBg)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 2.dp else 6.dp)
                    .offset(y = topOffset)
                    .height(blockHeight)
                    .clip(RoundedCornerShape(if (isCompact) 5.dp else 8.dp))
                    .background(pillBg)
                    .clickable { onEventClick(event) }
                    .padding(horizontal = if (isCompact) 3.dp else 8.dp, vertical = 2.dp),
            ) {
                Column {
                    Text(
                        text = event.title,
                        color = pillFg,
                        fontSize = if (isCompact) 9.sp else 12.sp,
                        lineHeight = if (isCompact) 10.sp else 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (isCompact) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isCompact && durationMins >= 45) {
                        val fmt = DateTimeFormatter.ofPattern("HH:mm")
                        val rangeStr = "${Instant.ofEpochMilli(event.startMillis).atZone(zone).format(fmt)} – ${Instant.ofEpochMilli(event.endMillis).atZone(zone).format(fmt)}"
                        Text(
                            text = if (event.location.isNotBlank()) "$rangeStr · ${event.location}" else rangeStr,
                            color = pillFg.copy(alpha = 0.88f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // 4. Current time red indicator line on today
        if (date == LocalDate.now()) {
            val now = LocalTime.now()
            val nowMins = now.hour * 60 + now.minute
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = hourHeight * (nowMins / 60f))
                    .height(2.dp)
                    .background(Color(0xFFEF4444)),
            )
        }
    }
}

@Composable
private fun ShiftBandBlock(
    shift: ResolvedShift,
    startMinute: Int,
    endMinute: Int,
    hourHeight: Dp,
    label: String,
    isDark: Boolean,
    baseSurface: Color,
) {
    val top = hourHeight * (startMinute / 60f)
    val height = (hourHeight * ((endMinute - startMinute).coerceAtLeast(15) / 60f))
    val bandBg = ShiftPalette.pastelCellBackground(shift.colorArgb, isDark, baseSurface)
    val borderColor = ShiftPalette.pastelCellBorder(shift.colorArgb, isDark)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = top)
            .height(height)
            .background(bandBg)
            .border(width = 1.dp, color = borderColor)
            .padding(horizontal = 4.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
