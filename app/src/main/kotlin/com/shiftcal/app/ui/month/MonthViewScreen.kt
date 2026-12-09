package com.shiftcal.app.ui.month

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiftcal.app.domain.model.CalendarEvent
import com.shiftcal.app.domain.model.DaySchedule
import com.shiftcal.app.domain.model.PaintBrush
import com.shiftcal.app.domain.model.SecondaryTag
import com.shiftcal.app.domain.model.ShiftPreset
import com.shiftcal.app.domain.model.ShiftTimeUtils
import com.shiftcal.app.ui.theme.LocalShiftCalDarkTheme
import com.shiftcal.app.ui.theme.ShiftPalette
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun MonthGridView(
    displayedMonth: YearMonth,
    weekStartDay: DayOfWeek,
    selectedDate: LocalDate,
    schedules: Map<LocalDate, DaySchedule>,
    isPaintMode: Boolean,
    onDateClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val dates = ShiftTimeUtils.monthGridDates(displayedMonth, weekStartDay)
    val weeks = dates.chunked(7)
    val orderedWeekDays = ShiftTimeUtils.orderedDaysOfWeek(weekStartDay)

    Column(modifier = modifier.fillMaxSize()) {
        // Day of week header strip (iOS-style airy uppercase/short labels)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            orderedWeekDays.forEach { dow ->
                val isWeekend = dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY
                Text(
                    text = dow.getDisplayName(TextStyle.SHORT, Locale.getDefault()).uppercase(),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isWeekend) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                        },
                    ),
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

        // Full-height responsive month grid with subtle iOS row hairlines
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 4.dp),
        ) {
            weeks.forEachIndexed { rowIndex, week ->
                if (rowIndex > 0) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    week.forEach { date ->
                        val isCurrentMonth = YearMonth.from(date) == displayedMonth
                        val schedule = schedules[date] ?: DaySchedule(date = date)
                        MonthDayCell(
                            date = date,
                            schedule = schedule,
                            isCurrentMonth = isCurrentMonth,
                            isToday = date == today,
                            isSelected = date == selectedDate,
                            isPaintMode = isPaintMode,
                            onClick = { onDateClick(date) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthDayCell(
    date: LocalDate,
    schedule: DaySchedule,
    isCurrentMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    isPaintMode: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalShiftCalDarkTheme.current
    val shift = schedule.primaryShift
    val baseSurface = MaterialTheme.colorScheme.background

    val cellBg = if (shift != null) {
        ShiftPalette.pastelCellBackground(shift.colorArgb, isDark, baseSurface)
    } else {
        Color.Transparent
    }

    val borderStroke: BorderStroke? = when {
        isSelected && !isPaintMode -> BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
        shift != null -> BorderStroke(0.5.dp, ShiftPalette.pastelCellBorder(shift.colorArgb, isDark).copy(alpha = 0.6f))
        else -> null
    }

    val shape = RoundedCornerShape(10.dp)

    Column(
        modifier = modifier
            .alpha(if (isCurrentMonth) 1f else 0.38f)
            .clip(shape)
            .background(cellBg)
            .then(if (borderStroke != null) Modifier.border(borderStroke, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        // 1. Bigger, centered date number (iOS-style circular badge for Today)
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                fontSize = 15.sp,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                fontWeight = when {
                    isToday -> FontWeight.Bold
                    shift != null -> FontWeight.SemiBold
                    else -> FontWeight.Medium
                },
                color = if (isToday) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }

        // 2. Centered shift capsule + optional secondary tag directly below the date
        val tagCode = shift?.secondaryTagCode ?: schedule.secondaryTagOnly?.shortCode
        val tagColor = shift?.secondaryTagColorArgb ?: schedule.secondaryTagOnly?.colorArgb
        if (shift != null || !tagCode.isNullOrBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (shift != null) {
                    val badgeBg = ShiftPalette.shiftBadgeContainer(shift.colorArgb, isDark)
                    val badgeFg = ShiftPalette.readableOnColor(badgeBg)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (shift.isOvernight) {
                            Icon(
                                imageVector = Icons.Default.NightsStay,
                                contentDescription = "Overnight",
                                tint = badgeFg,
                                modifier = Modifier.size(8.dp),
                            )
                            Spacer(modifier = Modifier.width(1.5.dp))
                        }
                        Text(
                            text = shift.shortCode,
                            fontSize = 8.5.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
                if (!tagCode.isNullOrBlank() && tagColor != null) {
                    val tBg = ShiftPalette.colorFromArgb(tagColor)
                    val tFg = ShiftPalette.readableOnColor(tBg)
                    Text(
                        text = tagCode,
                        fontSize = 7.5.sp,
                        lineHeight = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = tFg,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(tBg)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }

        // Subtle centered overnight continuation cue from yesterday
        schedule.overnightSpilloverFromPreviousDay?.let { spill ->
            Text(
                text = "→${ShiftTimeUtils.formatMinute(spill.endMinute)}",
                fontSize = 7.5.sp,
                lineHeight = 9.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }

        // 3. Centered color-coded event pills stacked below the shift
        val hasShiftRow = shift != null || !tagCode.isNullOrBlank()
        val hasSpill = schedule.overnightSpilloverFromPreviousDay != null
        val maxTabs = when {
            hasShiftRow && hasSpill -> 3
            hasShiftRow || hasSpill -> 4
            else -> 5
        }
        val visibleEvents = schedule.events.take(maxTabs)
        val overflowCount = (schedule.events.size - visibleEvents.size).coerceAtLeast(0)

        visibleEvents.forEach { event ->
            MonthEventTab(event = event, isDark = isDark)
        }

        if (overflowCount > 0) {
            Text(
                text = "+$overflowCount",
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MonthEventTab(
    event: CalendarEvent,
    isDark: Boolean,
) {
    val bg = ShiftPalette.eventPillBackground(event.colorArgb, isDark)
    val fg = ShiftPalette.readableOnColor(bg)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = event.title,
            fontSize = 8.5.sp,
            lineHeight = 10.sp,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ShiftPaintBar(
    visible: Boolean,
    presets: List<ShiftPreset>,
    secondaryTags: List<SecondaryTag>,
    activeBrush: PaintBrush?,
    undoCount: Int,
    onSelectBrush: (PaintBrush) -> Unit,
    onNewPresetClick: () -> Unit,
    onNewTagClick: () -> Unit,
    onUndoClick: () -> Unit,
    onDoneClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }),
        exit = slideOutVertically(targetOffsetY = { it }),
        modifier = modifier,
    ) {
        Surface(
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Create new preset shortcut
                    FilterChip(
                        selected = false,
                        onClick = onNewPresetClick,
                        label = { Text("New Shift", maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "New shift preset",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )

                    // Saved shift preset brushes
                    presets.forEach { preset ->
                        val isSelected = activeBrush is PaintBrush.PresetBrush && activeBrush.preset.id == preset.id
                        val dotColor = ShiftPalette.colorFromArgb(preset.colorArgb)
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectBrush(PaintBrush.PresetBrush(preset)) },
                            label = {
                                Text(
                                    text = "${preset.shortCode} · ${preset.name}",
                                    maxLines = 1,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = dotColor.copy(alpha = 0.24f),
                            ),
                        )
                    }

                    // Secondary tag brushes
                    secondaryTags.forEach { tag ->
                        val isSelected = activeBrush is PaintBrush.SecondaryTagBrush &&
                            activeBrush.shortCode == tag.shortCode &&
                            activeBrush.name == tag.name
                        val tagColor = ShiftPalette.colorFromArgb(tag.colorArgb)
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onSelectBrush(
                                    PaintBrush.SecondaryTagBrush(
                                        name = tag.name,
                                        shortCode = tag.shortCode,
                                        colorArgb = tag.colorArgb,
                                    ),
                                )
                            },
                            label = { Text("Tag: ${tag.shortCode}", maxLines = 1) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(tagColor),
                                )
                            },
                        )
                    }

                    FilterChip(
                        selected = false,
                        onClick = onNewTagClick,
                        label = { Text("+ Tag", maxLines = 1) },
                    )

                    // Eraser brush
                    FilterChip(
                        selected = activeBrush is PaintBrush.ClearShiftBrush,
                        onClick = { onSelectBrush(PaintBrush.ClearShiftBrush) },
                        label = { Text("Clear Shift", maxLines = 1) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                contentDescription = "Clear shift",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (presets.isEmpty()) {
                            "Add a shift preset to start tapping dates"
                        } else {
                            "Tap dates above to stamp"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onUndoClick,
                            enabled = undoCount > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (undoCount > 0) "Undo ($undoCount)" else "Undo", fontSize = 12.sp)
                        }

                        Button(
                            onClick = onDoneClick,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Done painting",
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Done", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
